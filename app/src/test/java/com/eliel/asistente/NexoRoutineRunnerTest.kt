package com.eliel.asistente

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexoRoutineRunnerTest {
    private val quiet = NexoRoutineStep.QUIET
    private val medium = NexoRoutineStep.NORMAL_VOLUME
    private val waze = NexoRoutineStep.OPEN_WAZE

    @Test fun appLaunchIsTerminalAndStepCountBounded() {
        assertFalse(NexoRoutineRunner.valid(emptyList()))
        assertFalse(NexoRoutineRunner.valid(List(7) { quiet }))
        assertFalse(NexoRoutineRunner.valid(listOf(waze, quiet)))
        assertFalse(NexoRoutineRunner.valid(listOf(waze, NexoRoutineStep.OPEN_SPOTIFY)))
        assertTrue(NexoRoutineRunner.valid(listOf(quiet, waze)))
    }

    @Test fun deniedStepPreventsAllSideEffects() {
        val performed = mutableListOf<NexoRoutineStep>()
        val result = NexoRoutineRunner.run(listOf(quiet, waze), check = {
            if (it == waze) "La app no está disponible." else null
        }, perform = {
            performed.add(it)
            null
        })
        assertEquals(NexoRoutineResult(0, "La app no está disponible."), result)
        assertTrue(performed.isEmpty())
    }

    @Test fun anExecutionFailureStopsRemainingSteps() {
        val performed = mutableListOf<NexoRoutineStep>()
        val result = NexoRoutineRunner.run(listOf(quiet, medium, waze), check = { null }, perform = {
            performed.add(it)
            if (it == medium) "Error de volumen" else null
        })
        assertEquals(NexoRoutineResult(1, "Error de volumen"), result)
        assertEquals(listOf(quiet, medium), performed)
    }

    @Test fun changedAuthorizationStopsAtTheNextStep() {
        var unlocked = true
        val performed = mutableListOf<NexoRoutineStep>()
        val result = NexoRoutineRunner.run(listOf(quiet, waze), check = {
            if (!unlocked) "Desbloquea la tablet." else null
        }, perform = {
            performed.add(it)
            unlocked = false
            null
        })
        assertEquals(NexoRoutineResult(1, "Desbloquea la tablet."), result)
        assertEquals(listOf(quiet), performed)
    }

    @Test fun onlyApprovedOrderedStepsAreExecuted() {
        val performed = mutableListOf<NexoRoutineStep>()
        val result = NexoRoutineRunner.run(listOf(quiet, waze), check = { null }, perform = {
            performed.add(it)
            null
        })
        assertEquals(NexoRoutineResult(2, null), result)
        assertEquals(listOf(quiet, waze), performed)
    }
}
