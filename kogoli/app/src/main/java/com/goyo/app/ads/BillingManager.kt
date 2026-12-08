package com.goyo.app.ads

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.goyo.app.data.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** 광고 제거 1회 결제(비소모성). 환불되면 다음 확인 때 광고가 다시 나옵니다. */
@Singleton
class BillingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) : PurchasesUpdatedListener {

    data class State(
        val price: String = "",
        val ready: Boolean = false,
        @androidx.annotation.StringRes val message: Int? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var details: ProductDetails? = null

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    fun connect() {
        if (client.isReady) {
            refresh()
            return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    _state.value = _state.value.copy(ready = true)
                    refresh()
                }
            }

            override fun onBillingServiceDisconnected() {
                _state.value = _state.value.copy(ready = false)
            }
        })
    }

    /** 상품 가격과 구매 상태를 다시 읽습니다(구매 복원 겸용) */
    fun refresh(userAction: Boolean = false) {
        if (!client.isReady) {
            if (userAction) _state.value = _state.value.copy(message = com.goyo.app.R.string.billing_no_connect)
            connect()
            return
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(PRODUCT_ID)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build(),
            ),
        ).build()
        client.queryProductDetailsAsync(params) { result, list ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                details = list.productDetailsList.firstOrNull()
                details?.oneTimePurchaseOfferDetails?.formattedPrice?.let { p ->
                    _state.value = _state.value.copy(price = p)
                }
            }
        }
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
        ) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                if (userAction) _state.value = _state.value.copy(message = com.goyo.app.R.string.billing_check_failed)
                return@queryPurchasesAsync
            }
            val owned = purchases.filter { PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
            owned.forEach(::acknowledge)
            scope.launch {
                settings.setAdsRemoved(owned.isNotEmpty())
                if (userAction) {
                    _state.value = _state.value.copy(message = if (owned.isNotEmpty()) com.goyo.app.R.string.billing_restored else com.goyo.app.R.string.billing_nothing)
                }
            }
        }
    }

    fun purchase(activity: Activity) {
        val d = details
        if (!client.isReady || d == null) {
            _state.value = _state.value.copy(message = com.goyo.app.R.string.billing_unavailable)
            connect()
            return
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()))
            .build()
        client.launchBillingFlow(activity, params)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases.orEmpty()
                .filter { PRODUCT_ID in it.products }
                .forEach { p ->
                    if (p.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        acknowledge(p)
                        scope.launch {
                            settings.setAdsRemoved(true)
                            _state.value = _state.value.copy(message = com.goyo.app.R.string.billing_done)
                        }
                    } else if (p.purchaseState == Purchase.PurchaseState.PENDING) {
                        _state.value = _state.value.copy(message = com.goyo.app.R.string.billing_pending)
                    }
                }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> refresh(userAction = true)
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            else -> _state.value = _state.value.copy(message = com.goyo.app.R.string.billing_failed)
        }
    }

    private fun acknowledge(p: Purchase) {
        if (p.isAcknowledged) return
        client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
    }

    fun consumeMessage() {
        _state.value = _state.value.copy(message = null)
    }

    companion object {
        const val PRODUCT_ID = "remove_ads"
        /** 가격 시험 전 값(PRD 12장) */
    }
}
