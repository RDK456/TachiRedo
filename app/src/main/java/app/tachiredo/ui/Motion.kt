package app.tachiredo.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** What a cover needs to glide from one screen into the next. */
@OptIn(ExperimentalSharedTransitionApi::class)
class SharedScopes(val transition: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

val LocalSharedScopes = compositionLocalOf<SharedScopes?> { null }

/** Which row the last tapped cover sits in: the same title can be on screen twice, and only one may fly. */
object SharedCover {
    var from by mutableStateOf("")
}

/** [row] names the list the cover is in; an empty one is the cover it lands on. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedCover(cover: Any?, row: String?): Modifier {
    val scopes = LocalSharedScopes.current ?: return this
    if (row == null || cover !is String || (row.isNotEmpty() && row != SharedCover.from)) return this
    return with(scopes.transition) {
        sharedElement(rememberSharedContentState(cover), scopes.visibility)
    }
}

/** Gives under the finger and springs back. */
@Composable
fun Modifier.pressBounce(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.94f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Floats up into place the first time it is shown, one after another by [index]. */
@Composable
fun Modifier.riseIn(index: Int): Modifier {
    var risen by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (risen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (risen) return@LaunchedEffect
        delay(index * 80L)
        progress.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow))
        risen = true
    }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 48.dp.toPx()
    }
}

/** Off when the phone's animations are, so nothing moves by itself then. */
fun Context.animationsOn() = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
