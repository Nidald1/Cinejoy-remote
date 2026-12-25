package com.nedal.cinejoyremote.ui.v3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nedal.cinejoyremote.presentation.ConnectionViewModel

private const val DISABLED_ALPHA = 0.45f
private val ROW_MIN_HEIGHT = 54.dp
private val TEXT_INDENT = 50.dp

@Composable
internal fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(V3Space.sm)) {
        Text(title, style = V3Type.sectionTitle, color = v3.text)
        content()
    }
}

/** Rows of one section on one shared surface. */
@Composable
internal fun SettingsGroup(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(V3Radius.card)).background(v3.raised)) { content() }
}

/** Icon, label, optional second line; a row without [onClick] only informs. */
@Composable
internal fun SettingsRow(
    icon: ImageVector,
    label: String,
    note: String? = null,
    noteColor: Color = v3.textTertiary,
    enabled: Boolean = true,
    busy: Boolean = false,
    danger: Boolean = false,
    opensPage: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val c = v3
    val clickable = if (onClick == null) Modifier else Modifier.clickable(enabled = enabled && !busy, onClick = onClick)
    RowBody(clickable.alpha(if (enabled) 1f else DISABLED_ALPHA), icon, label, note, noteColor, danger) {
        when {
            busy -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.accent)
            opensPage -> Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = c.textTertiary,
            )
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    icon: ImageVector,
    label: String,
    note: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val c = v3
    val toggle = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
    RowBody(toggle, icon, label, note, c.textTertiary, danger = false) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
        )
    }
}

@Composable
private fun RowBody(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    note: String?,
    noteColor: Color,
    danger: Boolean,
    trailing: @Composable () -> Unit,
) {
    val c = v3
    Row(
        modifier.fillMaxWidth().heightIn(min = ROW_MIN_HEIGHT).padding(horizontal = V3Space.lg, vertical = V3Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (danger) c.error else c.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = V3Type.body14, color = if (danger) c.error else c.text)
            if (note != null) Text(note, style = V3Type.caption12, color = noteColor)
        }
        Spacer(Modifier.width(V3Space.sm))
        trailing()
    }
}

/** Longer text under a row, lined up with its label. */
@Composable
internal fun SettingsText(text: String) {
    Text(
        text,
        style = V3Type.caption12,
        color = v3.textSecondary,
        modifier = Modifier.padding(start = TEXT_INDENT, end = V3Space.lg, bottom = V3Space.md),
    )
}

/** Each leg of the connection check, with what to know about it. */
@Composable
internal fun CheckResults(result: ConnectionViewModel.CheckState.Done) {
    val c = v3
    Column(
        Modifier.padding(start = TEXT_INDENT, end = V3Space.lg, bottom = V3Space.md),
        verticalArrangement = Arrangement.spacedBy(V3Space.sm),
    ) {
        Text(
            if (result.ok) "This phone can see and control the PC." else "Something in between is not answering.",
            style = V3Type.caption12,
            color = if (result.ok) c.success else c.error,
        )
        result.steps.forEach { step ->
            val color = if (step.ok) c.success else if (step.critical) c.error else c.warning
            Row(horizontalArrangement = Arrangement.spacedBy(V3Space.sm)) {
                Icon(
                    if (step.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = if (step.ok) "OK" else "Problem",
                    tint = color,
                    modifier = Modifier.padding(top = 1.dp).size(15.dp),
                )
                Column {
                    Text(step.label, style = V3Type.caption12, color = c.text)
                    Text(step.detail, style = V3Type.caption12, color = c.textTertiary)
                }
            }
        }
    }
}
