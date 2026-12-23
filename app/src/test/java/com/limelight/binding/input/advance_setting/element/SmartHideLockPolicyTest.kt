package com.limelight.binding.input.advance_setting.element

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartHideLockPolicyTest {

    @Test
    fun cursorHiddenIsLockedWithoutTextInput() {
        assertTrue(SmartHideLockPolicy.isLocked(hostCursorVisible = false, textInputActive = false))
    }

    @Test
    fun cursorVisibleIsUnlocked() {
        assertFalse(SmartHideLockPolicy.isLocked(hostCursorVisible = true, textInputActive = false))
    }

    @Test
    fun textInputIsTreatedAsUnlockedEvenWhenCursorHidden() {
        assertFalse(SmartHideLockPolicy.isLocked(hostCursorVisible = false, textInputActive = true))
    }

    @Test
    fun textInputHasStateWithoutCursorReport() {
        assertTrue(SmartHideLockPolicy.hasState(hostCursorVisible = null, textInputActive = true))
        assertFalse(SmartHideLockPolicy.isLocked(hostCursorVisible = null, textInputActive = true))
    }

    @Test
    fun noSignalOutsideTextInputLeavesSmartHideInactive() {
        assertFalse(SmartHideLockPolicy.hasState(hostCursorVisible = null, textInputActive = false))
    }

    @Test
    fun cursorReportHasStateOutsideTextInput() {
        assertTrue(SmartHideLockPolicy.hasState(hostCursorVisible = true, textInputActive = false))
        assertTrue(SmartHideLockPolicy.hasState(hostCursorVisible = false, textInputActive = false))
    }

    @Test
    fun releasingTextInputIsUnlockedWhileCursorReportIsStale() {
        assertFalse(SmartHideLockPolicy.isLocked(
            hostCursorVisible = false, textInputActive = false, releasingInput = true))
    }

    @Test
    fun releaseGraceEndsBackToCursorReport() {
        assertTrue(SmartHideLockPolicy.isLocked(
            hostCursorVisible = false, textInputActive = false, releasingInput = false))
    }

    @Test
    fun releaseGraceKeepsVisibleCursorUnlocked() {
        assertFalse(SmartHideLockPolicy.isLocked(
            hostCursorVisible = true, textInputActive = false, releasingInput = true))
    }
}
