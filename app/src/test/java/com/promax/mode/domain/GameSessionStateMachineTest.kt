package com.promax.mode.domain

import com.promax.mode.domain.model.GameSessionPhase
import com.promax.mode.domain.session.GameSessionStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSessionStateMachineTest {
    @Test
    fun completeSessionLifecycleReturnsToIdle() {
        val machine = GameSessionStateMachine()
        assertTrue(machine.begin("com.example.game", 100L))
        assertEquals(GameSessionPhase.STARTING_GAME, machine.state.value.phase)
        assertTrue(machine.markInGame(200L))
        assertTrue(machine.pauseOrSwitch(300L))
        assertTrue(machine.resume(400L))
        assertTrue(machine.beginExit("game closed", 500L))
        assertTrue(machine.finishExit(600L))
        assertEquals(GameSessionPhase.IDLE, machine.state.value.phase)
        assertEquals(null, machine.state.value.packageName)
    }

    @Test
    fun rejectsInvalidTransitions() {
        val machine = GameSessionStateMachine()
        assertFalse(machine.markInGame())
        assertFalse(machine.begin(" "))
        assertTrue(machine.begin("com.example.game"))
        assertFalse(machine.begin("com.other.game"))
        assertFalse(machine.finishExit())
    }
}
