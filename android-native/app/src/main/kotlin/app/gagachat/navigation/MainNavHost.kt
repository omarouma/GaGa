package app.gagachat.navigation

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Call
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import app.gagachat.core.ui.theme.GagaDimens
import app.gagachat.core.ui.i18n.GagaStrings
import app.gagachat.core.ui.i18n.LocalGagaStrings
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.gagachat.feature.calls.navigation.CallRoutes
import app.gagachat.feature.calls.navigation.activeCallScreen
import app.gagachat.feature.calls.navigation.callHistoryScreen
import app.gagachat.feature.calls.navigation.incomingCallScreen
import app.gagachat.feature.chat.navigation.ChatRoutes
import app.gagachat.feature.chat.navigation.chatInfoScreen
import app.gagachat.feature.chat.navigation.chatScreen
import app.gagachat.feature.contacts.navigation.ContactsRoutes
import app.gagachat.feature.contacts.navigation.contactsScreen
import app.gagachat.feature.groups.GroupsRoutes
import app.gagachat.feature.groups.groupsGraph
import app.gagachat.feature.home.navigation.HomeRoutes
import app.gagachat.feature.home.navigation.homeScreen
import app.gagachat.feature.people.PeopleRoutes
import app.gagachat.feature.people.peopleGraph
import app.gagachat.feature.profile.navigation.ProfileRoutes
import app.gagachat.feature.qr.QrRoutes
import app.gagachat.feature.qr.qrGraph
import app.gagachat.feature.profile.navigation.profileScreen
import app.gagachat.feature.settings.navigation.SettingsRoutes
import app.gagachat.feature.settings.navigation.settingsScreen
import app.gagachat.feature.wallet.WalletRoutes
import app.gagachat.feature.wallet.walletGraph
import app.gagachat.feature.dailylife.DailyRoutes
import app.gagachat.feature.dailylife.dailyLifeGraph
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.outlined.Dashboard
import app.gagachat.push.PendingDeepLink

/**
 * The five top-level tabs, in the product order:
 * Chats / People / Calls / Today / Me. [route] is the concrete navigation target;
 * [routePattern] is the registered pattern used to detect selection (the Profile
 * route carries an optional argument so its pattern differs from its target).
 */
private enum class TopLevelDestination(
    val route: String,
    val routePattern: String,
    val label: (GagaStrings) -> String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    CHAT(
        HomeRoutes.HOME,
        HomeRoutes.HOME,
        { it.navChats },
        Icons.AutoMirrored.Filled.Chat,
        Icons.AutoMirrored.Outlined.Chat,
    ),
    PEOPLE(PeopleRoutes.PEOPLE, PeopleRoutes.PEOPLE, { it.navPeople }, Icons.Filled.People, Icons.Outlined.People),
    CALLS(CallRoutes.CALL_HISTORY, CallRoutes.CALL_HISTORY, { it.navCalls }, Icons.Filled.Call, Icons.Outlined.Call),
    DAILY(DailyRoutes.HOME, DailyRoutes.HOME, { it.navToday }, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    PROFILE(ProfileRoutes.profile(), ProfileRoutes.PROFILE, { it.navMe }, Icons.Filled.Person, Icons.Outlined.Person),
}

/** Five tabs stay available on small screens; larger text collapses only unselected labels. */
internal fun useCompactBottomLabels(widthDp: Float, textScale: Float): Boolean =
    widthDp < 350f || textScale > 1.40f

/** Routes that keep the bottom bar visible (top-level tabs only). */
private val bottomBarRoutes: Set<String> = TopLevelDestination.entries
    .map { it.routePattern }
    .toSet()

/** The keyboard must never compete for height with five main navigation tabs. */
internal fun shouldShowBottomTabs(route: String?, keyboardVisible: Boolean, profileUserId: String? = null): Boolean =
    (route in bottomBarRoutes || route == PeopleRoutes.REQUESTS) && !keyboardVisible &&
        !(route == ProfileRoutes.PROFILE && !profileUserId.isNullOrBlank())

/**
 * Main graph (PDF §2.1). Hosts the five top-level destinations behind a bottom
 * bar plus the detail surfaces (chat, profile, active call, More menu). Deep
 * links captured at cold start are consumed here once the graph is ready (§8).
 */
@Composable
fun MainNavHost(pendingDeepLink: String?) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val showBottomBar = shouldShowBottomTabs(
        currentRoute, keyboardVisible,
        backStackEntry?.arguments?.getString(ProfileRoutes.ARG_USER_ID),
    )
    val viewModel: MainNavViewModel = hiltViewModel()
    val totalUnread by viewModel.totalUnread.collectAsStateWithLifecycle()
    val pendingRequests by viewModel.pendingRequests.collectAsStateWithLifecycle()
    val missedCalls by viewModel.missedCalls.collectAsStateWithLifecycle()

    LaunchedEffect(pendingDeepLink) {
        if (!pendingDeepLink.isNullOrBlank()) {
            runCatching { navController.navigate(pendingDeepLink) }
            PendingDeepLink.consume()
        }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                GagaBottomBar(
                    navController = navController,
                    currentRoute = currentRoute,
                    chatBadgeCount = totalUnread,
                    peopleBadgeCount = pendingRequests,
                    callsBadgeCount = missedCalls,
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoutes.HOME,
            // F02: the outer Scaffold already reserves the status-bar and
            // navigation-bar space via `innerPadding`. Consume those insets so
            // each destination's own TopAppBar/Scaffold does NOT apply the
            // status-bar inset a second time (which produced the excessive empty
            // space above every header). Keyboard (IME) insets are intentionally
            // left untouched for the chat composer to handle.
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            homeScreen(
                navController = navController,
                onOpenConversation = { id -> navController.navigate(ChatRoutes.chat(id)) },
                onOpenNewChat = { navController.navigate(PeopleRoutes.PEOPLE) },
                onOpenNewGroup = { navController.navigate(GroupsRoutes.CREATE) },
                onOpenQrScan = { navController.navigate(QrRoutes.SCAN) },
                onOpenMyQr = { navController.navigate(QrRoutes.MY_QR) },
                onOpenNotifications = { navController.navigate(SettingsRoutes.NOTIFICATIONS_INBOX) },
                onOpenToday = { navController.navigate(DailyRoutes.HOME) },
                onCreateTask = { navController.navigate(DailyRoutes.edit("task")) },
                onOpenCircles = { navController.navigate(GroupsRoutes.GROUPS) },
            )
            chatScreen(
                navController = navController,
                onDailyAction = { kind, text, chat, message -> navController.navigate(DailyRoutes.edit(kind, text = text, chat = chat, message = message)) },
                onStartCall = { conversationId, isVideo ->
                    navController.navigate(CallRoutes.activeCall(conversationId, isVideo))
                },
                onOpenProfile = { userId ->
                    navController.navigate(ProfileRoutes.profile(userId))
                },
                onTransferCoins = { navController.navigate(WalletRoutes.SEND) },
                onOpenPaymentHistory = { navController.navigate(WalletRoutes.WALLET) },
            )
            chatInfoScreen(
                navController = navController,
                onStartCall = { conversationId, isVideo ->
                    navController.navigate(CallRoutes.activeCall(conversationId, isVideo))
                },
                onOpenProfile = { userId ->
                    navController.navigate(ProfileRoutes.profile(userId))
                },
                onSendMoney = { navController.navigate(WalletRoutes.WALLET) },
                onOpenGroupInfo = { groupId -> navController.navigate(GroupsRoutes.info(groupId)) },
            )
            peopleGraph(
                navController = navController,
                onOpenProfile = { userId -> navController.navigate(ProfileRoutes.profile(userId)) },
                onOpenConversation = { conversationId ->
                    navController.navigate(ChatRoutes.chat(conversationId))
                },
                onOpenGroups = { navController.navigate(GroupsRoutes.GROUPS) },
                onOpenMyQr = { navController.navigate(QrRoutes.MY_QR) },
                onOpenAddByCode = { navController.navigate(QrRoutes.ADD_BY_CODE) },
            )
            contactsScreen(
                navController = navController,
                onOpenProfile = { userId -> navController.navigate(ProfileRoutes.profile(userId)) },
                onOpenConversation = { conversationId ->
                    navController.navigate(ChatRoutes.chat(conversationId))
                },
            )
            groupsGraph(
                navController = navController,
                onOpenConversation = { conversationId ->
                    navController.navigate(ChatRoutes.chat(conversationId))
                },
            )
            qrGraph(
                navController = navController,
                onOpenChat = { conversationId -> navController.navigate(ChatRoutes.chat(conversationId)) },
                onOpenProfile = { userId -> navController.navigate(ProfileRoutes.profile(userId)) },
            )
            callHistoryScreen(
                navController = navController,
                onOpenConversation = { id -> navController.navigate(ChatRoutes.chat(id)) },
                onStartCall = { conversationId, isVideo ->
                    navController.navigate(CallRoutes.activeCall(conversationId, isVideo))
                },
            )
            activeCallScreen(
                navController = navController,
                onCallFinished = { /* pop handled inside */ },
            )
            // Incoming calls arrive as a deep link (full-screen call notification
            // or a live Realtime invite); this destination rings and only joins
            // the LiveKit room once the user accepts.
            incomingCallScreen(
                navController = navController,
                onCallFinished = { /* pop handled inside */ },
            )
            profileScreen(
                navController = navController,
                onOpenConversation = { conversationId ->
                    navController.navigate(ChatRoutes.chat(conversationId))
                },
                onStartCall = { conversationId, isVideo ->
                    navController.navigate(CallRoutes.activeCall(conversationId, isVideo))
                },
                onEditProfile = { navController.navigate(SettingsRoutes.EDIT_PROFILE) },
                onOpenPrivacy = { navController.navigate(SettingsRoutes.PRIVACY) },
                onOpenMyQr = { navController.navigate(QrRoutes.MY_QR) },
                onOpenSavedMessages = { navController.navigate(SettingsRoutes.SAVED_MESSAGES) },
                onOpenWallet = { navController.navigate(WalletRoutes.WALLET) },
                onOpenSettings = { navController.navigate(SettingsRoutes.SETTINGS) },
                onOpenBlocked = { navController.navigate(SettingsRoutes.BLOCKED) },
                onOpenLanguage = { navController.navigate(SettingsRoutes.LANGUAGE) },
                onOpenStorage = { navController.navigate(SettingsRoutes.STORAGE) },
                onOpenHelp = { navController.navigate(SettingsRoutes.HELP) },
                onOpenAbout = { navController.navigate(SettingsRoutes.ABOUT) },
            )
            settingsScreen(
                navController = navController,
                onOpenProfile = { navController.navigate(ProfileRoutes.profile()) },
                onSignedOut = { /* session flow swaps to auth graph */ },
                onOpenChat = { navController.navigate(ChatRoutes.chat(it)) },
                onOpenPeople = { navController.navigate(PeopleRoutes.PEOPLE) },
                onOpenCalls = { navController.navigate(CallRoutes.CALL_HISTORY) },
                onOpenRequests = { navController.navigate(PeopleRoutes.REQUESTS) },
                onOpenToday = { navController.navigate(DailyRoutes.HOME) },
            )
            walletGraph(navController = navController)
            dailyLifeGraph(navController, onSaved = { navController.navigate(SettingsRoutes.SAVED_MESSAGES) }, onChat = { navController.navigate(ChatRoutes.chat(it)) })
        }
    }
}

/**
 * The app-wide bottom navigation. A hairline divider separates it from content,
 * the selected tab gets a soft green pill indicator with a bold label, and each
 * tab can carry its own live badge (unread chats / pending requests / missed
 * calls) so the user never misses a signal. Selected tabs use the filled icon
 * and unselected tabs the outlined variant, per the Material 3 spec.
 */
@Composable
private fun GagaBottomBar(
    navController: NavHostController,
    currentRoute: String?,
    chatBadgeCount: Int,
    peopleBadgeCount: Int,
    callsBadgeCount: Int,
) {
    BoxWithConstraints {
        val effectiveTextScale = maxOf(
            LocalDensity.current.fontScale,
            MaterialTheme.typography.labelMedium.fontSize.value / 12f,
        )
        val compactLabels = useCompactBottomLabels(maxWidth.value, effectiveTextScale) ||
            app.gagachat.core.ui.theme.LocalGagaLayoutSize.current == app.gagachat.core.model.LayoutSize.COMPACT
    Column {
        HorizontalDivider(
            thickness = GagaDimens.hairline,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        val layoutSize = app.gagachat.core.ui.theme.LocalGagaLayoutSize.current
        val labelHeight = with(LocalDensity.current) {
            (if (compactLabels) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium).lineHeight.toDp()
        }
        val barHeight = (labelHeight + 34.dp).coerceAtLeast(layoutSize.navigationDp.dp)
        Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.windowInsetsPadding(NavigationBarDefaults.windowInsets)
                .height(barHeight).selectableGroup(),
        ) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = currentRoute == destination.routePattern ||
                    (currentRoute == PeopleRoutes.REQUESTS && destination == TopLevelDestination.PEOPLE)
                val label = destination.label(LocalGagaStrings.current)
                NavigationBarItem(
                    selected = selected,
                    // Large-text and 320dp layouts retain five accessible targets.
                    // Hide unselected labels only when they would overlap.
                    alwaysShowLabel = effectiveTextScale <= 1.40f,
                    onClick = {
                        if (currentRoute != destination.routePattern) {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    icon = {
                        val badgeCount = when (destination) {
                            TopLevelDestination.CHAT -> chatBadgeCount
                            TopLevelDestination.PEOPLE -> peopleBadgeCount
                            TopLevelDestination.CALLS -> callsBadgeCount
                            TopLevelDestination.PROFILE, TopLevelDestination.DAILY -> 0
                        }
                        val icon = if (selected) destination.selectedIcon else destination.unselectedIcon
                        if (badgeCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                    ) {
                                        Text(if (badgeCount > 99) "99+" else "$badgeCount")
                                    }
                                },
                            ) {
                                Icon(icon, contentDescription = label, modifier = Modifier.size(if (compactLabels) 22.dp else 24.dp))
                            }
                        } else {
                            Icon(icon, contentDescription = label, modifier = Modifier.size(if (compactLabels) 22.dp else 24.dp))
                        }
                    },
                    label = {
                        Text(
                            text = label,
                            style = if (compactLabels) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
        }
    }
    }
}
