package com.goyo.app.ui

import com.goyo.app.service.MeasureStatus
import com.goyo.app.ui.measure.finishMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FinishMessageTest {
    @Test
    fun beforeStartAndShortAreDifferent() {
        assertNull(finishMessage(MeasureStatus(finishedShort = true, finishedBeforeStart = true)))
        assertEquals(com.goyo.app.R.string.measure_too_short, finishMessage(MeasureStatus(finishedShort = true)))
    }
}
