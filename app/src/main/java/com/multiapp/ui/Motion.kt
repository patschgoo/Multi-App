package com.multiapp.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.multiapp.data.Store

/**
 * The three standard moves inside an area (handling pick 8A): detail pages slide in from the right with a fade,
 * list items move smoothly, bars slide up. All follow Einstellungen › Bedienung › Animationen and the phone's
 * "Animationen entfernen".
 */
object Motion {
    /** Android's animator duration scale; 0 when the person switched animations off for the whole phone. */
    fun systemScale(ctx: Context): Float =
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)

    /** Duration factor from the app setting: Aus 0, Schnell .6, Normal 1, Verspielt 1.3. */
    fun factor(ctx: Context): Float {
        if (systemScale(ctx) == 0f) return 0f
        return when (Store.look.anim) { 0 -> 0f; 1 -> .6f; 3 -> 1.3f; else -> 1f }
    }

    fun ms(ctx: Context, base: Int): Int = (base * factor(ctx)).toInt()
}

@Composable
fun motionOn(): Boolean = Motion.factor(LocalContext.current) > 0f

@Composable
fun <T> motionSpec(base: Int): FiniteAnimationSpec<T> = tween(Motion.ms(LocalContext.current, base))

/** Enter/exit of a detail page: 24 dp from the right with a fade, 220 ms in, 160 ms out. */
@Composable
fun detailEnter(): EnterTransition {
    val ctx = LocalContext.current
    if (Motion.factor(ctx) == 0f) return EnterTransition.None
    val px = with(LocalDensity.current) { 24.dp.roundToPx() }
    return fadeIn(tween(Motion.ms(ctx, 220))) + slideInHorizontally(tween(Motion.ms(ctx, 220))) { px }
}

@Composable
fun detailExit(): ExitTransition {
    val ctx = LocalContext.current
    if (Motion.factor(ctx) == 0f) return ExitTransition.None
    val px = with(LocalDensity.current) { 24.dp.roundToPx() }
    return fadeOut(tween(Motion.ms(ctx, 160))) + slideOutHorizontally(tween(Motion.ms(ctx, 160))) { px }
}

/** Shows a detail page over its list with the standard move. */
@Composable
fun DetailPage(visible: Boolean, content: @Composable AnimatedVisibilityScope.() -> Unit) =
    AnimatedVisibility(visible, enter = detailEnter(), exit = detailExit(), content = content)

/** Bars and the message bar: slide up from below with a fade (200 ms). */
@Composable
fun barEnter(base: Int = 200): EnterTransition {
    val ctx = LocalContext.current
    if (Motion.factor(ctx) == 0f) return EnterTransition.None
    return slideInVertically(tween(Motion.ms(ctx, base))) { it } + fadeIn(tween(Motion.ms(ctx, base)))
}

@Composable
fun barExit(base: Int = 200): ExitTransition {
    val ctx = LocalContext.current
    if (Motion.factor(ctx) == 0f) return ExitTransition.None
    return slideOutVertically(tween(Motion.ms(ctx, base))) { it } + fadeOut(tween(Motion.ms(ctx, base)))
}

/** Viewer bars: plain fade, 150 ms. */
@Composable
fun fadeEnter(base: Int = 150): EnterTransition {
    val ctx = LocalContext.current
    return if (Motion.factor(ctx) == 0f) EnterTransition.None else fadeIn(tween(Motion.ms(ctx, base)))
}

@Composable
fun fadeExit(base: Int = 150): ExitTransition {
    val ctx = LocalContext.current
    return if (Motion.factor(ctx) == 0f) ExitTransition.None else fadeOut(tween(Motion.ms(ctx, base)))
}

/** Smooth moves for list rows (fade 150 ms, move 250 ms). Needs keys on the list items. */
@Composable
fun Modifier.listMove(scope: LazyItemScope): Modifier {
    val ctx = LocalContext.current
    val f = Motion.factor(ctx)
    if (f == 0f) return this
    return with(scope) {
        this@listMove.animateItem(
            fadeInSpec = tween(Motion.ms(ctx, 150)),
            placementSpec = tween<IntOffset>(Motion.ms(ctx, 250)),
            fadeOutSpec = tween(Motion.ms(ctx, 150)),
        )
    }
}

/** [listMove] for grids (Dateien as tiles). */
@Composable
fun Modifier.listMove(scope: androidx.compose.foundation.lazy.grid.LazyGridItemScope): Modifier {
    val ctx = LocalContext.current
    if (Motion.factor(ctx) == 0f) return this
    return with(scope) {
        this@listMove.animateItem(
            fadeInSpec = tween(Motion.ms(ctx, 150)),
            placementSpec = tween<IntOffset>(Motion.ms(ctx, 250)),
            fadeOutSpec = tween(Motion.ms(ctx, 150)),
        )
    }
}

/** [listMove] for staggered grids (Notizen). */
@Composable
fun Modifier.listMove(scope: androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridItemScope): Modifier {
    val ctx = LocalContext.current
    if (Motion.factor(ctx) == 0f) return this
    return with(scope) {
        this@listMove.animateItem(
            fadeInSpec = tween(Motion.ms(ctx, 150)),
            placementSpec = tween<IntOffset>(Motion.ms(ctx, 250)),
            fadeOutSpec = tween(Motion.ms(ctx, 150)),
        )
    }
}

/**
 * A page that moves in when it first shows: 24 dp from the right (detail pages) or from below (full player), with a fade.
 * Used where a screen swaps to its detail page in place.
 */
@Composable
fun Modifier.appear(fromBelow: Boolean = false, base: Int = 220): Modifier {
    val ctx = LocalContext.current
    val ms = Motion.ms(ctx, base)
    if (ms == 0) return this
    val p = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { p.animateTo(1f, tween(ms)) }
    val dist = with(LocalDensity.current) { 24.dp.toPx() }
    return this.graphicsLayer {
        alpha = p.value
        if (fromBelow) translationY = (1f - p.value) * size.height * .35f else translationX = (1f - p.value) * dist
    }
}
