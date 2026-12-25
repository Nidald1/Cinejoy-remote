package com.nedal.cinejoyremote.ui.v3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nedal.cinejoyremote.domain.StorageEpisode
import com.nedal.cinejoyremote.domain.StorageFileEntry
import com.nedal.cinejoyremote.domain.StorageLargeFile
import com.nedal.cinejoyremote.domain.StorageMovie
import com.nedal.cinejoyremote.domain.StorageSeason
import com.nedal.cinejoyremote.domain.StorageShow
import com.nedal.cinejoyremote.ui.countOf
import com.nedal.cinejoyremote.ui.episodeCode
import com.nedal.cinejoyremote.ui.formatBytes
import com.nedal.cinejoyremote.ui.formatClock
import com.nedal.cinejoyremote.ui.formatTimeLeft
import com.nedal.cinejoyremote.ui.v3.components.V3ProgressBar

private val ROW_MIN_HEIGHT = 48.dp

// A checkbox is a 48dp target around a 20dp box, so 2dp puts the box itself on
// the 16dp gutter.
private val CHECK_START = 2.dp
private val INDENT = 24.dp

@Composable
internal fun MovieRow(
    movie: StorageMovie,
    expanded: Boolean,
    onExpand: () -> Unit,
    checked: Boolean,
    onCheck: () -> Unit,
) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .heightIn(min = ROW_MIN_HEIGHT)
            .padding(start = CHECK_START, end = V3Space.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = { onCheck() }, colors = checkboxColors())
        Icon(Icons.Rounded.Movie, null, tint = c.textTertiary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(V3Space.sm))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(movie.title, style = V3Type.body14, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (movie.watched) {
                    Spacer(Modifier.width(V3Space.xs))
                    WatchedChip()
                }
            }
            Text("${countOf(movie.files.size, "file")} · ${formatBytes(movie.bytes)}", style = V3Type.caption, color = c.textTertiary)
            JfProgress(movie.watched, movie.positionSeconds, movie.runtimeSeconds)
        }
        Icon(
            if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
            "Files",
            tint = c.textTertiary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun ShowRow(show: StorageShow, expanded: Boolean, onExpand: () -> Unit) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .heightIn(min = ROW_MIN_HEIGHT)
            .padding(start = V3Space.gutter, end = V3Space.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Tv, null, tint = c.activeText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(V3Space.sm))
        Column(Modifier.weight(1f)) {
            Text(show.title, style = V3Type.body14, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${countOf(show.seasons.size, "season")} · ${formatBytes(show.bytes)}", style = V3Type.caption, color = c.textTertiary)
        }
        Icon(
            if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
            "Seasons",
            tint = c.textTertiary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun SeasonRow(
    season: StorageSeason,
    expanded: Boolean,
    onExpand: () -> Unit,
    checked: Boolean,
    onCheck: () -> Unit,
) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .padding(start = CHECK_START + INDENT, end = V3Space.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = { onCheck() }, colors = checkboxColors())
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (season.season > 0) "Season ${season.season}" else "Specials", style = V3Type.caption12, color = c.textSecondary)
                if (season.watched) {
                    Spacer(Modifier.width(V3Space.xs))
                    WatchedChip()
                }
            }
            Text("${countOf(season.episodes.size, "episode")} · ${formatBytes(season.bytes)}", style = V3Type.caption, color = c.textTertiary)
        }
        Icon(
            if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
            "Episodes",
            tint = c.textTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun StorageEpisodeRow(episode: StorageEpisode, checked: Boolean, onCheck: () -> Unit) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onCheck)
            .padding(start = CHECK_START + INDENT * 2, end = V3Space.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = { onCheck() }, colors = checkboxColors())
        Column(Modifier.weight(1f)) {
            Text(
                "${episodeCode(episode.season, episode.episode)} · ${episode.name.ifBlank { "Episode ${episode.episode}" }}",
                style = V3Type.caption12,
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatBytes(episode.bytes), style = V3Type.caption, color = c.textTertiary)
                if (episode.watched) {
                    Spacer(Modifier.width(V3Space.sm))
                    WatchedChip()
                }
                if (episode.positionSeconds > 0 && !episode.watched) {
                    Spacer(Modifier.width(V3Space.sm))
                    Text(formatTimeLeft(episode.runtimeSeconds - episode.positionSeconds), style = V3Type.caption, color = c.activeText)
                }
            }
        }
    }
}

@Composable
internal fun FileRow(file: StorageFileEntry, depth: Int, checked: Boolean, onCheck: () -> Unit) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onCheck)
            .padding(start = CHECK_START + INDENT * (depth + 1), end = V3Space.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = { onCheck() }, colors = checkboxColors())
        Icon(Icons.AutoMirrored.Rounded.InsertDriveFile, null, tint = c.textTertiary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(V3Space.xs))
        Text(file.name, style = V3Type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(formatBytes(file.size), style = V3Type.caption, color = c.textTertiary)
    }
}

@Composable
internal fun LargeFileRow(file: StorageLargeFile, checked: Boolean, onCheck: () -> Unit) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onCheck() }
            .padding(start = CHECK_START, end = V3Space.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = { onCheck() }, colors = checkboxColors())
        Column(Modifier.weight(1f)) {
            Text(file.name, style = V3Type.caption12, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(file.parent, style = V3Type.caption, color = c.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatBytes(file.size), style = V3Type.caption12, color = c.textSecondary)
    }
}

@Composable
internal fun InfoCard(title: String, body: String, tint: androidx.compose.ui.graphics.Color) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(V3Radius.card))
            .background(v3.surface)
            .padding(V3Space.md),
        verticalArrangement = Arrangement.spacedBy(V3Space.xs),
    ) {
        Text(title, style = V3Type.itemTitle, color = v3.text)
        Text(body, style = V3Type.caption, color = tint)
    }
}

@Composable
internal fun WatchedChip() {
    val c = v3
    Row(
        Modifier
            .clip(RoundedCornerShape(V3Radius.pill))
            .background(c.success.copy(alpha = 0.15f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CheckCircle, null, tint = c.success, modifier = Modifier.size(10.dp))
        Spacer(Modifier.width(3.dp))
        Text("Watched", style = V3Type.caption, color = c.success)
    }
}

@Composable
private fun JfProgress(watched: Boolean, position: Double, runtime: Double) {
    if (!watched && (position <= 0 || runtime <= 0)) return
    val c = v3
    val fraction = if (watched) 1f else (position / runtime).toFloat().coerceIn(0f, 1f)
    Spacer(Modifier.height(2.dp))
    V3ProgressBar(fraction, color = if (watched) c.success else c.activeText, thickness = 3.dp)
    Text(
        if (watched) "Watched" else "${formatClock(position)} / ${formatClock(runtime)} · ${formatTimeLeft(runtime - position)}",
        style = V3Type.caption,
        color = if (watched) c.success else c.textTertiary,
    )
}

@Composable
internal fun checkboxColors() = CheckboxDefaults.colors(
    checkedColor = v3.accent,
    uncheckedColor = v3.textTertiary,
    checkmarkColor = androidx.compose.ui.graphics.Color.White,
)
