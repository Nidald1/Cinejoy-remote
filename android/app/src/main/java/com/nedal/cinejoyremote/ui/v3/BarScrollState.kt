package com.nedal.cinejoyremote.ui.v3

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

private val BAR_TRAVEL = 24.dp

/**
 * Hides the app bars while a list scrolls down and brings them back on a short
 * scroll up. It only observes: the list keeps every pixel. Only distance the
 * list really moved counts, so a page that fits the screen never hides them,
 * and pulling past the top always shows them again.
 */
class BarScrollState(private val travelPx: Float) : NestedScrollConnection {
    var visible by mutableStateOf(true)
        private set
    private var travelled = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y > 0f) {
            show()
            return Offset.Zero
        }
        val moved = consumed.y
        if (moved == 0f) return Offset.Zero
        travelled = if ((moved > 0f) == (travelled > 0f)) travelled + moved else moved
        if (travelled <= -travelPx) visible = false
        if (travelled >= travelPx) visible = true
        return Offset.Zero
    }

    fun show() {
        visible = true
        travelled = 0f
    }
}

@Composable
fun rememberBarScrollState(): BarScrollState {
    val travelPx = with(LocalDensity.current) { BAR_TRAVEL.toPx() }
    return remember(travelPx) { BarScrollState(travelPx) }
}
