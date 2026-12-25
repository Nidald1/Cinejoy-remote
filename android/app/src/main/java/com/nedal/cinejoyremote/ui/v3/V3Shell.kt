package com.nedal.cinejoyremote.ui.v3

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Tune
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nedal.cinejoyremote.domain.AuthState
import com.nedal.cinejoyremote.notifications.EventNotifier
import com.nedal.cinejoyremote.presentation.AppViewModelFactory
import com.nedal.cinejoyremote.presentation.AuthViewModel
import com.nedal.cinejoyremote.presentation.ConnectionViewModel
import com.nedal.cinejoyremote.presentation.DevicesViewModel
import com.nedal.cinejoyremote.presentation.DownloadsViewModel
import com.nedal.cinejoyremote.presentation.FetchQueueViewModel
import com.nedal.cinejoyremote.presentation.LibraryViewModel
import com.nedal.cinejoyremote.presentation.PcToolsViewModel
import com.nedal.cinejoyremote.presentation.RequestsViewModel
import com.nedal.cinejoyremote.presentation.ServiceLocator
import com.nedal.cinejoyremote.presentation.ShowDetailViewModel
import com.nedal.cinejoyremote.presentation.UpdateViewModel
import com.nedal.cinejoyremote.share.SharedLinkInbox
import com.nedal.cinejoyremote.share.TmdbRef
import com.nedal.cinejoyremote.share.parseTmdbRef
import com.nedal.cinejoyremote.ui.AuthScreen
import com.nedal.cinejoyremote.ui.DetailPickInbox
import com.nedal.cinejoyremote.ui.theme.Motion
import com.nedal.cinejoyremote.ui.SeerrSession
import com.nedal.cinejoyremote.ui.SharedTitleScreen
import com.nedal.cinejoyremote.ui.UpdateDialog
import com.nedal.cinejoyremote.ui.v3.components.BarVisibility
import com.nedal.cinejoyremote.ui.v3.components.CountBadge
import com.nedal.cinejoyremote.ui.v3.components.NavSpec
import com.nedal.cinejoyremote.ui.v3.components.V3BottomNav
import com.nedal.cinejoyremote.ui.v3.components.V3IconAction
import com.nedal.cinejoyremote.ui.v3.components.V3TopBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import com.nedal.cinejoyremote.presentation.StorageViewModel

/** Entry point of the v3 redesign — wired into MainActivity. */
@Composable
fun V3App(authVm: AuthViewModel = viewModel()) {
    val authState by authVm.authState.collectAsState(initial = AuthState.Loading)
    when (authState) {
        is AuthState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = v3.accent)
        }
        is AuthState.SignedOut -> AuthScreen(authVm)
        is AuthState.SignedIn -> V3MainShell(onSignOut = authVm::signOut, authVm = authVm)
    }
}

// PC heartbeats once a minute; older than 2.5 min reads as away (same window
// ConnectionViewModel uses, so the dot can never contradict the diagnostics).
private fun pcOnline(lastSeen: String?): Boolean {
    if (lastSeen.isNullOrBlank()) return false
    val at = runCatching { Instant.parse(lastSeen) }.getOrNull()
        ?: runCatching { java.time.OffsetDateTime.parse(lastSeen).toInstant() }.getOrNull()
        ?: return false
    return Duration.between(at, Instant.now()).seconds < 150
}

private val ACTIVE_TASK_STATES = setOf("queued", "resolving", "downloading", "paused", "extracting")

private const val HOME_ROUTE = "library"
private const val BACK_AGAIN_WINDOW_MS = 2_200L
private const val UPDATE_POLL_MS = 5 * 60 * 1000L

// Pages that draw their own header (or, for Seerr, no app chrome at all).
private val OWN_HEADER_ROUTES = setOf("show/{showId}", "batch/{showId}/{season}")

private val ROUTE_TITLES = mapOf(
    HOME_ROUTE to "Library",
    "downloads" to "Downloads",
    "notifications" to "Notifications",
    "settings" to "Settings",
    "fetch" to "Choose a source",
    "storage" to "Storage",
    "search" to "Search",
    "shared/{type}/{tmdbId}" to "Shared title",
)

private val TAB_ROUTES = setOf(HOME_ROUTE, "downloads", "notifications", "seerr", "settings")

/** The bottom tab a page belongs to, so a tab stays lit on its sub-pages. */
private fun tabFor(route: String): String = when (route) {
    in TAB_ROUTES -> route
    "fetch" -> "downloads"
    "storage" -> "settings"
    else -> HOME_ROUTE
}

/**
 * Opens a bottom tab. A tab that is already under the current page is reached
 * by popping back to it: navigating to it with restoreState would bring back
 * the page that was open on top, and the tab would seem dead.
 */
private fun NavController.openTab(route: String) {
    val popped = popBackStack(route, inclusive = false, saveState = true)
    if (popped || route == HOME_ROUTE) return
    navigate(route) {
        popUpTo(HOME_ROUTE) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavController.openPage(route: String) = navigate(route) { launchSingleTop = true }

@Composable
fun V3MainShell(onSignOut: () -> Unit, authVm: AuthViewModel) {
    val nav = rememberNavController()
    val devicesVm: DevicesViewModel = viewModel()
    val factory = remember(devicesVm) { AppViewModelFactory(devicesVm) }
    val requestsVm: RequestsViewModel = viewModel(factory = factory)
    val downloadsVm: DownloadsViewModel = viewModel(factory = factory)
    // Shell-scoped on purpose: the fetch queue keeps resolving sources while
    // the user browses anywhere else in the app. Scoping it to a screen (like
    // ShowDetailViewModel) would cancel an in-flight Cinejoy capture — the
    // whole reason the old bottom sheet had to be replaced.
    val fetchVm: FetchQueueViewModel = viewModel(factory = factory)
    val pendingRequests by requestsVm.requests.collectAsState()
    val tasks by downloadsVm.tasks.collectAsState()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "library"
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var backAt by remember { mutableLongStateOf(0L) }

    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val bars = rememberBarScrollState()
    LaunchedEffect(route) { bars.show() }
    var addLinkOpen by remember { mutableStateOf(false) }

    // Update flow: silent launch check, then a popup when there is a release.
    val updateVm: UpdateViewModel = viewModel()
    val updateState by updateVm.state.collectAsState()
    val updatePopup by updateVm.popupVisible.collectAsState()
    // A release published while the app is open must show up without a manual
    // check, so poll in the background instead of checking only at launch.
    LaunchedEffect(Unit) {
        while (true) {
            updateVm.autoCheck(context)
            delay(UPDATE_POLL_MS)
        }
    }

    // Back: any page -> the one before it; Library -> "press back again".
    // (Seerr and the batch wizard claim back themselves first.)
    BackHandler(enabled = true) {
        if (nav.previousBackStackEntry != null) {
            nav.popBackStack()
            return@BackHandler
        }
        val now = System.currentTimeMillis()
        if (now - backAt < BACK_AGAIN_WINDOW_MS) {
            (context as? Activity)?.finish()
        } else {
            backAt = now
            scope.launch { snackbar.showSnackbar("Press back again to exit") }
        }
    }

    // Android 13+ notification grant + local notification channel.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        EventNotifier.ensureChannel(context)
    }

    // Realtime cj_events inserts -> local notifications, once per event.
    val selectedDevice by devicesVm.selectedDeviceId.collectAsState()
    LaunchedEffect(selectedDevice) {
        val deviceId = selectedDevice ?: return@LaunchedEffect
        val seen = LinkedHashSet<Long>()
        ServiceLocator.mirrorRepository.observeEventInserts(deviceId)
            .catch { }
            .collect { event ->
                if (!seen.add(event.id)) return@collect
                if (seen.size > 200) seen.remove(seen.first())
                runCatching { EventNotifier.show(context, event) }
            }
    }

    val devices by devicesVm.devices.collectAsState()
    LaunchedEffect(devices) { devicesVm.autoSelect(devices) }
    val online = remember(devices) { devices.any { pcOnline(it.lastSeen) } }

    val shellAuth by authVm.authState.collectAsState(initial = AuthState.Loading)
    val signedInEmail = (shellAuth as? AuthState.SignedIn)?.email
    var profileOpen by remember { mutableStateOf(false) }

    val fullscreen = route == "seerr" // Seerr owns the whole screen (spec §3.5)
    val activeDownloads = remember(tasks) { tasks.count { it.state in ACTIVE_TASK_STATES } }
    // Link lookups run in the background; the button appears only while there
    // is something to look at, so the bar stays quiet the rest of the time.
    val fetching by fetchVm.activeCount.collectAsState()
    val fetchReady by fetchVm.availableCount.collectAsState()

    Scaffold(
        modifier = Modifier.nestedScroll(bars),
        topBar = {
            if (!fullscreen) {
                // The bar owns the status-bar band: it stays opaque when the
                // row collapses, so content never collides with the clock.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(v3.background)
                        .windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    if (route !in OWN_HEADER_ROUTES) {
                        BarVisibility(visible = bars.visible) {
                            V3TopBar(
                                title = ROUTE_TITLES[route] ?: "CineJoy",
                                online = online,
                                avatarLetter = (signedInEmail?.firstOrNull() ?: '●').uppercaseChar(),
                                onAvatar = { profileOpen = true },
                                // Through the system back, so a page with
                                // something open inside closes that first.
                                onBack = if (route in TAB_ROUTES) null else {
                                    { backDispatcher?.onBackPressed() }
                                },
                                actions = {
                                    if (route != "fetch" && fetching + fetchReady > 0) {
                                        FetchButton(fetching) { nav.openPage("fetch") }
                                    }
                                    if (route == HOME_ROUTE) {
                                        V3IconAction(Icons.Rounded.Search, "Search library") {
                                            nav.openPage("search")
                                        }
                                        V3IconAction(Icons.Rounded.Add, "Add by link") { addLinkOpen = true }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        },
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(data, containerColor = v3.sheet, contentColor = v3.text, actionColor = v3.activeText)
            }
        },
        bottomBar = {
            if (!fullscreen) {
                BarVisibility(visible = bars.visible) {
                    V3BottomNav(
                        items = listOf(
                            NavSpec("library", "Library", Icons.Rounded.Home),
                            NavSpec("downloads", "Downloads", Icons.Rounded.Download, badge = activeDownloads),
                            NavSpec("notifications", "Notifications", Icons.Rounded.Notifications, dot = pendingRequests.isNotEmpty()),
                            NavSpec("seerr", "Seerr", Icons.Rounded.Language),
                            NavSpec("settings", "Settings", Icons.Rounded.Tune),
                        ),
                        current = tabFor(route),
                        onSelect = { nav.openTab(it) },
                    )
                }
            }
        },
    ) { padding ->
        // A link shared from any app opens the details page, even cold start.
        val sharedText by SharedLinkInbox.pending.collectAsState()
        LaunchedEffect(sharedText) {
            val text = sharedText ?: return@LaunchedEffect
            SharedLinkInbox.consume()
            val ref = parseTmdbRef(text)
            if (ref == null) {
                snackbar.showSnackbar("The shared text has no TMDb movie or series link")
            } else {
                nav.openPage("shared/${ref.type}/${ref.id}")
            }
        }

        NavHost(
            navController = nav,
            startDestination = HOME_ROUTE,
            enterTransition = { Motion.screenEnter },
            exitTransition = { Motion.screenExit },
            popEnterTransition = { Motion.screenPopEnter },
            popExitTransition = { Motion.screenPopExit },
            modifier = Modifier.padding(padding),
        ) {
            composable(HOME_ROUTE) {
                val libraryVm: LibraryViewModel = viewModel(factory = factory)
                V3LibraryScreen(
                    devicesVm = devicesVm,
                    vm = libraryVm,
                    snackbar = snackbar,
                    onOpenShow = { showId -> nav.navigate("show/${Uri.encode(showId)}") },
                    addLinkOpen = addLinkOpen,
                    onAddLink = { addLinkOpen = it },
                )
            }
            composable("downloads") {
                V3DownloadsScreen(
                    devicesVm = devicesVm,
                    vm = downloadsVm,
                    snackbar = snackbar,
                    onOpenShow = { showId -> nav.openPage("show/${Uri.encode(showId)}") },
                    onBrowseLibrary = { nav.openTab(HOME_ROUTE) },
                    onOpenSeerr = { nav.openTab("seerr") },
                )
            }
            composable("notifications") {
                V3NotificationsScreen(
                    vm = requestsVm,
                    snackbar = snackbar,
                    onAcceptedShow = { showId ->
                        DetailPickInbox.offer(showId)
                        nav.navigate("show/${Uri.encode(showId)}")
                    },
                    onOpenSeerr = { nav.openTab("seerr") },
                )
            }
            composable("search") {
                val vm: LibraryViewModel = viewModel(factory = factory)
                V3SearchScreen(devicesVm, vm) { showId ->
                    nav.navigate("show/${Uri.encode(showId)}")
                }
            }
            composable("show/{showId}") { entry ->
                val id = Uri.decode(entry.arguments?.getString("showId") ?: "")
                val vm: ShowDetailViewModel = viewModel(factory = factory)
                V3DetailScreen(
                    devicesVm, vm, fetchVm, id, snackbar,
                    onBack = { nav.popBackStack() },
                    onOpenBatch = { s -> nav.navigate("batch/${Uri.encode(id)}/$s") },
                    onOpenFetch = { nav.openPage("fetch") },
                )
            }
            // Multi-episode download wizard, reached from the season button: it
            // picks episodes, source and quality, then queues them in one go.
            composable("batch/{showId}/{season}") { entry ->
                val id = Uri.decode(entry.arguments?.getString("showId") ?: "")
                val season = entry.arguments?.getString("season")?.toIntOrNull() ?: 0
                val vm: ShowDetailViewModel = viewModel(factory = factory)
                V3BatchScreen(
                    vm = vm,
                    fetchVm = fetchVm,
                    downloadsVm = downloadsVm,
                    showId = id,
                    startSeason = season,
                    snackbar = snackbar,
                    onBack = { nav.popBackStack() },
                    onOpenDownloads = { nav.openTab("downloads") },
                )
            }
            composable("fetch") {
                V3FetchScreen(
                    vm = fetchVm,
                    snackbar = snackbar,
                    onOpenShow = { showId -> nav.navigate("show/${Uri.encode(showId)}") },
                    onOpenDownloads = { nav.openTab("downloads") },
                    onBrowseLibrary = { nav.openTab(HOME_ROUTE) },
                )
            }
            composable("shared/{type}/{tmdbId}") { entry ->
                val type = entry.arguments?.getString("type") ?: "movie"
                val id = entry.arguments?.getString("tmdbId")?.toLongOrNull() ?: 0L
                SharedTitleScreen(devicesVm, TmdbRef(type, id), snackbar)
            }
            composable("seerr") {
                // ONE WebView for the app's lifetime: Activity-scoped session
                // VM, reused across tab switches and rotation (spec §3.5.4).
                val seerrSession: SeerrSession = viewModel(
                    factory = object : ViewModelProvider.Factory {
                        override fun <T : ViewModel> create(
                            modelClass: Class<T>,
                            extras: CreationExtras,
                        ): T {
                            val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                                as android.app.Application
                            val handle = extras.createSavedStateHandle()
                            @Suppress("UNCHECKED_CAST")
                            return SeerrSession(app, handle) as T
                        }
                    },
                )
                V3SeerrScreen(
                    vm = requestsVm,
                    snackbar = snackbar,
                    session = seerrSession,
                    selectedDevice = selectedDevice,
                    onGoHome = { nav.openTab(HOME_ROUTE) },
                )
            }
            composable("storage") {
                val storageVm: StorageViewModel = viewModel(factory = factory)
                V3StorageScreen(storageVm, snackbar)
            }
            composable("settings") {
                val pcToolsVm: PcToolsViewModel = viewModel(factory = factory)
                val connectionVm: ConnectionViewModel = viewModel(factory = factory)
                V3SettingsScreen(
                    authVm = authVm,
                    pcTools = pcToolsVm,
                    updateVm = updateVm,
                    devicesVm = devicesVm,
                    connection = connectionVm,
                    snackbar = snackbar,
                    onOpenStorage = { nav.openPage("storage") },
                )
            }
        }
    }

    if (profileOpen) {
        V3ProfileSheet(
            email = signedInEmail,
            devices = devices.map { d ->
                Triple(d.name, pcOnline(d.lastSeen), d.deviceId == selectedDevice)
            },
            onSelectDevice = { name ->
                devices.firstOrNull { it.name == name }?.let { devicesVm.select(it.deviceId) }
                profileOpen = false
            },
            onSignOut = { profileOpen = false; onSignOut() },
            onDismiss = { profileOpen = false },
        )
    }

    if (updatePopup) {
        UpdateDialog(
            state = updateState,
            installedVersion = updateVm.versionName(context),
            onDownload = { info -> updateVm.downloadAndInstall(context, info) },
            onCancel = { info -> updateVm.cancelDownload(info) },
            onDismiss = { version -> updateVm.dismissPopup(context, version) },
            onRetry = { updateVm.check(context) },
        )
    }
}

/** Shortcut to the link lookups: a count while they run, a green dot when ready. */
@Composable
private fun FetchButton(running: Int, onClick: () -> Unit) {
    Box {
        V3IconAction(Icons.Rounded.TravelExplore, "Links being found", onClick = onClick)
        if (running > 0) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp)) { CountBadge(running, selected = true) }
        } else {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(v3.success),
            )
        }
    }
}
