package com.nedal.cinejoyremote.ui.v3

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import com.nedal.cinejoyremote.domain.DownloadTask
import com.nedal.cinejoyremote.presentation.DevicesViewModel
import com.nedal.cinejoyremote.presentation.DownloadsViewModel
import com.nedal.cinejoyremote.ui.countOf
import com.nedal.cinejoyremote.ui.formatBytes
import com.nedal.cinejoyremote.ui.v3.components.EmptyState
import com.nedal.cinejoyremote.ui.v3.components.SheetRow
import com.nedal.cinejoyremote.ui.v3.components.V3IconAction
import com.nedal.cinejoyremote.ui.v3.components.V3Segmented
import com.nedal.cinejoyremote.ui.v3.components.V3Sheet
import java.time.Instant
import java.time.OffsetDateTime

private enum class DownloadGroup(val label: String, val states: Set<String>) {
    ACTIVE("Active", setOf("queued", "resolving", "downloading", "stopping", "paused")),
    FAILED("Failed", setOf("error")),
    FINISHED("Finished", setOf("done")),
}

private enum class DownloadKind(val label: String) { ALL("Movies and series"), MOVIES("Movies only"), SERIES("Series only") }

private enum class DownloadSort(val label: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    NAME("Name A to Z"),
    NAME_DESC("Name Z to A"),
    LARGEST("Largest first"),
    SMALLEST("Smallest first"),
}

private enum class DownloadSheet { VIEW, ACTIONS }

/** Files about to be deleted: a whole group, or one download. */
private data class PendingDelete(val title: String, val tasks: List<DownloadTask>)

// Older mirrors have no created_at, so the last change stands in for it.
private fun dateKey(task: DownloadTask): Long {
    fun parse(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return runCatching { Instant.parse(raw) }.getOrNull()?.toEpochMilli()
            ?: runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
    }
    return parse(task.createdAt) ?: parse(task.updatedAt) ?: 0L
}

private fun showIdOf(task: DownloadTask): String = task.episodeKey.substringBefore(':')

private val MOVIE_ID = Regex("-movie-\\d+$")

// The library is the authority; the id pattern covers titles removed from it.
private fun isSeries(task: DownloadTask, types: Map<String, String>): Boolean {
    val showId = showIdOf(task)
    return types[showId]?.let { it == "tv" } ?: !showId.contains(MOVIE_ID)
}

private fun sortTasks(tasks: List<DownloadTask>, sort: DownloadSort): List<DownloadTask> {
    val byName = compareBy<DownloadTask>({ it.title.lowercase() }, { it.episodeLabel.lowercase() })
    fun size(task: DownloadTask): Long = task.total ?: task.downloaded ?: 0L
    return when (sort) {
        DownloadSort.NEWEST -> tasks.sortedByDescending(::dateKey)
        DownloadSort.OLDEST -> tasks.sortedBy(::dateKey)
        DownloadSort.NAME -> tasks.sortedWith(byName)
        DownloadSort.NAME_DESC -> tasks.sortedWith(byName.reversed())
        DownloadSort.LARGEST -> tasks.sortedByDescending(::size)
        DownloadSort.SMALLEST -> tasks.sortedBy(::size)
    }
}

/**
 * Downloads: one of three groups at a time, a line saying what is going on,
 * and compact cards. View options and queue-wide actions are two sheets.
 */
@Composable
fun V3DownloadsScreen(
    devicesVm: DevicesViewModel,
    vm: DownloadsViewModel,
    snackbar: SnackbarHostState,
    onOpenShow: (String) -> Unit,
    onBrowseLibrary: () -> Unit,
    onOpenSeerr: () -> Unit,
) {
    val devices by devicesVm.devices.collectAsState()
    val selected by devicesVm.selectedDeviceId.collectAsState()
    val tasks by vm.tasks.collectAsState()
    val posters by vm.posters.collectAsState()
    val showTypes by vm.showTypes.collectAsState()
    val queuePaused by vm.queuePaused.collectAsState()
    val error by vm.error.collectAsState()

    LaunchedEffect(devices) { devicesVm.autoSelect(devices) }
    LaunchedEffect(selected) { if (selected != null) vm.loadQueueState() }
    LaunchedEffect(error) { error?.let { snackbar.showSnackbar(it); vm.clearError() } }

    var group by rememberSaveable { mutableStateOf(DownloadGroup.ACTIVE) }
    var kind by rememberSaveable { mutableStateOf(DownloadKind.ALL) }
    var sort by rememberSaveable { mutableStateOf(DownloadSort.NEWEST) }
    var sheet by remember { mutableStateOf<DownloadSheet?>(null) }
    var actionsFor by remember { mutableStateOf<DownloadTask?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    val groups = remember(tasks, showTypes, kind) {
        val ofKind = tasks.filter { kind == DownloadKind.ALL || isSeries(it, showTypes) == (kind == DownloadKind.SERIES) }
        DownloadGroup.entries.associateWith { g -> ofKind.filter { it.state in g.states } }
    }
    val shown = remember(groups, group, sort) { sortTasks(groups.getValue(group), sort) }
    fun send(command: String, task: DownloadTask? = null) {
        selected?.let { vm.command(it, command, task?.taskId) }
    }
    fun remove(rows: List<DownloadTask>, withFiles: Boolean) {
        selected?.let { device -> rows.forEach { vm.deleteTask(device, it.taskId, withFiles) } }
    }

    Column(Modifier.fillMaxSize()) {
        V3Segmented(
            options = DownloadGroup.entries.map { it to "${it.label} ${groups.getValue(it).size}" },
            selected = group,
            onSelect = { group = it },
            modifier = Modifier.padding(horizontal = V3Space.gutter),
        )
        SummaryRow(group, shown, kind, onView = { sheet = DownloadSheet.VIEW }, onActions = { sheet = DownloadSheet.ACTIONS })
        if (queuePaused == true) QueuePausedBanner { vm.queuePause(false) }

        if (shown.isEmpty()) {
            EmptyGroup(group, onBrowseLibrary, onOpenSeerr)
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(V3Space.listGap),
                contentPadding = PaddingValues(
                    start = V3Space.gutter,
                    end = V3Space.gutter,
                    bottom = V3Space.bottomClearance,
                ),
            ) {
                items(shown, key = { it.taskId }) { task ->
                    DownloadCard(
                        task = task,
                        poster = task.poster ?: posters[showIdOf(task)],
                        onAction = { send(it.command, task) },
                        onMore = { actionsFor = task },
                    )
                }
            }
        }
    }

    when (sheet) {
        DownloadSheet.VIEW -> ViewSheet(kind, sort, { kind = it }, { sort = it }, onDismiss = { sheet = null })
        DownloadSheet.ACTIONS -> QueueSheet(
            failed = groups.getValue(DownloadGroup.FAILED),
            finished = groups.getValue(DownloadGroup.FINISHED),
            queuePaused = queuePaused == true,
            onDismiss = { sheet = null },
            onQueuePause = { vm.queuePause(it) },
            onCommand = { send(it) },
            onRetry = { rows -> rows.forEach { send(TaskAction.RETRY.command, it) } },
            onClear = { remove(it, withFiles = false) },
            onDelete = { pendingDelete = it },
        )
        null -> Unit
    }
    actionsFor?.let { opened ->
        // The live row: its state may change while the sheet is open.
        val task = tasks.firstOrNull { it.taskId == opened.taskId } ?: opened
        DownloadActionsSheet(
            task = task,
            onDismiss = { actionsFor = null },
            onAction = { send(it.command, task) },
            // Titles already removed from the library have no page to open.
            onOpenTitle = showIdOf(task).takeIf { it in showTypes }?.let { showId -> { onOpenShow(showId) } },
            onRemove = { withFiles -> remove(listOf(task), withFiles) },
            onAskDelete = { pendingDelete = PendingDelete("Delete “${task.title}”?", listOf(task)) },
        )
    }
    pendingDelete?.let { pending ->
        DeleteDownloadsDialog(
            title = pending.title,
            body = "This removes ${countOf(pending.tasks.size, "download")} from the list and deletes " +
                "the downloaded ${if (pending.tasks.size == 1) "file" else "files"} from the PC.",
            onDismiss = { pendingDelete = null },
            onDelete = { remove(pending.tasks, withFiles = true); pendingDelete = null },
        )
    }
}

/** "2 downloading · 14.2 MB/s" plus the view and queue buttons. */
@Composable
private fun SummaryRow(
    group: DownloadGroup,
    shown: List<DownloadTask>,
    kind: DownloadKind,
    onView: () -> Unit,
    onActions: () -> Unit,
) {
    val c = v3
    val running = shown.filter { it.state == "downloading" }
    val speed = running.sumOf { it.speed ?: 0L }
    val summary = when {
        group == DownloadGroup.ACTIVE && running.isNotEmpty() ->
            listOfNotNull("${running.size} downloading", speed.takeIf { it > 0 }?.let { "${formatBytes(it)}/s" })
                .joinToString(" · ")
        else -> countOf(shown.size, "download")
    }
    Row(
        Modifier.fillMaxWidth().padding(start = V3Space.gutter, end = V3Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (kind == DownloadKind.ALL) summary else "$summary · ${kind.label.lowercase()}",
            style = V3Type.caption12,
            color = c.textSecondary,
            modifier = Modifier.weight(1f),
        )
        V3IconAction(
            Icons.Rounded.Tune,
            "Filter and sort",
            tint = if (kind == DownloadKind.ALL) null else c.activeText,
            onClick = onView,
        )
        V3IconAction(Icons.Rounded.MoreVert, "Queue actions", onClick = onActions)
    }
}

@Composable
private fun QueuePausedBanner(onResume: () -> Unit) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = V3Space.gutter, end = V3Space.gutter, bottom = V3Space.sm)
            .clip(RoundedCornerShape(V3Radius.sm))
            .background(c.warning.copy(alpha = 0.14f))
            .padding(start = V3Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "The queue is paused. Nothing new starts.",
            style = V3Type.caption12,
            color = c.text,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onResume) { Text("Resume", style = V3Type.chip, color = c.activeText) }
    }
}

@Composable
private fun EmptyGroup(group: DownloadGroup, onBrowseLibrary: () -> Unit, onOpenSeerr: () -> Unit) {
    when (group) {
        DownloadGroup.ACTIVE -> EmptyState(
            icon = Icons.Rounded.Download,
            title = "No active downloads",
            body = "Pick a title in the library, or request one in Seerr.",
            actions = {
                Button(onClick = onBrowseLibrary, shape = RoundedCornerShape(V3Radius.sm)) { Text("Browse Library") }
                TextButton(onClick = onOpenSeerr) { Text("Open Seerr", color = v3.activeText) }
            },
        )
        DownloadGroup.FAILED -> EmptyState(
            icon = Icons.Rounded.CheckCircleOutline,
            title = "No failed downloads",
            body = "If one fails, the reason and a retry button show up here.",
        )
        DownloadGroup.FINISHED -> EmptyState(
            icon = Icons.Rounded.CheckCircleOutline,
            title = "Nothing finished yet",
            body = "Finished downloads stay listed here until you clear them.",
        )
    }
}

@Composable
private fun ViewSheet(
    kind: DownloadKind,
    sort: DownloadSort,
    onKind: (DownloadKind) -> Unit,
    onSort: (DownloadSort) -> Unit,
    onDismiss: () -> Unit,
) {
    V3Sheet(title = "Show", onDismiss = onDismiss) {
        DownloadKind.entries.forEach { option ->
            SheetRow(option.label, selected = option == kind, onClick = { onKind(option); onDismiss() })
        }
        Spacer(Modifier.height(V3Space.lg))
        Text("Sort by", style = V3Type.sectionTitle, color = v3.text)
        Spacer(Modifier.height(V3Space.sm))
        DownloadSort.entries.forEach { option ->
            SheetRow(option.label, selected = option == sort, onClick = { onSort(option); onDismiss() })
        }
    }
}

@Composable
private fun QueueSheet(
    failed: List<DownloadTask>,
    finished: List<DownloadTask>,
    queuePaused: Boolean,
    onDismiss: () -> Unit,
    onQueuePause: (Boolean) -> Unit,
    onCommand: (String) -> Unit,
    onRetry: (List<DownloadTask>) -> Unit,
    onClear: (List<DownloadTask>) -> Unit,
    onDelete: (PendingDelete) -> Unit,
) {
    fun run(action: () -> Unit): () -> Unit = { onDismiss(); action() }
    V3Sheet(title = "Queue", onDismiss = onDismiss) {
        if (queuePaused) {
            SheetRow("Resume the queue", onClick = run { onQueuePause(false) }, icon = Icons.Rounded.PlayArrow)
        } else {
            SheetRow(
                "Pause the queue",
                onClick = run { onQueuePause(true) },
                icon = Icons.Rounded.Pause,
                note = "Running downloads finish; nothing new starts",
            )
        }
        SheetRow("Pause every download", onClick = run { onCommand("pause-all") }, icon = Icons.Rounded.Pause)
        SheetRow("Resume every download", onClick = run { onCommand("resume-all") }, icon = Icons.Rounded.PlayArrow)
        SheetRow(
            "Queue missing episodes",
            onClick = run { onCommand("queue-missing") },
            icon = Icons.Rounded.PlaylistAdd,
            note = "For the series that is open on the PC",
        )
        SheetRow(
            "Empty the queue",
            onClick = run { onCommand("queue-clear") },
            icon = Icons.Rounded.ClearAll,
            note = "Waiting downloads stay listed as paused",
        )
        if (failed.isNotEmpty()) {
            SheetRow("Retry all failed (${failed.size})", onClick = run { onRetry(failed) }, icon = Icons.Rounded.Refresh)
            SheetRow("Clear failed from the list", onClick = run { onClear(failed) }, icon = Icons.Rounded.ClearAll)
        }
        if (finished.isNotEmpty()) {
            SheetRow(
                "Clear finished from the list",
                onClick = run { onClear(finished) },
                icon = Icons.Rounded.ClearAll,
                note = "The files stay on the PC",
            )
            SheetRow(
                "Delete finished files…",
                onClick = run {
                    onDelete(PendingDelete("Delete ${countOf(finished.size, "finished download")}?", finished))
                },
                icon = Icons.Rounded.Delete,
                danger = true,
            )
        }
    }
}
