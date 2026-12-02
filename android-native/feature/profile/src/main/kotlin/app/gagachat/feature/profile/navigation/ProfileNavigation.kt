package app.gagachat.feature.profile.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import app.gagachat.feature.profile.presentation.ProfileRoute

object ProfileRoutes {
    const val ARG_USER_ID = "userId"
    const val PROFILE = "profile?$ARG_USER_ID={$ARG_USER_ID}"

    fun profile(userId: String? = null): String =
        if (userId.isNullOrBlank()) "profile" else "profile?$ARG_USER_ID=$userId"
}

fun NavGraphBuilder.profileScreen(
    navController: NavController,
    onOpenConversation: (String) -> Unit,
    onStartCall: (String, Boolean) -> Unit,
    onEditProfile: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onShare: (String) -> Unit = {},
    onOpenMyQr: () -> Unit = {},
    onOpenSavedMessages: () -> Unit = {},
    onOpenWallet: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenBlocked: () -> Unit = {},
    onOpenLanguage: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
) {
    composable(
        route = ProfileRoutes.PROFILE,
        arguments = listOf(
            navArgument(ProfileRoutes.ARG_USER_ID) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { entry ->
        ProfileRoute(
            onNavigateBack = { navController.popBackStack() },
            showBack = !entry.arguments?.getString(ProfileRoutes.ARG_USER_ID).isNullOrBlank(),
            onOpenConversation = onOpenConversation,
            onStartCall = onStartCall,
            onEditProfile = onEditProfile,
            onOpenPrivacy = onOpenPrivacy,
            onShare = onShare,
            onOpenMyQr = onOpenMyQr,
            onOpenSavedMessages = onOpenSavedMessages,
            onOpenWallet = onOpenWallet,
            onOpenSecurity = onOpenSecurity,
            onOpenSettings = onOpenSettings,
            onOpenBlocked = onOpenBlocked,
            onOpenLanguage = onOpenLanguage,
            onOpenStorage = onOpenStorage,
            onOpenHelp = onOpenHelp,
            onOpenAbout = onOpenAbout,
        )
    }
}
