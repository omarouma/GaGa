package app.gagachat.feature.chat.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.gagachat.core.ui.theme.ContextMenuSurface
import app.gagachat.core.ui.theme.ContextMenuContent
import app.gagachat.core.ui.theme.ContextMenuSecondary
import app.gagachat.core.ui.theme.ContextMenuDanger

internal data class MessageMenuPlacement(val offset: IntOffset, val above: Boolean)

/** Uses window coordinates and clamps the whole menu to the visible window. */
internal fun messageMenuPlacement(anchor: IntRect?, window: IntSize, menu: IntSize, margin: Int): MessageMenuPlacement {
    val maxX = (window.width - menu.width - margin).coerceAtLeast(0)
    val maxY = (window.height - menu.height - margin).coerceAtLeast(0)
    val minX = margin.coerceAtMost(maxX)
    val minY = margin.coerceAtMost(maxY)
    val x = ((anchor?.center?.x ?: (window.width / 2)) - menu.width / 2).coerceIn(minX, maxX)
    val aboveY = (anchor?.top ?: 0) - menu.height - margin
    val belowY = (anchor?.bottom ?: 0) + margin
    val above = anchor != null && aboveY >= minY
    val y = when {
        above -> aboveY
        anchor != null && belowY <= maxY -> belowY
        else -> (window.height - menu.height) / 2
    }.coerceIn(minY, maxY)
    return MessageMenuPlacement(IntOffset(x, y), above)
}

internal data class MessageMenuAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
internal fun MessageActionsPopup(anchor: Rect?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val margin = with(density) { 12.dp.roundToPx() }
    var above by remember { mutableStateOf(true) }
    val provider = remember(anchor, margin) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val bounds = anchor?.let { IntRect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
                val placement = messageMenuPlacement(bounds, windowSize, popupContentSize, margin)
                above = placement.above
                return placement.offset
            }
        }
    }
    Popup(popupPositionProvider = provider, onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true)) {
        val colors = darkColorScheme(
            surface = ContextMenuSurface, onSurface = ContextMenuContent,
            onSurfaceVariant = ContextMenuSecondary, primary = ContextMenuContent,
            error = ContextMenuDanger, outlineVariant = ContextMenuSecondary.copy(alpha = .25f),
        )
        MaterialTheme(colorScheme = colors) {
            Column(Modifier.width(minOf(420.dp, (configuration.screenWidthDp.dp - 24.dp).coerceAtLeast(1.dp)))) {
                if (!above) MenuPointer(up = true)
                Surface(color = ContextMenuSurface, contentColor = ContextMenuContent,
                    shape = RoundedCornerShape(14.dp), shadowElevation = 12.dp) {
                    Column(Modifier.heightIn(max = configuration.screenHeightDp.dp * .7f)
                        .verticalScroll(rememberScrollState()).padding(vertical = 8.dp), content = content)
                }
                if (above) MenuPointer(up = false)
            }
        }
    }
}

@Composable
private fun ColumnScope.MenuPointer(up: Boolean) {
    Canvas(Modifier.align(Alignment.CenterHorizontally).size(18.dp, 8.dp)) {
        drawPath(Path().apply {
            if (up) { moveTo(0f, size.height); lineTo(size.width / 2, 0f); lineTo(size.width, size.height) }
            else { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height) }
            close()
        }, ContextMenuSurface)
    }
}

@Composable
internal fun MessageActionGrid(actions: List<MessageMenuAction>) {
    val configuration = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale
    val columns = if (fontScale > 1.4f) 3 else if (configuration.screenWidthDp >= 430) 5 else 4
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        actions.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { action ->
                    Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = action.label, onClick = action.onClick)
                        .heightIn(min = 76.dp).padding(horizontal = 3.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(action.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                        Text(action.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
