package com.eliel.asistente

import org.junit.Assert.assertEquals
import org.junit.Test

class NexoContactMatchTest {
    @Test fun exactNameWinsAndDuplicateNumberIsNotAmbiguity() {
        val result = NexoContactMatch.resolve("Jose", listOf(
            NexoContactMatch.Entry("José Pérez", "61112222"),
            NexoContactMatch.Entry("José", "+507 63334444"),
            NexoContactMatch.Entry("Jose", "6333-4444")
        ))
        assertEquals(NexoContactMatch.Result.Unique("50763334444"), result)
    }

    @Test fun sameNameDifferentNumbersAsksForClarification() {
        assertEquals(NexoContactMatch.Result.Ambiguous, NexoContactMatch.resolve("Ana", listOf(
            NexoContactMatch.Entry("Ana Pérez", "61111111"),
            NexoContactMatch.Entry("Ana Díaz", "62222222")
        )))
    }

    @Test fun blankAndSubstringDoNotOpenTheWrongChat() {
        val contacts = listOf(NexoContactMatch.Entry("Mariana", "61111111"))
        assertEquals(NexoContactMatch.Result.None, NexoContactMatch.resolve("Ana", contacts))
        assertEquals(NexoContactMatch.Result.None, NexoContactMatch.resolve(" ", contacts))
    }
}
