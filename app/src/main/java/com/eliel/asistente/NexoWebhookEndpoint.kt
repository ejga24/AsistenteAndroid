package com.eliel.asistente

import java.net.URI

object NexoWebhookEndpoint {
    private val shape = Regex("/api/webhook/[A-Za-z0-9_-]{20,128}")

    fun parse(input: String): URI? {
        if (input.length !in 30..512) return null
        val uri = runCatching { URI(input) }.getOrNull() ?: return null
        if (!"https".equals(uri.scheme, ignoreCase = true) || uri.isOpaque ||
            uri.host.isNullOrBlank() || uri.rawUserInfo != null ||
            uri.rawQuery != null || uri.rawFragment != null ||
            uri.rawAuthority?.endsWith(":") != false ||
            !(uri.port == -1 || uri.port in 1..65535) ||
            !shape.matches(uri.rawPath.orEmpty())
        ) return null
        return uri
    }
}
