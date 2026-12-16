package app.tachiredo.desktop

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Grey cover shapes that breathe while a page loads, in place of a spinner on an empty screen. */
@Composable
internal fun Skeleton() {
    val pulse by rememberInfiniteTransition().animateFloat(0.35f, 0.85f, infiniteRepeatable(tween(800), RepeatMode.Reverse))
    Column(Modifier.fillMaxSize().padding(24.dp).graphicsLayer { alpha = pulse }, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                repeat(6) {
                    Box(Modifier.weight(1f).aspectRatio(2f / 3f).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(18.dp)))
                }
            }
        }
    }
}
