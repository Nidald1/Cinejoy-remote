package com.nedal.cinejoyremote.ui.v3

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nedal.cinejoyremote.domain.Episode
import com.nedal.cinejoyremote.domain.LibraryShow
import com.nedal.cinejoyremote.presentation.SubtitleLangState
import com.nedal.cinejoyremote.presentation.SubtitleLinkState
import com.nedal.cinejoyremote.presentation.defaultSubtitleLangs
import com.nedal.cinejoyremote.presentation.subtitleSourceLabel
import com.nedal.cinejoyremote.presentation.subtitleSourcesFor
import com.nedal.cinejoyremote.ui.countOf
import com.nedal.cinejoyremote.ui.episodeCode
import com.nedal.cinejoyremote.ui.formatBytes

// ---------------------------------------------------------------- subtitle languages

@Composable
internal fun V3SubtitleLangDialog(
    state: SubtitleLangState,
    targetLabel: String,
    seasonTargets: List<Episode>,
    onDismiss: () -> Unit,
    onDownload: (List<String>, List<String>, List<String>) -> Unit,
) {
    val c = v3
    when (state) {
        SubtitleLangState.Idle -> Unit
        is SubtitleLangState.Loading -> AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = c.sheet,
            title = { Text("Download subtitles", color = c.text) },
            text = { subtitleDialogBody(targetLabel, "Asking the PC which languages it can find…") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
        )
        is SubtitleLangState.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = c.sheet,
            title = { Text("Download subtitles", color = c.text) },
            text = { subtitleDialogBody(targetLabel, state.message) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("OK", color = c.activeText) } },
        )
        is SubtitleLangState.Ready -> V3SubtitleLangReadyDialog(state, targetLabel, seasonTargets, onDismiss, onDownload)
    }
}

@Composable
private fun V3SubtitleLangReadyDialog(
    state: SubtitleLangState.Ready,
    targetLabel: String,
    seasonTargets: List<Episode>,
    onDismiss: () -> Unit,
    onDownload: (List<String>, List<String>, List<String>) -> Unit,
) {
    val c = v3
    // Subtitle source scope: both by default, so one press takes everything the
    // two providers have for this episode.
    var scope by remember(state.key) { mutableStateOf("all") }
    val rows = if (scope == "all") state.languages else state.bySource[scope].orEmpty()
    var selected by remember(state.key, scope) { mutableStateOf(defaultSubtitleLangs(rows)) }
    // Which episodes this press covers: the one being opened by default. Tick
    // any others (or All) and the PC sweeps them in the background, so a whole
    // batch is one press instead of one visit per episode.
    var picked by remember(state.key) { mutableStateOf(setOf(state.key)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        title = { Text("Choose subtitle languages", color = c.text) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(V3Space.xs),
            ) {
                val shownTotal = rows.sumOf { it.count }
                Text(targetLabel, style = V3Type.chip, color = c.activeText)
                Text(
                    if (rows.isEmpty()) {
                        "No subtitles for this episode on ${subtitleSourceLabel(scope)}."
                    } else {
                        "$shownTotal subtitle${if (shownTotal == 1) "" else "s"} available in " +
                            "${rows.size} language${if (rows.size == 1) "" else "s"} on ${subtitleSourceLabel(scope)}"
                    },
                    style = V3Type.caption,
                    color = c.textSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(V3Space.xs)) {
                    listOf("all", "cinejoy", "atlantic").forEach { option ->
                        TextButton(onClick = { scope = option }) {
                            Text(
                                subtitleSourceLabel(option),
                                style = V3Type.caption12,
                                color = if (scope == option) c.activeText else c.textSecondary,
                                fontWeight = if (scope == option) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                if (seasonTargets.size > 1) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = V3Space.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Episodes (${picked.size} of ${seasonTargets.size})",
                            style = V3Type.chip,
                            color = c.text,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { picked = seasonTargets.map { it.key }.toSet() }) {
                            Text("All", style = V3Type.caption12, color = c.textSecondary)
                        }
                        TextButton(onClick = { picked = setOf(state.key) }) {
                            Text("Just this", style = V3Type.caption12, color = c.textSecondary)
                        }
                    }
                    seasonTargets.forEach { ep ->
                        val on = ep.key in picked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { picked = if (on) picked - ep.key else picked + ep.key },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = on,
                                onCheckedChange = { tick ->
                                    picked = if (tick) picked + ep.key else picked - ep.key
                                },
                            )
                            Text(
                                "E${ep.episode}" + (if (ep.name.isBlank()) "" else " · ${ep.name}"),
                                style = V3Type.caption,
                                color = c.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                rows.forEach { lang ->
                    val checked = lang.code in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                selected = if (checked) selected - lang.code else selected + lang.code
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { on ->
                                selected = if (on) selected + lang.code else selected - lang.code
                            },
                        )
                        Text(
                            if (lang.name.isBlank()) lang.code else lang.name,
                            style = V3Type.caption,
                            color = c.text,
                            modifier = Modifier.weight(1f),
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${lang.count} available", style = V3Type.caption12, color = c.textSecondary)
                            if (lang.bySource.size > 1) {
                                Text(
                                    lang.bySource.entries.joinToString(" · ") { (src, n) ->
                                        "${if (src == "atlantic") "Atlantic" else "Cinejoy"} $n"
                                    },
                                    style = V3Type.caption12,
                                    color = c.textTertiary,
                                )
                            }
                            if (lang.existing > 0) {
                                Text("${lang.existing} downloaded", style = V3Type.caption12, color = c.textTertiary)
                            }
                        }
                    }
                }
                if (rows.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(V3Space.xs)) {
                        TextButton(onClick = { selected = rows.map { it.code }.toSet() }) {
                            Text("All", style = V3Type.caption, color = c.textSecondary)
                        }
                        TextButton(onClick = { selected = emptySet() }) {
                            Text("None", style = V3Type.caption, color = c.textSecondary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected.isNotEmpty() && picked.isNotEmpty(),
                onClick = {
                    val keys = seasonTargets.map { it.key }.filter { it in picked }.ifEmpty { listOf(state.key) }
                    onDownload(keys, selected.toList(), subtitleSourcesFor(scope))
                },
            ) {
                Text(
                    when {
                        selected.isEmpty() -> "Download"
                        picked.size > 1 -> "Download for ${countOf(picked.size, "episode")}"
                        else -> "Download (${selected.size})"
                    },
                    color = if (selected.isEmpty()) c.textTertiary else c.activeText,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
    )
}

// The title-level wizard: pick the season (when there are several), tick the
// episodes, then the languages. Each ticked episode is fetched on its own — its
// own season/episode query, its own files — never one list shared between them.
@Composable
internal fun V3SubtitleWizardDialog(
    show: LibraryShow?,
    episodes: List<Episode>,
    state: SubtitleLangState,
    onLoadLanguages: (String) -> Unit,
    onClose: () -> Unit,
    onDownload: (List<String>, List<String>, List<String>) -> Unit,
) {
    val c = v3
    val seasons = episodes.map { it.season }.distinct().sorted()
    var season by remember(show?.showId) { mutableStateOf(seasons.firstOrNull() ?: 0) }
    val seasonEps = episodes.filter { it.season == season }.sortedBy { it.episode }
    var picked by remember(season) { mutableStateOf(setOfNotNull(seasonEps.firstOrNull()?.key)) }
    val ready = state as? SubtitleLangState.Ready
    val firstKey = seasonEps.firstOrNull { it.key in picked }?.key ?: seasonEps.firstOrNull()?.key
    var scope by remember { mutableStateOf("all") }
    val rows = if (scope == "all") ready?.languages.orEmpty() else ready?.bySource?.get(scope).orEmpty()
    var selected by remember(firstKey) { mutableStateOf(defaultSubtitleLangs(rows)) }
    // Availability is episode-specific, so it is reloaded whenever the first
    // ticked episode changes; the counts always describe that episode.
    LaunchedEffect(firstKey) { firstKey?.let(onLoadLanguages) }
    LaunchedEffect(ready?.key) {
        if (ready != null && ready.languages.isNotEmpty()) selected = defaultSubtitleLangs(ready.languages)
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = c.sheet,
        title = { Text("Download subtitles", color = c.text) },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(V3Space.xs),
            ) {
                Text(show?.title ?: "This title", style = V3Type.chip, color = c.activeText)
                if (seasons.size > 1) {
                    Text("Season", style = V3Type.chip, color = c.text, modifier = Modifier.padding(top = V3Space.sm))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(V3Space.xs),
                    ) {
                        seasons.forEach { s ->
                            TextButton(onClick = { season = s }) {
                                Text(
                                    if (s <= 0) "Specials" else "Season $s",
                                    style = V3Type.caption12,
                                    color = if (s == season) c.activeText else c.textSecondary,
                                    fontWeight = if (s == season) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
                if (seasonEps.size > 1) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = V3Space.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Episodes (${picked.size} of ${seasonEps.size})",
                            style = V3Type.chip,
                            color = c.text,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { picked = seasonEps.map { it.key }.toSet() }) {
                            Text("All", style = V3Type.caption12, color = c.textSecondary)
                        }
                        TextButton(onClick = { picked = emptySet() }) {
                            Text("None", style = V3Type.caption12, color = c.textSecondary)
                        }
                    }
                    seasonEps.forEach { ep ->
                        val on = ep.key in picked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { picked = if (on) picked - ep.key else picked + ep.key },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = on,
                                onCheckedChange = { tick ->
                                    picked = if (tick) picked + ep.key else picked - ep.key
                                },
                            )
                            Text(
                                "E${ep.episode}" + (if (ep.name.isBlank()) "" else " · ${ep.name}"),
                                style = V3Type.caption,
                                color = c.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                HorizontalDivider(color = c.divider, modifier = Modifier.padding(vertical = V3Space.sm))
                val firstEp = seasonEps.firstOrNull { it.key == firstKey }
                Text(
                    "Every episode gets its own subtitles." +
                        if (seasonEps.size > 1 && firstEp != null) " Counts below are for E${firstEp.episode}." else "",
                    style = V3Type.caption12,
                    color = c.textTertiary,
                )
                when {
                    state is SubtitleLangState.Loading -> Text(
                        "Asking the PC which subtitles exist…",
                        style = V3Type.caption,
                        color = c.textSecondary,
                    )
                    state is SubtitleLangState.Failed -> Text(state.message, style = V3Type.caption, color = c.error)
                    ready != null -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(V3Space.xs)) {
                            listOf("all", "cinejoy", "atlantic").forEach { option ->
                                TextButton(onClick = { scope = option }) {
                                    Text(
                                        subtitleSourceLabel(option),
                                        style = V3Type.caption12,
                                        color = if (scope == option) c.activeText else c.textSecondary,
                                        fontWeight = if (scope == option) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                        rows.forEach { lang ->
                            val checked = lang.code in selected
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selected = if (checked) selected - lang.code else selected + lang.code
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        selected = if (on) selected + lang.code else selected - lang.code
                                    },
                                )
                                Text(
                                    if (lang.name.isBlank()) lang.code else lang.name,
                                    style = V3Type.caption,
                                    color = c.text,
                                    modifier = Modifier.weight(1f),
                                )
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${lang.count} available", style = V3Type.caption12, color = c.textSecondary)
                                    if (lang.existing > 0) {
                                        Text("${lang.existing} downloaded", style = V3Type.caption12, color = c.textTertiary)
                                    }
                                }
                            }
                        }
                        if (rows.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(V3Space.xs)) {
                                TextButton(onClick = { selected = rows.map { it.code }.toSet() }) {
                                    Text("All", style = V3Type.caption, color = c.textSecondary)
                                }
                                TextButton(onClick = { selected = emptySet() }) {
                                    Text("None", style = V3Type.caption, color = c.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val canGo = selected.isNotEmpty() && picked.isNotEmpty() && ready != null
            TextButton(
                enabled = canGo,
                onClick = {
                    val keys = seasonEps.map { it.key }.filter { it in picked }.ifEmpty { listOfNotNull(firstKey) }
                    onDownload(keys, selected.toList(), subtitleSourcesFor(scope))
                },
            ) {
                Text(
                    if (!canGo) "Download" else "Download for ${countOf(picked.size, "episode")}",
                    color = if (canGo) c.activeText else c.textTertiary,
                )
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = c.textSecondary) } },
    )
}

// The picker says what it acts on: "Silo · S01E06 · Name", or the movie title.
internal fun subtitleTargetLabel(show: LibraryShow?, ep: Episode): String {
    val parts = buildList {
        show?.title?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (show?.type != "movie") add(episodeCode(ep.season, ep.episode))
        ep.name.takeIf { it.isNotBlank() }?.let { add(it) }
    }
    return parts.joinToString(" · ")
}

@Composable
private fun subtitleDialogBody(label: String, message: String) {
    Column(verticalArrangement = Arrangement.spacedBy(V3Space.xs)) {
        Text(label, style = V3Type.chip, color = v3.activeText)
        Text(message, style = V3Type.caption, color = v3.textSecondary)
    }
}

// ---------------------------------------------------------------- link subtitles

@Composable
internal fun V3LinkSubtitlesDialog(
    state: SubtitleLinkState,
    onDismiss: () -> Unit,
    onLink: (String, String, List<String>) -> Unit,
) {
    val c = v3
    when (state) {
        SubtitleLinkState.Idle -> Unit
        is SubtitleLinkState.Loading -> AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = c.sheet,
            title = { Text("Link subtitles", color = c.text) },
            text = { Text("Reading the subtitles saved for this episode…", color = c.textSecondary) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
        )
        is SubtitleLinkState.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = c.sheet,
            title = { Text("Link subtitles", color = c.text) },
            text = { Text(state.message, color = c.textSecondary) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("OK", color = c.activeText) } },
        )
        is SubtitleLinkState.Ready -> V3LinkReadyDialog(state, onDismiss, onLink)
    }
}

@Composable
private fun V3LinkReadyDialog(
    state: SubtitleLinkState.Ready,
    onDismiss: () -> Unit,
    onLink: (String, String, List<String>) -> Unit,
) {
    val c = v3
    var base by remember(state.key) {
        mutableStateOf((state.videos.firstOrNull { it.current } ?: state.videos.firstOrNull())?.base ?: "")
    }
    var selected by remember(state.key) {
        // Everything this episode already has, pre-ticked: one press moves the
        // whole set next to the new video, which is the point of the action.
        mutableStateOf(state.subtitles.filter { !it.linked }.map { it.id }.toSet())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        title = { Text("Link subtitles", color = c.text) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(V3Space.xs),
            ) {
                Text(
                    "Every subtitle already saved for this episode is ticked. Press Link once and they all sit next to the video — nothing is fetched again.",
                    style = V3Type.caption,
                    color = c.textSecondary,
                )
                if (state.videos.size > 1) {
                    Text(
                        "Video file",
                        style = V3Type.chip,
                        color = c.text,
                        modifier = Modifier.padding(top = V3Space.sm),
                    )
                    state.videos.forEach { video ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(V3Radius.sm))
                                .clickable { base = video.base },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = base == video.base,
                                onClick = { base = video.base },
                            )
                            Spacer(Modifier.width(V3Space.xs))
                            Column(Modifier.weight(1f)) {
                                Text(video.name, style = V3Type.caption, color = c.text, maxLines = 2)
                                Text(
                                    "${formatBytes(video.size)}${if (video.current) " · current" else ""}",
                                    style = V3Type.caption12,
                                    color = c.textTertiary,
                                )
                            }
                        }
                    }
                }
                if (state.subtitles.isEmpty()) {
                    Text(
                        "No subtitles saved for this episode yet — download some first.",
                        style = V3Type.caption,
                        color = c.textSecondary,
                    )
                } else {
                    Text(
                        "Subtitles on disk (${state.subtitles.size})",
                        style = V3Type.chip,
                        color = c.text,
                        modifier = Modifier.padding(top = V3Space.sm),
                    )
                    state.subtitles.forEach { subtitle ->
                        val checked = subtitle.id in selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (checked) selected - subtitle.id else selected + subtitle.id
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { on ->
                                    selected = if (on) selected + subtitle.id else selected - subtitle.id
                                },
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "[${subtitle.lang}] ${subtitle.label}",
                                    style = V3Type.caption,
                                    color = c.text,
                                    maxLines = 2,
                                )
                                Text(
                                    "${subtitle.cues} cues" + if (subtitle.linked) " · linked" else "",
                                    style = V3Type.caption12,
                                    color = c.textTertiary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected.isNotEmpty() && base.isNotBlank(),
                onClick = { onLink(state.key, base, selected.toList()) },
            ) {
                Text(
                    if (selected.isEmpty()) "Link" else "Link (${selected.size})",
                    color = if (selected.isEmpty()) c.textTertiary else c.activeText,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
    )
}
