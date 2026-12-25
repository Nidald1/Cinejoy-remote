package com.nedal.cinejoyremote.ui

import com.nedal.cinejoyremote.presentation.FetchJob
import java.util.Locale

private const val BYTES_PER_STEP = 1024.0
private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600
private val BYTE_UNITS = listOf("KB", "MB", "GB", "TB")

/** File size as the PC app prints it: "943.7 MB". */
fun formatBytes(bytes: Long): String {
    if (bytes < BYTES_PER_STEP) return "$bytes B"
    var value = bytes / BYTES_PER_STEP
    var unit = 0
    while (value >= BYTES_PER_STEP && unit < BYTE_UNITS.lastIndex) {
        value /= BYTES_PER_STEP
        unit++
    }
    return String.format(Locale.US, "%.1f %s", value, BYTE_UNITS[unit])
}

/** Playback position: "1:02:09" or "12:40". */
fun formatClock(seconds: Double): String {
    val total = seconds.toInt().coerceAtLeast(0)
    val hours = total / SECONDS_PER_HOUR
    val minutes = (total % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val rest = total % SECONDS_PER_MINUTE
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest)
    else String.format(Locale.US, "%d:%02d", minutes, rest)
}

/** What is left to watch: "1 h 12 min left", "23 min left", "almost done". */
fun formatTimeLeft(seconds: Double): String {
    val minutes = (seconds / SECONDS_PER_MINUTE).toInt().coerceAtLeast(0)
    return when {
        minutes <= 0 -> "almost done"
        minutes >= SECONDS_PER_MINUTE -> "${minutes / SECONDS_PER_MINUTE} h ${minutes % SECONDS_PER_MINUTE} min left"
        else -> "$minutes min left"
    }
}

/** "S01E06" */
fun episodeCode(season: Int, episode: Int): String =
    String.format(Locale.US, "S%02dE%02d", season, episode)

fun formatRating(rating: Double): String = String.format(Locale.US, "%.1f", rating)

/** "1 file", "3 files" */
fun countOf(count: Int, noun: String, plural: String = "${noun}s"): String =
    "$count ${if (count == 1) noun else plural}"

/** Source ids as people read them: "movy" -> "Movy". */
fun sourceName(source: String): String =
    FetchJob.SOURCE_LABELS[source] ?: source.replaceFirstChar { it.uppercaseChar() }
