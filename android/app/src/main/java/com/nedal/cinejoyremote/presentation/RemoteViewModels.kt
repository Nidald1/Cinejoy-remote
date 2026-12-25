package com.nedal.cinejoyremote.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nedal.cinejoyremote.domain.Device
import com.nedal.cinejoyremote.domain.DownloadTask
import com.nedal.cinejoyremote.domain.Episode
import com.nedal.cinejoyremote.domain.LibraryShow
import com.nedal.cinejoyremote.domain.MirrorRepository
import com.nedal.cinejoyremote.domain.PlaybackState
import com.nedal.cinejoyremote.core.WolSender
import com.nedal.cinejoyremote.domain.RemoteEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.nedal.cinejoyremote.domain.SeerrRequest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

class DevicesViewModel(
    private val mirror: MirrorRepository = ServiceLocator.mirrorRepository,
) : ViewModel() {
    val devices: StateFlow<List<Device>> =
        mirror.observeDevices()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selected = MutableStateFlow<String?>(null)
    val selectedDeviceId: StateFlow<String?> = _selected

    fun select(deviceId: String) {
        _selected.value = deviceId
    }

    // Keep the selection valid against the live device list: pair when none is
    // chosen, and re-pair when the chosen id no longer exists (account switch,
    // reinstalled PC). Without revalidation a stale id silently captured every
    // command — cj_commands rows the real PC never polls. An empty list is left
    // alone: it may be a transient fetch error, and dropping the pairing on it
    // would break "No PC selected" flows for no reason.
    fun autoSelect(devices: List<Device>) {
        if (devices.isEmpty()) return
        val current = _selected.value
        if (current == null || devices.none { it.deviceId == current }) {
            _selected.value = devices.first().deviceId
        }
    }
}

private const val QUEUE_STATE_TIMEOUT_MS = 15_000L

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadsViewModel(
    private val mirror: MirrorRepository = ServiceLocator.mirrorRepository,
    private val devicesVm: DevicesViewModel,
) : ViewModel() {
    val tasks: StateFlow<List<DownloadTask>> =
        devicesVm.selectedDeviceId.flatMapLatest { deviceId ->
            if (deviceId == null) flowOf(emptyList()) else mirror.observeDownloads(deviceId)
        }.catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // showId -> poster URL, joined client-side from the library mirror so
    // download cards can show real posters before the v3 mirror columns exist
    // (episode_key is "showId:season:episode").
    val posters: StateFlow<Map<String, String>> =
        devicesVm.selectedDeviceId.flatMapLatest { deviceId ->
            if (deviceId == null) flowOf(emptyMap()) else mirror.observeLibrary(deviceId)
                .map { shows -> shows.mapNotNull { s -> s.poster?.let { s.showId to it } }.toMap() }
        }.catch { emit(emptyMap()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // showId -> "movie" / "tv" from the library mirror, so the Downloads tab
    // can keep movies and series on separate screens without a schema change.
    val showTypes: StateFlow<Map<String, String>> =
        devicesVm.selectedDeviceId.flatMapLatest { deviceId ->
            if (deviceId == null) flowOf(emptyMap()) else mirror.observeLibrary(deviceId)
                .map { shows -> shows.associate { it.showId to it.type } }
        }.catch { emit(emptyMap()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun command(deviceId: String, action: String, taskId: String? = null) = viewModelScope.launch {
        val payload = if (taskId != null) mapOf("taskId" to taskId) else emptyMap()
        val result = ServiceLocator.sendCommand(deviceId, action, payload)
        result.exceptionOrNull()?.let { _error.value = it.message }
    }

    // Composite stop + forget on the PC (task-delete). withFiles=true also
    // deletes the downloaded file(s) — always behind a confirmation in the UI.
    fun deleteTask(deviceId: String, taskId: String, withFiles: Boolean) = viewModelScope.launch {
        val result = ServiceLocator.sendCommand(
            deviceId,
            "task-delete",
            mapOf("taskId" to taskId, "files" to withFiles.toString()),
        )
        result.exceptionOrNull()?.let { _error.value = it.message }
    }

    // Null until the PC has said whether its queue is paused.
    private val _queuePaused = MutableStateFlow<Boolean?>(null)
    val queuePaused: StateFlow<Boolean?> = _queuePaused

    /** Asks the PC; a PC that does not answer leaves the last known state. */
    fun loadQueueState() = viewModelScope.launch {
        val d = devicesVm.selectedDeviceId.value ?: return@launch
        mirror.sendCommandForResult(d, "ping", emptyMap(), timeoutMs = QUEUE_STATE_TIMEOUT_MS)
            .getOrNull()
            ?.get("queuePaused")?.jsonPrimitive?.booleanOrNull
            ?.let { _queuePaused.value = it }
    }

    // Pause/resume the whole queue on the PC (parity with the desktop toolbar).
    fun queuePause(paused: Boolean) = viewModelScope.launch {
        val d = devicesVm.selectedDeviceId.value ?: return@launch
        val before = _queuePaused.value
        _queuePaused.value = paused
        val result = ServiceLocator.sendCommand(d, "queue-pause", mapOf("paused" to paused.toString()))
        result.exceptionOrNull()?.let {
            _queuePaused.value = before
            _error.value = it.message
        }
    }

    fun clearError() {
        _error.value = null
    }
}

/** A title the user started in Jellyfin and has not finished. */
data class ContinueItem(val show: LibraryShow, val playback: PlaybackState)

private const val CONTINUE_LIMIT = 10

private fun continueItems(shows: List<LibraryShow>, playback: List<PlaybackState>): List<ContinueItem> {
    val byId = shows.associateBy { it.showId }
    return playback
        .filter { !it.played && it.positionSeconds > 0 && it.positionSeconds < it.runtimeSeconds }
        .sortedByDescending { it.lastPlayedAt ?: "" }
        .distinctBy { it.showId }
        .mapNotNull { state -> byId[state.showId]?.let { ContinueItem(it, state) } }
        .take(CONTINUE_LIMIT)
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val mirror: MirrorRepository = ServiceLocator.mirrorRepository,
    devicesVm: DevicesViewModel,
) : ViewModel() {
    // False until the first library rows arrive, so the screen can tell "still
    // loading" from "really empty".
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    val shows: StateFlow<List<LibraryShow>> =
        devicesVm.selectedDeviceId.flatMapLatest { deviceId ->
            if (deviceId == null) flowOf(emptyList())
            else mirror.observeLibrary(deviceId).onEach { _loaded.value = true }
        }.catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Started but unfinished in Jellyfin, newest first, one entry per title.
    val continueWatching: StateFlow<List<ContinueItem>> =
        devicesVm.selectedDeviceId.flatMapLatest { deviceId ->
            if (deviceId == null) flowOf(emptyList())
            else combine(shows, mirror.observePlayback(deviceId), ::continueItems)
        }.catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _adding = MutableStateFlow(false)
    val adding: StateFlow<Boolean> = _adding

    // Set when the PC confirms a catalog-add, so the UI can open the show.
    private val _addedShowId = MutableStateFlow<String?>(null)
    val addedShowId: StateFlow<String?> = _addedShowId

    fun command(deviceId: String, action: String, payload: Map<String, String> = emptyMap()) =
        viewModelScope.launch {
            val result = ServiceLocator.sendCommand(deviceId, action, payload)
            result.exceptionOrNull()?.let { _error.value = it.message }
        }

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice

    fun clearNotice() { _notice.value = null }

    // "Refresh" button: ask the PC to re-mirror library + episodes + downloads
    // immediately; the polling flows pick the new rows up within a second.
    fun refresh(deviceId: String) = viewModelScope.launch {
        _refreshing.value = true
        try {
            val r = ServiceLocator.mirrorRepository.sendCommandForResult(
                deviceId, "mirror-refresh", emptyMap(), timeoutMs = 15_000,
            )
            val err = r.exceptionOrNull()
            if (err != null) _error.value = err.message
            else _notice.value = "Library refreshed"
        } finally {
            _refreshing.value = false
        }
    }

    // Paste-a-link flow: waits for the PC's verdict so failures surface
    // instead of silently doing nothing.
    fun addShow(deviceId: String, url: String) = viewModelScope.launch {
        _adding.value = true
        _error.value = null
        try {
            val r = mirror.sendCommandForResult(
                deviceId, "catalog-add", mapOf("url" to url.trim()), timeoutMs = 60_000,
            )
            val err = r.exceptionOrNull()
            if (err != null) {
                _error.value = err.message
            } else {
                _addedShowId.value = r.getOrNull()?.get("showId")?.jsonPrimitive?.contentOrNull
            }
        } finally {
            _adding.value = false
        }
    }

    // Long-press on a poster: remove the title from the PC's catalog. Files
    // on disk are kept; the mirrored row disappears once the PC re-mirrors
    // (catalog-remove broadcasts catalog-changed).
    fun removeShow(deviceId: String, showId: String) = viewModelScope.launch {
        val r = mirror.sendCommandForResult(
            deviceId, "catalog-remove", mapOf("showId" to showId), timeoutMs = 30_000,
        )
        val err = r.exceptionOrNull()
        if (err != null) _error.value = err.message
        else _notice.value = "Removed from the library"
    }

    fun clearAdded() {
        _addedShowId.value = null
    }

    fun clearError() {
        _error.value = null
    }
}

// ---------------------------------------------------------- link subtitles
// The PC lists the videos on disk for an episode plus every subtitle file it
// already has for that title; the phone just picks a video and some files.
sealed interface SubtitleLinkState {
    data object Idle : SubtitleLinkState
    data class Loading(val key: String) : SubtitleLinkState
    data class Failed(val message: String) : SubtitleLinkState
    data class Ready(
        val key: String,
        val videos: List<VideoTarget>,
        val subtitles: List<SubtitleChoice>,
    ) : SubtitleLinkState
}

data class VideoTarget(val base: String, val name: String, val size: Long, val current: Boolean)

data class SubtitleChoice(val id: String, val lang: String, val label: String, val cues: Int, val linked: Boolean)

private fun parseSubtitleLink(obj: JsonObject?): Pair<List<VideoTarget>, List<SubtitleChoice>> {
    if (obj == null) return emptyList<VideoTarget>() to emptyList()
    fun JsonObject.field(name: String) = this[name]?.jsonPrimitive?.contentOrNull
    val videos = (obj["videos"] as? JsonArray)?.mapNotNull { element ->
        val o = element as? JsonObject ?: return@mapNotNull null
        VideoTarget(
            base = o.field("base") ?: return@mapNotNull null,
            name = o.field("name") ?: "",
            size = o.field("size")?.toLongOrNull() ?: 0L,
            current = o.field("current") == "true",
        )
    } ?: emptyList()
    val subtitles = (obj["subtitles"] as? JsonArray)?.mapNotNull { element ->
        val o = element as? JsonObject ?: return@mapNotNull null
        SubtitleChoice(
            id = o.field("id") ?: return@mapNotNull null,
            lang = o.field("lang") ?: "und",
            label = o.field("label") ?: "",
            cues = o.field("cues")?.toIntOrNull() ?: 0,
            linked = ((o["linked"] as? JsonArray)?.isNotEmpty() ?: false),
        )
    } ?: emptyList()
    return videos to subtitles
}

// ------------------------------------------------------ subtitle languages
// "Get subtitles" asks the PC what its sources list for this episode, then the
// phone shows the same rows as the desktop modal: one per language, with how
// many are available and how many are already saved, and only ticked ones are
// downloaded. This replaces the old blind `langs = "ar,en"` sweep.
sealed interface SubtitleLangState {
    data object Idle : SubtitleLangState
    data class Loading(val key: String) : SubtitleLangState
    data class Failed(val message: String) : SubtitleLangState
    data class Ready(
        val key: String,
        val languages: List<SubtitleLang>,
        val total: Int,
        val bySource: Map<String, List<SubtitleLang>> = emptyMap(),
    ) : SubtitleLangState
}

data class SubtitleLang(
    val code: String,
    val name: String,
    val count: Int,
    val existing: Int,
    val bySource: Map<String, Int> = emptyMap(),
)

// The providers the PC can fetch subtitles from. "Both" is the default so one
// press brings everything the two sites have for the episode.
val SUBTITLE_SOURCES = listOf("cinejoy", "atlantic")

fun subtitleSourcesFor(scope: String): List<String> =
    if (scope == "all") SUBTITLE_SOURCES else listOf(scope)

fun subtitleSourceLabel(scope: String): String = when (scope) {
    "cinejoy" -> "Cinejoy"
    "atlantic" -> "Atlantic"
    else -> "Cinejoy + Atlantic"
}

// Same rule as the desktop picker: Arabic, else English, else the first row.
fun defaultSubtitleLangs(langs: List<SubtitleLang>): Set<String> {
    val codes = langs.map { it.code }
    return when {
        codes.contains("ar") -> setOf("ar")
        codes.contains("en") -> setOf("en")
        codes.isNotEmpty() -> setOf(codes.first())
        else -> emptySet()
    }
}

private fun parseSubtitleLanguages(obj: JsonObject?): Triple<List<SubtitleLang>, Int, Map<String, List<SubtitleLang>>> {
    if (obj == null) return Triple(emptyList(), 0, emptyMap())
    fun parseRows(array: JsonArray?): List<SubtitleLang> = (array)?.mapNotNull { element ->
        val o = element as? JsonObject ?: return@mapNotNull null
        fun field(name: String) = o[name]?.jsonPrimitive?.contentOrNull
        val perSource = (o["bySource"] as? JsonObject)?.entries?.mapNotNull { (source, value) ->
            val n = value.jsonPrimitive.contentOrNull?.toIntOrNull() ?: return@mapNotNull null
            source to n
        }?.toMap() ?: emptyMap()
        SubtitleLang(
            code = field("code") ?: return@mapNotNull null,
            name = field("name") ?: "",
            count = field("count")?.toIntOrNull() ?: 0,
            existing = field("existing")?.toIntOrNull() ?: 0,
            bySource = perSource,
        )
    } ?: emptyList()
    val languages = parseRows(obj["languages"] as? JsonArray)
    val total = obj["total"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: languages.sumOf { it.count }
    val bySource = (obj["bySource"] as? JsonObject)?.entries?.mapNotNull { (source, value) ->
        val o = value as? JsonObject ?: return@mapNotNull null
        source to parseRows(o["languages"] as? JsonArray)
    }?.toMap() ?: emptyMap()
    return Triple(languages, total, bySource)
}

// ------------------------------------------------------- delete episode files
// Deleting used to guess file names on the PC ("<clean name>.*"), so a tagged
// download ("S01E01 - Freedom Day [movy - miami - 1080p - 2d6f38e6].mp4") was
// never matched: the phone said "Files deleted" and the file stayed on disk. The
// PC now lists what the episode really owns (every source's video, .part
// leftovers, published and archived subtitles) and deletes exactly the paths
// ticked in the dialog.
sealed interface EpisodeFilesState {
    data object Idle : EpisodeFilesState
    data class Loading(val key: String) : EpisodeFilesState
    data class Failed(val key: String, val message: String) : EpisodeFilesState
    data class Ready(val key: String, val files: List<EpisodeFile>, val bytes: Long) : EpisodeFilesState
    data class Deleting(val key: String, val count: Int) : EpisodeFilesState
}

data class EpisodeFile(
    val path: String,
    val name: String,
    val kind: String, // video | part | subtitle | archive
    val size: Long,
    val lang: String = "",
)

private fun parseEpisodeFiles(obj: JsonObject?): Pair<List<EpisodeFile>, Long> {
    if (obj == null) return emptyList<EpisodeFile>() to 0L
    val files = (obj["files"] as? JsonArray)?.mapNotNull { element ->
        val o = element as? JsonObject ?: return@mapNotNull null
        fun field(name: String) = o[name]?.jsonPrimitive?.contentOrNull
        EpisodeFile(
            path = field("path") ?: return@mapNotNull null,
            name = field("name") ?: "",
            kind = field("kind") ?: "video",
            size = field("size")?.toLongOrNull() ?: 0L,
            lang = field("lang") ?: "",
        )
    } ?: emptyList()
    val bytes = obj["bytes"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: files.sumOf { it.size }
    return files to bytes
}

// What the source picker shows while the PC resolves servers/qualities.
sealed interface SourceInfoState {
    data object Idle : SourceInfoState
    data object Loading : SourceInfoState
    data class Ready(val source: String, val data: JsonObject) : SourceInfoState
    data class Failed(val message: String) : SourceInfoState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ShowDetailViewModel(
    private val mirror: MirrorRepository = ServiceLocator.mirrorRepository,
    private val devicesVm: DevicesViewModel,
) : ViewModel() {
    private val _showId = MutableStateFlow<String?>(null)
    val showId: StateFlow<String?> = _showId

    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice

    private val _sourceInfo = MutableStateFlow<SourceInfoState>(SourceInfoState.Idle)
    val sourceInfo: StateFlow<SourceInfoState> = _sourceInfo

    fun load(showId: String) {
        if (_showId.value != showId) {
            _showId.value = showId
            _sourceInfo.value = SourceInfoState.Idle
        }
    }

    val episodes: StateFlow<List<Episode>> =
        combine(devicesVm.selectedDeviceId, _showId) { d, s -> d to s }
            .flatMapLatest { (d, s) ->
                if (d == null || s == null) {
                    flowOf(emptyList())
                } else {
                    // Jellyfin's live position rides on the episode row so the
                    // existing card draws the progress line without a new param.
                    combine(mirror.observeEpisodes(d, s), mirror.observePlayback(d)) { eps, states ->
                        val byKey = states.associateBy { it.itemKey }
                        eps.map { ep ->
                            val p = byKey[ep.key]
                            if (p == null) ep else ep.copy(
                                watched = ep.watched || p.played,
                                jellyfinPlayed = p.played,
                                positionSeconds = p.positionSeconds,
                                runtimeSeconds = p.runtimeSeconds,
                                jellyfinLastPlayed = p.lastPlayedAt,
                            )
                        }
                    }
                }
            }.catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val show: StateFlow<LibraryShow?> =
        combine(devicesVm.selectedDeviceId, _showId) { d, s -> d to s }
            .flatMapLatest { (d, s) ->
                if (d == null || s == null) flowOf(null)
                else mirror.observeLibrary(d).map { list -> list.find { it.showId == s } }
            }.catch { emit(null) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private suspend fun exec(
        action: String,
        payload: Map<String, String> = emptyMap(),
        timeoutMs: Long = 45_000,
    ): Result<JsonObject> {
        val d = devicesVm.selectedDeviceId.value
            ?: return Result.failure(IllegalStateException("no PC selected"))
        _busy.value = action
        try {
            return mirror.sendCommandForResult(d, action, payload, timeoutMs)
        } finally {
            _busy.value = null
        }
    }

    private fun op(action: String, payload: Map<String, String> = emptyMap(), success: String? = null) =
        viewModelScope.launch {
            val r = exec(action, payload)
            val err = r.exceptionOrNull()
            if (err != null) _error.value = err.message
            else success?.let { _notice.value = it }
        }

    fun queueMissing() = op("queue-missing", mapOf("showId" to (_showId.value ?: "")), "Queueing missing episodes")
    fun queueSeason(season: Int) = op("queue-season", mapOf("showId" to (_showId.value ?: ""), "season" to season.toString()), "Queueing season $season")
    fun removeFromPc() = op("catalog-remove", mapOf("showId" to (_showId.value ?: "")), "Removed from the PC")
    fun watchedToggle(key: String) = op("watched-toggle", mapOf("key" to key))

    // Subtitle sweeps on the PC can run for minutes (hundreds of files), so the
    // download itself is fire-and-forget: the PC posts an Activity event when
    // it ends and the episode row refreshes with the new subtitle counts.
    private val _subLangs = MutableStateFlow<SubtitleLangState>(SubtitleLangState.Idle)
    val subLangs: StateFlow<SubtitleLangState> = _subLangs

    fun loadSubtitleLanguages(key: String) = viewModelScope.launch {
        _subLangs.value = SubtitleLangState.Loading(key)
        val r = exec("subs-languages", mapOf("key" to key), timeoutMs = 60_000)
        val err = r.exceptionOrNull()
        _subLangs.value = if (err != null) {
            SubtitleLangState.Failed(err.message ?: "could not reach the PC")
        } else {
            val parsed = parseSubtitleLanguages(r.getOrNull())
            SubtitleLangState.Ready(key, parsed.first, parsed.second, parsed.third)
        }
    }

    // Only the languages ticked in the picker are downloaded, and only from the
    // subtitle source(s) chosen there (Cinejoy, Atlantic, or both).
    fun downloadSubtitles(key: String, langs: List<String>, sources: List<String> = SUBTITLE_SOURCES) =
        downloadSubtitles(listOf(key), langs, sources)

    // Several episodes at once (a whole season): the PC runs the sweep in the
    // background and reports once through the Activity tab, so this never holds
    // the app's command channel for the minutes a season takes.
    fun downloadSubtitles(keys: List<String>, langs: List<String>, sources: List<String> = SUBTITLE_SOURCES) = viewModelScope.launch {
        val d = devicesVm.selectedDeviceId.value ?: return@launch
        val targets = keys.filter { it.isNotBlank() }.distinct()
        if (targets.isEmpty()) return@launch
        val picked = langs.ifEmpty { listOf("ar", "en") }
        val scope = sources.ifEmpty { SUBTITLE_SOURCES }
        val r = if (targets.size == 1) {
            ServiceLocator.sendCommand(
                d,
                "subs-download",
                mapOf(
                    "key" to targets.first(),
                    "langs" to picked.joinToString(","),
                    "sources" to scope.joinToString(","),
                ),
            )
        } else {
            ServiceLocator.sendCommand(
                d,
                "subs-download-many",
                mapOf(
                    "keys" to targets.joinToString("\n"),
                    "langs" to picked.joinToString(","),
                    "sources" to scope.joinToString(","),
                ),
            )
        }
        val err = r.exceptionOrNull()
        if (err != null) {
            _error.value = err.message
        } else {
            val from = if (scope.size > 1) "Cinejoy + Atlantic" else subtitleSourceLabel(scope.first())
            _notice.value = if (targets.size == 1) {
                "Downloading ${picked.joinToString(", ")} from $from — you'll get an Activity alert when it's done"
            } else {
                "Downloading ${picked.joinToString(", ")} from $from for ${targets.size} episodes — you'll get an Activity alert when it's done"
            }
        }
        _subLangs.value = SubtitleLangState.Idle
    }

    fun subsDownload(key: String) { downloadSubtitles(key, listOf("ar", "en")) }

    fun clearSubtitleLanguages() { _subLangs.value = SubtitleLangState.Idle }
    // Link subtitles that were already downloaded for this episode (from another
    // source) to the video file on the PC, so nothing is downloaded twice.
    private val _subSources = MutableStateFlow<SubtitleLinkState>(SubtitleLinkState.Idle)
    val subSources: StateFlow<SubtitleLinkState> = _subSources

    fun loadSubtitleSources(key: String) = viewModelScope.launch {
        _subSources.value = SubtitleLinkState.Loading(key)
        val r = exec("subs-sources", mapOf("key" to key), timeoutMs = 25_000)
        val err = r.exceptionOrNull()
        _subSources.value = if (err != null) {
            SubtitleLinkState.Failed(err.message ?: "could not reach the PC")
        } else {
            val parsed = parseSubtitleLink(r.getOrNull())
            SubtitleLinkState.Ready(key, parsed.first, parsed.second)
        }
    }

    fun linkSubtitles(key: String, base: String, ids: List<String>) = viewModelScope.launch {
        // Newline-joined: subtitle file names can contain commas.
        val r = exec("subs-link", mapOf("key" to key, "base" to base, "ids" to ids.joinToString("\n")), timeoutMs = 30_000)
        val err = r.exceptionOrNull()
        if (err != null) {
            _error.value = err.message
        } else {
            val written = r.getOrNull()?.get("published")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            _notice.value = if (written > 0) {
                "Subtitles linked — refresh Jellyfin to see them on the new video"
            } else {
                "Those subtitles are already next to that video"
            }
        }
        _subSources.value = SubtitleLinkState.Idle
    }

    fun clearSubtitleSources() { _subSources.value = SubtitleLinkState.Idle }

    fun subsPublish(key: String) = op("subs-publish", mapOf("key" to key), "Subtitles published next to the video")
    fun subsPublishAll() = op("subs-publish-all", success = "All subtitles published")
    fun subsClear(key: String) = op("subs-clear", mapOf("key" to key, "lang" to "ar"), "Arabic subtitles cleared")

    // ---- delete picker (videos from every source, subtitles, leftovers)
    private val _epFiles = MutableStateFlow<EpisodeFilesState>(EpisodeFilesState.Idle)
    val epFiles: StateFlow<EpisodeFilesState> = _epFiles

    fun loadEpisodeFiles(key: String) = viewModelScope.launch {
        _epFiles.value = EpisodeFilesState.Loading(key)
        val r = exec("ep-files", mapOf("key" to key), timeoutMs = 40_000)
        val err = r.exceptionOrNull()
        val obj = r.getOrNull()
        val failed = obj?.get("ok")?.jsonPrimitive?.contentOrNull == "false"
        _epFiles.value = when {
            err != null -> EpisodeFilesState.Failed(key, err.message ?: "could not reach the PC")
            obj == null -> EpisodeFilesState.Failed(key, "the PC sent nothing back")
            failed -> EpisodeFilesState.Failed(
                key,
                obj["error"]?.jsonPrimitive?.contentOrNull ?: "could not list the files",
            )
            else -> {
                val parsed = parseEpisodeFiles(obj)
                EpisodeFilesState.Ready(key, parsed.first, parsed.second)
            }
        }
    }

    fun deleteEpisodeFiles(key: String, paths: List<String>) = viewModelScope.launch {
        if (paths.isEmpty()) return@launch
        _epFiles.value = EpisodeFilesState.Deleting(key, paths.size)
        // Newline-joined: file names contain commas, brackets and dots.
        val r = exec(
            "ep-delete-files",
            mapOf("key" to key, "paths" to paths.joinToString("\n")),
            timeoutMs = 60_000,
        )
        val err = r.exceptionOrNull()
        val obj = r.getOrNull()
        if (err != null) {
            _error.value = err.message
            _epFiles.value = EpisodeFilesState.Idle
            return@launch
        }
        if (obj?.get("ok")?.jsonPrimitive?.contentOrNull == "false") {
            _error.value = obj["error"]?.jsonPrimitive?.contentOrNull ?: "the PC could not delete those files"
        } else {
            val deleted = obj?.get("deleted")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            val failed = obj?.get("failed")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            _notice.value = when {
                deleted > 0 && failed > 0 -> "Deleted $deleted file(s), $failed could not be removed"
                deleted > 0 -> "Deleted $deleted file(s) on the PC"
                failed > 0 -> "The PC could not delete those files"
                else -> "Those files were already gone"
            }
        }
        _epFiles.value = EpisodeFilesState.Idle
    }

    fun clearEpisodeFiles() {
        _epFiles.value = EpisodeFilesState.Idle
    }

    fun queueDownload(key: String, opts: Map<String, String> = emptyMap()) = viewModelScope.launch {
        val r = exec("start-download", opts + mapOf("key" to key))
        val err = r.exceptionOrNull()
        if (err != null) _error.value = err.message
        else {
            _notice.value = "Queued on the PC"
            _sourceInfo.value = SourceInfoState.Idle
        }
    }

    // Source picker data for one source (cinejoy | movy | akwam). The PC can
    // take up to a minute to resolve every server, hence the long timeout.
    fun loadSource(key: String, source: String) = viewModelScope.launch {
        _sourceInfo.value = SourceInfoState.Loading
        // Cinejoy captures alone can burn ~80s on a bad title; 120s keeps the
        // phone from giving up while the PC is still resolving.
        val r = exec("src-info", mapOf("key" to key, "source" to source), timeoutMs = 120_000)
        val err = r.exceptionOrNull()
        _sourceInfo.value = if (err != null) {
            SourceInfoState.Failed(err.message ?: "could not reach the PC")
        } else {
            SourceInfoState.Ready(source, r.getOrNull() ?: JsonObject(emptyMap()))
        }
    }

    fun clearSourceInfo() {
        _sourceInfo.value = SourceInfoState.Idle
    }

    fun clearError() { _error.value = null }
    fun clearNotice() { _notice.value = null }
}

// PC-side maintenance tools surfaced in Settings: log tail, engine restart and
// Seerr inbox scan — the same executors the desktop app's buttons use.
class PcToolsViewModel(
    private val mirror: MirrorRepository = ServiceLocator.mirrorRepository,
    private val devicesVm: DevicesViewModel,
) : ViewModel() {
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy

    private val _log = MutableStateFlow<String?>(null)
    val log: StateFlow<String?> = _log

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice

    private fun op(
        action: String,
        payload: Map<String, String> = emptyMap(),
        timeoutMs: Long = 30_000,
        onResult: ((JsonObject) -> Unit)? = null,
        success: String? = null,
    ) = viewModelScope.launch {
        val d = devicesVm.selectedDeviceId.value
        if (d == null) {
            _error.value = "No PC selected"
            return@launch
        }
        _busy.value = action
        try {
            val r = mirror.sendCommandForResult(d, action, payload, timeoutMs)
            val err = r.exceptionOrNull()
            if (err != null) {
                _error.value = err.message
            } else {
                r.getOrNull()?.let { res -> onResult?.invoke(res) }
                success?.let { _notice.value = it }
            }
        } finally {
            _busy.value = null
        }
    }

    fun fetchLog() = op("get-log", timeoutMs = 20_000, onResult = { res ->
        _log.value = res["lines"]?.jsonPrimitive?.contentOrNull ?: "(no log output)"
    })

    fun restartEngine() = op("engine-restart", timeoutMs = 60_000, success = "Engine restarted")
    fun scanSeerr() = op("seerr-scan", timeoutMs = 60_000, success = "Seerr inbox scanned")

    fun clearError() { _error.value = null }
    fun clearNotice() { _notice.value = null }
    fun closeLog() { _log.value = null }
}

// Connection diagnostics + Wake-on-LAN — the answer to "the app says PC
// offline, but the PC app is right there". Each leg of the chain is tested
// with its own evidence so the report names the broken hop instead of just
// repeating "PC offline":
//   1. phone → Supabase (auth + RLS + network on this side)
//   2. PC heartbeat freshness (the exact signal behind the header dot)
//   3. command round trip (the PC app is polling and answering)
//   4. Wake-on-LAN readiness (informational — needs migration-v4 columns)
class ConnectionViewModel(
    private val mirror: MirrorRepository = ServiceLocator.mirrorRepository,
    private val devicesVm: DevicesViewModel,
) : ViewModel() {

    data class CheckStep(
        val label: String,
        val ok: Boolean,
        val detail: String,
        val critical: Boolean = true,
    )

    sealed interface CheckState {
        data object Idle : CheckState
        data object Running : CheckState
        data class Done(val steps: List<CheckStep>, val ok: Boolean) : CheckState
    }

    private val _state = MutableStateFlow<CheckState>(CheckState.Idle)
    val state: StateFlow<CheckState> = _state

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice

    fun clearNotice() { _notice.value = null }

    // Same 150s window the header chip uses, so the check can never
    // contradict the "PC online/offline" dot next to it.
    private fun ageSeconds(lastSeen: String?): Long? {
        if (lastSeen.isNullOrBlank()) return null
        val at = runCatching { Instant.parse(lastSeen) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(lastSeen).toInstant() }.getOrNull()
            ?: return null
        return Duration.between(at, Instant.now()).seconds
    }

    fun check() = viewModelScope.launch {
        val deviceId = devicesVm.selectedDeviceId.value
        _state.value = CheckState.Running
        val steps = mutableListOf<CheckStep>()

        if (deviceId == null) {
            steps += CheckStep("Phone to cloud", false, "No PC selected yet")
            _state.value = CheckState.Done(steps, false)
            return@launch
        }
        val t0 = System.currentTimeMillis()
        val read = mirror.fetchDevice(deviceId)
        val dbMs = System.currentTimeMillis() - t0
        val readErr = read.exceptionOrNull()
        if (readErr != null) {
            steps += CheckStep("Phone to cloud", false, readErr.message ?: "read failed")
            _state.value = CheckState.Done(steps, false)
            return@launch
        }
        val device = read.getOrNull()
        steps += CheckStep("Phone to cloud", true, "answered in $dbMs ms")

        val age = ageSeconds(device?.lastSeen)
        val fresh = age != null && age < ONLINE_WINDOW_S
        steps += CheckStep(
            "PC to cloud",
            fresh,
            when {
                age == null -> "CineJoy on the PC has never signed in"
                fresh -> "last seen $age s ago"
                else -> "last seen ${age / 60} min ago: the PC is off, asleep, or CineJoy is closed"
            },
        )

        val t1 = System.currentTimeMillis()
        val pong = mirror.sendCommandForResult(deviceId, "ping", emptyMap(), timeoutMs = 20_000)
        val pingMs = System.currentTimeMillis() - t1
        val pongErr = pong.exceptionOrNull()
        if (pongErr != null) {
            steps += CheckStep("Phone to PC and back", false, pongErr.message ?: "no answer in 20 seconds")
        } else {
            val res = pong.getOrNull()
            val version = res?.get("version")?.jsonPrimitive?.contentOrNull ?: "?"
            val host = res?.get("host")?.jsonPrimitive?.contentOrNull ?: "PC"
            steps += CheckStep("Phone to PC and back", true, "answered in $pingMs ms · $host, CineJoy $version")
        }

        val mac = device?.mac
        val bcast = device?.bcast
        steps += CheckStep(
            "Waking the PC",
            !mac.isNullOrBlank() && !bcast.isNullOrBlank(),
            when {
                mac.isNullOrBlank() -> "the PC has not shared its network address yet"
                bcast.isNullOrBlank() -> "the home network address is unknown"
                else -> "ready ($mac)"
            },
            critical = false,
        )

        _state.value = CheckState.Done(steps, steps.filter { it.critical }.all { it.ok })
    }

    // Magic packet to the PC's last mirrored broadcast address. Nothing
    // acknowledges it (a sleeping PC cannot answer), so the notice says the
    // packet was sent — not that the PC came up.
    //
    // Two paths, because the packet is a LAN broadcast and the phone often is
    // not on that LAN:
    //   1. requestWake() queues a row any relay device on the LAN can pick up
    //      (this is the path that works from mobile data behind CGNAT)
    //   2. a direct send, which is instant when this phone is on the same LAN
    // Both are harmless if duplicated — a magic packet is idempotent.
    fun wakePc() = viewModelScope.launch {
        val deviceId = devicesVm.selectedDeviceId.value
        if (deviceId == null) {
            _notice.value = "No PC selected"
            return@launch
        }
        val device = mirror.fetchDevice(deviceId).getOrNull()
        val mac = device?.mac
        if (mac.isNullOrBlank()) {
            _notice.value = "No MAC address mirrored yet — the PC must run the updated app once " +
                "(and migration-v4-wake.sql must be applied)"
            return@launch
        }
        val targets = listOfNotNull(device.bcast, "255.255.255.255")
        // Queue for the relay first: if this phone is on mobile data the
        // direct send below goes nowhere, and the relay is the only path.
        val queued = mirror.requestWake(deviceId, requestedBy = "CineJoy Remote")
        val sent = runCatching { WolSender.send(mac, targets) }
        val msg = when {
            queued.isSuccess && sent.isSuccess ->
                "Wake packet sent to $mac · relay request queued (covers mobile data)"
            queued.isSuccess ->
                "Relay request queued — waiting for a device on the home network to send it"
            sent.isSuccess ->
                "Wake packet sent to $mac via ${targets.joinToString()} (relay queue failed: " +
                    "${queued.exceptionOrNull()?.message})"
            else -> "Wake packet failed: ${sent.exceptionOrNull()?.message}"
        }
        _notice.value = msg
        if (queued.isSuccess || sent.isSuccess) awaitWake(deviceId, device.lastSeen, msg)
    }

    // A sleeping PC cannot acknowledge the packet — that is the whole problem
    // with Wake-on-LAN, and why "sent" is not proof of anything. The one
    // honest signal that a wake worked is that the PC stops being asleep: its
    // app resumes heartbeating and cj_devices.last_seen moves forward. So watch
    // for that instead of claiming success on send.
    private suspend fun awaitWake(deviceId: String, lastSeenBefore: String?, msg: String) {
        // Already inside the online window means it never went down, so there
        // is nothing to wait for — say so instead of timing out on it.
        // Null = no parseable heartbeat, which still warrants watching.
        val age = ageSeconds(lastSeenBefore)
        if (age != null && age < ONLINE_WINDOW_S) {
            _notice.value = "$msg · PC was already awake"
            return
        }
        _notice.value = "$msg · waiting for the PC to report back…"
        repeat(WAKE_CONFIRM_ATTEMPTS) {
            delay(WAKE_CONFIRM_POLL_MS)
            val now = mirror.fetchDevice(deviceId).getOrNull()?.lastSeen
            // Any change means the PC wrote a fresh heartbeat, i.e. it is up.
            if (!now.isNullOrBlank() && now != lastSeenBefore) {
                _notice.value = "$msg · PC is awake — it just reported in"
                return
            }
        }
        _notice.value = "$msg · no response yet. It may still be booting, or no " +
            "relay is online at home."
    }

    companion object {
        // Mirrors the header chip's window in ui/App.kt (pcOnline).
        const val ONLINE_WINDOW_S = 150L

        // How long to watch for the PC to report back after a wake, and how
        // often to look. Deliberately generous: a cold boot plus the PC app
        // starting can take well over a minute, and a timeout that fires early
        // reads as failure when the wake was merely still in progress.
        private const val WAKE_CONFIRM_ATTEMPTS = 30
        private const val WAKE_CONFIRM_POLL_MS = 4_000L
    }
}

// Notifications: pending Seerr requests the PC is holding for this phone.
// Each row is a cj_events row with kind="request" and a JSON body; the PC
// deletes it the moment it is decided (or when Seerr stops showing the
// request as open), so the list is always exactly what needs a decision.
@OptIn(ExperimentalCoroutinesApi::class)
class RequestsViewModel(
    private val mirror: MirrorRepository = ServiceLocator.mirrorRepository,
    private val devicesVm: DevicesViewModel,
) : ViewModel() {

    val requests: StateFlow<List<SeerrRequest>> =
        devicesVm.selectedDeviceId.flatMapLatest { deviceId ->
            if (deviceId == null) flowOf(emptyList()) else mirror.observeEvents(deviceId)
        }.map { rows -> rows.mapNotNull { it.toRequest() }.sortedByDescending { it.rowId } }
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy // reqId currently being decided

    // Pull-to-refresh: the list itself is a live mirror, so the only real
    // "refresh" is asking the PC to re-scan the Seerr inbox right now — that
    // both posts new requests and clears decided ones immediately.
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    // When the PC *notices* a request is the bottleneck: it only mirrors a
    // cj_events row on its Seerr scan pass, while the phone's own event poll
    // runs every 1.5s. Entering the Notifications screen therefore fires the
    // same `seerr-scan` command the pull-to-refresh uses (silently, no
    // spinner) so a fresh request surfaces within seconds instead of waiting
    // for the PC's background cadence. Throttled so tab-switching can't spam
    // the PC with scans.
    private var lastAutoScanAt = 0L

    fun autoScan() {
        val now = System.currentTimeMillis()
        if (now - lastAutoScanAt < AUTO_SCAN_THROTTLE_MS) return
        lastAutoScanAt = now
        val d = devicesVm.selectedDeviceId.value ?: return
        viewModelScope.launch {
            runCatching {
                mirror.sendCommandForResult(d, "seerr-scan", emptyMap(), timeoutMs = 30_000)
            }
        }
    }

    fun refresh() = viewModelScope.launch {
        val d = devicesVm.selectedDeviceId.value
        if (d == null) {
            _error.value = "No PC selected"
            return@launch
        }
        _refreshing.value = true
        try {
            val r = mirror.sendCommandForResult(d, "seerr-scan", emptyMap(), timeoutMs = 30_000)
            r.exceptionOrNull()?.let { _error.value = it.message ?: "the PC did not answer" }
        } finally {
            _refreshing.value = false
        }
    }

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice

    // One-shot: set when an accepted request has a page to open (showId).
    private val _acceptedShow = MutableStateFlow<String?>(null)
    val acceptedShow: StateFlow<String?> = _acceptedShow
    fun clearAcceptedShow() { _acceptedShow.value = null }

    // Seerr's own web UI, addressed through the PC — the only machine that
    // knows where Seerr listens. The WebView page signs in with its own
    // session; the API key never leaves the PC.
    private val _seerrUrl = MutableStateFlow<String?>(null)
    val seerrUrl: StateFlow<String?> = _seerrUrl
    // Secondary address the PC sent (LAN when the primary is the Tailscale
    // one) — the WebView falls back to it when the primary is unreachable.
    private val _seerrFallback = MutableStateFlow<String?>(null)
    val seerrFallback: StateFlow<String?> = _seerrFallback

    private val _seerrLoading = MutableStateFlow(false)
    val seerrLoading: StateFlow<Boolean> = _seerrLoading

    fun openSeerr() = viewModelScope.launch {
        val d = devicesVm.selectedDeviceId.value
        if (d == null) {
            _error.value = "No PC selected"
            return@launch
        }
        _seerrLoading.value = true
        try {
            val r = mirror.sendCommandForResult(d, "seerr-info", emptyMap(), timeoutMs = 30_000)
            val err = r.exceptionOrNull()
            if (err != null) {
                _error.value = err.message ?: "the PC did not answer"
                return@launch
            }
            val url = r.getOrNull()?.get("url")?.jsonPrimitive?.contentOrNull
            val lan = r.getOrNull()?.get("lanUrl")?.jsonPrimitive?.contentOrNull
            if (url.isNullOrBlank()) _error.value = "the PC did not return a Seerr address"
            else {
                _seerrFallback.value = lan?.takeIf { it != url }
                _seerrUrl.value = url
            }
        } finally {
            _seerrLoading.value = false
        }
    }

    // Approved in Seerr and imported on the PC — but no download starts
    // there: the caller opens the title's page where source + quality are
    // chosen in the normal picker.
    fun accept(req: SeerrRequest) = decide(
        req, "seerr-accept", emptyMap(),
        "Accepted — choose where to download ${req.title}",
        onSuccess = { payload ->
            _acceptedShow.value = (payload?.get("showId") as? JsonPrimitive)?.contentOrNull
        },
    )

    // Declined inside Seerr as well, so the requester can ask again.
    fun reject(req: SeerrRequest) = decide(
        req, "seerr-reject", mapOf("reason" to "Declined from CineJoy Remote"),
        "Declined in Seerr — ${req.title}",
    )

    private fun decide(
        req: SeerrRequest,
        action: String,
        extra: Map<String, String>,
        success: String,
        onSuccess: ((JsonObject?) -> Unit)? = null,
    ) = viewModelScope.launch {
        val d = devicesVm.selectedDeviceId.value
        if (d == null) {
            _error.value = "No PC selected"
            return@launch
        }
        _busy.value = req.reqId
        try {
            val r = mirror.sendCommandForResult(
                d, action, mapOf("reqId" to req.reqId) + extra, timeoutMs = 45_000,
            )
            val err = r.exceptionOrNull()
            if (err != null) {
                val msg = err.message ?: ""
                _error.value = msg
                // The PC no longer knows this request: it was settled on the
                // PC between the last sync and this tap. Re-scan Seerr now so
                // the mirror row is deleted this second instead of on the
                // next background pass.
                if (msg.contains("no longer queued", ignoreCase = true)) rescan(req.title)
            } else {
                _notice.value = success
                onSuccess?.invoke(r.getOrNull())
            }
        } finally {
            _busy.value = null
        }
    }

    // The request is gone on the PC (settled, declined, or removed) but the
    // mirror hasn't caught up yet. Ask the PC to re-scan Seerr now so the row
    // is deleted this second instead of on the next background sync — the same
    // executor the desktop app's "Scan Seerr inbox" button uses.
    private fun rescan(title: String) = viewModelScope.launch {
        val d = devicesVm.selectedDeviceId.value ?: return@launch
        _notice.value = "$title already handled — removed"
        mirror.sendCommandForResult(d, "seerr-scan", emptyMap(), timeoutMs = 30_000)
    }

    fun clearError() { _error.value = null }
    fun clearNotice() { _notice.value = null }

    private fun RemoteEvent.toRequest(): SeerrRequest? {
        if (kind != "request") return null
        val obj = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        fun str(key: String): String? = (obj[key] as? JsonPrimitive)?.contentOrNull
        val reqId = str("reqId")?.takeIf { it.isNotBlank() } ?: return null
        val seasons = (obj["seasons"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.toIntOrNull() }
            ?.filter { it > 0 }
            ?: emptyList()
        return SeerrRequest(
            rowId = id,
            reqId = reqId,
            type = str("type") ?: "movie",
            title = str("title")?.takeIf { it.isNotBlank() } ?: "Untitled request",
            year = str("year")?.takeIf { it.isNotBlank() },
            seasons = if (seasons.isEmpty()) null else seasons.joinToString(", ") { "S$it" },
            poster = str("poster")?.takeIf { it.isNotBlank() },
        )
    }

    companion object {
        private const val AUTO_SCAN_THROTTLE_MS = 45_000L
    }
}
