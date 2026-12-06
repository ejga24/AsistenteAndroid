package com.eliel.asistente

import java.text.Normalizer
import java.util.Locale

/** The whole supported memory vocabulary. Never retain user-supplied text or identifiers. */
internal object NexoContextPolicy {
    const val RETENTION_MILLIS = 24L * 60 * 60 * 1000

    data class KnownApp(val packageName: String, val label: String)

    private val knownApps = listOf(
        KnownApp("com.spotify.music", "Spotify"),
        KnownApp("com.waze", "Waze"),
        KnownApp("com.google.android.youtube", "YouTube"),
        KnownApp("com.google.android.apps.maps", "Google Maps"),
    ).associateBy { it.packageName }

    private val reopenPhrases = setOf(
        "abre la misma app", "abre la misma aplicacion", "abre esa app",
        "abre esa aplicacion", "abre la ultima app", "abre la ultima aplicacion",
        "vuelve a la misma app", "vuelve a la misma aplicacion",
        "vuelve a la ultima app", "vuelve a la ultima aplicacion",
    )

    fun isReopenRequest(command: String): Boolean {
        val normalized = Normalizer.normalize(command, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[¿?¡!.,]"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
        return normalized in reopenPhrases
    }

    fun knownApp(packageName: String): KnownApp? = knownApps[packageName]

    fun encode(packageName: String, now: Long): String? =
        knownApp(packageName)?.let { "${it.packageName}|${now}" }

    fun resolve(stored: String, now: Long): KnownApp? {
        val packageName = stored.substringBefore('|')
        val timestamp = stored.substringAfter('|', "").toLongOrNull() ?: return null
        if (timestamp <= 0L || now < timestamp || now - timestamp >= RETENTION_MILLIS) return null
        return knownApp(packageName)
    }
}
