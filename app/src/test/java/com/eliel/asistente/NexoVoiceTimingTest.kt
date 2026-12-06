package com.eliel.asistente

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NexoVoiceTimingTest {
    @Test fun prefersPanamaSpanishIfInstalled() {
        assertEquals("es-PA", NexoVoiceTiming.chooseInstalledSpanish(listOf("en-US", "es-ES", "es_PA", "es-MX")))
    }

    @Test fun prefersLatinAmericanPackOverOtherSpanishVariants() {
        assertEquals("es-MX", NexoVoiceTiming.chooseInstalledSpanish(listOf("ca-ES", "es-ES", "es-MX")))
    }

    @Test fun neverSelectsAnotherLanguageForSpanishRecognition() {
        assertNull(NexoVoiceTiming.chooseInstalledSpanish(listOf("en-US", "pt-BR")))
    }

    @Test fun measuresOnlyObservedEndOfSpeechWithoutAnAbsoluteTimestamp() {
        assertEquals(350L, NexoVoiceTiming.finalizationMs(650L, 1000L))
        assertNull(NexoVoiceTiming.finalizationMs(null, 1000L))
        assertNull(NexoVoiceTiming.finalizationMs(1000L, 650L))
    }
}
