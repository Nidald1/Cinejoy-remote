package com.nedal.cinejoyremote.ui.v3

import androidx.compose.ui.graphics.Color
import com.nedal.cinejoyremote.domain.DownloadTask
import com.nedal.cinejoyremote.ui.formatBytes
import com.nedal.cinejoyremote.ui.sourceName

/** One wording for a download's state on every screen. */
internal fun taskStateLabel(state: String): String = when (state) {
    "queued" -> "Waiting"
    "resolving" -> "Finding the link"
    "downloading" -> "Downloading"
    "stopping" -> "Stopping"
    "paused" -> "Paused"
    "error" -> "Failed"
    "done" -> "Finished"
    else -> state.replaceFirstChar { it.uppercaseChar() }
}

internal fun taskStateColor(state: String, colors: V3Colors): Color = when (state) {
    "done" -> colors.success
    "error" -> colors.error
    "paused" -> colors.warning
    "downloading", "resolving" -> colors.activeText
    else -> colors.textSecondary
}

internal fun taskPercent(task: DownloadTask): Float? =
    task.percent?.let { (it / 100.0).toFloat().coerceIn(0f, 1f) }

/** "412.0 MB of 1.9 GB", or whichever half is known. */
internal fun taskSizeLabel(task: DownloadTask): String? {
    val total = task.total?.takeIf { it > 0 }
    val done = task.downloaded?.takeIf { it > 0 }
    return when {
        task.state == "done" -> (total ?: done)?.let(::formatBytes)
        total != null && done != null -> "${formatBytes(done)} of ${formatBytes(total)}"
        else -> (total ?: done)?.let(::formatBytes)
    }
}

/** "Movy, 1080p" — where the file comes from. */
internal fun taskOriginLabel(task: DownloadTask): String? =
    listOfNotNull(task.source?.let(::sourceName), task.quality)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .ifBlank { null }
