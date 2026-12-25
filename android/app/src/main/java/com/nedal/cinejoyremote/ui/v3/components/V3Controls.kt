package com.nedal.cinejoyremote.ui.v3.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nedal.cinejoyremote.ui.v3.V3Radius
import com.nedal.cinejoyremote.ui.v3.V3Space
import com.nedal.cinejoyremote.ui.v3.V3Type
import com.nedal.cinejoyremote.ui.v3.v3

/** Rounded filter pill (spec mockups: "Filters", "All", "Date added"). */
@Composable
fun V3Pill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    val c = v3
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(V3RadiusChip))
            .background(if (selected) c.accent.copy(alpha = 0.18f) else c.raised)
            .clickable(onClick = onClick)
            .padding(horizontal = V3Space.md, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(
                leadingIcon,
                contentDescription = null,
                tint = if (selected) c.accent else c.textSecondary,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            style = V3Type.caption12,
            color = when {
                selected -> c.accent
                else -> c.textSecondary
            },
        )
    }
}

private val V3RadiusChip = 14.dp

/**
 * Design-system bottom sheet: title + rows (optional checkmark for the
 * selected one, danger tint for destructive). Backdrop and handle per spec.
 *
 * [dismissable] = false vetoes gesture dismissal (backdrop tap, drag-down)
 * while the sheet's job is still running: the sheet snaps back instead of
 * closing, so a stray touch can't throw away an in-flight wait (e.g. the
 * source picker's up-to-120s Cinejoy capture) and force a reload. Back press
 * still closes it — the system back path ignores confirmValueChange — which
 * keeps a deliberate escape hatch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun V3Sheet(
    title: String,
    onDismiss: () -> Unit,
    dismissable: Boolean = true,
    content: @Composable () -> Unit,
) {
    val c = v3
    // Hoisted so the lambda instance never changes: rememberModalBottomSheetState
    // keys its saveable state on it, and a fresh instance per recomposition would
    // re-init the sheet as Hidden mid-flight (re-animating on Loading -> Ready).
    // The lambda reads the live flag through the State, not a captured Boolean.
    val dismissableNow = rememberUpdatedState(dismissable)
    val confirmValueChange = remember<(SheetValue) -> Boolean> {
        { dismissableNow.value || it != SheetValue.Hidden }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = confirmValueChange,
        ),
        containerColor = c.sheet,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.divider),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = V3Space.gutter)
                .padding(bottom = 16.dp),
        ) {
            Text(title, style = V3Type.sectionTitle, color = c.text)
            Spacer(Modifier.height(V3Space.md))
            content()
        }
    }
}

/** One tappable row inside a [V3Sheet]: optional icon, optional second line. */
@Composable
fun SheetRow(
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    danger: Boolean = false,
    icon: ImageVector? = null,
    note: String? = null,
) {
    val c = v3
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(V3Radius.sm))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = V3Space.sm, horizontal = V3Space.sm),
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (danger) c.error else c.textSecondary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(V3Space.md))
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = V3Type.body14, color = if (danger) c.error else c.text)
            if (note != null) Text(note, style = V3Type.caption12, color = c.textTertiary)
        }
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = c.accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Thin rounded progress line; Material's own draws a gap and a stop dot. */
@Composable
fun V3ProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = v3.accent,
    track: Color = v3.divider,
    thickness: Dp = 4.dp,
) {
    val value = fraction.coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(thickness)
            .clip(RoundedCornerShape(V3Radius.pill))
            .background(track)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f) },
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(value)
                .clip(RoundedCornerShape(V3Radius.pill))
                .background(color),
        )
    }
}

/** Equal-width choice strip for two to four options that exclude each other. */
@Composable
fun <T> V3Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = v3
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(V3Radius.sm))
            .background(c.raised)
            .padding(3.dp),
    ) {
        for ((value, label) in options) {
            val active = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(SEGMENT_RADIUS))
                    .background(if (active) c.accent else Color.Transparent)
                    .selectable(selected = active, role = Role.Tab) { onSelect(value) }
                    .heightIn(min = 38.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = V3Type.caption12,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) c.onAccent else c.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

private val SEGMENT_RADIUS = 9.dp

/**
 * Lets one row of a padded list run to both screen edges, so a carousel is not
 * cut off at the gutter. The row adds the gutter back as its content padding.
 */
fun Modifier.fullBleed(gutter: Dp = V3Space.gutter): Modifier = layout { measurable, constraints ->
    val extra = gutter.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

/** 24dp glyph in a 48dp touch target — top-bar and card actions. */
@Composable
fun V3IconAction(
    icon: ImageVector,
    desc: String,
    modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit,
) {
    val c = v3
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = desc,
            tint = tint ?: c.textSecondary,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** Hairline divider pulled to full gutter width. */
@Composable
fun V3Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(v3.divider))
}
