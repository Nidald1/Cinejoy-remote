package com.nedal.cinejoyremote.ui.v3

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.nedal.cinejoyremote.domain.Episode
import com.nedal.cinejoyremote.presentation.DownloadsViewModel
import com.nedal.cinejoyremote.presentation.FetchJob
import com.nedal.cinejoyremote.presentation.FetchQueueViewModel
import com.nedal.cinejoyremote.presentation.ShowDetailViewModel
import com.nedal.cinejoyremote.presentation.SubtitleLangState
import com.nedal.cinejoyremote.presentation.defaultSubtitleLangs

/**
 * Multi-episode download wizard.
 *
 * 1. episodes (checkboxes, All/None, season picker for multi-season titles),
 * 2. source ("Any" or one of the five the PC can resolve),
 * 3. one list row per episode; tapping a row opens that episode's own source
 *    screen, where any number of offers can be ticked (the same episode can be
 *    downloaded from several sources at once). Back returns to the list, which
 *    shows what was chosen — source, quality and size — so nothing needs
 *    scrolling through every offer again,
 * 4. subtitles for the same batch (languages and provider), then download.
 *
 * After queueing it stays on screen as a live progress list: every download
 * task's state/percent/speed, plus the subtitle sweep note.
 *
 * Data comes from the shell-scoped [FetchQueueViewModel] (same `src-info`
 * lookups the sand-clock screen runs); starts use the same `start-download`
 * payload the source panes send, one per ticked offer.
 */
@Composable
fun V3BatchScreen(
    vm: ShowDetailViewModel,
    fetchVm: FetchQueueViewModel,
    downloadsVm: DownloadsViewModel,
    showId: String,
    startSeason: Int,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onOpenDownloads: () -> Unit,
) {
    val c = v3
    LaunchedEffect(showId) { vm.load(showId) }
    val show by vm.show.collectAsState()
    val episodes by vm.episodes.collectAsState()
    val jobs by fetchVm.jobs.collectAsState()
    val tasks by downloadsVm.tasks.collectAsState()
    val error by fetchVm.error.collectAsState()
    val notice by fetchVm.notice.collectAsState()
    val subLangsState by vm.subLangs.collectAsState()

    LaunchedEffect(error) { error?.let { snackbar.showSnackbar(it); fetchVm.clearError() } }
    LaunchedEffect(notice) { notice?.let { snackbar.showSnackbar(it); fetchVm.clearNotice() } }

    var step by rememberSaveable { mutableIntStateOf(1) }
    var season by rememberSaveable { mutableIntStateOf(startSeason) }
    var pickedCsv by rememberSaveable { mutableStateOf("") }
    var sourceChoice by rememberSaveable { mutableStateOf("any") }
    var chosenCsv by rememberSaveable { mutableStateOf("") }
    var queuedCount by rememberSaveable { mutableIntStateOf(0) }
    // Episode whose own source screen is open (blank = the episode list).
    var editingKey by rememberSaveable { mutableStateOf("") }
    // Subtitle half of the flow: one language choice for the whole batch.
    var subsOn by rememberSaveable { mutableStateOf(true) }
    var subsCsv by rememberSaveable { mutableStateOf("ar,en") }
    var subsScope by rememberSaveable { mutableStateOf("all") }
    var subsSummary by rememberSaveable { mutableStateOf("") }
    var pendingItems by remember { mutableStateOf<List<Pair<String, Map<String, String>>>>(emptyList()) }
    var pendingKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    // A stray back press must not throw the whole flow away: closing from the
    // first step (or after queueing) asks first.
    var confirmClose by rememberSaveable { mutableStateOf(false) }

    val picked = remember(pickedCsv) { pickedCsv.split('\n').filter { it.isNotBlank() }.toSet() }
    val chosen: Map<String, List<String>> = remember(chosenCsv) {
        chosenCsv.split('\n').filter { it.contains('\t') }.associate {
            it.substringBefore('\t') to
                it.substringAfter('\t').split(',').filter { id -> id.isNotBlank() }
        }
    }
    val subsPicked = remember(subsCsv) { subsCsv.split(',').filter { it.isNotBlank() }.toSet() }

    fun setPicked(next: Set<String>) { pickedCsv = next.joinToString("\n") }
    fun writeChosen(next: Map<String, List<String>>) {
        chosenCsv = next.entries
            .filter { it.value.isNotEmpty() }
            .joinToString("\n") { "${it.key}\t${it.value.joinToString(",")}" }
    }
    fun toggleChoice(key: String, offerId: String) {
        val next = chosen.toMutableMap()
        val ids = next[key].orEmpty().toMutableSet()
        if (!ids.add(offerId)) ids.remove(offerId)
        if (ids.isEmpty()) next.remove(key) else next[key] = ids.toList()
        writeChosen(next)
    }
    fun setChoices(key: String, ids: List<String>) {
        val next = chosen.toMutableMap()
        if (ids.isEmpty()) next.remove(key) else next[key] = ids
        writeChosen(next)
    }

    val seasons = remember(episodes) { episodes.map { it.season }.distinct().sorted() }
    LaunchedEffect(seasons) {
        if (seasons.isNotEmpty() && season !in seasons) season = seasons.first()
    }
    val seasonEps = remember(episodes, season) {
        episodes.filter { it.season == season }.sortedBy { it.episode }
    }
    // Opened from a season button: start with what that season still misses
    // ticked, or all of it when nothing is missing. Once only, so unticking
    // everything is not undone by the next live update.
    var preticked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(seasonEps) {
        if (preticked || seasonEps.isEmpty()) return@LaunchedEffect
        preticked = true
        setPicked(seasonEps.filter { it.state != "done" }.ifEmpty { seasonEps }.map { it.key }.toSet())
    }

    // Every resolved source is always listed: the step-2 choice only biases the
    // automatic pick, because one episode may be wanted from several sources.
    fun offersFor(key: String): List<BatchOffer> {
        val job = jobs.firstOrNull { it.key == key } ?: return emptyList()
        return bestFirst(
            FetchJob.SOURCE_KEYS.flatMap { src -> job.sources[src]?.data?.let { batchOffers(src, it) }.orEmpty() },
        )
    }

    val orderedPicked = seasonEps.map { it.key }.filter { it in picked } +
        picked.filter { key -> seasonEps.none { it.key == key } }

    // Every ticked offer becomes its own download; the same episode from two
    // sources is two files and the PC queues them separately.
    val downloadItems = orderedPicked.flatMap { key ->
        val offers = offersFor(key)
        chosen[key].orEmpty().mapNotNull { id ->
            offers.firstOrNull { it.id == id }?.let { key to it.opts }
        }
    }

    // Default each episode to its best offer when links arrive. Manual ticks are
    // kept; an episode with several ticks stays multi-source.
    LaunchedEffect(jobs, sourceChoice, pickedCsv, step) {
        if (step < 3) return@LaunchedEffect
        val map = chosen.toMutableMap()
        var changed = false
        for (key in picked) {
            if (!map[key].isNullOrEmpty()) continue
            val all = offersFor(key)
            val best = if (sourceChoice == "any") all.firstOrNull()
                else all.firstOrNull { it.source == sourceChoice } ?: all.firstOrNull()
            if (best == null) continue
            map[key] = listOf(best.id)
            changed = true
        }
        if (changed) writeChosen(map)
    }

    // Subtitle rows describe the first selected episode; every ticked episode is
    // swept with the same language codes, each with its own lookup and files.
    val subReady = subLangsState as? SubtitleLangState.Ready
    val subRows = if (subsScope == "all") subReady?.languages.orEmpty() else subReady?.bySource?.get(subsScope).orEmpty()
    val subFirstKey = orderedPicked.firstOrNull()
    LaunchedEffect(step, subFirstKey) {
        if (step == 4 && subFirstKey != null) vm.loadSubtitleLanguages(subFirstKey)
    }
    LaunchedEffect(subReady, step) {
        if (step != 4) return@LaunchedEffect
        if (subsCsv.isBlank() && subReady != null && subReady.languages.isNotEmpty()) {
            subsCsv = defaultSubtitleLangs(subReady.languages).joinToString(",")
        }
    }

    val editing = editingKey.takeIf { it.isNotBlank() }

    // Back walks one step at a time: an episode's sources -> the episode list
    // -> the source step -> episodes. Only leaving the wizard entirely asks.
    fun requestBack() {
        when {
            editingKey.isNotBlank() -> editingKey = ""
            step in 2..4 -> step -= 1
            else -> confirmClose = true
        }
    }
    // The shell's BackHandler pops the whole route, so the wizard has to claim
    // the system back button itself. The dialog consumes back while it is up.
    BackHandler { requestBack() }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = V3Space.xs, vertical = V3Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { requestBack() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.text)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        editing != null -> jobs.firstOrNull { it.key == editing }?.subtitle ?: "Choose sources"
                        else -> show?.title ?: "Download"
                    },
                    style = V3Type.sectionTitle,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        editing != null -> "Tick every source you want this episode from"
                        step == 1 -> "Step 1 of 4 · Choose episodes"
                        step == 2 -> "Step 2 of 4 · Choose source"
                        step == 3 -> "Step 3 of 4 · Sources per episode"
                        step == 4 -> "Step 4 of 4 · Subtitles"
                        else -> "Live progress"
                    },
                    style = V3Type.caption,
                    color = c.textSecondary,
                )
            }
        }

        when {
            editing != null -> EpisodePicker(
                offers = offersFor(editing),
                selected = chosen[editing].orEmpty().toSet(),
                loading = jobs.firstOrNull { it.key == editing }?.anyLoading == true,
                onToggle = { id -> toggleChoice(editing, id) },
                onBestPerSource = { setChoices(editing, bestPerSource(offersFor(editing)).map { it.id }) },
                onClear = { setChoices(editing, emptyList()) },
                onDone = { editingKey = "" },
            )

            step == 1 -> StepEpisodes(
                seasons = seasons,
                season = season,
                onSeason = { season = it },
                eps = seasonEps,
                picked = picked,
                onToggle = { key -> setPicked(if (key in picked) picked - key else picked + key) },
                onAll = { setPicked(picked + seasonEps.map { it.key }) },
                onNone = { setPicked(picked - seasonEps.map { it.key }.toSet()) },
                onNext = { step = 2 },
            )

            step == 2 -> StepSource(
                pickedCount = picked.size,
                season = season,
                source = sourceChoice,
                onSource = { sourceChoice = it; chosenCsv = "" },
                onFetch = {
                    val selected = seasonEps.filter { it.key in picked }
                    selected.forEach { ep -> show?.let { s -> fetchVm.enqueue(s, ep) } }
                    // Episodes already queued keep their result; only stale
                    // links are re-resolved, so nothing is fetched twice.
                    fetchVm.refreshStale()
                    chosenCsv = ""
                    step = 3
                },
            )

            step == 3 -> StepEpisodeList(
                picked = orderedPicked,
                jobs = jobs,
                offersFor = { key -> offersFor(key) },
                chosen = chosen,
                totalDownloads = downloadItems.size,
                onOpen = { key -> editingKey = key },
                onNext = {
                    pendingItems = downloadItems
                    pendingKeys = orderedPicked.filter { !chosen[it].isNullOrEmpty() }
                    step = 4
                },
            )

            step == 4 -> StepSubtitles(
                count = pendingKeys.size,
                state = subLangsState,
                rows = subRows,
                subsOn = subsOn,
                onSubsOn = { subsOn = it },
                picked = subsPicked,
                onToggle = { code ->
                    subsCsv = (if (code in subsPicked) subsPicked - code else subsPicked + code).joinToString(",")
                },
                onAll = { subsCsv = subRows.map { it.code }.joinToString(",") },
                onNone = { subsCsv = "" },
                scope = subsScope,
                onScope = { subsScope = it },
                onDownload = {
                    fetchVm.startMany(pendingItems)
                    if (subsOn && subsPicked.isNotEmpty()) {
                        vm.downloadSubtitles(pendingKeys, subsPicked.toList(), batchSubtitleSources(subsScope))
                        subsSummary = subsPicked.joinToString(", ") { it.uppercase() }
                    } else {
                        subsSummary = ""
                    }
                    queuedCount = pendingItems.size
                    step = 5
                },
            )

            else -> StepProgress(
                keys = pendingKeys,
                labels = orderedPicked.associateWith { key ->
                    jobs.firstOrNull { it.key == key }?.subtitle ?: key
                },
                tasks = tasks,
                queued = queuedCount,
                subs = subsSummary,
                onDownloads = onOpenDownloads,
                onBack = onBack,
            )
        }
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("Close the download wizard?") },
            text = {
                Text(
                    if (step >= 5) {
                        "These downloads are already queued on the PC and keep running — " +
                            "follow them in Downloads."
                    } else {
                        "Your episode and source choices are not saved, so they are lost."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmClose = false; onBack() }) {
                    Text("Close wizard", color = c.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClose = false }) { Text("Keep going") }
            },
        )
    }
}
