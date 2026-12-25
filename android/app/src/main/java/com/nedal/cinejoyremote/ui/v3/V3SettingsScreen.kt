package com.nedal.cinejoyremote.ui.v3

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nedal.cinejoyremote.domain.AuthState
import com.nedal.cinejoyremote.presentation.AuthViewModel
import com.nedal.cinejoyremote.presentation.ConnectionViewModel
import com.nedal.cinejoyremote.presentation.DevicesViewModel
import com.nedal.cinejoyremote.presentation.PcToolsViewModel
import com.nedal.cinejoyremote.presentation.UpdateUiState
import com.nedal.cinejoyremote.presentation.UpdateViewModel
import com.nedal.cinejoyremote.relay.RelayPrefs
import com.nedal.cinejoyremote.relay.WakeRelayService
import com.nedal.cinejoyremote.ui.theme.ThemeController
import com.nedal.cinejoyremote.ui.theme.ThemeMode
import com.nedal.cinejoyremote.ui.v3.components.V3Segmented
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

private const val NOTES_LIMIT = 800
private const val ONLINE_SECONDS = 150L
private const val MINUTE_S = 60L
private const val HOUR_S = 3600L
private const val DAY_S = 86_400L

// The release body is markdown ("## What's new", "- commit subject"); the
// section already says what it is, so keep just the readable lines.
private fun notesPlain(raw: String): String = raw.lines()
    .map { it.trim() }
    .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("**") }
    .map { it.removePrefix("- ").removePrefix("* ").trim() }
    .filter { it.isNotEmpty() }
    .joinToString("\n")
    .take(NOTES_LIMIT)

// PostgREST renders timestamptz as "...+00:00", which Instant.parse rejects;
// OffsetDateTime handles both that and the plain "Z" form.
private fun secondsSince(lastSeen: String?): Long? {
    if (lastSeen.isNullOrBlank()) return null
    val at = runCatching { Instant.parse(lastSeen) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(lastSeen).toInstant() }.getOrNull()
        ?: return null
    return Duration.between(at, Instant.now()).seconds.coerceAtLeast(0)
}

private fun seenLabel(seconds: Long?): String = when {
    seconds == null -> "never seen"
    seconds < ONLINE_SECONDS -> "online"
    seconds < HOUR_S -> "last seen ${seconds / MINUTE_S} min ago"
    seconds < DAY_S -> "last seen ${seconds / HOUR_S} h ago"
    else -> "last seen ${seconds / DAY_S} d ago"
}

/** Settings: grouped compact rows. Results show under the row that asked. */
@Composable
fun V3SettingsScreen(
    authVm: AuthViewModel,
    pcTools: PcToolsViewModel,
    updateVm: UpdateViewModel,
    devicesVm: DevicesViewModel,
    connection: ConnectionViewModel,
    snackbar: SnackbarHostState,
    onOpenStorage: () -> Unit,
) {
    val context = LocalContext.current
    val toolError by pcTools.error.collectAsState()
    val toolNotice by pcTools.notice.collectAsState()
    val wakeNotice by connection.notice.collectAsState()
    val logText by pcTools.log.collectAsState()

    // Arriving here means the user wants the controls, not the popup: hide it
    // without marking the version dismissed.
    LaunchedEffect(Unit) { updateVm.hidePopup() }
    LaunchedEffect(toolError) { toolError?.let { snackbar.showSnackbar(it) } }
    LaunchedEffect(toolNotice) { toolNotice?.let { snackbar.showSnackbar(it) } }
    LaunchedEffect(wakeNotice) { wakeNotice?.let { snackbar.showSnackbar(it); connection.clearNotice() } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = V3Space.gutter)
            .padding(top = V3Space.sm, bottom = V3Space.bottomClearance),
        verticalArrangement = Arrangement.spacedBy(V3Space.xl),
    ) {
        AppearanceSection(context)
        PcSection(devicesVm, connection, onOpenStorage)
        ToolsSection(pcTools)
        RelaySection(context)
        AccountSection(authVm)
        AboutSection(updateVm, context)
    }

    logText?.let { lines -> LogDialog(lines) { pcTools.closeLog() } }
}

@Composable
private fun AppearanceSection(context: Context) {
    SettingsSection("Appearance") {
        V3Segmented(
            options = listOf(ThemeMode.DARK to "Dark", ThemeMode.LIGHT to "Light", ThemeMode.OLED to "OLED"),
            selected = ThemeController.mode,
            onSelect = { ThemeController.set(context, it) },
        )
    }
}

@Composable
private fun PcSection(devicesVm: DevicesViewModel, connection: ConnectionViewModel, onOpenStorage: () -> Unit) {
    val c = v3
    val devices by devicesVm.devices.collectAsState()
    val selected by devicesVm.selectedDeviceId.collectAsState()
    val check by connection.state.collectAsState()
    val pc = devices.find { it.deviceId == selected }
    val age = secondsSince(pc?.lastSeen)
    val running = check is ConnectionViewModel.CheckState.Running
    SettingsSection("PC") {
        SettingsGroup {
            SettingsRow(
                icon = Icons.Rounded.Computer,
                label = pc?.name ?: "No PC connected",
                note = if (pc == null) "Open CineJoy on your computer and sign in with this account"
                else "CineJoy ${pc.appVersion ?: "?"} · ${seenLabel(age)}",
                noteColor = if (age != null && age < ONLINE_SECONDS) c.success else c.textTertiary,
            )
            SettingsRow(
                icon = Icons.Rounded.NetworkCheck,
                label = if (running) "Checking the connection…" else "Check connection",
                busy = running,
                onClick = { connection.check() },
            )
            (check as? ConnectionViewModel.CheckState.Done)?.let { CheckResults(it) }
            SettingsRow(
                icon = Icons.Rounded.PowerSettingsNew,
                label = "Wake the PC",
                enabled = pc != null,
                onClick = { connection.wakePc() },
            )
            SettingsRow(
                icon = Icons.Rounded.Storage,
                label = "Storage",
                note = "Free space, large files, watched cleanup",
                opensPage = true,
                onClick = onOpenStorage,
            )
        }
    }
}

@Composable
private fun ToolsSection(pcTools: PcToolsViewModel) {
    val busy by pcTools.busy.collectAsState()
    SettingsSection("PC tools") {
        SettingsGroup {
            SettingsRow(
                icon = Icons.Rounded.Refresh,
                label = "Check Seerr for new requests",
                enabled = busy == null,
                onClick = { pcTools.scanSeerr() },
            )
            SettingsRow(
                icon = Icons.Rounded.Article,
                label = "View the PC log",
                enabled = busy == null,
                onClick = { pcTools.fetchLog() },
            )
            SettingsRow(
                icon = Icons.Rounded.RestartAlt,
                label = "Restart the download engine",
                note = "If downloads hang",
                enabled = busy == null,
                onClick = { pcTools.restartEngine() },
            )
        }
    }
}

// Magic packets are a LAN broadcast, so waking the PC from outside needs some
// device at home to send them. This switch makes this phone that device.
@Composable
private fun RelaySection(context: Context) {
    val running by WakeRelayService.running.collectAsState()
    var enabled by remember(running) { mutableStateOf(RelayPrefs.enabled(context)) }
    SettingsSection("Wake relay") {
        SettingsGroup {
            SettingsSwitchRow(
                icon = Icons.Rounded.WifiTethering,
                label = "Wake the PC from anywhere",
                note = if (running) "On: this phone is listening for wake requests"
                else "For a phone that stays home on the charger",
                checked = enabled,
                onChange = { next ->
                    enabled = next
                    RelayPrefs.setEnabled(context, next)
                    if (next) WakeRelayService.start(context) else WakeRelayService.stop(context)
                },
            )
        }
    }
}

@Composable
private fun AccountSection(authVm: AuthViewModel) {
    val c = v3
    val state by authVm.authState.collectAsState(initial = AuthState.Loading)
    var confirm by remember { mutableStateOf(false) }
    SettingsSection("Account") {
        SettingsGroup {
            SettingsRow(
                icon = Icons.Rounded.AccountCircle,
                label = (state as? AuthState.SignedIn)?.email ?: "Signed in",
            )
            SettingsRow(
                icon = Icons.AutoMirrored.Rounded.Logout,
                label = "Sign out…",
                danger = true,
                onClick = { confirm = true },
            )
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = c.sheet,
            title = { Text("Sign out?", color = c.text) },
            text = { Text("You need your password to sign in again. Downloads on the PC keep going.", color = c.textSecondary) },
            confirmButton = {
                TextButton(onClick = { confirm = false; authVm.signOut() }) { Text("Sign out", color = c.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel", color = c.textSecondary) } },
        )
    }
}

@Composable
private fun AboutSection(updateVm: UpdateViewModel, context: Context) {
    val c = v3
    val state by updateVm.state.collectAsState()
    SettingsSection("About") {
        SettingsGroup {
            val version = "Installed: ${updateVm.versionName(context)}"
            when (val s = state) {
                is UpdateUiState.Idle -> UpdateRow("Check for updates", version) { updateVm.checkFromSettings(context) }
                is UpdateUiState.Checking -> UpdateRow("Checking for updates…", version, busy = true)
                is UpdateUiState.UpToDate -> UpdateRow("CineJoy Remote is up to date", version, c.success) {
                    updateVm.checkFromSettings(context)
                }
                is UpdateUiState.Available -> {
                    UpdateRow("Update to ${s.info.version}", version, c.warning, onClick = updateVm::showPopup)
                    val notes = remember(s.info.notes) { notesPlain(s.info.notes) }
                    if (notes.isNotEmpty()) SettingsText(notes)
                }
                is UpdateUiState.Error -> UpdateRow("Check for updates again", s.message, c.error) {
                    updateVm.check(context)
                }
                is UpdateUiState.Downloading, is UpdateUiState.NeedsPermission, is UpdateUiState.Ready ->
                    UpdateRow("Continue the update", version, c.warning, onClick = updateVm::showPopup)
            }
        }
    }
}

@Composable
private fun UpdateRow(
    label: String,
    note: String,
    noteColor: androidx.compose.ui.graphics.Color = v3.textTertiary,
    busy: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    SettingsRow(
        icon = Icons.Rounded.SystemUpdate,
        label = label,
        note = note,
        noteColor = noteColor,
        busy = busy,
        onClick = onClick,
    )
}

@Composable
private fun LogDialog(lines: String, onClose: () -> Unit) {
    val c = v3
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = c.sheet,
        title = { Text("PC log, last lines", color = c.text) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(lines, style = V3Type.mono, color = c.textSecondary)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close", color = c.activeText) } },
    )
}
