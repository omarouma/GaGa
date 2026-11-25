package app.gagachat.feature.groups

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gagachat.core.model.Group
import app.gagachat.core.model.GroupMember
import app.gagachat.core.model.GroupPermission
import app.gagachat.core.model.GroupPrivacy
import app.gagachat.core.model.GroupRole
import app.gagachat.core.model.GroupSettings
import app.gagachat.core.model.MemberVisibility
import app.gagachat.core.ui.component.GagaAvatar
import app.gagachat.core.ui.component.GagaQrCode
import app.gagachat.core.ui.theme.GagaDimens
import app.gagachat.core.ui.theme.GagaGreen

/**
 * Shared building blocks for the group hub (Group Spec §19).
 *
 * These are intentionally built from the same tokens as the rest of GaGa
 * (`GagaDimens`, `MaterialTheme.colorScheme`, 20–24dp rounded surfaces) so the
 * new group surfaces look like the existing app rather than a separate product.
 */

/** Tabs of the group hub, in the order defined by the group spec. */
enum class GroupTab(val label: String) {
    OVERVIEW("Overview"),
    MEMBERS("Members"),
    WORKSPACE("Workspace"),
    MEDIA("Media"),
    SETTINGS("Settings"),
}

@Composable
fun GroupTabRow(
    selected: GroupTab,
    onSelect: (GroupTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    ScrollableTabRow(
        selectedTabIndex = selected.ordinal,
        modifier = modifier.fillMaxWidth(),
        edgePadding = GagaDimens.space12,
        containerColor = MaterialTheme.colorScheme.background,
        divider = {},
    ) {
        GroupTab.entries.forEach { tab ->
            Tab(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                text = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected == tab) FontWeight.SemiBold else FontWeight.Medium,
                    )
                },
            )
        }
    }
}

/**
 * Hero card: identity, purpose, privacy and the four actions a member actually
 * needs on arrival (chat, voice, video, invite).
 */
@Composable
fun GroupHeroCard(
    group: Group,
    settings: GroupSettings,
    isAdmin: Boolean,
    onChat: () -> Unit,
    onCall: () -> Unit,
    onVideo: () -> Unit,
    onInvite: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = GagaDimens.space12, vertical = GagaDimens.space8),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(GagaDimens.space16)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GagaAvatar(imageUrl = group.avatar, name = group.name, size = 64.dp)
                Spacer(Modifier.width(GagaDimens.space12))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${group.circleType.label} circle · ${group.memberCount} " +
                            if (group.memberCount == 1) "member" else "members",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(GagaDimens.space6))
                    Row(horizontalArrangement = Arrangement.spacedBy(GagaDimens.space6)) {
                        GroupPill(text = settings.privacy.label, icon = Icons.Filled.Lock)
                        if (settings.announcementOnly) {
                            GroupPill(text = "Announcements")
                        }
                        if (settings.disappearingSeconds > 0) {
                            GroupPill(text = settings.disappearingLabel)
                        }
                    }
                }
                if (isAdmin) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onEdit),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "Group options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(GagaDimens.space16))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                GroupQuickAction(Icons.Filled.Groups, "Chat", onChat)
                GroupQuickAction(Icons.Filled.Call, "Voice", onCall)
                GroupQuickAction(Icons.Filled.Videocam, "Video", onVideo)
                GroupQuickAction(Icons.Filled.QrCode2, "Invite", onInvite)
            }
        }
    }
}

@Composable
private fun GroupPill(text: String, icon: ImageVector? = null) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun GroupQuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Rounded white card used for every hub section. */
@Composable
fun GroupCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(GagaDimens.space16),
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = GagaDimens.space12, vertical = GagaDimens.space6),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(contentPadding)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(GagaDimens.space8))
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (actionLabel != null && onAction != null) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onAction)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.height(GagaDimens.space12))
            }
            content()
        }
    }
}

/** Compact four-up metric strip (members / active / tasks / files). */
@Composable
fun GroupStatStrip(
    stats: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = GagaDimens.space12, vertical = GagaDimens.space6),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(vertical = GagaDimens.space12),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            stats.forEach { (value, label) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun GroupRoleBadge(role: GroupRole, modifier: Modifier = Modifier) {
    val (bg, fg, label) = when (role) {
        GroupRole.OWNER -> Triple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.onPrimary,
            "Owner",
        )
        GroupRole.ADMIN -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            "Admin",
        )
        GroupRole.MEMBER -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Member",
        )
    }
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = bg) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** Settings row with a current value and a chevron. */
@Composable
fun GroupSettingRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(GagaDimens.space12))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun GroupToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** Empty-state card with an optional call to action. */
@Composable
fun GroupEmptyCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = GagaDimens.space12, vertical = GagaDimens.space6),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(GagaDimens.space24),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.height(GagaDimens.space12))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(GagaDimens.space4))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(GagaDimens.space8))
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Two-column tile grid for the circle's structured tools. */
@Composable
fun GroupToolGrid(
    tools: List<Pair<ImageVector, String>>,
    onTool: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = GagaDimens.space12)) {
        tools.chunked(2).forEach { rowTools ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
            ) {
                rowTools.forEach { (icon, label) ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onTool(label) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (rowTools.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Generic single-choice dialog used by privacy, permission and retention rows. */
@Composable
fun <T> GroupOptionDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    description: (T) -> String? = { null },
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    val isSelected = option == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else Color.Transparent,
                            )
                            .clickable { onSelect(option) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label(option),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            description(option)?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

/** Bottom-sheet style member actions, rendered as a dialog for consistency. */
@Composable
fun GroupMemberActionDialog(
    member: GroupMember,
    isOwner: Boolean,
    isMe: Boolean,
    onMessage: () -> Unit,
    onToggleRole: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    canManage: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GagaAvatar(imageUrl = member.avatar, name = member.displayName, size = 44.dp)
                Spacer(Modifier.width(GagaDimens.space12))
                Column {
                    Text(
                        text = member.displayName ?: "Member",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    GroupRoleBadge(member.role)
                }
            }
        },
        text = {
            Column {
                MemberActionRow(Icons.Filled.Groups, "Send message", onMessage)
                if (isOwner && canManage && !isMe && member.role != GroupRole.OWNER) {
                    MemberActionRow(
                        Icons.Filled.AdminPanelSettings,
                        if (member.role == GroupRole.ADMIN) "Remove admin rights" else "Make admin",
                        onToggleRole,
                    )
                }
                if (canManage && !isMe && member.role != GroupRole.OWNER) {
                    MemberActionRow(
                        Icons.Filled.PersonRemove,
                        "Remove from group",
                        onRemove,
                        danger = true,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun MemberActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(GagaDimens.space12))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Invite surface: QR code + share link + rotate/revoke controls. Uses the
 * persisted invite slug from `group_settings`, so the same link survives app
 * restarts and can be revoked server-side.
 */
@Composable
fun GroupInviteDialog(
    groupName: String,
    settings: GroupSettings,
    isAdmin: Boolean,
    onRotate: () -> Unit,
    onRevoke: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val link = settings.inviteLink

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Invite to $groupName") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (link != null) {
                    GagaQrCode(content = link, size = 180.dp)
                    Spacer(Modifier.height(GagaDimens.space12))
                    Text(
                        text = link,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(GagaDimens.space8))
                    Row(horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8)) {
                        InviteChip(Icons.Filled.ContentCopy, "Copy") {
                            clipboard.setText(AnnotatedString(link))
                        }
                        InviteChip(Icons.Filled.Share, "Share") {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Join $groupName on GaGa: $link")
                            }
                            context.startActivity(Intent.createChooser(send, "Share invite"))
                        }
                    }
                } else {
                    GroupEmptyCard(
                        icon = Icons.Filled.QrCode2,
                        title = "No active invite link",
                        body = if (isAdmin) {
                            "Create a link to let people request to join this group."
                        } else {
                            "Ask a group admin to create an invite link."
                        },
                    )
                }
                if (isAdmin) {
                    Spacer(Modifier.height(GagaDimens.space12))
                    HorizontalDivider()
                    Spacer(Modifier.height(GagaDimens.space8))
                    Row(horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8)) {
                        InviteChip(Icons.Filled.Share, if (link == null) "Create link" else "New link", onRotate)
                        if (link != null) InviteChip(Icons.Filled.Lock, "Revoke", onRevoke)
                    }
                    if (settings.inviteExpiresAt != null) {
                        Spacer(Modifier.height(GagaDimens.space8))
                        Text(
                            text = "Expires ${settings.inviteExpiresAt}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun InviteChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** Small outlined chip used for member filters. */
@Composable
fun GroupFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    count: Int? = null,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
        ),
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick),
    ) {
        Text(
            text = if (count != null) "$label · $count" else label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

/** Avatar stack used on group rows to show who is inside at a glance. */
@Composable
fun GroupAvatarStack(
    members: List<GroupMember>,
    modifier: Modifier = Modifier,
    max: Int = 3,
    size: Int = 22,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        members.take(max).forEachIndexed { index, member ->
            Box(
                modifier = Modifier
                    .padding(start = if (index == 0) 0.dp else (-8).dp)
                    .clip(CircleShape)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
            ) {
                GagaAvatar(
                    imageUrl = member.avatar,
                    name = member.displayName,
                    size = size.dp,
                )
            }
        }
        if (members.size > max) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = "+${members.size - max}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Convenience: privacy icon used in summary rows. */
val GroupPrivacy.icon: ImageVector
    get() = when (this) {
        GroupPrivacy.PRIVATE -> Icons.Filled.Lock
        GroupPrivacy.INVITE_ONLY -> Icons.Filled.QrCode2
        GroupPrivacy.PUBLIC -> Icons.Filled.Groups
    }

/** Convenience: short label for permission values in summary rows. */
val GroupPermission.shortLabel: String
    get() = if (this == GroupPermission.EVERYONE) "Everyone" else "Admins"

val MemberVisibility.shortLabel: String
    get() = if (this == MemberVisibility.MEMBERS) "Members" else "Admins"

/** Brand accent reused by the hub for emphasis without hard-coding colours. */
val GroupAccent: Color get() = GagaGreen

/** Label for retention options in the disappearing-messages picker. */
fun disappearingLabel(seconds: Int): String = when (seconds) {
    0 -> "Off"
    86_400 -> "24 hours"
    604_800 -> "7 days"
    2_592_000 -> "30 days"
    7_776_000 -> "90 days"
    else -> "${seconds / 3600} hours"
}

/** Retention choices offered in the UI (seconds). */
val DisappearingChoices = listOf(0, 86_400, 604_800, 2_592_000, 7_776_000)

/** Font size helper keeps long member subtitles readable on small screens. */
val GroupMetaSize = 12.sp
