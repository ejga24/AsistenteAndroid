package com.eliel.asistente

import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NexoVisionRequestTest {
    private class Connection : HttpURLConnection(URL("https://example.invalid")) {
        var disconnects = 0
        override fun disconnect() { disconnects++ }
        override fun usingProxy() = false
        override fun connect() = Unit
    }

    @Test
    fun closingVisionDisconnectsTheActiveRequestAndPreventsAnother() {
        val request = NexoVisionRequest()
        val connection = Connection()
        request.attach(connection)

        request.cancel()
        request.cancel()

        assertEquals(1, connection.disconnects)
        assertThrows(CancellationException::class.java) { request.checkActive() }
        assertThrows(CancellationException::class.java) { request.attach(Connection()) }
    }

    @Test
    fun finishedRequestDoesNotKeepTheConnection() {
        val request = NexoVisionRequest()
        val connection = Connection()
        request.attach(connection)
        request.detach()
        request.cancel()
        assertEquals(0, connection.disconnects)
    }
}
