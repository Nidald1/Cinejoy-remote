package com.nedal.cinejoyremote.ui.v3

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nedal.cinejoyremote.domain.Episode
import com.nedal.cinejoyremote.domain.LibraryShow
import com.nedal.cinejoyremote.presentation.DevicesViewModel
import com.nedal.cinejoyremote.presentation.FetchQueueViewModel
import com.nedal.cinejoyremote.presentation.SharedTitleState
import com.nedal.cinejoyremote.presentation.SharedTitleViewModel
import com.nedal.cinejoyremote.presentation.ShowDetailViewModel
import com.nedal.cinejoyremote.share.SharedTitle
import com.nedal.cinejoyremote.share.TmdbHint
import com.nedal.cinejoyremote.share.TmdbRef
import com.nedal.cinejoyremote.ui.DetailPickInbox
import com.nedal.cinejoyremote.ui.EpisodeFilesDialog
import com.nedal.cinejoyremote.ui.countOf
import com.nedal.cinejoyremote.ui.v3.components.SheetRow
import com.nedal.cinejoyremote.ui.v3.components.V3Sheet

// The header turns solid just before the title scrolls out of view.
private const val SOLID_BAR_AFTER_PX = 240

/**
 * One title: artwork header, two main buttons, story, then the episodes as
 * compact rows with their actions in a sheet.
 *
 * Download does not open a picker: it queues the episode in the shell-scoped
 * [FetchQueueViewModel], which looks the links up in the background while the
 * user keeps browsing, and everything is reviewed on the link page.
 */
@Composable
fun V3DetailScreen(
    devicesVm: DevicesViewModel,
    vm: ShowDetailViewModel,
    fetchVm: FetchQueueViewModel,
    showId: String,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onOpenFetch: () -> Unit = {},
    onOpenBatch: (Int) -> Unit = {},
) {
    LaunchedEffect(showId) { vm.load(showId) }

    val show by vm.show.collectAsState()
    val episodes by vm.episodes.collectAsState()
    val busy by vm.busy.collectAsState()
    val error by vm.error.collectAsState()
    val notice by vm.notice.collectAsState()

    var menuOpen by remember { mutableStateOf(false) }
    var confirmMissing by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var subsWizard by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<EpisodeDialog?>(null) }
    // Saveable and owned above the dialogs: the list keeps its place when a
    // dialog opens, the device rotates, or the user visits another tab.
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    LaunchedEffect(error) { error?.let { snackbar.showSnackbar(it); vm.clearError() } }
    LaunchedEffect(notice) { notice?.let { snackbar.showSnackbar(it); vm.clearNotice() } }

    // Each Download tap is queued for link lookup; nothing is modal.
    var queued by remember { mutableIntStateOf(0) }
    LaunchedEffect(queued) {
        if (queued == 0) return@LaunchedEffect
        val result = snackbar.showSnackbar(
            "Finding links in the background",
            actionLabel = "Show",
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) onOpenFetch()
    }
    fun enqueue(ep: Episode) {
        val title = show ?: return
        fetchVm.enqueue(title, ep)
        queued++
    }

    // An accepted Seerr request hands its showId over: queue the first
    // unfinished episode and go straight to choosing the source.
    var autoPicked by remember { mutableStateOf(false) }
    LaunchedEffect(showId, episodes) {
        if (autoPicked || episodes.isEmpty()) return@LaunchedEffect
        val title = show ?: return@LaunchedEffect
        if (!DetailPickInbox.take(showId)) return@LaunchedEffect
        autoPicked = true
        fetchVm.enqueue(title, episodes.firstOrNull { it.state != "done" } ?: episodes.first())
        onOpenFetch()
    }

    val title = show
    Box(Modifier.fillMaxSize().background(v3.background)) {
        if (title == null) {
            DetailSkeleton()
        } else {
            DetailContent(
                show = title,
                episodes = episodes,
                info = rememberTitleInfo(title, devicesVm),
                busy = busy != null,
                listState = listState,
                onDownload = ::enqueue,
                onDownloadMissing = { confirmMissing = true },
                onSubtitles = { subsWizard = true },
                onOpenBatch = onOpenBatch,
                onEpisode = { dialog = EpisodeDialog(EpisodeDialog.Kind.ACTIONS, it) },
            )
        }
        val solid by remember {
            derivedStateOf {
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > SOLID_BAR_AFTER_PX
            }
        }
        val openMenu: (() -> Unit)? = if (title == null) null else ({ menuOpen = true })
        DetailTopBar(title?.title.orEmpty(), solid, onBack, openMenu)
    }

    if (title != null && menuOpen) {
        TitleMenu(
            show = title,
            missing = episodes.count { it.state != "done" },
            onDismiss = { menuOpen = false },
            onDownloadMissing = { confirmMissing = true },
            onPublishAll = { vm.subsPublishAll() },
            onRemove = { confirmRemove = true },
        )
    }
    if (confirmMissing) {
        MissingEpisodesDialog(
            count = episodes.count { it.state != "done" },
            onDismiss = { confirmMissing = false },
            onConfirm = { confirmMissing = false; vm.queueMissing() },
        )
    }
    if (title != null && confirmRemove) {
        RemoveTitleDialog(
            title = title.title,
            onDismiss = { confirmRemove = false },
            onRemove = { confirmRemove = false; vm.removeFromPc(); onBack() },
        )
    }
    dialog?.let { open ->
        EpisodeDialogs(open, show, episodes, vm, onDownload = ::enqueue, onChange = { dialog = it })
    }
    if (subsWizard) {
        val langs by vm.subLangs.collectAsState()
        V3SubtitleWizardDialog(
            show = show,
            episodes = episodes,
            state = langs,
            onLoadLanguages = { key -> vm.loadSubtitleLanguages(key) },
            onClose = { subsWizard = false; vm.clearSubtitleLanguages() },
            onDownload = { keys, picked, sources ->
                subsWizard = false
                vm.downloadSubtitles(keys, picked, sources)
            },
        )
    }
}

/** Which dialog is open, and for which episode. Only one at a time. */
private data class EpisodeDialog(val kind: Kind, val episode: Episode) {
    enum class Kind { ACTIONS, SUBTITLES, LINK_SUBTITLES, DELETE }
}

@Composable
private fun EpisodeDialogs(
    open: EpisodeDialog,
    show: LibraryShow?,
    episodes: List<Episode>,
    vm: ShowDetailViewModel,
    onDownload: (Episode) -> Unit,
    onChange: (EpisodeDialog?) -> Unit,
) {
    val c = v3
    val isMovie = show?.type == "movie"
    // The live row, so a state that changes while the dialog is open shows.
    val ep = episodes.firstOrNull { it.key == open.episode.key } ?: open.episode
    when (open.kind) {
        EpisodeDialog.Kind.ACTIONS -> EpisodeActionsSheet(
            ep = ep,
            isMovie = isMovie,
            actions = EpisodeActions(
                download = onDownload,
                toggleWatched = { vm.watchedToggle(it.key) },
                getSubtitles = { onChange(EpisodeDialog(EpisodeDialog.Kind.SUBTITLES, it)); vm.loadSubtitleLanguages(it.key) },
                publishSubtitles = { vm.subsPublish(it.key) },
                linkSubtitles = { onChange(EpisodeDialog(EpisodeDialog.Kind.LINK_SUBTITLES, it)); vm.loadSubtitleSources(it.key) },
                clearArabic = { vm.subsClear(it.key) },
                deleteFiles = { onChange(EpisodeDialog(EpisodeDialog.Kind.DELETE, it)); vm.loadEpisodeFiles(it.key) },
            ),
            onDismiss = { onChange(null) },
        )
        // The scope can cover the whole season, so a sweep is one press.
        EpisodeDialog.Kind.SUBTITLES -> {
            val langs by vm.subLangs.collectAsState()
            V3SubtitleLangDialog(
                state = langs,
                targetLabel = subtitleTargetLabel(show, ep),
                seasonTargets = if (isMovie) listOf(ep) else {
                    episodes.filter { it.season == ep.season }.sortedBy { it.episode }.ifEmpty { listOf(ep) }
                },
                onDismiss = { onChange(null); vm.clearSubtitleLanguages() },
                onDownload = { keys, picked, sources ->
                    onChange(null)
                    vm.downloadSubtitles(keys, picked, sources)
                },
            )
        }
        EpisodeDialog.Kind.LINK_SUBTITLES -> {
            val sources by vm.subSources.collectAsState()
            V3LinkSubtitlesDialog(
                state = sources,
                onDismiss = { onChange(null); vm.clearSubtitleSources() },
                onLink = { key, base, ids -> onChange(null); vm.linkSubtitles(key, base, ids) },
            )
        }
        // Every file the episode owns on the PC: tick what goes.
        EpisodeDialog.Kind.DELETE -> {
            val files by vm.epFiles.collectAsState()
            EpisodeFilesDialog(
                state = files,
                onDismiss = { onChange(null); vm.clearEpisodeFiles() },
                onDelete = { paths -> onChange(null); vm.deleteEpisodeFiles(ep.key, paths) },
                containerColor = c.sheet,
                titleColor = c.text,
                bodyColor = c.textSecondary,
                dangerColor = c.error,
                checkColor = c.text,
            )
        }
    }
}

@Composable
private fun TitleMenu(
    show: LibraryShow,
    missing: Int,
    onDismiss: () -> Unit,
    onDownloadMissing: () -> Unit,
    onPublishAll: () -> Unit,
    onRemove: () -> Unit,
) {
    V3Sheet(title = show.title, onDismiss = onDismiss) {
        if (show.type != "movie" && missing > 0) {
            SheetRow(
                "Download ${countOf(missing, "missing episode")}",
                onClick = { onDismiss(); onDownloadMissing() },
                icon = Icons.Rounded.Download,
            )
        }
        SheetRow(
            "Put all subtitles next to the videos",
            onClick = { onDismiss(); onPublishAll() },
            icon = Icons.Rounded.Subtitles,
            note = "For every title on the PC",
        )
        SheetRow(
            "Remove from library…",
            onClick = { onDismiss(); onRemove() },
            icon = Icons.Rounded.Delete,
            danger = true,
        )
    }
}

@Composable
private fun MissingEpisodesDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val c = v3
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        title = { Text("Download ${countOf(count, "episode")}?", color = c.text) },
        text = {
            Text(
                "The PC queues every missing episode and picks the source and quality itself. " +
                    "To choose them yourself, use Download season.",
                color = c.textSecondary,
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Download", color = c.activeText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
    )
}

/** TMDb extras (backdrop, genres, story, cast); library data shows meanwhile. */
@Composable
private fun rememberTitleInfo(show: LibraryShow, devicesVm: DevicesViewModel): SharedTitle? {
    val type = if (show.type == "movie") "movie" else "tv"
    val vm: SharedTitleViewModel = viewModel(
        key = "detail-tmdb-${show.showId}",
        factory = remember(show.showId) {
            SharedTitleViewModel.factory(
                ref = show.tmdb?.let { TmdbRef(type, it) },
                devicesVm = devicesVm,
                hint = TmdbHint(type = type, title = show.title, year = show.year),
            )
        },
    )
    val state by vm.state.collectAsState()
    return (state as? SharedTitleState.Ready)?.title
}

/** The most recently played unfinished item. */
private fun currentEpisode(episodes: List<Episode>): Episode? = episodes
    .filter { !it.jellyfinPlayed && it.positionSeconds > 0 && it.positionSeconds < jellyfinRuntime(it) }
    .maxByOrNull { it.jellyfinLastPlayed ?: "" }

@Composable
private fun DetailContent(
    show: LibraryShow,
    episodes: List<Episode>,
    info: SharedTitle?,
    busy: Boolean,
    listState: LazyListState,
    onDownload: (Episode) -> Unit,
    onDownloadMissing: () -> Unit,
    onSubtitles: () -> Unit,
    onOpenBatch: (Int) -> Unit,
    onEpisode: (Episode) -> Unit,
) {
    val context = LocalContext.current
    val isMovie = show.type == "movie"
    val bySeason = remember(episodes) { episodes.groupBy { it.season }.toSortedMap() }
    val seasons = bySeason.keys.toList()
    var picked by rememberSaveable(show.showId) { mutableStateOf(SeasonMemory.get(context, show.showId)) }
    val season = picked?.takeIf { it in seasons } ?: seasons.firstOrNull { it > 0 } ?: seasons.firstOrNull() ?: 0
    val listed = if (isMovie) episodes else bySeason[season].orEmpty().sortedBy { it.episode }
    val current = remember(episodes) { currentEpisode(episodes) }
    val story = info?.overview?.ifBlank { null } ?: show.overview?.ifBlank { null }
    val cast = info?.cast.orEmpty()
    var seasonSheet by remember { mutableStateOf(false) }
    val section = Modifier.padding(horizontal = V3Space.gutter).padding(top = V3Space.lg)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = V3Space.bottomClearance),
    ) {
        item(key = "hero") { DetailHero(info, show, episodes) }
        if (episodes.isNotEmpty()) {
            item(key = "actions") {
                Box(section) { DetailButtons(isMovie, episodes, onDownload, onDownloadMissing, onSubtitles) }
            }
        }
        if (busy) {
            item(key = "busy") {
                LinearProgressIndicator(
                    section.fillMaxWidth().height(3.dp),
                    color = v3.accent,
                    trackColor = v3.divider,
                )
            }
        }
        if (story != null) {
            item(key = "story") { Box(Modifier.padding(top = V3Space.lg)) { DetailOverview(story) } }
        }
        if (current != null) {
            item(key = "continue") { Box(section) { ContinueCard(current, isMovie) } }
        }
        if (!isMovie && listed.isNotEmpty()) {
            item(key = "season") {
                Box(section) {
                    SeasonBar(
                        season = season,
                        episodes = listed,
                        canSwitch = seasons.size > 1,
                        onPick = { seasonSheet = true },
                        onDownloadSeason = { onOpenBatch(season) },
                    )
                }
            }
        }
        items(listed, key = { it.key }) { ep ->
            Box(Modifier.padding(horizontal = V3Space.gutter).padding(top = if (isMovie) V3Space.lg else V3Space.sm)) {
                EpisodeRow(ep, isMovie, onDownload = { onDownload(ep) }, onMore = { onEpisode(ep) })
            }
        }
        if (cast.isNotEmpty()) {
            item(key = "cast") { Box(Modifier.padding(top = V3Space.xl)) { DetailCast(cast) } }
        }
    }

    if (seasonSheet) {
        V3Sheet(title = "Season", onDismiss = { seasonSheet = false }) {
            seasons.forEach { option ->
                SheetRow(
                    label = seasonName(option),
                    note = countOf(bySeason[option].orEmpty().size, "episode"),
                    selected = option == season,
                    onClick = {
                        picked = option
                        SeasonMemory.set(context, show.showId, option)
                        seasonSheet = false
                    },
                )
            }
        }
    }
}

/** The page's two main buttons; the stronger one is whatever is still to do. */
@Composable
private fun DetailButtons(
    isMovie: Boolean,
    episodes: List<Episode>,
    onDownload: (Episode) -> Unit,
    onDownloadMissing: () -> Unit,
    onSubtitles: () -> Unit,
) {
    val missing = episodes.filter { it.state != "done" }
    val downloading = isMovie && missing.any { it.state == "downloading" }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(V3Space.sm)) {
        if (missing.isNotEmpty()) {
            MainButton(
                label = when {
                    downloading -> "Downloading"
                    isMovie && missing.first().state == "partial" -> "Resume download"
                    isMovie -> "Download"
                    else -> "Download missing (${missing.size})"
                },
                icon = Icons.Rounded.Download,
                primary = true,
                enabled = !downloading,
                modifier = Modifier.weight(1f),
                onClick = { if (isMovie) onDownload(missing.first()) else onDownloadMissing() },
            )
        }
        MainButton(
            label = "Subtitles",
            icon = Icons.Rounded.Subtitles,
            primary = missing.isEmpty(),
            modifier = if (missing.isEmpty()) Modifier.weight(1f) else Modifier,
            onClick = onSubtitles,
        )
    }
}

@Composable
private fun MainButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(V3Radius.sm)
    val padding = PaddingValues(horizontal = V3Space.lg)
    val content: @Composable () -> Unit = {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(V3Space.sm))
        Text(label, style = V3Type.chip, maxLines = 1)
    }
    val sized = modifier.height(46.dp)
    if (primary) {
        Button(onClick, sized, enabled, shape = shape, contentPadding = padding) { content() }
    } else {
        OutlinedButton(onClick, sized, enabled, shape = shape, contentPadding = padding) { content() }
    }
}

/** Last season shown per series; survives restarts. */
private object SeasonMemory {
    private const val PREFS = "cj_detail"
    private const val NONE = Int.MIN_VALUE

    fun get(context: Context, showId: String): Int? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(key(showId), NONE).takeIf { it != NONE }

    fun set(context: Context, showId: String, season: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(key(showId), season).apply()
    }

    private fun key(showId: String) = "season_$showId"
}
