package com.nedal.cinejoyremote.ui.v3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nedal.cinejoyremote.domain.DownloadTask
import com.nedal.cinejoyremote.domain.Episode
import com.nedal.cinejoyremote.presentation.FetchJob
import com.nedal.cinejoyremote.presentation.SubtitleLang
import com.nedal.cinejoyremote.presentation.SubtitleLangState
import com.nedal.cinejoyremote.ui.countOf
import com.nedal.cinejoyremote.ui.formatBytes
import com.nedal.cinejoyremote.ui.v3.components.V3Divider
import com.nedal.cinejoyremote.ui.v3.components.V3Pill
import com.nedal.cinejoyremote.ui.v3.components.V3ProgressBar

@Composable
internal fun StepEpisodes(
    seasons: List<Int>,
    season: Int,
    onSeason: (Int) -> Unit,
    eps: List<Episode>,
    picked: Set<String>,
    onToggle: (String) -> Unit,
    onAll: () -> Unit,
    onNone: () -> Unit,
    onNext: () -> Unit,
) {
    val c = v3
    Column(Modifier.fillMaxSize()) {
        if (seasons.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = V3Space.gutter, vertical = V3Space.xs),
                horizontalArrangement = Arrangement.spacedBy(V3Space.sm),
            ) {
                seasons.forEach { s ->
                    V3Pill(
                        label = if (s <= 0) "Specials" else "Season $s",
                        selected = s == season,
                        onClick = { onSeason(s) },
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = V3Space.gutter, vertical = V3Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${eps.count { it.key in picked }} of ${countOf(eps.size, "episode")} selected",
                style = V3Type.itemTitle,
                color = c.text,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAll) { Text("All", style = V3Type.caption, color = c.activeText) }
            TextButton(onClick = onNone) { Text("None", style = V3Type.caption, color = c.textSecondary) }
        }
        V3Divider()
        LazyColumn(Modifier.weight(1f)) {
            items(eps, key = { it.key }) { ep ->
                val on = ep.key in picked
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onToggle(ep.key) }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = V3Space.gutter, vertical = V3Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The whole row toggles, so the box must not toggle twice.
                    Checkbox(checked = on, onCheckedChange = null)
                    Spacer(Modifier.width(V3Space.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "E${ep.episode}" + (if (ep.name.isBlank()) "" else " · ${ep.name}"),
                            style = V3Type.body14,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            when (ep.state) {
                                "done" -> "On the PC. Ticking it adds a second file"
                                "partial" -> "Partly downloaded"
                                "downloading" -> "Downloading now"
                                else -> "Not downloaded yet"
                            },
                            style = V3Type.caption12,
                            color = when (ep.state) {
                                "done" -> c.success
                                "downloading" -> c.accent
                                else -> c.textTertiary
                            },
                        )
                    }
                }
            }
        }
        FooterButton(
            label = if (picked.isEmpty()) "Select at least one episode" else "Choose source for ${countOf(picked.size, "episode")}",
            enabled = picked.isNotEmpty(),
            onClick = onNext,
        )
    }
}

@Composable
internal fun StepSource(
    pickedCount: Int,
    season: Int,
    source: String,
    onSource: (String) -> Unit,
    onFetch: () -> Unit,
) {
    val c = v3
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = V3Space.gutter)) {
            item {
                Text(
                    "$pickedCount episode${if (pickedCount == 1) "" else "s"} from season $season",
                    style = V3Type.itemTitle,
                    color = c.text,
                    modifier = Modifier.padding(top = V3Space.sm),
                )
                Text(
                    "The source you pick here is ticked for every episode. You can still change " +
                        "any episode in the next step.",
                    style = V3Type.caption,
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = V3Space.xs, bottom = V3Space.md),
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(V3Space.xs)) {
                    SourceOption(
                        label = "Best available",
                        detail = "Checks every source and ticks the best quality",
                        selected = source == "any",
                        onClick = { onSource("any") },
                    )
                    FetchJob.SOURCE_KEYS.forEach { key ->
                        SourceOption(
                            label = FetchJob.SOURCE_LABELS[key] ?: key,
                            selected = source == key,
                            onClick = { onSource(key) },
                        )
                    }
                }
            }
            item {
                Text(
                    "Cinejoy takes about a minute for each episode; the other sources are quicker.",
                    style = V3Type.caption12,
                    color = c.textTertiary,
                    modifier = Modifier.padding(vertical = V3Space.md),
                )
            }
        }
        FooterButton(
            label = "Find links for ${countOf(pickedCount, "episode")}",
            enabled = pickedCount > 0,
            onClick = onFetch,
        )
    }
}

@Composable
private fun SourceOption(label: String, detail: String? = null, selected: Boolean, onClick: () -> Unit) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(V3Radius.sm))
            .background(if (selected) c.accent.copy(alpha = 0.14f) else c.raised)
            .clickable(onClick = onClick)
            .padding(horizontal = V3Space.md, vertical = V3Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(V3Space.md))
        Column(Modifier.weight(1f)) {
            Text(label, style = V3Type.body14, color = c.text)
            if (detail != null) Text(detail, style = V3Type.caption12, color = c.textTertiary)
        }
    }
}

@Composable
internal fun StepEpisodeList(
    picked: List<String>,
    jobs: List<FetchJob>,
    offersFor: (String) -> List<BatchOffer>,
    chosen: Map<String, List<String>>,
    totalDownloads: Int,
    onOpen: (String) -> Unit,
    onNext: () -> Unit,
) {
    val c = v3
    val withChoice = picked.count { chosen[it].orEmpty().isNotEmpty() }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = V3Space.gutter)) {
            Text(
                "$withChoice of ${picked.size} episodes have a source",
                style = V3Type.itemTitle,
                color = c.text,
                modifier = Modifier.padding(top = V3Space.sm),
            )
            Text(
                "Tap an episode to change its source. Two ticks on one episode download two files.",
                style = V3Type.caption,
                color = c.textSecondary,
                modifier = Modifier.padding(top = V3Space.xs, bottom = V3Space.sm),
            )
        }
        V3Divider()
        LazyColumn(Modifier.weight(1f)) {
            items(picked, key = { it }) { key ->
                val job = jobs.firstOrNull { it.key == key }
                val offers = offersFor(key)
                val chosenOffers = offers.filter { it.id in chosen[key].orEmpty() }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(key) }
                        .padding(horizontal = V3Space.gutter, vertical = V3Space.sm),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            job?.subtitle ?: key,
                            style = V3Type.itemTitle,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            when {
                                offers.isNotEmpty() -> "${offers.size} options"
                                job?.anyLoading == true -> "resolving…"
                                else -> "no links"
                            },
                            style = V3Type.caption12,
                            color = when {
                                offers.isNotEmpty() -> c.textSecondary
                                job?.anyLoading == true -> c.accent
                                else -> c.error
                            },
                        )
                    }
                    Text(
                        if (chosenOffers.isEmpty()) "No source chosen. Tap to pick one"
                        else chosenOffers.joinToString("  +  ") {
                            "${it.sourceLabel} ${it.label} · ${it.sizeLabel ?: "size unknown"}"
                        },
                        style = V3Type.caption,
                        color = if (chosenOffers.isEmpty()) c.textTertiary else c.success,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                V3Divider()
            }
        }
        FooterButton(
            label = when {
                totalDownloads == 0 -> "Choose a source for at least one episode"
                else -> "Subtitles for ${countOf(totalDownloads, "download")}"
            },
            enabled = totalDownloads > 0,
            onClick = onNext,
        )
    }
}

@Composable
internal fun EpisodePicker(
    offers: List<BatchOffer>,
    selected: Set<String>,
    loading: Boolean,
    onToggle: (String) -> Unit,
    onBestPerSource: () -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
) {
    val c = v3
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = V3Space.gutter)) {
            Text(
                "Each tick is a separate file with its own quality and size.",
                style = V3Type.caption,
                color = c.textSecondary,
                modifier = Modifier.padding(top = V3Space.xs),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(V3Space.xs)) {
                TextButton(onClick = onBestPerSource, enabled = offers.isNotEmpty()) {
                    Text("Best of each source", style = V3Type.caption, color = c.activeText)
                }
                TextButton(onClick = onClear, enabled = selected.isNotEmpty()) {
                    Text("Clear", style = V3Type.caption, color = c.textSecondary)
                }
            }
        }
        V3Divider()
        if (offers.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(V3Space.gutter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = c.accent)
                    Spacer(Modifier.height(V3Space.sm))
                    Text("Looking for this episode's links…", style = V3Type.caption, color = c.textSecondary)
                } else {
                    Text("No links found for this episode.", style = V3Type.body14, color = c.error)
                    Text(
                        "Go back and pick another source, or try again later.",
                        style = V3Type.caption12,
                        color = c.textTertiary,
                        modifier = Modifier.padding(top = V3Space.xs),
                    )
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(offers, key = { it.id }) { offer ->
                    val on = offer.id in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (on) c.accent.copy(alpha = 0.12f) else c.background)
                            .clickable { onToggle(offer.id) }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = V3Space.md, vertical = V3Space.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null)
                        Spacer(Modifier.width(V3Space.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${offer.sourceLabel} · ${offer.label}",
                                style = V3Type.body14,
                                color = c.text,
                            )
                            Text(
                                listOfNotNull(offer.server, offer.sizeLabel ?: "size unknown")
                                    .joinToString(" · "),
                                style = V3Type.caption12,
                                color = c.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        FooterButton(
            label = if (selected.isEmpty()) "Skip this episode" else "Done (${selected.size} selected)",
            enabled = true,
            onClick = onDone,
        )
    }
}

// The subtitle half of the wizard: one language choice for the batch, then the
// PC sweeps each episode with its own lookup and publishes beside every video.
@Composable
internal fun StepSubtitles(
    count: Int,
    state: SubtitleLangState,
    rows: List<SubtitleLang>,
    subsOn: Boolean,
    onSubsOn: (Boolean) -> Unit,
    picked: Set<String>,
    onToggle: (String) -> Unit,
    onAll: () -> Unit,
    onNone: () -> Unit,
    scope: String,
    onScope: (String) -> Unit,
    onDownload: () -> Unit,
) {
    val c = v3
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = V3Space.gutter)) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = V3Space.sm).clickable { onSubsOn(!subsOn) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = subsOn, onCheckedChange = null)
                    Spacer(Modifier.width(V3Space.md))
                    Column(Modifier.weight(1f)) {
                        Text("Also download subtitles", style = V3Type.itemTitle, color = c.text)
                        Text(
                            "For the same ${countOf(count, "episode")}",
                            style = V3Type.caption12,
                            color = c.textTertiary,
                        )
                    }
                }
            }
            if (subsOn) {
                item {
                    Text(
                        "The counts below are for the first selected episode.",
                        style = V3Type.caption12,
                        color = c.textTertiary,
                        modifier = Modifier.padding(vertical = V3Space.sm),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(V3Space.sm)) {
                        listOf("all" to "Both", "cinejoy" to "Cinejoy", "atlantic" to "Atlantic").forEach { (key, label) ->
                            V3Pill(label = label, selected = scope == key, onClick = { onScope(key) })
                        }
                    }
                    when (state) {
                        is SubtitleLangState.Loading -> Text(
                            "Asking the PC which subtitles exist…",
                            style = V3Type.caption,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = V3Space.sm),
                        )
                        is SubtitleLangState.Failed -> Text(
                            state.message,
                            style = V3Type.caption,
                            color = c.error,
                            modifier = Modifier.padding(top = V3Space.sm),
                        )
                        else -> {
                            if (rows.isEmpty()) {
                                Text(
                                    "No subtitles found for this episode on ${if (scope == "cinejoy") "Cinejoy" else if (scope == "atlantic") "Atlantic" else "Cinejoy or Atlantic"}.",
                                    style = V3Type.caption,
                                    color = c.textTertiary,
                                    modifier = Modifier.padding(top = V3Space.sm),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(V3Space.xs)) {
                                TextButton(onClick = onAll) { Text("All", style = V3Type.caption, color = c.activeText) }
                                TextButton(onClick = onNone) { Text("None", style = V3Type.caption, color = c.textSecondary) }
                            }
                        }
                    }
                }
                items(rows, key = { it.code }) { lang ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggle(lang.code) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = lang.code in picked, onCheckedChange = null)
                        Spacer(Modifier.width(V3Space.md))
                        Text(
                            if (lang.name.isBlank()) lang.code else lang.name,
                            style = V3Type.body14,
                            color = c.text,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            listOfNotNull(
                                "${lang.count} available".takeIf { lang.count > 0 },
                                "${lang.existing} downloaded".takeIf { lang.existing > 0 },
                            ).joinToString(" · ").ifBlank { "none yet" },
                            style = V3Type.caption12,
                            color = c.textTertiary,
                        )
                    }
                }
            }
        }
        FooterButton(
            label = when {
                !subsOn -> "Download ${countOf(count, "episode")}"
                picked.isEmpty() -> "Pick at least one subtitle language"
                else -> "Download ${countOf(count, "episode")} with subtitles"
            },
            enabled = !subsOn || picked.isNotEmpty(),
            onClick = onDownload,
        )
    }
}

@Composable
internal fun StepProgress(
    keys: List<String>,
    labels: Map<String, String>,
    tasks: List<DownloadTask>,
    queued: Int,
    subs: String,
    onDownloads: () -> Unit,
    onBack: () -> Unit,
) {
    val c = v3
    val mine = tasks.filter { it.episodeKey in keys }
    val done = mine.count { it.state == "done" }
    val errors = mine.count { it.state == "error" }
    val active = mine.count { it.state in listOf("queued", "resolving", "downloading", "stopping") }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = V3Space.gutter)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = c.success, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(V3Space.sm))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${countOf(queued, "download")} queued",
                        style = V3Type.itemTitle,
                        color = c.text,
                    )
                    Text(
                        buildList {
                            if (active > 0) add("$active active")
                            if (done > 0) add("$done done")
                            if (errors > 0) add("$errors failed")
                            if (isEmpty()) add("waiting for the PC")
                        }.joinToString(" · "),
                        style = V3Type.caption,
                        color = if (errors > 0) c.error else c.textSecondary,
                    )
                }
            }
            if (subs.isNotBlank()) {
                Text(
                    "The PC is also getting subtitles ($subs) and puts them next to each video.",
                    style = V3Type.caption12,
                    color = c.success,
                    modifier = Modifier.padding(top = V3Space.xs),
                )
            }
            Spacer(Modifier.height(V3Space.sm))
        }
        V3Divider()
        LazyColumn(Modifier.weight(1f)) {
            items(keys, key = { "p-$it" }) { key ->
                val epTasks = mine.filter { it.episodeKey == key }
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = V3Space.gutter, vertical = V3Space.sm),
                    verticalArrangement = Arrangement.spacedBy(V3Space.xs),
                ) {
                    Text(
                        labels[key] ?: key,
                        style = V3Type.itemTitle,
                        color = c.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (epTasks.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp, color = c.accent)
                            Spacer(Modifier.width(V3Space.sm))
                            Text("Waiting for the PC…", style = V3Type.caption12, color = c.textTertiary)
                        }
                    }
                    epTasks.forEach { task -> TaskRow(task) }
                }
                V3Divider()
            }
        }
        Column {
            V3Divider()
            Button(
                onClick = onDownloads,
                shape = RoundedCornerShape(V3Radius.sm),
                modifier = Modifier.fillMaxWidth().padding(horizontal = V3Space.gutter).padding(top = V3Space.gutter).height(46.dp),
            ) {
                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(V3Space.sm))
                Text("Open Downloads", style = V3Type.chip)
            }
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(V3Radius.sm),
                modifier = Modifier.fillMaxWidth().padding(horizontal = V3Space.gutter).padding(vertical = V3Space.sm).height(46.dp),
            ) {
                Text("Back to the title", style = V3Type.chip)
            }
        }
    }
}

@Composable
private fun TaskRow(task: DownloadTask) {
    val c = v3
    val accent = taskStateColor(task.state, c)
    val percent = taskPercent(task)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(V3Space.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                taskOriginLabel(task) ?: "PC",
                style = V3Type.caption12,
                color = c.text,
                modifier = Modifier.weight(1f),
            )
            Text(
                listOfNotNull(taskStateLabel(task.state), percent?.let { "${(it * 100).toInt()}%" }).joinToString(" "),
                style = V3Type.caption12,
                color = accent,
                fontWeight = FontWeight.SemiBold,
            )
        }
        percent?.let { V3ProgressBar(it, color = accent) }
        val progress = listOfNotNull(
            taskSizeLabel(task),
            task.speed?.let { "${formatBytes(it)}/s" },
            task.eta,
        ).joinToString(" · ")
        if (progress.isNotBlank()) Text(progress, style = V3Type.caption12, color = c.textTertiary)
        task.lastErr?.takeIf { task.state == "error" }?.let {
            Text(it, style = V3Type.caption12, color = c.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// "all" means both subtitle providers, the same scope the title picker sends.
internal fun batchSubtitleSources(scope: String): List<String> = when (scope) {
    "cinejoy" -> listOf("cinejoy")
    "atlantic" -> listOf("atlantic")
    else -> listOf("cinejoy", "atlantic")
}

internal fun bestPerSource(offers: List<BatchOffer>): List<BatchOffer> {
    val seen = mutableSetOf<String>()
    return bestFirst(offers).filter { seen.add(it.source) }
}

@Composable
private fun FooterButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    V3Divider()
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(V3Radius.sm),
        modifier = Modifier.fillMaxWidth().padding(V3Space.gutter).height(48.dp),
    ) {
        Text(label, style = V3Type.chip, fontWeight = FontWeight.SemiBold)
    }
}
