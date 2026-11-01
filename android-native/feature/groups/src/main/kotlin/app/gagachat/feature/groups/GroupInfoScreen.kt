package app.gagachat.feature.groups

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gagachat.core.model.CircleType
import app.gagachat.core.model.Group
import app.gagachat.core.model.GroupMember
import app.gagachat.core.model.GroupRole
import app.gagachat.core.ui.component.GagaAvatar
import app.gagachat.core.ui.component.GagaAvatarPicker
import app.gagachat.core.ui.component.GagaListRow
import app.gagachat.core.ui.component.GagaScaffold
import app.gagachat.core.ui.component.GagaSecondaryButton
import app.gagachat.core.ui.component.GagaSectionHeader
import app.gagachat.core.ui.component.GagaTextField
import app.gagachat.core.ui.state.GagaStateHost
import app.gagachat.core.ui.state.dataOrNull
import app.gagachat.core.ui.theme.GagaDimens

/** Group detail screen (Master Spec §C): members, add/remove, leave/delete/edit. */
@Composable
fun GroupInfoScreen(
    onLeft: () -> Unit,
    onBack: () -> Unit,
    viewModel: GroupInfoViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    val me = viewModel.currentUserId
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showEdit by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showInvite by remember { mutableStateOf(false) }
    var memberMenuFor by remember { mutableStateOf<String?>(null) }
    var transferTarget by remember { mutableStateOf<GroupMember?>(null) }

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
    val meRole = group?.members?.firstOrNull { it.userId == me }?.role
    val isAdmin = meRole == GroupRole.OWNER || meRole == GroupRole.ADMIN
    val isOwner = meRole == GroupRole.OWNER

    GagaScaffold(
        title = "Group info",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            if (isAdmin) {
                GroupOverflowMenu(
                    onEdit = { showEdit = true },
                    onInvite = { showInvite = true },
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
            val myRole = group.members.firstOrNull { it.userId == me }?.role
            val isAdmin = myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN
            val isOwner = myRole == GroupRole.OWNER
            val memberIds = group.members.map { it.userId }.toSet()
            val addable = friends.filter { !memberIds.contains(it.user.id) }

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item { GroupHeader(group) }
                item {
                    if (isAdmin) {
                        GagaSecondaryButton(
                            text = "Invite via link",
                            onClick = { showInvite = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = GagaDimens.space16),
                        )
                    }
                }
                item { GagaSectionHeader("Members (${group.memberCount})") }
                items(group.members, key = { it.id }) { member ->
                    GagaListRow(
                        title = member.displayName ?: if (member.userId == me) "You" else "Member",
                        subtitle = member.role.name.lowercase().replaceFirstChar { it.uppercase() },
                        avatar = { GagaAvatar(imageUrl = member.avatar, name = member.displayName) },
                        trailing = {
                            if (isAdmin && member.userId != me) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { viewModel.removeMember(member.userId) }) {
                                        Icon(
                                            Icons.Filled.PersonRemove,
                                            contentDescription = "Remove member",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Box {
                                        IconButton(onClick = { memberMenuFor = member.userId }) {
                                            Icon(
                                                Icons.Filled.MoreVert,
                                                contentDescription = "Member options",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = memberMenuFor == member.userId,
                                            onDismissRequest = { memberMenuFor = null },
                                        ) {
                                            if (member.role != GroupRole.OWNER) {
                                                if (member.role == GroupRole.MEMBER) {
                                                    DropdownMenuItem(
                                                        text = { Text("Make admin") },
                                                        onClick = {
                                                            memberMenuFor = null
                                                            viewModel.setMemberRole(member.userId, GroupRole.ADMIN)
                                                        },
                                                    )
                                                } else {
                                                    DropdownMenuItem(
                                                        text = { Text("Remove admin rights") },
                                                        onClick = {
                                                            memberMenuFor = null
                                                            viewModel.setMemberRole(member.userId, GroupRole.MEMBER)
                                                        },
                                                    )
                                                }
                                                if (isOwner) {
                                                    DropdownMenuItem(
                                                        text = { Text("Transfer ownership") },
                                                        onClick = {
                                                            memberMenuFor = null
                                                            transferTarget = member
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    )
                }

                if (addable.isNotEmpty()) {
                    item { GagaSectionHeader("Add members") }
                    items(addable, key = { it.user.id }) { friend ->
                        GagaListRow(
                            title = friend.user.displayLabel,
                            subtitle = friend.user.username?.let { "@$it" },
                            avatar = { GagaAvatar(imageUrl = friend.user.avatar, name = friend.user.displayLabel) },
                            trailing = {
                                IconButton(onClick = { viewModel.addMembers(listOf(friend.user.id)) }) {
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

                item {
                    Spacer(Modifier.height(GagaDimens.space16))
                    GagaSecondaryButton(
                        text = "Leave group",
                        onClick = { viewModel.leave(onLeft) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = GagaDimens.space16),
                    )
                    Spacer(Modifier.height(GagaDimens.space24))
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

    if (showInvite) {
        InviteDialog(
            groupName = group?.name.orEmpty(),
            code = action.inviteCode,
            isBusy = action.isBusy,
            onCreate = viewModel::createInvite,
            onCopy = { code ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("GaGa group invite", code))
                showInvite = false
                viewModel.dismissInvite()
            },
            onShare = { code ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "Join \"${group?.name.orEmpty()}\" on GaGa with invite code: $code",
                    )
                }
                context.startActivity(Intent.createChooser(intent, "Share invite"))
                showInvite = false
                viewModel.dismissInvite()
            },
            onDismiss = {
                showInvite = false
                viewModel.dismissInvite()
            },
        )
    }

    transferTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { transferTarget = null },
            title = { Text("Transfer ownership?") },
            text = {
                Text(
                    "${target.displayName ?: "This member"} becomes the group owner and you become an admin.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.transferOwnership(target.userId)
                    transferTarget = null
                }) {
                    Text("Transfer")
                }
            },
            dismissButton = {
                TextButton(onClick = { transferTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun InviteDialog(
    groupName: String,
    code: String?,
    isBusy: Boolean,
    onCreate: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Invite to ${groupName.ifBlank { "group" }}") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (code.isNullOrBlank()) {
                    Text(
                        text = "Create a code anyone can use to join this group. Codes expire after 7 days.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text(
                        text = code,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(GagaDimens.space8))
                    Text(
                        text = "Share this code. It expires in 7 days.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
        confirmButton = {
            if (code.isNullOrBlank()) {
                TextButton(onClick = onCreate, enabled = !isBusy) {
                    Text(if (isBusy) "Creating\u2026" else "Create code")
                }
            } else {
                Row {
                    TextButton(onClick = { onCopy(code) }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 2.dp))
                        Text("Copy")
                    }
                    TextButton(onClick = { onShare(code) }) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 2.dp))
                        Text("Share")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun GroupOverflowMenu(
    onEdit: () -> Unit,
    onInvite: () -> Unit,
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
            text = { Text("Invite via link") },
            leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null) },
            onClick = { expanded = false; onInvite() },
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

@Composable
private fun GroupHeader(group: Group) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(GagaDimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GagaAvatar(imageUrl = group.avatar, name = group.name, size = 96.dp)
        Spacer(Modifier.height(GagaDimens.space12))
        Text(text = group.name, style = MaterialTheme.typography.titleLarge)
        if (!group.description.isNullOrBlank()) {
            Spacer(Modifier.height(GagaDimens.space4))
            Text(
                text = group.description!!,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // GaGa Circles: the purpose and the structured tools it surfaces.
        Spacer(Modifier.height(GagaDimens.space8))
        Text(
            text = "${group.circleType.label} circle",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        if (group.circleType.tools.isNotEmpty()) {
            Spacer(Modifier.height(GagaDimens.space4))
            Text(
                text = group.circleType.tools.joinToString("  \u00b7  ") { it.label },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
