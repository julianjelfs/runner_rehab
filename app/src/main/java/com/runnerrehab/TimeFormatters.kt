package com.runnerrehab

import kotlin.math.ceil

const val MAX_DURATION_SECONDS = (59 * 60) + 59

fun formatMmSs(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

fun parseMmSs(input: String): Int? {
    val trimmed = input.trim()
    val match = Regex("""^(\d+):(\d{1,2})$""").matchEntire(trimmed) ?: return null
    val minutes = match.groupValues[1].toIntOrNull() ?: return null
    val seconds = match.groupValues[2].toIntOrNull() ?: return null
    if (minutes !in 0..59 || seconds !in 0..59) {
        return null
    }
    return (minutes * 60) + seconds
}

fun formatElapsed(elapsedMillis: Long): String {
    val totalSeconds = (elapsedMillis / 1000).toInt().coerceAtLeast(0)
    return formatMmSs(totalSeconds)
}

fun formatRemaining(remainingMillis: Long): String {
    val totalSeconds = ceil(remainingMillis / 1000.0).toInt().coerceAtLeast(0)
    return formatMmSs(totalSeconds)
}

fun segmentLabel(segment: SessionSegment): String = when (segment) {
    SessionSegment.IDLE -> "Ready"
    SessionSegment.COUNTDOWN_TO_RUN -> "Get ready to run"
    SessionSegment.RUN -> "Run"
    SessionSegment.COUNTDOWN_TO_WALK -> "Get ready to walk"
    SessionSegment.WALK -> "Walk"
}
