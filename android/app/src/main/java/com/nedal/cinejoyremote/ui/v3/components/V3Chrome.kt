package com.nedal.cinejoyremote.ui.v3.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nedal.cinejoyremote.ui.v3.V3Limits
import com.nedal.cinejoyremote.ui.v3.V3Space
import com.nedal.cinejoyremote.ui.v3.V3Type
import com.nedal.cinejoyremote.ui.v3.v3

/* ------------------------------------------------------------------ TopBar */

/**
 * 56dp slim top bar: optional back arrow, title, plain icon actions and the
 * circular avatar. The dot on the avatar says whether the PC is reachable.
 */
@Composable
fun V3TopBar(
    title: String,
    online: Boolean,
    avatarLetter: Char,
    onAvatar: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val c = v3
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(V3Limits.TOP_BAR_DP.dp)
            .padding(start = if (onBack == null) V3Space.gutter else V3Space.xs, end = V3Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            V3IconAction(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = c.text, onClick = onBack)
        }
        Text(
            title,
            style = V3Type.screenTitle,
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
        AvatarButton(avatarLetter, online, onAvatar)
    }
}

/** Account circle with a green or red presence dot for the PC. */
@Composable
private fun AvatarButton(letter: Char, online: Boolean, onClick: () -> Unit) {
    val c = v3
    val status = if (online) "PC online" else "PC offline"
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Account, $status" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
            Text(letter.toString(), color = c.onAccent, style = V3Type.itemTitle)
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 5.dp, bottom = 5.dp)
                .size(13.dp)
                .clip(CircleShape)
                .background(c.background)
                .padding(2.dp)
                .clip(CircleShape)
                .background(if (online) c.success else c.error),
        )
    }
}

/** Small count pill: blue when its tab is selected, dark gray otherwise. */
@Composable
fun CountBadge(count: Int, selected: Boolean) {
    val c = v3
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) c.accent else c.raised)
            .padding(horizontal = 7.dp, vertical = 1.dp),
    ) {
        Text(
            count.toString(),
            style = V3Type.caption.copy(fontWeight = FontWeight.Bold),
            color = if (selected) Color.White else c.textSecondary,
        )
    }
}

/* ---------------------------------------------------------------- BottomNav */

data class NavSpec(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val badge: Int = 0,
    val dot: Boolean = false,
)

/**
 * Opaque bottom nav: 64dp touch row plus the system gesture inset.
 * 24dp icons, 11sp labels; active item gets blue icon+label plus a 3dp line
 * pinned to the bar's top edge. Downloads carries a red count badge,
 * Notifications a red dot.
 */
@Composable
fun V3BottomNav(
    items: List<NavSpec>,
    current: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = v3
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.background),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(
            Modifier
                .fillMaxWidth()
                .height(V3Limits.BOTTOM_TOUCH_DP.dp),
            verticalAlignment = Alignment.Top,
        ) {
            for (item in items) {
                val active = item.route == current
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(item.route) }
                        .padding(top = 4.dp),
                ) {
                    // 3dp active indicator on the bar's top edge.
                    Box(
                        Modifier
                            .width(26.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (active) c.accent else Color.Transparent),
                    )
                    Spacer(Modifier.height(5.dp))
                    Box {
                        Icon(
                            item.icon,
                            contentDescription = item.label,
                            tint = if (active) c.accent else c.textSecondary,
                            modifier = Modifier.size(24.dp),
                        )
                        if (item.badge > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 10.dp, y = (-5).dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.badge)
                                    .padding(horizontal = 5.dp),
                            ) {
                                Text(
                                    item.badge.toString(),
                                    style = V3Type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                    color = Color.White,
                                )
                            }
                        }
                        if (item.dot) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 13.dp, y = (-4).dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(c.badge),
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label,
                        style = V3Type.tabLabel,
                        color = if (active) c.accent else c.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/* -------------------------------------------------- slide-in/out helper for bars */

@Composable
fun BarVisibility(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(180)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(160)) + fadeOut(tween(160)),
    ) { content() }
}

/* ---------------------------------------------------------------- states */

/** Centered empty state: tinted circle icon, title, one line, actions slot. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
) {
    val c = v3
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(c.accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = c.activeText, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(V3Space.lg))
        Text(title, style = V3Type.sectionTitle.copy(fontSize = 20.sp), color = c.text, textAlign = TextAlignCenter)
        Spacer(Modifier.height(V3Space.sm))
        Text(
            body,
            style = V3Type.body14,
            color = c.textSecondary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlignCenter,
        )
        if (actions != null) {
            Spacer(Modifier.height(20.dp))
            actions()
        }
    }
}

private val TextAlignCenter = androidx.compose.ui.text.style.TextAlign.Center

/** Pulsing skeleton block — keeps layout shape while loading. */
@Composable
fun Skeleton(modifier: Modifier = Modifier, corner: androidx.compose.ui.unit.Dp = 12.dp) {
    val c = v3
    val t = rememberInfiniteTransition(label = "sk")
    val alpha by t.animateFloat(
        initialValue = 0.35f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "sk-a",
    )
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(
                Brush.linearGradient(
                    listOf(c.raised.copy(alpha = alpha), c.surface.copy(alpha = alpha)),
                ),
            ),
    )
}
