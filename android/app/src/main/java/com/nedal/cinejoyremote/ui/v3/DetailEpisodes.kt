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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nedal.cinejoyremote.domain.Episode
import com.nedal.cinejoyremote.ui.countOf
import com.nedal.cinejoyremote.ui.formatBytes
import com.nedal.cinejoyremote.ui.formatRating
import com.nedal.cinejoyremote.ui.formatTimeLeft
import com.nedal.cinejoyremote.ui.v3.components.SheetRow
import com.nedal.cinejoyremote.ui.v3.components.V3IconAction
import com.nedal.cinejoyremote.ui.v3.components.V3ProgressBar
import com.nedal.cinejoyremote.ui.v3.components.V3Sheet

/** Everything one episode (or the movie file) can be asked to do. */
internal data class EpisodeActions(
    val download: (Episode) -> Unit,
    val toggleWatched: (Episode) -> Unit,
    val getSubtitles: (Episode) -> Unit,
    val publishSubtitles: (Episode) -> Unit,
    val linkSubtitles: (Episode) -> Unit,
    val clearArabic: (Episode) -> Unit,
    val deleteFiles: (Episode) -> Unit,
)

internal fun jellyfinRuntime(ep: Episode): Double =
    if (ep.runtimeSeconds > 0) ep.runtimeSeconds else ((ep.runtime ?: 0) * 60).toDouble()

internal fun seasonName(season: Int): String = if (season <= 0) "Specials" else "Season $season"

private fun watchFraction(ep: Episode): Float? {
    val runtime = jellyfinRuntime(ep)
    if (ep.watched || ep.positionSeconds <= 0 || runtime <= 0) return null
    return (ep.positionSeconds / runtime).toFloat().coerceIn(0f, 1f)
}

private fun downloadFraction(ep: Episode): Float? {
    val total = ep.total?.takeIf { it > 0 } ?: return null
    return ((ep.downloaded ?: 0L).toFloat() / total).coerceIn(0f, 1f)
}

private fun percent(fraction: Float): String = "${(fraction * 100).toInt()}%"

/** Season picker and "download this season" in one line. */
@Composable
internal fun SeasonBar(
    season: Int,
    episodes: List<Episode>,
    canSwitch: Boolean,
    onPick: () -> Unit,
    onDownloadSeason: () -> Unit,
) {
    val c = v3
    val done = episodes.count { it.state == "done" }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .clip(RoundedCornerShape(V3Radius.sm))
                .clickable(enabled = canSwitch, onClick = onPick)
                .heightIn(min = 48.dp)
                .padding(end = V3Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(seasonName(season), style = V3Type.sectionTitle, color = c.text)
                    if (canSwitch) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Change season", tint = c.textSecondary)
                    }
                }
                Text(
                    if (done == episodes.size) "${countOf(done, "episode")}, all on the PC"
                    else "$done of ${countOf(episodes.size, "episode")} on the PC",
                    style = V3Type.caption12,
                    color = c.textTertiary,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (done < episodes.size) {
            TextButton(onClick = onDownloadSeason) {
                Text("Download season", style = V3Type.chip, color = c.activeText)
            }
        }
    }
}

/**
 * One compact row: still with watch progress, name, facts, and a download
 * button only while there is something to download. The rest is behind ⋮.
 */
@Composable
internal fun EpisodeRow(ep: Episode, isMovie: Boolean, onDownload: () -> Unit, onMore: () -> Unit) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(V3Radius.card))
            .background(c.raised)
            .clickable(onClick = onMore)
            .padding(start = V3Space.sm, top = V3Space.sm, bottom = V3Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EpisodeStill(ep)
        Spacer(Modifier.width(V3Space.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                episodeTitle(ep, isMovie),
                style = V3Type.body14,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = c.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            EpisodeFacts(ep)
            EpisodeStatus(ep)
        }
        if (ep.state == "missing" || ep.state == "partial") {
            V3IconAction(
                Icons.Rounded.Download,
                if (ep.state == "partial") "Resume download" else "Download",
                tint = c.activeText,
                onClick = onDownload,
            )
        }
        V3IconAction(Icons.Rounded.MoreVert, "Episode actions", Modifier.width(40.dp), onClick = onMore)
    }
}

private fun episodeTitle(ep: Episode, isMovie: Boolean): String = when {
    isMovie -> "Movie file"
    ep.name.isBlank() -> "Episode ${ep.episode}"
    else -> "${ep.episode}. ${ep.name}"
}

@Composable
private fun EpisodeStill(ep: Episode) {
    val c = v3
    Box(
        Modifier
            .size(width = 104.dp, height = 58.dp)
            .clip(RoundedCornerShape(V3Radius.sm))
            .background(c.surface),
        contentAlignment = Alignment.Center,
    ) {
        if (ep.still.isNullOrBlank()) {
            Icon(Icons.Rounded.Movie, contentDescription = null, tint = c.textTertiary)
        } else {
            AsyncImage(
                model = ep.still,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        watchFraction(ep)?.let {
            V3ProgressBar(it, Modifier.align(Alignment.BottomCenter), track = Color.Black.copy(alpha = 0.55f))
        }
        if (ep.watched) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(V3Space.xs)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(c.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Watched", tint = c.onAccent, modifier = Modifier.size(13.dp))
            }
        }
    }
}

/** "52 min · ★ 8.1 · 943.7 MB", with a green tick once the file is on the PC. */
@Composable
private fun EpisodeFacts(ep: Episode) {
    val c = v3
    val onDisk = ep.state == "done"
    val facts = listOfNotNull(
        ep.runtime?.takeIf { it > 0 }?.let { "$it min" },
        ep.rating?.takeIf { it > 0 }?.let { "★ ${formatRating(it)}" },
        (ep.total ?: ep.downloaded)?.takeIf { onDisk && it > 0 }?.let(::formatBytes),
    )
    if (facts.isEmpty() && !onDisk) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onDisk) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "On the PC", tint = c.success, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(V3Space.xs))
        }
        Text(
            facts.joinToString(" · ").ifBlank { "On the PC" },
            style = V3Type.caption12,
            color = c.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Only what needs saying right now: transfer, position, subtitles. */
@Composable
private fun EpisodeStatus(ep: Episode) {
    val c = v3
    if (ep.state == "downloading" || ep.state == "partial") {
        val fraction = downloadFraction(ep)
        val label = if (ep.state == "downloading") "Downloading" else "Stopped"
        val color = if (ep.state == "downloading") c.activeText else c.warning
        Text(
            listOfNotNull(label, fraction?.let { "at ${percent(it)}" }).joinToString(" "),
            style = V3Type.caption12,
            color = color,
        )
        fraction?.let { V3ProgressBar(it, color = color, thickness = 3.dp) }
        return
    }
    val notes = listOfNotNull(
        watchFraction(ep)?.let { formatTimeLeft(jellyfinRuntime(ep) - ep.positionSeconds) },
        when {
            ep.needsPub -> "Subtitles not next to the video"
            ep.pubAr > 0 -> "Arabic subtitles"
            ep.subs > 0 -> countOf(ep.subs, "subtitle")
            else -> null
        },
    )
    if (notes.isEmpty()) return
    Text(
        notes.joinToString(" · "),
        style = V3Type.caption12,
        color = if (ep.needsPub) c.warning else c.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun EpisodeActionsSheet(ep: Episode, isMovie: Boolean, actions: EpisodeActions, onDismiss: () -> Unit) {
    fun run(action: (Episode) -> Unit): () -> Unit = { onDismiss(); action(ep) }
    V3Sheet(title = episodeTitle(ep, isMovie), onDismiss = onDismiss) {
        if (ep.state != "downloading") {
            SheetRow(
                when (ep.state) {
                    "done" -> "Download again"
                    "partial" -> "Resume download"
                    else -> "Download"
                },
                onClick = run(actions.download),
                icon = if (ep.state == "done") Icons.Rounded.Refresh else Icons.Rounded.Download,
                note = "Finds links on every source, then you choose",
            )
        }
        SheetRow(
            if (ep.watched) "Mark as not watched" else "Mark as watched",
            onClick = run(actions.toggleWatched),
            icon = if (ep.watched) Icons.Rounded.RemoveDone else Icons.Rounded.CheckCircle,
        )
        SheetRow("Get subtitles", onClick = run(actions.getSubtitles), icon = Icons.Rounded.Subtitles)
        SheetRow(
            "Put subtitles next to the video",
            onClick = run(actions.publishSubtitles),
            icon = Icons.Rounded.Subtitles,
            note = "So Jellyfin can show them",
        )
        SheetRow(
            "Use subtitles from another source",
            onClick = run(actions.linkSubtitles),
            icon = Icons.Rounded.Link,
        )
        SheetRow("Clear Arabic subtitles", onClick = run(actions.clearArabic), icon = Icons.Rounded.SubtitlesOff)
        SheetRow("Delete files…", onClick = run(actions.deleteFiles), icon = Icons.Rounded.Delete, danger = true)
    }
}
