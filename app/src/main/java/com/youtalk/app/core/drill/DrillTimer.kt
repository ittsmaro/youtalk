package com.youtalk.app.core.drill

/** Rounds of the 4-3-2 drill, in order. */
enum class DrillRound(val label: String) {
    FOUR("4:00"),
    THREE("3:00"),
    TWO("2:00"),
    DONE("Done")
}

data class DrillState(
    val round: DrillRound = DrillRound.FOUR,
    val remainingMs: Long = 0L,
    val paused: Boolean = false,
    val running: Boolean = false,
    val roundIndex: Int = 0
)

/**
 * Pure state machine for the 4-3-2 drill: 4 minutes, then 3, then 2, with pause/resume.
 * Kept free of Android types so it can be unit-tested on the JVM.
 */
class DrillTimer(private val roundDurationsMs: List<Long> = listOf(240_000L, 180_000L, 120_000L)) {

    var state: DrillState = DrillState(remainingMs = roundDurationsMs.firstOrNull() ?: 0L)
        private set

    /** True on the tick that moved the drill into a new round (used for haptics + context update). */
    var roundChanged: Boolean = false
        private set

    val isFinished: Boolean get() = state.round == DrillRound.DONE

    fun start() {
        state = DrillState(
            round = DrillRound.FOUR,
            remainingMs = roundDurationsMs.first(),
            paused = false,
            running = true,
            roundIndex = 0
        )
        roundChanged = false
    }

    fun pause() {
        if (!state.running || state.paused) return
        state = state.copy(paused = true)
        roundChanged = false
    }

    fun resume() {
        if (!state.running || !state.paused) return
        state = state.copy(paused = false)
        roundChanged = false
    }

    fun stop() {
        state = state.copy(running = false, paused = false)
        roundChanged = false
    }

    /** Advance the clock. Returns the new state. */
    fun tick(deltaMs: Long): DrillState {
        roundChanged = false
        if (!state.running || state.paused || deltaMs <= 0L) return state
        var remaining = state.remainingMs - deltaMs
        var index = state.roundIndex
        while (remaining <= 0L && index < roundDurationsMs.lastIndex) {
            index += 1
            remaining += roundDurationsMs[index]
            roundChanged = true
        }
        if (remaining <= 0L) {
            state = DrillState(
                round = DrillRound.DONE,
                remainingMs = 0L,
                paused = false,
                running = false,
                roundIndex = roundDurationsMs.lastIndex
            )
            roundChanged = true
            return state
        }
        val round = when (index) {
            0 -> DrillRound.FOUR
            1 -> DrillRound.THREE
            else -> DrillRound.TWO
        }
        state = state.copy(round = round, remainingMs = remaining, roundIndex = index)
        return state
    }

    companion object {
        fun format(ms: Long): String {
            val totalSeconds = (ms.coerceAtLeast(0L) + 999L) / 1000L
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            return "%d:%02d".format(minutes, seconds)
        }
    }
}
