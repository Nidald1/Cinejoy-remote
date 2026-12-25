package com.nedal.cinejoyremote.ui.v3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.nedal.cinejoyremote.domain.LibraryShow
import com.nedal.cinejoyremote.presentation.ContinueItem
import com.nedal.cinejoyremote.share.TmdbFetcher
import com.nedal.cinejoyremote.share.TmdbHint
import com.nedal.cinejoyremote.share.TmdbRef
import com.nedal.cinejoyremote.ui.countOf
import com.nedal.cinejoyremote.ui.episodeCode
import com.nedal.cinejoyremote.ui.formatTimeLeft
import com.nedal.cinejoyremote.ui.theme.pressScale
import com.nedal.cinejoyremote.ui.v3.components.V3ProgressBar
import kotlinx.coroutines.delay
import java.util.Collections

internal const val POSTER_RATIO = 2f / 3f
internal val HERO_HEIGHT = 260.dp
private const val STILL_RATIO = 16f / 9f
private const val HERO_INTERVAL_MS = 6_000L
private const val HERO_HOLD_MS = 4_000L
private val CONTINUE_WIDTH = 232.dp

// Round only where the picture is: round bottom corners would cut the caption.
private val TILE_SHAPE = RoundedCornerShape(topStart = V3Radius.poster, topEnd = V3Radius.poster)

// ---------------------------------------------------------------- artwork

// A library row can arrive without a poster, or with a picsum.photos seed (a
// placeholder, not the title). Real art is then looked up from TMDb by id, or
// by title and year. "" means "looked, found nothing", so it is asked once.
private val posterArtCache: MutableMap<String, String> =
    Collections.synchronizedMap(mutableMapOf<String, String>())

private fun isRealPoster(url: String?): Boolean =
    !url.isNullOrBlank() && url != "null" && "picsum.photos" !in url

private suspend fun resolvePosterArt(show: LibraryShow): String? {
    show.tmdb?.let { tmdb ->
        TmdbFetcher.fetch(TmdbRef(show.type, tmdb)).getOrNull()?.posterUrl?.let { return it }
    }
    val ref = TmdbFetcher.searchRef(TmdbHint(show.type, show.title, show.year)) ?: return null
    return TmdbFetcher.fetch(ref).getOrNull()?.posterUrl
}

@Composable
internal fun rememberPosterArt(show: LibraryShow): String? {
    var art by remember(show.showId) {
        mutableStateOf(
            show.poster.takeIf { isRealPoster(it) } ?: posterArtCache[show.showId]?.ifBlank { null },
        )
    }
    LaunchedEffect(show.showId) {
        if (art != null || posterArtCache.containsKey(show.showId)) return@LaunchedEffect
        val resolved = runCatching { resolvePosterArt(show) }.getOrNull()
        posterArtCache[show.showId] = resolved ?: ""
        art = resolved
    }
    return art
}

/** Wide artwork: the poster at once, the real backdrop when TMDb answers. */
@Composable
private fun rememberBackdropArt(show: LibraryShow): String? {
    var art by remember(show.showId, show.poster) { mutableStateOf(show.poster.takeIf { isRealPoster(it) }) }
    LaunchedEffect(show.showId, show.tmdb) {
        val tmdb = show.tmdb ?: return@LaunchedEffect
        TmdbFetcher.fetch(TmdbRef(show.type, tmdb)).getOrNull()?.backdropUrl?.let { art = it }
    }
    return art
}

// ---------------------------------------------------------------- banner

/** Rotating banner: next title every six seconds, still while touched or hidden. */
@Composable
internal fun HeroPager(items: List<LibraryShow>, onOpenShow: (String) -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    val pagerState = rememberPagerState { items.size }
    val inForeground = rememberInForeground()
    val dragging by pagerState.interactionSource.collectIsDraggedAsState()
    var holdUntil by remember { mutableLongStateOf(0L) }

    LaunchedEffect(dragging) {
        if (!dragging) holdUntil = System.currentTimeMillis() + HERO_HOLD_MS
    }
    LaunchedEffect(pagerState, items.size, inForeground, dragging) {
        if (items.size < 2 || !inForeground || dragging) return@LaunchedEffect
        while (true) {
            delay(HERO_INTERVAL_MS)
            if (System.currentTimeMillis() < holdUntil) continue
            pagerState.animateScrollToPage((pagerState.currentPage + 1) % items.size)
        }
    }

    Box(modifier.height(HERO_HEIGHT)) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            HeroSlide(items[page]) { onOpenShow(items[page].showId) }
        }
        Row(
            Modifier.align(Alignment.BottomEnd).padding(end = V3Space.gutter, bottom = V3Space.lg),
            horizontalArrangement = Arrangement.spacedBy(V3Space.xs),
        ) {
            items.indices.forEach { index ->
                val active = index == pagerState.currentPage
                Box(
                    Modifier
                        .size(width = if (active) 14.dp else 5.dp, height = 5.dp)
                        .clip(RoundedCornerShape(V3Radius.pill))
                        .background(if (active) Color.White else Color.White.copy(alpha = 0.4f)),
                )
            }
        }
    }
}

@Composable
private fun rememberInForeground(): Boolean {
    val owner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(true) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return resumed
}

@Composable
private fun HeroSlide(show: LibraryShow, onClick: () -> Unit) {
    val c = v3
    Box(Modifier.fillMaxSize().background(c.raised).clickable(onClick = onClick)) {
        AsyncImage(
            model = rememberBackdropArt(show),
            contentDescription = show.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.35f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.88f),
                ),
            ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = V3Space.gutter, end = 96.dp, bottom = V3Space.md),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(showKind(show), style = V3Type.caption12, color = Color.White.copy(alpha = 0.8f))
            Text(
                show.title,
                style = V3Type.screenTitle.copy(
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    textDirection = TextDirection.Content,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "Movie · 2025" or "Series · 2022 · 3 episodes" */
private fun showKind(show: LibraryShow): String = listOfNotNull(
    if (show.type == "movie") "Movie" else "Series",
    show.year?.takeIf { it.isNotBlank() },
    if (show.type == "movie") null else countOf(show.episodes, "episode"),
).joinToString(" · ")

// ---------------------------------------------------------------- tiles

/** 16:9 card with how far you got. */
@Composable
internal fun ContinueTile(item: ContinueItem, onClick: () -> Unit) {
    val c = v3
    val state = item.playback
    val left = formatTimeLeft(state.runtimeSeconds - state.positionSeconds)
    Column(
        Modifier
            .width(CONTINUE_WIDTH)
            .clip(TILE_SHAPE)
            .clickable(onClick = onClick)
            .pressScale(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(STILL_RATIO)
                .clip(RoundedCornerShape(V3Radius.poster))
                .background(c.raised),
        ) {
            AsyncImage(
                model = rememberBackdropArt(item.show),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            V3ProgressBar(
                fraction = (state.positionSeconds / state.runtimeSeconds).toFloat(),
                modifier = Modifier.align(Alignment.BottomCenter),
                track = Color.Black.copy(alpha = 0.55f),
            )
        }
        Spacer(Modifier.height(2.dp))
        TileTitle(item.show.title)
        Text(
            if (item.show.type == "movie") left else "${episodeCode(state.season, state.episode)} · $left",
            style = V3Type.caption12,
            color = c.textTertiary,
            maxLines = 1,
        )
    }
}

/** 2:3 poster with title and year. Long-press offers removal where allowed. */
@Composable
internal fun PosterTile(
    show: LibraryShow,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val c = v3
    Column(
        modifier
            .clip(TILE_SHAPE)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .pressScale(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(POSTER_RATIO)
                .clip(RoundedCornerShape(V3Radius.poster))
                .background(c.raised),
            contentAlignment = Alignment.Center,
        ) {
            val poster = rememberPosterArt(show)
            if (poster == null) {
                Icon(
                    if (show.type == "movie") Icons.Rounded.Movie else Icons.Rounded.Tv,
                    contentDescription = null,
                    tint = c.textTertiary,
                )
            } else {
                AsyncImage(
                    model = poster,
                    contentDescription = show.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        TileTitle(show.title)
        Text(tileMeta(show), style = V3Type.caption, color = c.textTertiary, maxLines = 1)
        Spacer(Modifier.height(2.dp))
    }
}

private fun tileMeta(show: LibraryShow): String = listOfNotNull(
    show.year?.takeIf { it.isNotBlank() },
    if (show.type == "movie") "Movie" else "${show.episodes} ep",
).joinToString(" · ")

@Composable
private fun TileTitle(title: String) {
    Text(
        title,
        style = V3Type.caption12.copy(textDirection = TextDirection.Content),
        fontWeight = FontWeight.SemiBold,
        color = v3.text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
