package com.goyo.app.ui

import com.goyo.app.service.MeasureStatus
import com.goyo.app.ui.measure.finishMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinishMessageTest {
    @Test
    fun beforeStartAndShortAreDifferent() {
        val before = finishMessage(MeasureStatus(finishedShort = true, finishedBeforeStart = true))
        assertTrue(before.endsWith("측정 시작 전에 꺼서 기록하지 않았어요"))
        assertEquals("측정한 시간이 1시간보다 짧아 기록하지 않았어요", finishMessage(MeasureStatus(finishedShort = true)))
    }
}
