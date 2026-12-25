package com.nedal.cinejoyremote.ui.v3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nedal.cinejoyremote.domain.DownloadTask
import com.nedal.cinejoyremote.ui.formatBytes
import com.nedal.cinejoyremote.ui.v3.components.SheetRow
import com.nedal.cinejoyremote.ui.v3.components.V3IconAction
import com.nedal.cinejoyremote.ui.v3.components.V3ProgressBar
import com.nedal.cinejoyremote.ui.v3.components.V3Sheet

/** What the PC is asked to do with one download; [command] is its wire name. */
internal enum class TaskAction(val command: String, val label: String, val icon: ImageVector) {
    PAUSE("pause", "Pause", Icons.Rounded.Pause),
    RESUME("resume", "Resume", Icons.Rounded.PlayArrow),
    RETRY("retry", "Try again", Icons.Rounded.Refresh),
}

private fun mainAction(state: String): TaskAction? = when (state) {
    "queued", "resolving", "downloading" -> TaskAction.PAUSE
    "paused" -> TaskAction.RESUME
    "error" -> TaskAction.RETRY
    else -> null
}

/** Second title line; the PC repeats the title there for movies. */
private fun episodeLine(task: DownloadTask): String? =
    task.episodeLabel.takeIf { it.isNotBlank() && it != task.title }

/**
 * One download: poster, name, what it is doing, progress, and the one action
 * that fits its state. Everything else is behind ⋮.
 */
@Composable
internal fun DownloadCard(
    task: DownloadTask,
    poster: String?,
    onAction: (TaskAction) -> Unit,
    onMore: () -> Unit,
) {
    val c = v3
    val color = taskStateColor(task.state, c)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(V3Radius.card))
            .background(c.raised)
            .clickable(onClick = onMore)
            .padding(start = V3Space.md, top = V3Space.md, bottom = V3Space.md, end = V3Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosterThumb(poster)
        Spacer(Modifier.width(V3Space.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(task.title, style = V3Type.itemTitle, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            episodeLine(task)?.let { OneLine(it, c.textSecondary) }
            // The Finished tab already says it.
            if (task.state != "done") Row(horizontalArrangement = Arrangement.spacedBy(V3Space.xs)) {
                Text(stateLine(task), style = V3Type.caption12, color = color, maxLines = 1)
                if (task.state == "downloading") {
                    listOfNotNull(task.speed?.let { "${formatBytes(it)}/s" }, task.eta)
                        .filter { it.isNotBlank() }
                        .takeIf { it.isNotEmpty() }
                        ?.let { OneLine("· " + it.joinToString(" · "), c.textSecondary) }
                }
            }
            if (task.state != "done") {
                taskPercent(task)?.let { V3ProgressBar(it, color = color) }
            }
            listOfNotNull(taskSizeLabel(task), taskOriginLabel(task))
                .takeIf { it.isNotEmpty() }
                ?.let { OneLine(it.joinToString(" · "), c.textTertiary) }
            if (task.state == "error" && !task.lastErr.isNullOrBlank()) {
                Text(task.lastErr, style = V3Type.caption12, color = c.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        mainAction(task.state)?.let { action ->
            V3IconAction(action.icon, action.label, tint = c.text) { onAction(action) }
        }
        V3IconAction(Icons.Rounded.MoreVert, "Download actions", Modifier.width(40.dp), onClick = onMore)
    }
}

private fun stateLine(task: DownloadTask): String {
    val percent = task.percent?.takeIf { task.state == "downloading" || task.state == "paused" }
    return if (percent == null) taskStateLabel(task.state) else "${taskStateLabel(task.state)} ${percent.toInt()}%"
}

@Composable
private fun OneLine(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text, style = V3Type.caption12, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun PosterThumb(poster: String?) {
    val c = v3
    Box(
        Modifier
            .size(width = 50.dp, height = 75.dp)
            .clip(RoundedCornerShape(V3Radius.poster))
            .background(c.surface),
        contentAlignment = Alignment.Center,
    ) {
        if (poster.isNullOrBlank()) {
            Icon(Icons.Rounded.Movie, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(22.dp))
        } else {
            AsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Labelled actions for one download. */
@Composable
internal fun DownloadActionsSheet(
    task: DownloadTask,
    onDismiss: () -> Unit,
    onAction: (TaskAction) -> Unit,
    onOpenTitle: (() -> Unit)?,
    onRemove: (withFiles: Boolean) -> Unit,
    onAskDelete: () -> Unit,
) {
    V3Sheet(title = listOfNotNull(task.title, episodeLine(task)).joinToString(" · "), onDismiss = onDismiss) {
        mainAction(task.state)?.let { action ->
            SheetRow(action.label, onClick = { onDismiss(); onAction(action) }, icon = action.icon)
        }
        if (onOpenTitle != null) {
            SheetRow("Open title page", onClick = { onDismiss(); onOpenTitle() }, icon = Icons.Rounded.Movie)
        }
        SheetRow(
            if (task.state == "done" || task.state == "error") "Remove from this list" else "Stop and remove from this list",
            onClick = { onDismiss(); onRemove(false) },
            icon = Icons.Rounded.Close,
            note = "Anything already downloaded stays on the PC",
        )
        SheetRow(
            "Delete download and file…",
            onClick = { onDismiss(); onAskDelete() },
            icon = Icons.Rounded.Delete,
            danger = true,
        )
    }
}

/** Confirms deleting files from the PC, for one download or a whole group. */
@Composable
internal fun DeleteDownloadsDialog(title: String, body: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val c = v3
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        title = { Text(title, color = c.text) },
        text = { Text(body, color = c.textSecondary) },
        confirmButton = { TextButton(onClick = onDelete) { Text("Delete", color = c.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
    )
}
