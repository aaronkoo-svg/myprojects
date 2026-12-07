// 감지기: Android 의존성 없는 순수 Kotlin. WAV 파일로 단위 테스트(./gradlew :detector:test)
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
