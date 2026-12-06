package com.eliel.asistente

enum class NexoRoutineStep(val label: String, val tool: String, val argument: Int? = null) {
    QUIET("Volumen multimedia al 25 %", "set_volume", 25),
    NORMAL_VOLUME("Volumen multimedia al 50 %", "set_volume", 50),
    OPEN_WAZE("Abrir Waze", "open_app"),
    OPEN_SPOTIFY("Abrir Spotify", "open_app"),
    OPEN_YOUTUBE("Abrir YouTube", "open_app");

    // Application launches are terminal: execution must not continue outside the visible Hub.
    val terminal: Boolean get() = tool == "open_app"
}

data class NexoRoutine(val id: String, val name: String, val steps: List<NexoRoutineStep>)

data class NexoRoutineResult(val completed: Int, val error: String?)

object NexoRoutineRunner {
    const val MAX_STEPS = 6
    const val MAX_ROUTINES = 12
    const val MAX_NAME = 40

    fun valid(steps: List<NexoRoutineStep>): Boolean =
        steps.isNotEmpty() && steps.size <= MAX_STEPS && steps.dropLast(1).none { it.terminal }

    /**
     * Preflight all actions before any side effect, then recheck at the point of use.
     * Inflight actions are synchronous and short; never dispatch after a failure or a launch.
     */
    fun run(
        steps: List<NexoRoutineStep>,
        check: (NexoRoutineStep) -> String?,
        perform: (NexoRoutineStep) -> String?
    ): NexoRoutineResult {
        if (!valid(steps)) return NexoRoutineResult(0, "La secuencia no es válida.")
        for (step in steps) check(step)?.let { return NexoRoutineResult(0, it) }
        for ((index, step) in steps.withIndex()) {
            (check(step) ?: perform(step))?.let { return NexoRoutineResult(index, it) }
        }
        return NexoRoutineResult(steps.size, null)
    }
}
