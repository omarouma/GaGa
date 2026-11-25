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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gagachat.core.model.CircleType
import app.gagachat.core.model.GroupPrivacy
import app.gagachat.core.ui.component.GagaAvatar
import app.gagachat.core.ui.component.GagaAvatarPicker
import app.gagachat.core.ui.component.GagaListRow
import app.gagachat.core.ui.component.GagaPrimaryButton
import app.gagachat.core.ui.component.GagaScaffold
import app.gagachat.core.ui.component.GagaSearchBar
import app.gagachat.core.ui.component.GagaSecondaryButton
import app.gagachat.core.ui.component.GagaTextField
import app.gagachat.core.ui.theme.GagaDimens
import app.gagachat.core.ui.theme.GagaGreen

/**
 * Create-group wizard (Group Spec §2).
 *
 * Three steps — Details, Members, Review — so a group can be created with a
 * photo, a purpose (Circle type), a join policy, house rules and a welcome
 * message in one pass. Everything entered here is persisted through the same
 * repositories the group hub reads from, so the new group opens fully
 * configured instead of needing a second visit to Settings.
 */
@Composable
fun CreateGroupScreen(
    onCreated: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: CreateGroupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    GagaScaffold(
        title = "New group",
        subtitle = stepTitle(state.step),
        onBack = { if (!viewModel.back()) onBack() },
        bottomBar = {
            WizardBottomBar(
                step = state.step,
                canContinue = state.canContinueFromDetails,
                isCreating = state.isCreating,
                onBack = { if (!viewModel.back()) onBack() },
                onNext = viewModel::next,
                onCreate = { viewModel.create(onCreated) },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            StepIndicator(step = state.step)
            when (state.step) {
                0 -> DetailsStep(
                    state = state,
                    onNameChange = viewModel::onNameChange,
                    onDescriptionChange = viewModel::onDescriptionChange,
                    onCircleTypeChange = viewModel::onCircleTypeChange,
                    onPrivacyChange = viewModel::onPrivacyChange,
                    onPickAvatar = { uri -> viewModel.uploadAvatar(uri) {} },
                )
                1 -> MembersStep(
                    state = state,
                    onToggleMember = viewModel::toggleMember,
                )
                else -> ReviewStep(
                    state = state,
                    onWelcomeChange = viewModel::onWelcomeChange,
                    onRulesChange = viewModel::onRulesChange,
                )
            }
            if (state.error != null) {
                Text(
                    text = state.error!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space8),
                )
            }
        }
    }
}

private fun stepTitle(step: Int): String = when (step) {
    0 -> "Details"
    1 -> "Members"
    else -> "Review"
}

/** Three slim progress bars: the wizard's position, not a modal dialog. */
@Composable
private fun StepIndicator(step: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space8),
        horizontalArrangement = Arrangement.spacedBy(GagaDimens.space6),
    ) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .background(
                        color = if (index <= step) GagaGreen else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(2.dp),
                    ),
            )
        }
    }
}

@Composable
private fun WizardBottomBar(
    step: Int,
    canContinue: Boolean,
    isCreating: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onCreate: () -> Unit,
) {
    Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space12),
            horizontalArrangement = Arrangement.spacedBy(GagaDimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GagaSecondaryButton(
                text = if (step == 0) "Cancel" else "Back",
                onClick = onBack,
                modifier = Modifier.weight(1f),
            )
            GagaPrimaryButton(
                text = when (step) {
                    0 -> "Continue"
                    1 -> "Review"
                    else -> "Create group"
                },
                onClick = if (step == 2) onCreate else onNext,
                modifier = Modifier.weight(1f),
                enabled = if (step == 0) canContinue else true,
                loading = isCreating,
                leadingIcon = if (step == 2) Icons.Filled.Check else null,
            )
        }
    }
}

@Composable
private fun DetailsStep(
    state: CreateGroupUiState,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onCircleTypeChange: (CircleType) -> Unit,
    onPrivacyChange: (GroupPrivacy) -> Unit,
    onPickAvatar: (android.net.Uri) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = GagaDimens.space24),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GagaAvatarPicker(
                imageUrl = state.avatar,
                name = state.name.ifBlank { "New group" },
                onImagePicked = onPickAvatar,
                size = 76.dp,
                isUploading = state.isUploadingAvatar,
            )
            Spacer(Modifier.width(GagaDimens.space16))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Group photo",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Tap the badge to add a photo. You can change it later.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SectionLabel("Name & description")
        GagaTextField(
            value = state.name,
            onValueChange = onNameChange,
            label = "Group name",
            modifier = Modifier.padding(horizontal = GagaDimens.space16),
            leadingIcon = Icons.Filled.Groups,
            imeAction = ImeAction.Next,
        )
        Spacer(Modifier.height(GagaDimens.space8))
        GagaTextField(
            value = state.description,
            onValueChange = onDescriptionChange,
            label = "Description (optional)",
            modifier = Modifier.padding(horizontal = GagaDimens.space16),
            leadingIcon = Icons.AutoMirrored.Filled.Notes,
            singleLine = false,
            imeAction = ImeAction.Done,
        )

        SectionLabel("Circle type")
        Text(
            text = "The type only changes which tools appear around the same group chat.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = GagaDimens.space16),
        )
        Spacer(Modifier.height(GagaDimens.space8))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = GagaDimens.space16),
            horizontalArrangement = Arrangement.spacedBy(GagaDimens.space8),
        ) {
            CircleType.entries.forEach { type ->
                FilterChip(
                    selected = state.circleType == type,
                    onClick = { onCircleTypeChange(type) },
                    label = { Text(type.label) },
                )
            }
        }
        Spacer(Modifier.height(GagaDimens.space8))
        Text(
            text = state.circleType.tools.take(4).joinToString(" · ") { it.label },
            style = MaterialTheme.typography.labelMedium,
            color = GagaGreen,
            modifier = Modifier.padding(horizontal = GagaDimens.space16),
        )

        SectionLabel("Who can join")
        GroupPrivacy.entries.forEach { privacy ->
            PrivacyRow(
                privacy = privacy,
                selected = state.privacy == privacy,
                onClick = { onPrivacyChange(privacy) },
            )
        }
    }
}

@Composable
private fun PrivacyRow(
    privacy: GroupPrivacy,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(GagaDimens.space8))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = privacy.label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                text = privacy.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MembersStep(
    state: CreateGroupUiState,
    onToggleMember: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(state.friends, query) {
        if (query.isBlank()) {
            state.friends
        } else {
            state.friends.filter { friend ->
                friend.user.displayLabel.contains(query, ignoreCase = true) ||
                    friend.user.username?.contains(query, ignoreCase = true) == true
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GagaSearchBar(
            query = query,
            onQueryChange = { query = it },
            modifier = Modifier.padding(horizontal = GagaDimens.space8, vertical = GagaDimens.space4),
            placeholder = "Search friends",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space8),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Add members",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "${state.selectedIds.size} selected",
                style = MaterialTheme.typography.labelMedium,
                color = GagaGreen,
                fontWeight = FontWeight.SemiBold,
            )
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(filtered, key = { it.user.id }) { friend ->
                val checked = state.selectedIds.contains(friend.user.id)
                GagaListRow(
                    title = friend.user.displayLabel,
                    subtitle = friend.user.username?.let { "@$it" },
                    avatar = { GagaAvatar(imageUrl = friend.user.avatar, name = friend.user.displayLabel) },
                    trailing = {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleMember(friend.user.id) },
                        )
                    },
                    onClick = { onToggleMember(friend.user.id) },
                )
            }
            if (filtered.isEmpty()) {
                item {
                    Column(modifier = Modifier.padding(GagaDimens.space24)) {
                        Icon(
                            Icons.Filled.PersonAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(GagaDimens.space8))
                        Text(
                            text = if (state.friends.isEmpty()) {
                                "No friends to add yet. You can invite people after the group is created."
                            } else {
                                "No friends match “$query”."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(GagaDimens.space24)) }
        }
    }
}

@Composable
private fun ReviewStep(
    state: CreateGroupUiState,
    onWelcomeChange: (String) -> Unit,
    onRulesChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = GagaDimens.space24),
    ) {
        SectionLabel("Preview")
        // Live preview of the card members will see in their group list.
        GroupCard(modifier = Modifier.padding(horizontal = 0.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GagaAvatar(
                    imageUrl = state.avatar,
                    name = state.name.ifBlank { "New group" },
                    size = 52.dp,
                )
                Spacer(Modifier.width(GagaDimens.space12))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.name.ifBlank { "Untitled group" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${state.circleType.label} circle · ${state.selectedIds.size + 1} members",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(GagaDimens.space4))
                    Text(
                        text = state.privacy.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = GagaGreen,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (state.description.isNotBlank()) {
                Spacer(Modifier.height(GagaDimens.space8))
                Text(
                    text = state.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        SectionLabel("Welcome message")
        Text(
            text = "Pinned for everyone who joins. Leave it blank to skip.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = GagaDimens.space16),
        )
        Spacer(Modifier.height(GagaDimens.space8))
        GagaTextField(
            value = state.welcomeMessage,
            onValueChange = onWelcomeChange,
            label = "Say hello to new members",
            modifier = Modifier.padding(horizontal = GagaDimens.space16),
            leadingIcon = Icons.Filled.Campaign,
            singleLine = false,
            imeAction = ImeAction.Done,
        )

        SectionLabel("House rules")
        GagaTextField(
            value = state.rules,
            onValueChange = onRulesChange,
            label = "Rules shown in Group info",
            modifier = Modifier.padding(horizontal = GagaDimens.space16),
            leadingIcon = Icons.Filled.Shield,
            singleLine = false,
            imeAction = ImeAction.Done,
        )

        SectionLabel("Summary")
        SummaryRow("Circle", state.circleType.label)
        SummaryRow("Privacy", state.privacy.label)
        SummaryRow("Members", "${state.selectedIds.size + 1} (including you)")
        SummaryRow("Tools", state.circleType.tools.size.toString())
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(
            start = GagaDimens.space16,
            end = GagaDimens.space16,
            top = GagaDimens.space16,
            bottom = GagaDimens.space8,
        ),
    )
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GagaDimens.space16, vertical = GagaDimens.space6),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
