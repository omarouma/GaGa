package app.gagachat.feature.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gagachat.core.model.CircleType
import app.gagachat.core.model.Group
import app.gagachat.core.ui.component.GagaAvatar
import app.gagachat.core.ui.component.GagaScaffold
import app.gagachat.core.ui.component.GagaSearchBar
import app.gagachat.core.ui.state.GagaStateHost
import app.gagachat.core.ui.theme.GagaDimens
import app.gagachat.core.ui.theme.GagaGreen

/**
 * Lists the user's groups (Master Spec §C), with the same search + filter
 * pattern as the Members tab of the group hub so the two surfaces feel like one
 * product. Rows are richer than a plain list row: avatar, circle badge, member
 * count and a stack of the first few faces.
 */
@Composable
fun GroupsScreen(
    onOpenGroup: (String) -> Unit,
    onCreateGroup: () -> Unit,
    onBack: () -> Unit,
    viewModel: GroupsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentUserId by viewModel.currentUserId.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(GroupListFilter.ALL) }

    GagaScaffold(
        title = "Groups",
        onBack = onBack,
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
                TextButton(onClick = onCreateGroup) {
                    Text("Create a group")
                }
            },
        ) { groups ->
            val visible = remember(groups, query, filter, currentUserId) {
                groups.filter { group ->
                    val matchesQuery = query.isBlank() ||
                        group.name.contains(query, ignoreCase = true) ||
                        group.description?.contains(query, ignoreCase = true) == true
                    matchesQuery && filter.matches(group, currentUserId)
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                GagaSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    modifier = Modifier.padding(horizontal = GagaDimens.space8, vertical = GagaDimens.space4),
                    placeholder = "Search groups",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = GagaDimens.space12, vertical = GagaDimens.space4),
                    horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
                ) {
                    GroupListFilter.entries.forEach { option ->
                        GroupFilterChip(
                            label = option.label,
                            selected = filter == option,
                            onClick = { filter = option },
                            count = groups.count { option.matches(it, currentUserId) },
                        )
                    }
                }

                if (visible.isEmpty()) {
                    NoMatches(
                        query = query,
                        onClear = {
                            query = ""
                            filter = GroupListFilter.ALL
                        },
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(visible, key = { it.id }) { group ->
                            GroupRow(
                                group = group,
                                isAdmin = group.isAdminFor(currentUserId),
                                onClick = { onOpenGroup(group.id) },
                            )
                        }
                        item { Spacer(Modifier.height(GagaDimens.space24)) }
                    }
                }
            }
        }
    }
}

/** List filters. "Admin" surfaces the circles the user actually manages. */
private enum class GroupListFilter(val label: String) {
    ALL("All"),
    CIRCLES("Circles"),
    ADMIN("Admin");

    fun matches(group: Group, userId: String?): Boolean = when (this) {
        ALL -> true
        CIRCLES -> group.circleType != CircleType.GENERAL
        ADMIN -> group.isAdminFor(userId)
    }
}

private fun Group.isAdminFor(userId: String?): Boolean {
    if (userId.isNullOrBlank()) return false
    return members.firstOrNull { it.userId == userId }?.isAdmin == true
}

@Composable
private fun GroupRow(
    group: Group,
    isAdmin: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GagaAvatar(imageUrl = group.avatar, name = group.name, size = 48.dp)
        Spacer(Modifier.width(GagaDimens.space12))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isAdmin) {
                    Spacer(Modifier.width(GagaDimens.space6))
                    Badge(text = "Admin")
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    if (group.circleType != CircleType.GENERAL) {
                        append(group.circleType.label)
                        append(" circle · ")
                    }
                    append(group.memberCount)
                    append(if (group.memberCount == 1) " member" else " members")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (group.description?.isNotBlank() == true) {
                Text(
                    text = group.description!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (group.members.isNotEmpty()) {
            Spacer(Modifier.width(GagaDimens.space8))
            GroupAvatarStack(members = group.members, max = 3, size = 24)
        }
    }
}

@Composable
private fun Badge(text: String) {
    Surface(
        color = GagaGreen.copy(alpha = 0.12f),
        contentColor = GagaGreen,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun NoMatches(query: String, onClear: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(GagaDimens.space24),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(GagaDimens.space8))
            Text(
                text = if (query.isBlank()) "Nothing in this filter yet" else "No groups match “$query”",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onClear) { Text("Clear filters") }
        }
    }
}
