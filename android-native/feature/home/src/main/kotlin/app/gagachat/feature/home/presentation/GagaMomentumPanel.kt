package app.gagachat.feature.home.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * GaGa's own workflow-oriented entry point, not a static WhatsApp-like inbox.
 *
 * Only cached, real user counts are displayed. No fake Today tasks, unread
 * messages or group activity is generated, and no network call is made merely
 * to paint the panel. All actions navigate to the existing real screens.
 */
@Composable
internal fun GagaMomentumPanel(
    unreadConversations: Int,
    circleConversations: Int,
    onSeeUnread: () -> Unit,
    onOpenToday: () -> Unit,
    onCreateTask: () -> Unit,
    onOpenCircles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    val palette = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 9.dp)
            .background(
                Brush.linearGradient(
                    listOf(palette.surfaceContainerHigh, palette.primaryContainer),
                ),
                shape = shape,
            )
            .border(BorderStroke(1.dp, palette.outlineVariant.copy(alpha = 0.55f)), shape)
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = palette.primary,
                contentColor = palette.onPrimary,
            ) {
                Icon(
                    Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.padding(10.dp).size(21.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "GAGA MOMENTUM",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.primary,
                )
                Text(
                    "Chat. Organize. Get things done.",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Text(
            momentumSummary(unreadConversations),
            color = palette.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onOpenToday,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Today", maxLines = 1)
            }
            OutlinedButton(
                onClick = onSeeUnread,
                enabled = unreadConversations > 0,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = palette.surface,
                ),
            ) {
                Icon(Icons.Outlined.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    if (unreadConversations > 0) "$unreadConversations to reply" else "All caught up",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                onClick = onCreateTask,
                shape = RoundedCornerShape(12.dp),
                color = palette.surface.copy(alpha = .90f),
                contentColor = palette.onSurface,
                border = BorderStroke(1.dp, palette.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.TaskAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New task", style = MaterialTheme.typography.labelLarge)
                }
            }
            Surface(
                onClick = onOpenCircles,
                shape = RoundedCornerShape(12.dp),
                color = palette.surface.copy(alpha = .90f),
                contentColor = palette.onSurface,
                border = BorderStroke(1.dp, palette.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Circles ($circleConversations)", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

/** Display copy is deterministic and computed only from the actual inbox. */
internal fun momentumSummary(unreadConversations: Int): String = when {
    unreadConversations <= 0 -> "You're caught up with chats. Plan something in Today."
    unreadConversations == 1 -> "1 conversation needs a reply. Keep your day moving."
    else -> "$unreadConversations conversations need replies. Keep your day moving."
}
