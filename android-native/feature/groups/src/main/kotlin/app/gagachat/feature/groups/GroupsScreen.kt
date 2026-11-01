package app.gagachat.feature.groups

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gagachat.core.model.CircleType
import app.gagachat.core.ui.component.GagaAvatar
import app.gagachat.core.ui.component.GagaListRow
import app.gagachat.core.ui.component.GagaScaffold
import app.gagachat.core.ui.component.GagaTextField
import app.gagachat.core.ui.state.GagaStateHost
import app.gagachat.core.ui.theme.GagaDimens

/** Lists the user's groups (Master Spec §C). */
@Composable
fun GroupsScreen(
    onOpenGroup: (String) -> Unit,
    onCreateGroup: () -> Unit,
    onBack: () -> Unit,
    viewModel: GroupsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val join by viewModel.join.collectAsStateWithLifecycle()
    var showJoin by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }

    GagaScaffold(
        title = "Groups",
        onBack = onBack,
        actions = {
            TextButton(onClick = { showJoin = true }) { Text("Join") }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreateGroup) {
                Icon(Icons.Filled.Add, contentDescription = "Create group")
            }
        },
    ) { padding ->
        GagaStateHost(
            state = state,
            modifier = Modifier.fillMaxSize().padding(padding),
            onRetry = viewModel::refresh,
            emptyIcon = Icons.Filled.Groups,
            emptyTitle = "No groups yet",
            emptyDescription = "Create a group to chat with several people at once.",
            emptyAction = {
                androidx.compose.material3.TextButton(onClick = onCreateGroup) {
                    androidx.compose.material3.Text("Create a group")
                }
            },
        ) { groups ->
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(groups, key = { it.id }) { group ->
                    val members = "${group.memberCount} member" + if (group.memberCount == 1) "" else "s"
                    val subtitle = if (group.circleType == CircleType.GENERAL) {
                        members
                    } else {
                        "${group.circleType.label} circle  ·  $members"
                    }
                    GagaListRow(
                        title = group.name,
                        subtitle = subtitle,
                        avatar = { GagaAvatar(imageUrl = group.avatar, name = group.name) },
                        onClick = { onOpenGroup(group.id) },
                    )
                }
            }
        }
    }

    if (showJoin) {
        AlertDialog(
            onDismissRequest = {
                showJoin = false
                code = ""
                viewModel.clearJoinError()
            },
            title = { Text("Join a group") },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text("Enter the invite code you were given.")
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GagaDimens.space8))
                    GagaTextField(
                        value = code,
                        onValueChange = { code = it.uppercase() },
                        label = "Invite code",
                    )
                    join.error?.let {
                        androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GagaDimens.space8))
                        Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.joinByInvite(code) { groupId ->
                            showJoin = false
                            code = ""
                            onOpenGroup(groupId)
                        }
                    },
                    enabled = !join.isBusy && code.isNotBlank(),
                ) {
                    Text(if (join.isBusy) "Joining\u2026" else "Join")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showJoin = false
                    code = ""
                    viewModel.clearJoinError()
                }) { Text("Cancel") }
            },
        )
    }
}
