package app.gagachat.feature.groups

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gagachat.core.model.CircleTool
import app.gagachat.core.model.CircleType
import app.gagachat.core.model.Friend
import app.gagachat.core.model.Group
import app.gagachat.core.model.GroupMember
import app.gagachat.core.model.GroupPermission
import app.gagachat.core.model.GroupPrivacy
import app.gagachat.core.model.GroupRole
import app.gagachat.core.model.GroupSettings
import app.gagachat.core.model.MemberVisibility
import app.gagachat.core.ui.component.GagaAvatar
import app.gagachat.core.ui.component.GagaAvatarPicker
import app.gagachat.core.ui.component.GagaListRow
import app.gagachat.core.ui.component.GagaScaffold
import app.gagachat.core.ui.component.GagaSearchBar
import app.gagachat.core.ui.component.GagaSectionHeader
import app.gagachat.core.ui.component.GagaTextField
import app.gagachat.core.ui.state.GagaStateHost
import app.gagachat.core.ui.state.dataOrNull
import app.gagachat.core.ui.theme.GagaDimens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Group hub (Group Spec §19).
 *
 * The existing flat "Group info" screen is upgraded in place into a tabbed hub:
 * Overview · Members · Workspace · Media · Settings. The group chat itself is
 * untouched — this screen only organises the surrounding group features. Every
 * write goes through [GroupInfoViewModel] to the real Supabase RPCs.
 */
@Composable
fun GroupInfoScreen(
    onLeft: () -> Unit,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit = {},
    onMessageMember: (String) -> Unit = {},
    onStartCall: ((Boolean) -> Unit)? = null,
    viewModel: GroupInfoViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val me = viewModel.currentUserId
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(GroupTab.OVERVIEW) }
    var showEdit by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showInvite by remember { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<GroupMember?>(null) }
    var editing by remember { mutableStateOf<SettingKind?>(null) }
    var textEdit by remember { mutableStateOf<TextEditKind?>(null) }

    LaunchedEffect(action.errorMessage) {
        action.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
    }
    LaunchedEffect(action.noticeMessage) {
        action.noticeMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
    }

    val group = state.dataOrNull()
    val isAdmin = group?.members?.firstOrNull { it.userId == me }?.isAdmin == true

    GagaScaffold(
        title = "Group info",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            if (isAdmin) {
                GroupOverflowMenu(
                    onEdit = { showEdit = true },
                    onDelete = { showDeleteConfirm = true },
                )
            }
        },
    ) { padding ->
        GagaStateHost(
            state = state,
            modifier = Modifier.fillMaxSize().padding(padding),
            onRetry = viewModel::refresh,
        ) { group ->
            val settings = settingsState ?: GroupSettings(groupId = group.id)
            val myRole = group.members.firstOrNull { it.userId == me }?.role ?: GroupRole.MEMBER
            val canManage = myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN
            val memberIds = group.members.map { it.userId }.toSet()
            val addable = friends.filter { it.user.id !in memberIds }

            Column(modifier = Modifier.fillMaxSize()) {
                GroupTabRow(selected = tab, onSelect = { tab = it })
                when (tab) {
                    GroupTab.OVERVIEW -> OverviewTab(
                        group = group,
                        settings = settings,
                        isAdmin = canManage,
                        onChat = { onOpenChat(group.id) },
                        onCall = { startCall(scope, snackbarHostState, onStartCall, video = false) },
                        onVideo = { startCall(scope, snackbarHostState, onStartCall, video = true) },
                        onInvite = { showInvite = true },
                        onEdit = { showEdit = true },
                        onSeeMembers = { tab = GroupTab.MEMBERS },
                        onSeeWorkspace = { tab = GroupTab.WORKSPACE },
                        onTool = { tab = GroupTab.WORKSPACE },
                    )
                    GroupTab.MEMBERS -> MembersTab(
                        group = group,
                        me = me,
                        canManage = canManage,
                        addable = addable,
                        onAdd = { viewModel.addMembers(listOf(it)) },
                        onMemberClick = { selectedMember = it },
                    )
                    GroupTab.WORKSPACE -> WorkspaceTab(
                        group = group,
                        onTool = { tool ->
                            scope.launch {
                                snackbarHostState.showSnackbar("$tool opens in the group chat")
                            }
                        },
                    )
                    GroupTab.MEDIA -> MediaTab()
                    GroupTab.SETTINGS -> SettingsTab(
                        group = group,
                        settings = settings,
                        canManage = canManage,
                        onEditSetting = { editing = it },
                        onEditText = { textEdit = it },
                        onToggleJoinApproval = {
                            viewModel.updateSettings(
                                settings.copy(joinApproval = it),
                                notice = if (it) "Join requests require approval" else "Anyone with a link can join",
                            )
                        },
                        onToggleAnnouncements = {
                            viewModel.updateSettings(
                                settings.copy(announcementOnly = it),
                                notice = if (it) "Only admins can post" else "Everyone can post",
                            )
                        },
                        onOpenInvite = { showInvite = true },
                        onRotateInvite = viewModel::rotateInvite,
                        onRevokeInvite = viewModel::revokeInvite,
                        onLeave = { viewModel.leave(onLeft) },
                        onDelete = { showDeleteConfirm = true },
                    )
                }
            }
        }
    }

    if (showEdit && group != null) {
        EditGroupDialog(
            group = group,
            isSaving = action.isBusy,
            isUploadingAvatar = action.isUploadingAvatar,
            onDismiss = { showEdit = false },
            onPickAvatar = { uri, onUploaded -> viewModel.uploadAvatar(uri, onUploaded) },
            onSave = { name, description, avatar, circleType ->
                viewModel.updateGroup(name, description, avatar, circleType) { showEdit = false }
            },
        )
    }

    if (showInvite && group != null) {
        GroupInviteDialog(
            groupName = group.name,
            settings = settingsState ?: GroupSettings(groupId = group.id),
            isAdmin = isAdmin,
            onRotate = viewModel::rotateInvite,
            onRevoke = viewModel::revokeInvite,
            onDismiss = { showInvite = false },
        )
    }

    selectedMember?.let { member ->
        GroupMemberActionDialog(
            member = member,
            isOwner = isAdmin && group?.members?.firstOrNull { it.userId == me }?.role == GroupRole.OWNER,
            isMe = member.userId == me,
            canManage = isAdmin,
            onMessage = {
                selectedMember = null
                onMessageMember(member.userId)
            },
            onToggleRole = {
                selectedMember = null
                viewModel.setMemberRole(
                    member.userId,
                    if (member.role == GroupRole.ADMIN) GroupRole.MEMBER else GroupRole.ADMIN,
                )
            },
            onRemove = {
                selectedMember = null
                viewModel.removeMember(member.userId)
            },
            onDismiss = { selectedMember = null },
        )
    }

    val currentSettings = settingsState
    if (currentSettings != null) {
        editing?.let { kind ->
            SettingOptionDialog(
                kind = kind,
                settings = currentSettings,
                onApply = { updated, notice ->
                    viewModel.updateSettings(updated, notice)
                    editing = null
                },
                onDismiss = { editing = null },
            )
        }
        textEdit?.let { kind ->
            TextEditDialog(
                kind = kind,
                settings = currentSettings,
                onSave = { updated, notice ->
                    viewModel.updateSettings(updated, notice)
                    textEdit = null
                },
                onDismiss = { textEdit = null },
            )
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete group?") },
            text = { Text("This removes the group for everyone. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.delete(onLeft)
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

/* ------------------------------------------------------------------ */
/* Overview                                                            */
/* ------------------------------------------------------------------ */

@Composable
private fun OverviewTab(
    group: Group,
    settings: GroupSettings,
    isAdmin: Boolean,
    onChat: () -> Unit,
    onCall: () -> Unit,
    onVideo: () -> Unit,
    onInvite: () -> Unit,
    onEdit: () -> Unit,
    onSeeMembers: () -> Unit,
    onSeeWorkspace: () -> Unit,
    onTool: (String) -> Unit,
) {
    val adminCount = group.members.count { it.isAdmin }
    val tools = group.circleType.tools

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = GagaDimens.space24),
    ) {
        item {
            GroupHeroCard(
                group = group,
                settings = settings,
                isAdmin = isAdmin,
                onChat = onChat,
                onCall = onCall,
                onVideo = onVideo,
                onInvite = onInvite,
                onEdit = onEdit,
            )
        }
        item {
            GroupStatStrip(
                stats = listOf(
                    group.memberCount.toString() to "Members",
                    adminCount.toString() to "Admins",
                    tools.size.toString() to "Tools",
                ),
            )
        }
        item {
            GroupCard(title = "About", icon = Icons.Filled.Info) {
                Text(
                    text = group.description?.takeIf { it.isNotBlank() }
                        ?: "No description yet. Add one so new members know what this group is for.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(GagaDimens.space12))
                Row(horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8)) {
                    GroupMetaPill(Icons.Filled.Groups, "${group.circleType.label} circle")
                    GroupMetaPill(Icons.Filled.Lock, settings.privacy.label)
                }
                if (settings.tags.isNotEmpty()) {
                    Spacer(Modifier.height(GagaDimens.space12))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(GagaDimens.space6),
                    ) {
                        settings.tags.forEach { tag ->
                            GroupMetaPill(Icons.Filled.Tag, tag)
                        }
                    }
                }
            }
        }
        if (!settings.welcomeMessage.isNullOrBlank() || !settings.rules.isNullOrBlank()) {
            item {
                GroupCard(title = "House rules", icon = Icons.Filled.Shield) {
                    settings.welcomeMessage?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(GagaDimens.space8))
                    }
                    settings.rules?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item {
            HubSectionTitle("Circle tools", actionLabel = "Open", onAction = onSeeWorkspace)
        }
        item {
            GroupToolGrid(
                tools = tools.take(4).map { it.icon() to it.label },
                onTool = onTool,
            )
        }
        item {
            HubSectionTitle("Members", actionLabel = "See all", onAction = onSeeMembers)
        }
        item {
            GroupCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GroupAvatarStack(members = group.members, max = 5, size = 34)
                    Spacer(Modifier.width(GagaDimens.space12))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${group.memberCount} " +
                                if (group.memberCount == 1) "member" else "members",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = if (adminCount > 0) {
                                "$adminCount admin" + if (adminCount == 1) "" else "s"
                            } else {
                                "No admins yet"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(GagaDimens.space8)) }
    }
}

/* ------------------------------------------------------------------ */
/* Members                                                             */
/* ------------------------------------------------------------------ */

private enum class MemberFilter(val label: String) {
    ALL("All"),
    ADMINS("Admins"),
    MEMBERS("Members"),
}

@Composable
private fun MembersTab(
    group: Group,
    me: String,
    canManage: Boolean,
    addable: List<Friend>,
    onAdd: (String) -> Unit,
    onMemberClick: (GroupMember) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(MemberFilter.ALL) }

    val visible = remember(group.members, query, filter) {
        group.members
            .filter { member ->
                when (filter) {
                    MemberFilter.ALL -> true
                    MemberFilter.ADMINS -> member.isAdmin
                    MemberFilter.MEMBERS -> !member.isAdmin
                }
            }
            .filter { member ->
                query.isBlank() ||
                    (member.displayName ?: "").contains(query, ignoreCase = true) ||
                    (if (member.userId == me) "you" else "").contains(query, ignoreCase = true)
            }
            .sortedWith(compareByDescending<GroupMember> { it.role.ordinal }.thenBy { it.displayName })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = GagaDimens.space24),
    ) {
        item {
            GagaSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search members",
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = GagaDimens.space12, vertical = GagaDimens.space8),
                horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
            ) {
                MemberFilter.entries.forEach { option ->
                    val count = when (option) {
                        MemberFilter.ALL -> group.members.size
                        MemberFilter.ADMINS -> group.members.count { it.isAdmin }
                        MemberFilter.MEMBERS -> group.members.count { !it.isAdmin }
                    }
                    GroupFilterChip(
                        label = option.label,
                        selected = filter == option,
                        onClick = { filter = option },
                        count = count,
                    )
                }
            }
        }
        if (visible.isEmpty()) {
            item {
                GroupEmptyCard(
                    icon = Icons.Filled.Search,
                    title = "No members found",
                    body = "Try a different name or filter.",
                )
            }
        } else {
            items(visible, key = { it.id }) { member ->
                val isMe = member.userId == me
                GagaListRow(
                    title = member.displayName ?: if (isMe) "You" else "Member",
                    subtitle = when {
                        isMe -> "You · ${member.role.display()}"
                        else -> member.role.display()
                    },
                    avatar = { GagaAvatar(imageUrl = member.avatar, name = member.displayName) },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GroupRoleBadge(member.role)
                            IconButton(onClick = { onMemberClick(member) }) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "Member actions",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    onClick = { onMemberClick(member) },
                )
            }
        }

        if (canManage && addable.isNotEmpty()) {
            item { GagaSectionHeader("Add members") }
            items(addable, key = { it.user.id }) { friend ->
                GagaListRow(
                    title = friend.user.displayLabel,
                    subtitle = friend.user.username?.let { "@$it" },
                    avatar = { GagaAvatar(imageUrl = friend.user.avatar, name = friend.user.displayLabel) },
                    trailing = {
                        IconButton(onClick = { onAdd(friend.user.id) }) {
                            Icon(
                                Icons.Filled.PersonAdd,
                                contentDescription = "Add member",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                )
            }
        }
        item { Spacer(Modifier.height(GagaDimens.space8)) }
    }
}

/* ------------------------------------------------------------------ */
/* Workspace                                                           */
/* ------------------------------------------------------------------ */

@Composable
private fun WorkspaceTab(
    group: Group,
    onTool: (String) -> Unit,
) {
    val tools = group.circleType.tools
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = GagaDimens.space24),
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space12)) {
                Text(
                    text = "${group.circleType.label} workspace",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Structured tools that live around this group chat. Anything you create here is shared with the whole group.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            GroupToolGrid(
                tools = tools.map { it.icon() to it.label },
                onTool = onTool,
            )
        }
        item {
            GroupEmptyCard(
                icon = Icons.Filled.TaskAlt,
                title = "Nothing pinned yet",
                body = "Create a task, event or poll from the chat's + menu and it will show up here for everyone.",
                actionLabel = "Open chat",
                onAction = { onTool("Chat") },
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Media                                                               */
/* ------------------------------------------------------------------ */

private enum class MediaFilter(val label: String) {
    PHOTOS("Photos"),
    FILES("Files"),
    LINKS("Links"),
}

@Composable
private fun MediaTab() {
    var filter by remember { mutableStateOf(MediaFilter.PHOTOS) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = GagaDimens.space24),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = GagaDimens.space12, vertical = GagaDimens.space8),
                horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
            ) {
                MediaFilter.entries.forEach { option ->
                    GroupFilterChip(
                        label = option.label,
                        selected = filter == option,
                        onClick = { filter = option },
                    )
                }
            }
        }
        item {
            GroupCard(title = "Shared media", icon = Icons.Filled.Storage) {
                Text(
                    text = "0 files · 0 B",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(GagaDimens.space8))
                LinearProgressIndicator(
                    progress = { 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(GagaDimens.space8))
                Text(
                    text = "Photos, videos, documents and links shared in this group are collected here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            GroupEmptyCard(
                icon = when (filter) {
                    MediaFilter.PHOTOS -> Icons.Filled.Image
                    MediaFilter.FILES -> Icons.Filled.Folder
                    MediaFilter.LINKS -> Icons.Filled.Link
                },
                title = "No ${filter.label.lowercase()} yet",
                body = "Share something in the group chat and it will appear in this library.",
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Settings                                                            */
/* ------------------------------------------------------------------ */

@Composable
private fun SettingsTab(
    group: Group,
    settings: GroupSettings,
    canManage: Boolean,
    onEditSetting: (SettingKind) -> Unit,
    onEditText: (TextEditKind) -> Unit,
    onToggleJoinApproval: (Boolean) -> Unit,
    onToggleAnnouncements: (Boolean) -> Unit,
    onOpenInvite: () -> Unit,
    onRotateInvite: () -> Unit,
    onRevokeInvite: () -> Unit,
    onLeave: () -> Unit,
    onDelete: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = GagaDimens.space24),
    ) {
        item { HubSectionTitle("Privacy & access") }
        item {
            GroupCard {
                GroupSettingRow(
                    title = "Group privacy",
                    value = settings.privacy.label,
                    icon = settings.privacy.icon,
                    subtitle = settings.privacy.description,
                    enabled = canManage,
                    onClick = { onEditSetting(SettingKind.PRIVACY) },
                )
                GroupToggleRow(
                    title = "Approve join requests",
                    subtitle = "Admins review people before they enter.",
                    checked = settings.joinApproval,
                    enabled = canManage,
                    onCheckedChange = onToggleJoinApproval,
                )
                GroupSettingRow(
                    title = "Who can see members",
                    value = settings.memberVisibility.shortLabel,
                    icon = Icons.Filled.Visibility,
                    enabled = canManage,
                    onClick = { onEditSetting(SettingKind.VISIBILITY) },
                )
            }
        }

        item { HubSectionTitle("Permissions") }
        item {
            GroupCard {
                GroupSettingRow(
                    title = "Send messages",
                    value = settings.whoCanSend.shortLabel,
                    icon = Icons.Filled.Chat,
                    enabled = canManage,
                    onClick = { onEditSetting(SettingKind.WHO_SEND) },
                )
                GroupSettingRow(
                    title = "Add members",
                    value = settings.whoCanAddMembers.shortLabel,
                    icon = Icons.Filled.PersonAdd,
                    enabled = canManage,
                    onClick = { onEditSetting(SettingKind.WHO_ADD) },
                )
                GroupSettingRow(
                    title = "Edit group info",
                    value = settings.whoCanEditInfo.shortLabel,
                    icon = Icons.Filled.Edit,
                    enabled = canManage,
                    onClick = { onEditSetting(SettingKind.WHO_EDIT) },
                )
                GroupSettingRow(
                    title = "Start calls",
                    value = settings.whoCanStartCalls.shortLabel,
                    icon = Icons.Filled.AdminPanelSettings,
                    enabled = canManage,
                    onClick = { onEditSetting(SettingKind.WHO_CALL) },
                )
            }
        }

        item { HubSectionTitle("Messaging") }
        item {
            GroupCard {
                GroupToggleRow(
                    title = "Announcement mode",
                    subtitle = "Only admins can post; everyone can react.",
                    checked = settings.announcementOnly,
                    enabled = canManage,
                    onCheckedChange = onToggleAnnouncements,
                )
                GroupSettingRow(
                    title = "Disappearing messages",
                    value = settings.disappearingLabel,
                    icon = Icons.Filled.Timer,
                    enabled = canManage,
                    onClick = { onEditSetting(SettingKind.DISAPPEARING) },
                )
                GroupSettingRow(
                    title = "Welcome message",
                    value = if (settings.welcomeMessage.isNullOrBlank()) "Add" else "Edit",
                    icon = Icons.Filled.Campaign,
                    subtitle = settings.welcomeMessage?.takeIf { it.isNotBlank() },
                    enabled = canManage,
                    onClick = { onEditText(TextEditKind.WELCOME) },
                )
                GroupSettingRow(
                    title = "Group rules",
                    value = if (settings.rules.isNullOrBlank()) "Add" else "Edit",
                    icon = Icons.Filled.Article,
                    subtitle = settings.rules?.takeIf { it.isNotBlank() },
                    enabled = canManage,
                    onClick = { onEditText(TextEditKind.RULES) },
                )
            }
        }

        item { HubSectionTitle("Invitations") }
        item {
            GroupCard(title = "Invite link", icon = Icons.Filled.QrCode2) {
                val link = settings.inviteLink
                Text(
                    text = link ?: "No active invite link",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (settings.inviteExpiresAt != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Expires ${settings.inviteExpiresAt}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(GagaDimens.space12))
                Row(horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8)) {
                    TextButton(onClick = onOpenInvite) {
                        Text(if (link == null) "Create invite" else "Show QR")
                    }
                    if (canManage) {
                        TextButton(onClick = onRotateInvite) { Text("New link") }
                        if (link != null) {
                            TextButton(onClick = onRevokeInvite) {
                                Text("Revoke", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        item { HubSectionTitle("Danger zone") }
        item {
            GroupCard {
                GroupSettingRow(
                    title = "Leave group",
                    value = "",
                    icon = Icons.Filled.Logout,
                    subtitle = "You can rejoin later if you are invited.",
                    onClick = onLeave,
                )
                if (canManage) {
                    GroupSettingRow(
                        title = "Delete group",
                        value = "",
                        icon = Icons.Filled.DeleteForever,
                        subtitle = "Permanently removes the group for everyone.",
                        onClick = onDelete,
                    )
                }
            }
        }
        item { Spacer(Modifier.height(GagaDimens.space8)) }
    }
}

/* ------------------------------------------------------------------ */
/* Setting dialogs                                                     */
/* ------------------------------------------------------------------ */

private enum class SettingKind { PRIVACY, VISIBILITY, WHO_SEND, WHO_ADD, WHO_EDIT, WHO_CALL, DISAPPEARING }
private enum class TextEditKind { WELCOME, RULES }

@Composable
private fun SettingOptionDialog(
    kind: SettingKind,
    settings: GroupSettings,
    onApply: (GroupSettings, String) -> Unit,
    onDismiss: () -> Unit,
) {
    when (kind) {
        SettingKind.PRIVACY -> GroupOptionDialog(
            title = "Group privacy",
            options = GroupPrivacy.entries,
            selected = settings.privacy,
            label = { it.label },
            description = { it.description },
            onSelect = { onApply(settings.copy(privacy = it), "Privacy updated") },
            onDismiss = onDismiss,
        )
        SettingKind.VISIBILITY -> GroupOptionDialog(
            title = "Who can see members",
            options = MemberVisibility.entries,
            selected = settings.memberVisibility,
            label = { it.label },
            onSelect = { onApply(settings.copy(memberVisibility = it), "Member visibility updated") },
            onDismiss = onDismiss,
        )
        SettingKind.WHO_SEND -> GroupOptionDialog(
            title = "Who can send messages",
            options = GroupPermission.entries,
            selected = settings.whoCanSend,
            label = { it.label },
            onSelect = { onApply(settings.copy(whoCanSend = it), "Messaging permission updated") },
            onDismiss = onDismiss,
        )
        SettingKind.WHO_ADD -> GroupOptionDialog(
            title = "Who can add members",
            options = GroupPermission.entries,
            selected = settings.whoCanAddMembers,
            label = { it.label },
            onSelect = { onApply(settings.copy(whoCanAddMembers = it), "Permission updated") },
            onDismiss = onDismiss,
        )
        SettingKind.WHO_EDIT -> GroupOptionDialog(
            title = "Who can edit group info",
            options = GroupPermission.entries,
            selected = settings.whoCanEditInfo,
            label = { it.label },
            onSelect = { onApply(settings.copy(whoCanEditInfo = it), "Permission updated") },
            onDismiss = onDismiss,
        )
        SettingKind.WHO_CALL -> GroupOptionDialog(
            title = "Who can start calls",
            options = GroupPermission.entries,
            selected = settings.whoCanStartCalls,
            label = { it.label },
            onSelect = { onApply(settings.copy(whoCanStartCalls = it), "Calling permission updated") },
            onDismiss = onDismiss,
        )
        SettingKind.DISAPPEARING -> GroupOptionDialog(
            title = "Disappearing messages",
            options = DisappearingChoices,
            selected = settings.disappearingSeconds,
            label = { disappearingLabel(it) },
            description = {
                if (it == 0) "Messages stay in the group until deleted."
                else "New messages disappear after this window."
            },
            onSelect = { onApply(settings.copy(disappearingSeconds = it), "Retention updated") },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun TextEditDialog(
    kind: TextEditKind,
    settings: GroupSettings,
    onSave: (GroupSettings, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isWelcome = kind == TextEditKind.WELCOME
    var text by remember {
        mutableStateOf(if (isWelcome) settings.welcomeMessage.orEmpty() else settings.rules.orEmpty())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isWelcome) "Welcome message" else "Group rules") },
        text = {
            Column {
                Text(
                    text = if (isWelcome) {
                        "Shown to new members when they join."
                    } else {
                        "A short code of conduct for this group."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(GagaDimens.space12))
                GagaTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = if (isWelcome) "Welcome message" else "Rules",
                    singleLine = false,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val updated = if (isWelcome) {
                    settings.copy(welcomeMessage = text.trim().takeIf { it.isNotBlank() })
                } else {
                    settings.copy(rules = text.trim().takeIf { it.isNotBlank() })
                }
                onSave(updated, if (isWelcome) "Welcome message saved" else "Rules saved")
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/* ------------------------------------------------------------------ */
/* Small helpers                                                       */
/* ------------------------------------------------------------------ */

@Composable
private fun HubSectionTitle(
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = GagaDimens.space16,
                end = GagaDimens.space16,
                top = GagaDimens.space12,
                bottom = 2.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun GroupMetaPill(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.height(14.dp).width(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun GroupRole.display(): String = when (this) {
    GroupRole.OWNER -> "Owner"
    GroupRole.ADMIN -> "Admin"
    GroupRole.MEMBER -> "Member"
}

/** Maps a circle tool to the closest Material icon. */
private fun CircleTool.icon(): ImageVector = when (this) {
    CircleTool.TASKS -> Icons.Filled.Checklist
    CircleTool.ASSIGNMENTS -> Icons.Filled.Description
    CircleTool.EVENTS -> Icons.Filled.Event
    CircleTool.REMINDERS -> Icons.Filled.Notifications
    CircleTool.POLLS -> Icons.Filled.Poll
    CircleTool.SHARED_LIST -> Icons.Filled.ListAlt
    CircleTool.SPLIT_BILL -> Icons.Filled.Payments
    CircleTool.LIVE_LOCATION -> Icons.Filled.LocationOn
    CircleTool.SAFE_CHECK_IN -> Icons.Filled.Shield
    CircleTool.NOTES -> Icons.Filled.Notes
    CircleTool.TRANSLATE -> Icons.Filled.Translate
}

private fun startCall(
    scope: CoroutineScope,
    snackbar: SnackbarHostState,
    onStartCall: ((Boolean) -> Unit)?,
    video: Boolean,
) {
    if (onStartCall != null) {
        onStartCall(video)
    } else {
        scope.launch {
            snackbar.showSnackbar(
                if (video) "Group video calling isn't enabled in this build yet."
                else "Group voice calling isn't enabled in this build yet.",
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Existing edit / overflow flows                                      */
/* ------------------------------------------------------------------ */

@Composable
private fun GroupOverflowMenu(
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }) {
        Icon(Icons.Filled.MoreVert, contentDescription = "More")
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = { Text("Edit group") },
            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
            onClick = { expanded = false; onEdit() },
        )
        DropdownMenuItem(
            text = { Text("Delete group") },
            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
            onClick = { expanded = false; onDelete() },
        )
    }
}

@Composable
private fun EditGroupDialog(
    group: Group,
    isSaving: Boolean,
    isUploadingAvatar: Boolean,
    onDismiss: () -> Unit,
    onPickAvatar: (Uri, (String) -> Unit) -> Unit,
    onSave: (name: String, description: String?, avatar: String?, circleType: CircleType) -> Unit,
) {
    var name by remember { mutableStateOf(group.name) }
    var description by remember { mutableStateOf(group.description.orEmpty()) }
    var avatar by remember { mutableStateOf(group.avatar) }
    var circleType by remember { mutableStateOf(group.circleType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit group") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GagaAvatarPicker(
                    imageUrl = avatar,
                    name = name,
                    isUploading = isUploadingAvatar,
                    onImagePicked = { uri -> onPickAvatar(uri) { url -> avatar = url } },
                )
                Spacer(Modifier.height(GagaDimens.space16))
                GagaTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Group name",
                )
                Spacer(Modifier.height(GagaDimens.space12))
                GagaTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Description",
                    singleLine = false,
                )
                Spacer(Modifier.height(GagaDimens.space12))
                Text(
                    text = "Circle type",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
                ) {
                    CircleType.entries.forEach { type ->
                        FilterChip(
                            selected = circleType == type,
                            onClick = { circleType = type },
                            label = { Text(type.label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, description, avatar, circleType) },
                enabled = !isSaving && name.isNotBlank(),
            ) {
                Text(if (isSaving) "Saving…" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
