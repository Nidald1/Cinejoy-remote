package com.nedal.cinejoyremote.ui.v3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nedal.cinejoyremote.domain.LibraryShow
import com.nedal.cinejoyremote.presentation.ContinueItem
import com.nedal.cinejoyremote.presentation.DevicesViewModel
import com.nedal.cinejoyremote.presentation.LibraryViewModel
import com.nedal.cinejoyremote.ui.v3.components.EmptyState
import com.nedal.cinejoyremote.ui.v3.components.SheetRow
import com.nedal.cinejoyremote.ui.v3.components.Skeleton
import com.nedal.cinejoyremote.ui.v3.components.V3Pill
import com.nedal.cinejoyremote.ui.v3.components.V3Sheet
import com.nedal.cinejoyremote.ui.v3.components.fullBleed
import kotlinx.coroutines.delay

private const val HERO_COUNT = 8
private const val RECENT_COUNT = 12
private const val CONNECT_GRACE_MS = 8_000L
private const val SKELETON_TILES = 9
private val POSTER_MIN_WIDTH = 104.dp

private enum class LibrarySort(val label: String, val short: String) {
    NEWEST("Newest first", "Newest"),
    OLDEST("Oldest first", "Oldest"),
    NAME("Name A to Z", "A to Z"),
    NAME_DESC("Name Z to A", "Z to A"),
}

private enum class LibraryFilter(val label: String, val type: String?) {
    ALL("All", null),
    MOVIES("Movies", "movie"),
    SERIES("Series", "tv"),
}

private fun sortShows(shows: List<LibraryShow>, sort: LibrarySort): List<LibraryShow> = when (sort) {
    LibrarySort.NEWEST -> shows.sortedByDescending { it.addedAt ?: "" }
    LibrarySort.OLDEST -> shows.sortedBy { it.addedAt ?: "" }
    LibrarySort.NAME -> shows.sortedBy { it.title.lowercase() }
    LibrarySort.NAME_DESC -> shows.sortedByDescending { it.title.lowercase() }
}

/** Newest titles with movies and series taking turns, so the banner varies. */
private fun heroPool(shows: List<LibraryShow>): List<LibraryShow> {
    val newest = shows.sortedByDescending { it.addedAt ?: "" }
    val (movies, series) = newest.partition { it.type == "movie" }
    return (0 until HERO_COUNT)
        .flatMap { listOfNotNull(movies.getOrNull(it), series.getOrNull(it)) }
        .take(HERO_COUNT)
}

/**
 * Library: rotating banner, what you were watching, what is new, then every
 * title in one filterable poster grid. Pull down to refresh; long-press a
 * poster to remove it. Search and "add by link" sit in the top bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun V3LibraryScreen(
    devicesVm: DevicesViewModel,
    vm: LibraryViewModel,
    snackbar: SnackbarHostState,
    onOpenShow: (String) -> Unit,
    addLinkOpen: Boolean,
    onAddLink: (Boolean) -> Unit,
) {
    val selected by devicesVm.selectedDeviceId.collectAsState()
    val shows by vm.shows.collectAsState()
    val loaded by vm.loaded.collectAsState()
    val continueWatching by vm.continueWatching.collectAsState()
    val adding by vm.adding.collectAsState()
    val refreshing by vm.refreshing.collectAsState()

    var sort by rememberSaveable { mutableStateOf(LibrarySort.NAME) }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var sortSheet by remember { mutableStateOf(false) }
    var pendingRemove by remember { mutableStateOf<LibraryShow?>(null) }

    LibraryMessages(vm, snackbar) { showId -> onAddLink(false); onOpenShow(showId) }

    if (shows.isEmpty()) {
        LibraryPlaceholder(hasPc = selected != null, loaded = loaded, onAdd = { onAddLink(true) })
    } else {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { selected?.let { vm.refresh(it) } },
            modifier = Modifier.fillMaxSize(),
        ) {
            LibraryGrid(
                shows = shows,
                continueWatching = continueWatching,
                filter = filter,
                sort = sort,
                onFilter = { filter = it },
                onSort = { sortSheet = true },
                onOpenShow = onOpenShow,
                onRemove = { pendingRemove = it },
            )
        }
    }

    if (sortSheet) {
        V3Sheet(title = "Sort by", onDismiss = { sortSheet = false }) {
            LibrarySort.entries.forEach { option ->
                SheetRow(option.label, selected = sort == option, onClick = { sort = option; sortSheet = false })
            }
        }
    }
    pendingRemove?.let { show ->
        RemoveTitleDialog(
            title = show.title,
            onDismiss = { pendingRemove = null },
            onRemove = {
                selected?.let { vm.removeShow(it, show.showId) }
                pendingRemove = null
            },
        )
    }
    if (addLinkOpen) {
        AddLinkSheet(
            hasPc = selected != null,
            adding = adding,
            onDismiss = { onAddLink(false) },
            onAdd = { url -> selected?.let { vm.addShow(it, url) } },
        )
    }
}

/** Errors and notices go to the snackbar; a freshly added title opens itself. */
@Composable
private fun LibraryMessages(vm: LibraryViewModel, snackbar: SnackbarHostState, onAdded: (String) -> Unit) {
    val error by vm.error.collectAsState()
    val notice by vm.notice.collectAsState()
    val addedShowId by vm.addedShowId.collectAsState()
    LaunchedEffect(addedShowId) { addedShowId?.let { vm.clearAdded(); onAdded(it) } }
    LaunchedEffect(error) { error?.let { snackbar.showSnackbar(it); vm.clearError() } }
    LaunchedEffect(notice) { notice?.let { snackbar.showSnackbar(it); vm.clearNotice() } }
}

@Composable
private fun LibraryGrid(
    shows: List<LibraryShow>,
    continueWatching: List<ContinueItem>,
    filter: LibraryFilter,
    sort: LibrarySort,
    onFilter: (LibraryFilter) -> Unit,
    onSort: () -> Unit,
    onOpenShow: (String) -> Unit,
    onRemove: (LibraryShow) -> Unit,
) {
    val hero = remember(shows) { heroPool(shows) }
    val recent = remember(shows) { sortShows(shows, LibrarySort.NEWEST).take(RECENT_COUNT) }
    val visible = remember(shows, filter, sort) {
        sortShows(shows.filter { filter.type == null || it.type == filter.type }, sort)
    }
    LazyVerticalGrid(
        state = rememberLazyGridState(),
        columns = GridCells.Adaptive(minSize = POSTER_MIN_WIDTH),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(V3Space.listGap),
        verticalArrangement = Arrangement.spacedBy(V3Space.lg),
        contentPadding = PaddingValues(
            start = V3Space.gutter,
            end = V3Space.gutter,
            bottom = V3Space.bottomClearance,
        ),
    ) {
        wide("hero") { HeroPager(hero, onOpenShow, Modifier.fullBleed()) }
        if (continueWatching.isNotEmpty()) {
            wide("continue") {
                LibraryRow("Continue watching") {
                    items(continueWatching, key = { it.show.showId }) { item ->
                        ContinueTile(item) { onOpenShow(item.show.showId) }
                    }
                }
            }
        }
        wide("recent") {
            LibraryRow("Recently added") {
                items(recent, key = { it.showId }) { show ->
                    PosterTile(
                        show = show,
                        onClick = { onOpenShow(show.showId) },
                        onLongClick = { onRemove(show) },
                        modifier = Modifier.width(POSTER_MIN_WIDTH),
                    )
                }
            }
        }
        wide("filters") { FilterBar(shows, filter, sort, onFilter, onSort) }
        if (visible.isEmpty()) {
            wide("empty") {
                Text(
                    "No ${filter.label.lowercase()} in the library yet.",
                    style = V3Type.body14,
                    color = v3.textSecondary,
                    modifier = Modifier.padding(vertical = V3Space.xl),
                )
            }
        }
        items(visible, key = { it.showId }) { show ->
            PosterTile(
                show = show,
                onClick = { onOpenShow(show.showId) },
                onLongClick = { onRemove(show) },
            )
        }
    }
}

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }, key = key) { content() }
}

/** Section title over a carousel that runs to both screen edges. */
@Composable
private fun LibraryRow(title: String, content: LazyListScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(V3Space.md)) {
        Text(title, style = V3Type.sectionTitle, color = v3.text)
        LazyRow(
            modifier = Modifier.fullBleed(),
            contentPadding = PaddingValues(horizontal = V3Space.gutter),
            horizontalArrangement = Arrangement.spacedBy(V3Space.md),
            content = content,
        )
    }
}

@Composable
private fun FilterBar(
    shows: List<LibraryShow>,
    filter: LibraryFilter,
    sort: LibrarySort,
    onFilter: (LibraryFilter) -> Unit,
    onSort: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = V3Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(V3Space.sm),
    ) {
        LibraryFilter.entries.forEach { option ->
            val count = shows.count { option.type == null || it.type == option.type }
            V3Pill("${option.label} $count", selected = filter == option, onClick = { onFilter(option) })
        }
        Spacer(Modifier.weight(1f))
        V3Pill(sort.short, selected = false, onClick = onSort, leadingIcon = Icons.Rounded.SwapVert)
    }
}

/** Nothing to show yet: say whether we are loading, waiting for the PC, or empty. */
@Composable
private fun LibraryPlaceholder(hasPc: Boolean, loaded: Boolean, onAdd: () -> Unit) {
    var waited by remember(hasPc) { mutableStateOf(false) }
    LaunchedEffect(hasPc) { delay(CONNECT_GRACE_MS); waited = true }
    when {
        loaded -> EmptyState(
            icon = Icons.Rounded.Movie,
            title = "Your library is empty",
            body = "Paste a link to a movie or series and the PC adds it here.",
            actions = {
                Button(onClick = onAdd, shape = RoundedCornerShape(V3Radius.sm)) { Text("Add by link") }
            },
        )
        !waited -> LibrarySkeleton()
        hasPc -> EmptyState(
            icon = Icons.Rounded.Computer,
            title = "Still loading",
            body = "The library has not arrived yet. Check this phone's internet connection; it keeps trying on its own.",
        )
        else -> EmptyState(
            icon = Icons.Rounded.Computer,
            title = "Connect your PC",
            body = "Open CineJoy on your computer and sign in with this same account. Your library then appears here.",
        )
    }
}

@Composable
private fun LibrarySkeleton() {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(V3Space.lg)) {
        Skeleton(Modifier.fillMaxWidth().height(HERO_HEIGHT), corner = 0.dp)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = POSTER_MIN_WIDTH),
            horizontalArrangement = Arrangement.spacedBy(V3Space.listGap),
            verticalArrangement = Arrangement.spacedBy(V3Space.lg),
            contentPadding = PaddingValues(horizontal = V3Space.gutter),
            userScrollEnabled = false,
        ) {
            items(SKELETON_TILES) { Skeleton(Modifier.fillMaxWidth().aspectRatio(POSTER_RATIO)) }
        }
    }
}

/** Same question wherever a title is removed: only the list entry goes. */
@Composable
internal fun RemoveTitleDialog(title: String, onDismiss: () -> Unit, onRemove: () -> Unit) {
    val c = v3
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        title = { Text("Remove from library?", color = c.text) },
        text = {
            Text(
                "“$title” leaves the library on the PC and here. Downloaded files stay on the PC's disk.",
                color = c.textSecondary,
            )
        },
        confirmButton = { TextButton(onClick = onRemove) { Text("Remove", color = c.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
    )
}

@Composable
private fun AddLinkSheet(hasPc: Boolean, adding: Boolean, onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    val c = v3
    var url by remember { mutableStateOf("") }
    V3Sheet(title = "Add by link", onDismiss = onDismiss, dismissable = !adding) {
        Text(
            if (hasPc) "Paste a link from Cinejoy, Movy, Akwam, TMDb or IMDb. You choose the download source next."
            else "No PC is connected. Open CineJoy on your computer first.",
            style = V3Type.body,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(V3Space.md))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Link") },
            placeholder = { Text("https://…") },
            singleLine = true,
            enabled = hasPc && !adding,
            shape = RoundedCornerShape(V3Radius.field),
            modifier = Modifier.fillMaxWidth(),
        )
        if (adding) {
            Spacer(Modifier.height(V3Space.md))
            LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp), color = c.accent, trackColor = c.divider)
        }
        Spacer(Modifier.height(V3Space.lg))
        Button(
            onClick = { onAdd(url.trim()) },
            enabled = hasPc && !adding && url.isNotBlank(),
            shape = RoundedCornerShape(V3Radius.sm),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) { Text(if (adding) "The PC is reading the link…" else "Add to library", style = V3Type.chip) }
    }
}
