package app.gagachat.core.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One entrance, no loop or startup delay. Compose honors the system animation scale. */
@Composable
fun GagaAnimatedLogo(modifier: Modifier = Modifier, size: Dp = 96.dp, elevation: Dp = 8.dp) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val progress by animateFloatAsState(if (entered) 1f else 0f,
        animationSpec = tween(760, easing = FastOutSlowInEasing), label = "GaGa brand entrance")
    val brand = MaterialTheme.colorScheme.primary
    Box(modifier.size(size + 24.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawArc(brand.copy(alpha = (1f - progress) * 0.65f), startAngle = -90f,
                sweepAngle = progress * 360f, useCenter = false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        GagaLogo(size = size, elevation = elevation,
            modifier = Modifier.scale(0.86f + 0.14f * progress).alpha(progress))
    }
}
