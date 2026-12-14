package com.eliel.asistente

/** The HTTP response and the observed remote effect are distinct evidence. */
internal enum class NexoWebhookEffectCheck(val needsReview: Boolean, val message: String) {
    NONE(false, ""),
    ACCEPTED(true, "El servidor aceptó el evento. Aún falta comprobar si la acción ocurrió."),
    REDIRECTED(true, "El servidor respondió con una redirección y NEXO no la siguió. Comprueba la acción antes de repetir."),
    UNCERTAIN(true, "No se confirmó la entrega ni el efecto. Comprueba Home Assistant antes de repetir."),
    OBSERVED(false, "Acción observada y confirmada por ti. NEXO no la verificó automáticamente."),
    NOT_OBSERVED(false, "Marcaste que no observaste la acción. Revisa el historial del servidor antes de repetir.");

    companion object {
        fun fromHttp(code: Int) = when (code) {
            in 200..299 -> ACCEPTED
            in 300..399 -> REDIRECTED
            else -> UNCERTAIN
        }

        fun fromStored(value: String?) = if (value == null) NONE else
            entries.firstOrNull { it.name == value } ?: UNCERTAIN
    }
}
