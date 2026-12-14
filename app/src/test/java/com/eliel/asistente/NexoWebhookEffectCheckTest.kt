package com.eliel.asistente

import org.junit.Assert.*
import org.junit.Test

class NexoWebhookEffectCheckTest {
    @Test fun aSuccessfulResponseCannotVerifyAnEffect() {
        for (code in 200..299) {
            val check = NexoWebhookEffectCheck.fromHttp(code)
            assertEquals(NexoWebhookEffectCheck.ACCEPTED, check)
            assertTrue(check.needsReview)
        }
    }

    @Test fun redirectsAndErrorsRequireManualReview() {
        assertEquals(NexoWebhookEffectCheck.REDIRECTED, NexoWebhookEffectCheck.fromHttp(307))
        assertTrue(NexoWebhookEffectCheck.fromHttp(307).needsReview)
        assertTrue(NexoWebhookEffectCheck.fromHttp(404).needsReview)
        assertTrue(NexoWebhookEffectCheck.fromHttp(503).needsReview)
    }

    @Test fun verificationAndUncertaintyCanBeRestoredSeparately() {
        assertFalse(NexoWebhookEffectCheck.fromStored(null).needsReview)
        assertFalse(NexoWebhookEffectCheck.fromStored("OBSERVED").needsReview)
        assertFalse(NexoWebhookEffectCheck.fromStored("NOT_OBSERVED").needsReview)
        assertTrue(NexoWebhookEffectCheck.fromStored("UNCERTAIN").needsReview)
        assertTrue(NexoWebhookEffectCheck.fromStored("unknown").needsReview)
    }
}
