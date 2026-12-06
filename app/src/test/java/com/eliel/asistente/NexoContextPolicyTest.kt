package com.eliel.asistente

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NexoContextPolicyTest {
    @Test
    fun acceptsOnlyUnambiguousFollowUps() {
        assertTrue(NexoContextPolicy.isReopenRequest("¿Abre la última app?"))
        assertTrue(NexoContextPolicy.isReopenRequest("VUELVE A LA MISMA APLICACIÓN"))
        assertFalse(NexoContextPolicy.isReopenRequest("No abras la misma app"))
        assertFalse(NexoContextPolicy.isReopenRequest("Abre la misma app y manda dinero"))
        assertFalse(NexoContextPolicy.isReopenRequest("¿Por qué le dijiste abre la misma app?"))
    }

    @Test
    fun retainsOnlyAnAllowedAppAndExpires() {
        val time = 1_234_567L
        val stored = NexoContextPolicy.encode("com.spotify.music", time)!!
        assertEquals("Spotify", NexoContextPolicy.resolve(stored, time + 20)?.label)
        assertNull(NexoContextPolicy.resolve(stored, time + NexoContextPolicy.RETENTION_MILLIS))
        assertNull(NexoContextPolicy.resolve(stored, time - 1))
        assertNull(NexoContextPolicy.encode("com.whatsapp", time))
        assertNull(NexoContextPolicy.resolve("com.whatsapp|$time", time))
        assertNull(NexoContextPolicy.resolve("com.spotify.music|corrupt", time))
        assertNull(NexoContextPolicy.resolve("com.spotify.music|0", time))
    }
}
