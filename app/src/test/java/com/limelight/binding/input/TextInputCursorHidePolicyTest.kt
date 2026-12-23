package com.limelight.binding.input

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextInputCursorHidePolicyTest {

    @Test
    fun hiddenReportIsSuppressedDuringTextInput() {
        assertTrue(TextInputCursorHidePolicy.suppressesHiddenReport(
            textInputActive = true, releasedAtMs = 0L, nowMs = 1_000L))
    }

    @Test
    fun hiddenReportIsSuppressedWithinReleaseGrace() {
        assertTrue(TextInputCursorHidePolicy.suppressesHiddenReport(
            textInputActive = false,
            releasedAtMs = 1_000L,
            nowMs = 1_000L + TextInputCursorHidePolicy.RELEASE_GRACE_MS - 1))
    }

    @Test
    fun hiddenReportIsCountedAfterReleaseGraceExpires() {
        assertFalse(TextInputCursorHidePolicy.suppressesHiddenReport(
            textInputActive = false,
            releasedAtMs = 1_000L,
            nowMs = 1_000L + TextInputCursorHidePolicy.RELEASE_GRACE_MS))
    }

    @Test
    fun hiddenReportIsCountedWithNoTextInputHistory() {
        assertFalse(TextInputCursorHidePolicy.suppressesHiddenReport(
            textInputActive = false, releasedAtMs = 0L, nowMs = 5_000L))
    }
}
