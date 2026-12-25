package com.nedal.cinejoyremote.ui.v3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nedal.cinejoyremote.domain.Episode
import com.nedal.cinejoyremote.domain.LibraryShow
import com.nedal.cinejoyremote.share.CastMember
import com.nedal.cinejoyremote.share.SharedTitle
import com.nedal.cinejoyremote.ui.countOf
import com.nedal.cinejoyremote.ui.episodeCode
import com.nedal.cinejoyremote.ui.formatRating
import com.nedal.cinejoyremote.ui.formatTimeLeft
import com.nedal.cinejoyremote.ui.v3.components.Skeleton
import com.nedal.cinejoyremote.ui.v3.components.V3ProgressBar

private val DETAIL_HERO_HEIGHT = 300.dp
private const val MAX_GENRES = 3
private const val OVERVIEW_LINES = 4

/** Backdrop fading into the page, with poster, title and facts on top of it. */
@Composable
internal fun DetailHero(info: SharedTitle?, show: LibraryShow, episodes: List<Episode>) {
    val c = v3
    val poster = info?.posterUrl ?: rememberPosterArt(show)
    Box(Modifier.fillMaxWidth().height(DETAIL_HERO_HEIGHT).background(c.raised)) {
        AsyncImage(
            model = info?.backdropUrl ?: poster,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // The page colour, not black, so the text on it reads in every theme.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to c.background.copy(alpha = 0.10f),
                    0.45f to c.background.copy(alpha = 0.60f),
                    0.85f to c.background.copy(alpha = 0.96f),
                    1f to c.background,
                ),
            ),
        )
        Row(
            Modifier.align(Alignment.BottomStart).padding(horizontal = V3Space.gutter),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(V3Space.lg),
        ) {
            AsyncImage(
                model = poster,
                contentDescription = show.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(104.dp)
                    .aspectRatio(POSTER_RATIO)
                    .clip(RoundedCornerShape(V3Radius.poster))
                    .background(c.raised),
            )
            HeroFacts(info, show, episodes, Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroFacts(info: SharedTitle?, show: LibraryShow, episodes: List<Episode>, modifier: Modifier) {
    val c = v3
    Column(modifier, verticalArrangement = Arrangement.spacedBy(V3Space.xs)) {
        Text(
            show.title,
            style = V3Type.screenTitle.copy(
                fontSize = 24.sp,
                lineHeight = 30.sp,
                textDirection = TextDirection.Content,
            ),
            color = c.text,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        val facts = listOfNotNull(
            if (show.type == "movie") "Movie" else "Series",
            show.year?.takeIf { it.isNotBlank() && it != "null" },
            info?.rating?.let { "★ ${formatRating(it)}" },
        )
        Text(facts.joinToString(" · "), style = V3Type.body, color = c.textSecondary)
        val genres = info?.genres.orEmpty().take(MAX_GENRES)
        if (genres.isNotEmpty()) {
            Text(genres.joinToString(" · "), style = V3Type.caption12, color = c.textSecondary, maxLines = 1)
        }
        if (show.type != "movie" && episodes.isNotEmpty()) {
            val done = episodes.count { it.state == "done" }
            Text(
                if (done == episodes.size) "All ${countOf(done, "episode")} on the PC"
                else "$done of ${countOf(episodes.size, "episode")} on the PC",
                style = V3Type.caption12,
                color = if (done == episodes.size) c.success else c.textSecondary,
            )
        }
    }
}

/**
 * Back and menu buttons over the artwork. Once the page scrolls the row turns
 * solid and carries the title, so content never runs under loose icons.
 */
@Composable
internal fun DetailTopBar(title: String, solid: Boolean, onBack: () -> Unit, onMenu: (() -> Unit)?) {
    val c = v3
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (solid) c.background else Color.Transparent)
            .height(V3Limits.TOP_BAR_DP.dp)
            .padding(horizontal = V3Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OverlayButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", solid, onBack)
        Text(
            if (solid) title else "",
            style = V3Type.sectionTitle,
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = V3Space.sm),
        )
        if (onMenu != null) OverlayButton(Icons.Rounded.MoreVert, "More", solid, onMenu)
    }
}

@Composable
private fun OverlayButton(icon: ImageVector, desc: String, solid: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (solid) Color.Transparent else Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = desc, tint = if (solid) v3.text else Color.White)
        }
    }
}

/** Story text in its own direction (Arabic or English); tap to read all of it. */
@Composable
internal fun DetailOverview(text: String) {
    var open by rememberSaveable(text) { mutableStateOf(false) }
    Text(
        text,
        style = V3Type.body14.copy(textDirection = TextDirection.Content, lineHeight = 21.sp),
        color = v3.textSecondary,
        maxLines = if (open) Int.MAX_VALUE else OVERVIEW_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { open = !open }
            .padding(horizontal = V3Space.gutter),
    )
}

@Composable
internal fun DetailCast(cast: List<CastMember>) {
    val c = v3
    Column(verticalArrangement = Arrangement.spacedBy(V3Space.md)) {
        Text(
            "Cast",
            style = V3Type.sectionTitle,
            color = c.text,
            modifier = Modifier.padding(horizontal = V3Space.gutter),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = V3Space.gutter),
            horizontalArrangement = Arrangement.spacedBy(V3Space.md),
        ) {
            items(cast) { member -> CastTile(member) }
        }
    }
}

@Composable
private fun CastTile(member: CastMember) {
    val c = v3
    Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(c.raised),
            contentAlignment = Alignment.Center,
        ) {
            if (member.photoUrl == null) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = c.textTertiary)
            } else {
                AsyncImage(
                    model = member.photoUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(member.name, style = V3Type.caption, color = c.text, maxLines = 2, textAlign = TextAlign.Center)
        if (member.character.isNotBlank()) {
            Text(
                member.character,
                style = V3Type.caption,
                color = c.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "Which episode am I on?" — the latest unfinished one, live from Jellyfin. */
@Composable
internal fun ContinueCard(ep: Episode, isMovie: Boolean) {
    val c = v3
    val runtime = jellyfinRuntime(ep)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(V3Radius.card))
            .background(c.raised)
            .padding(V3Space.md),
        verticalArrangement = Arrangement.spacedBy(V3Space.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Continue watching", style = V3Type.caption12, color = c.textSecondary, modifier = Modifier.weight(1f))
            Text(formatTimeLeft(runtime - ep.positionSeconds), style = V3Type.caption12, color = c.activeText)
        }
        if (!isMovie) {
            Text(
                listOf(episodeCode(ep.season, ep.episode), ep.name).filter { it.isNotBlank() }.joinToString(" · "),
                style = V3Type.itemTitle,
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        V3ProgressBar((ep.positionSeconds / runtime).toFloat())
    }
}

@Composable
internal fun DetailSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(V3Space.lg)) {
        Skeleton(Modifier.fillMaxWidth().height(DETAIL_HERO_HEIGHT), corner = 0.dp)
        Column(
            Modifier.padding(horizontal = V3Space.gutter),
            verticalArrangement = Arrangement.spacedBy(V3Space.md),
        ) {
            Skeleton(Modifier.fillMaxWidth().height(48.dp))
            repeat(3) { Skeleton(Modifier.fillMaxWidth().height(76.dp)) }
        }
    }
}
