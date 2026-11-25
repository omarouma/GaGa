package app.gagachat.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Behaviour and permission configuration for a group (Group Spec §4, §5, §12).
 *
 * This is deliberately separate from [Group]: `groups` owns identity
 * (name / avatar / circle), while these settings own *how the group behaves*.
 * The row lives in `public.group_settings` and is only mutable through the
 * `gaga_group_settings_upsert` RPC, which re-checks admin rights server-side.
 *
 * Every field has a safe default so a group that has never opened its settings
 * screen still renders a complete, private-by-default configuration.
 */
@Serializable
data class GroupSettings(
    @SerialName("group_id") val groupId: String = "",
    val privacy: GroupPrivacy = GroupPrivacy.PRIVATE,
    @SerialName("join_approval") val joinApproval: Boolean = true,
    @SerialName("who_can_send") val whoCanSend: GroupPermission = GroupPermission.EVERYONE,
    @SerialName("who_can_add_members") val whoCanAddMembers: GroupPermission = GroupPermission.ADMINS,
    @SerialName("who_can_edit_info") val whoCanEditInfo: GroupPermission = GroupPermission.ADMINS,
    @SerialName("who_can_start_calls") val whoCanStartCalls: GroupPermission = GroupPermission.EVERYONE,
    @SerialName("member_visibility") val memberVisibility: MemberVisibility = MemberVisibility.MEMBERS,
    @SerialName("announcement_only") val announcementOnly: Boolean = false,
    @SerialName("welcome_message") val welcomeMessage: String? = null,
    val rules: String? = null,
    val tags: List<String> = emptyList(),
    /** 0 = off. Otherwise the retention window in seconds (max 90 days). */
    @SerialName("disappearing_seconds") val disappearingSeconds: Int = 0,
    @SerialName("invite_slug") val inviteSlug: String? = null,
    @SerialName("invite_expires_at") val inviteExpiresAt: String? = null,
    @SerialName("invite_revoked") val inviteRevoked: Boolean = false,
) {
    /** Shareable https link for the invite, or null when none has been minted. */
    val inviteLink: String?
        get() = inviteSlug?.takeIf { it.isNotBlank() && !inviteRevoked }
            ?.let { "https://gagachat.app/join/$it" }

    val disappearingLabel: String
        get() = when {
            disappearingSeconds <= 0 -> "Off"
            disappearingSeconds < 3600 -> "${disappearingSeconds / 60} minutes"
            disappearingSeconds < 86_400 -> "${disappearingSeconds / 3600} hours"
            else -> "${disappearingSeconds / 86_400} days"
        }
}

/** Who can discover and join the group. */
@Serializable
enum class GroupPrivacy {
    @SerialName("private") PRIVATE,
    @SerialName("invite_only") INVITE_ONLY,
    @SerialName("public") PUBLIC;

    val label: String
        get() = when (this) {
            PRIVATE -> "Private"
            INVITE_ONLY -> "Invite only"
            PUBLIC -> "Public"
        }

    val description: String
        get() = when (this) {
            PRIVATE -> "Only members can see this group. New people join by invitation."
            INVITE_ONLY -> "Hidden from search. Anyone with an invite link can request to join."
            PUBLIC -> "Listed in discovery. Anyone can ask to join."
        }
}

/** Coarse capability gate used by the permission rows in group settings. */
@Serializable
enum class GroupPermission {
    @SerialName("everyone") EVERYONE,
    @SerialName("admins") ADMINS;

    val label: String
        get() = when (this) {
            EVERYONE -> "Everyone"
            ADMINS -> "Admins only"
        }
}

/** Whether the member list is readable by everyone or admins only. */
@Serializable
enum class MemberVisibility {
    @SerialName("members") MEMBERS,
    @SerialName("admins") ADMINS;

    val label: String
        get() = when (this) {
            MEMBERS -> "All members"
            ADMINS -> "Admins only"
        }
}
