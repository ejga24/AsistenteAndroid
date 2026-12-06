package com.eliel.asistente

import android.graphics.Bitmap

internal data class NexoVisionResult(val summary: String)

internal enum class NexoVisionPrompt(val label: String, val instruction: String) {
    DESCRIBE("Describir escena", "Describe brevemente los objetos y detalles visibles más útiles."),
    READ_TEXT("Leer texto", "Transcribe el texto visible respetando su orden. Señala lo ilegible; no lo inventes."),
    COMPARE_DETAILS("Revisar detalles", "Destaca los detalles visibles que merecen atención y qué no se puede determinar solo con esta imagen.");
}

internal interface NexoVisionEngine {
    fun analyze(bitmap: Bitmap, prompt: NexoVisionPrompt, request: NexoVisionRequest): Result<NexoVisionResult>
}

/** Disconnects the request when the user closes Vision; bytes already sent cannot be recalled. */
internal class NexoVisionRequest {
    private var cancelled = false
    private var connection: java.net.HttpURLConnection? = null

    @Synchronized
    fun attach(value: java.net.HttpURLConnection) {
        checkActive()
        connection = value
    }

    @Synchronized
    fun checkActive() {
        if (cancelled) throw java.util.concurrent.CancellationException("Vision cancelada")
    }

    @Synchronized
    fun detach() {
        connection = null
    }

    fun cancel() {
        val active = synchronized(this) {
            cancelled = true
            connection.also { connection = null }
        }
        active?.disconnect()
    }
}
