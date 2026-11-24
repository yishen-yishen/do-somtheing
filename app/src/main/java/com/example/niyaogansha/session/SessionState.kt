package com.example.niyaogansha.session

enum class Phase { IDLE, RUNNING, PAUSED, EXPIRED }
data class SessionState(
    val purpose: String = "", val phase: Phase = Phase.IDLE,
    val remainingMs: Long = 0, val deadline: Long = 0,
    val totalMs: Long = 0, val extensions: Int = 0,
    val id: String = "", val usedMs: Long = 0, val usageAnchor: Long = -1
) {
    companion object { const val MAX_EXTENSIONS = 1; const val EXTENSION_MS = 300_000L }
    fun remaining(now: Long): Long = if (phase == Phase.RUNNING) (deadline - now).coerceAtLeast(0) else remainingMs
    fun used(now: Long): Long = usedMs + if (usageAnchor >= 0) (now - usageAnchor).coerceAtLeast(0) else 0
    fun start(text: String, minutes: Int, now: Long): SessionState {
        require(text.isNotBlank() && minutes in 1..180)
        check(phase == Phase.IDLE)
        val duration = minutes * 60_000L
        return SessionState(text.trim(), Phase.RUNNING, duration, now + duration, duration, usageAnchor = now)
    }
    fun tick(now: Long): SessionState = if (phase == Phase.RUNNING && remaining(now) == 0L)
        copy(phase = Phase.EXPIRED, remainingMs = 0, deadline = 0) else this
    fun pause(now: Long): SessionState {
        if (phase != Phase.RUNNING && phase != Phase.EXPIRED) return this
        val next = tick(now)
        return next.copy(phase = if (next.phase == Phase.RUNNING) Phase.PAUSED else next.phase,
            remainingMs = remaining(now), deadline = 0, usedMs = used(now), usageAnchor = -1)
    }
    fun resume(now: Long): SessionState = when {
        phase == Phase.PAUSED -> copy(phase = Phase.RUNNING, deadline = now + remainingMs, usageAnchor = now)
        phase == Phase.EXPIRED && usageAnchor < 0 -> copy(usageAnchor = now)
        else -> this
    }
    fun extend(now: Long): SessionState {
        check(phase == Phase.EXPIRED && extensions < MAX_EXTENSIONS)
        return copy(phase = Phase.RUNNING, remainingMs = EXTENSION_MS, deadline = now + EXTENSION_MS,
            totalMs = totalMs + EXTENSION_MS, extensions = extensions + 1, usedMs = used(now), usageAnchor = now)
    }
    fun snapshot(now: Long): SessionState = copy(remainingMs = remaining(now), deadline = 0, usedMs = used(now), usageAnchor = -1)
    fun recovered(): SessionState = if (phase == Phase.RUNNING) copy(phase = Phase.PAUSED, deadline = 0, usageAnchor = -1) else copy(usageAnchor = -1)
}
fun formatTime(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0) + 999) / 1000
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}
