package com.kodax.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kodax.app.KodaxAppContainer
import com.kodax.app.authentication.AuthScreen
import com.kodax.app.authentication.AuthViewModel
import com.kodax.app.presentation.chat.ChatListScreen
import com.kodax.app.presentation.chat.ChatThreadScreen
import com.kodax.app.presentation.chat.ChatViewModel
import com.kodax.app.presentation.live.GoLiveScreen
import com.kodax.app.presentation.live.GoLiveViewModel
import com.kodax.app.presentation.live.LiveDiscoveryScreen
import com.kodax.app.presentation.live.LiveDiscoveryViewModel
import com.kodax.app.presentation.live.LiveViewerScreen
import com.kodax.app.presentation.live.LiveViewerViewModel
import com.kodax.app.presentation.profile.EditProfileScreen
import com.kodax.app.presentation.profile.ProfileScreen
import com.kodax.app.presentation.profile.ProfileViewModel
import com.kodax.app.presentation.profile.SettingsScreen
import com.kodax.app.presentation.theme.KodaxBlack
import com.kodax.app.presentation.theme.KodaxGlassBorderStrong
import com.kodax.app.presentation.theme.KodaxTextMuted
import com.kodax.app.presentation.theme.KodaxWhite
import com.kodax.app.services.ScreenBroadcastService

sealed class TopTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    data object Live : TopTab("live", "LIVE", Icons.Outlined.LiveTv)
    data object Chat : TopTab("chat", "CHAT", Icons.Outlined.ChatBubbleOutline)
    data object Me : TopTab("me", "ME", Icons.Outlined.PersonOutline)
}

object KodaxRoutes {
    const val LIVE = "live"
    const val CHAT = "chat"
    const val ME = "me"
    const val AUTH = "auth"
    const val GO_LIVE = "go_live"
    const val WATCH_STREAM = "watch/{streamId}"
    const val CHAT_THREAD = "chat_thread/{conversationId}"
    const val EDIT_PROFILE = "edit_profile"
    const val SETTINGS = "settings"

    fun watchStream(streamId: String) = "watch/$streamId"
    fun chatThread(conversationId: String) = "chat_thread/$conversationId"
}

@Composable
fun KodaxNavHost(container: KodaxAppContainer) {
    val navController = rememberNavController()

    val authViewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.Factory(container.authRepository, container.userRepository)
    )
    val discoveryViewModel: LiveDiscoveryViewModel = viewModel(
        factory = LiveDiscoveryViewModel.Factory(container.streamRepository)
    )
    val chatViewModel: ChatViewModel = viewModel(
        factory = ChatViewModel.Factory(
            currentUserFlow = authViewModel.currentUser,
            chatRepository = container.chatRepository,
            userRepository = container.userRepository
        )
    )
    val profileViewModel: ProfileViewModel = viewModel(
        factory = ProfileViewModel.Factory(
            currentUserFlow = authViewModel.currentUser,
            authRepository = container.authRepository,
            userRepository = container.userRepository,
            notificationRepository = container.notificationRepository
        )
    )

    val currentUser by authViewModel.currentUser.collectAsStateWithLifecycle()
    val chatListState by chatViewModel.listUiState.collectAsStateWithLifecycle()
    val broadcastState by ScreenBroadcastService.broadcastState.collectAsStateWithLifecycle()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val topTabRoutes = setOf(KodaxRoutes.LIVE, KodaxRoutes.CHAT, KodaxRoutes.ME)
    val showBottomBar = currentDestination?.route in topTabRoutes

    Scaffold(
        containerColor = KodaxBlack,
        bottomBar = {
            if (showBottomBar) {
                KodaxGlassBottomBar(
                    tabs = listOf(TopTab.Live, TopTab.Chat, TopTab.Me),
                    currentRoute = currentDestination?.route,
                    unreadChatCount = chatListState.totalUnreadCount,
                    isBroadcasting = broadcastState.isLive,
                    onSelectTab = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(KodaxBlack)
                .padding(bottom = if (showBottomBar) 0.dp else innerPadding.calculateBottomPadding())
        ) {
            NavHost(
                navController = navController,
                startDestination = KodaxRoutes.LIVE,
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Up,
                        animationSpec = tween(220)
                    )
                },
                exitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Down,
                        animationSpec = tween(220)
                    )
                }
            ) {
                composable(KodaxRoutes.LIVE) {
                    LiveDiscoveryScreen(
                        viewModel = discoveryViewModel,
                        currentUser = currentUser,
                        onWatchStream = { streamId ->
                            navController.navigate(KodaxRoutes.watchStream(streamId))
                        },
                        onGoLive = {
                            navController.navigate(KodaxRoutes.GO_LIVE)
                        },
                        onOpenAuth = {
                            navController.navigate(KodaxRoutes.AUTH)
                        }
                    )
                }

                composable(KodaxRoutes.CHAT) {
                    ChatListScreen(
                        viewModel = chatViewModel,
                        currentUser = currentUser,
                        onOpenConversation = { convId ->
                            navController.navigate(KodaxRoutes.chatThread(convId))
                        },
                        onOpenAuth = {
                            navController.navigate(KodaxRoutes.AUTH)
                        }
                    )
                }

                composable(KodaxRoutes.ME) {
                    ProfileScreen(
                        viewModel = profileViewModel,
                        onEditProfile = { navController.navigate(KodaxRoutes.EDIT_PROFILE) },
                        onOpenSettings = { navController.navigate(KodaxRoutes.SETTINGS) },
                        onOpenGoLive = { navController.navigate(KodaxRoutes.GO_LIVE) },
                        onOpenAuth = { navController.navigate(KodaxRoutes.AUTH) }
                    )
                }

                composable(KodaxRoutes.AUTH) {
                    AuthScreen(
                        viewModel = authViewModel,
                        firebaseConfigured = container.firebaseClient.isConfigured,
                        firebaseSetupMessage = container.firebaseClient.configurationError,
                        onAuthenticated = {
                            navController.popBackStack()
                        },
                        onContinueAsGuest = {
                            navController.popBackStack()
                        }
                    )
                }

                composable(KodaxRoutes.GO_LIVE) {
                    val goLiveViewModel: GoLiveViewModel = viewModel(
                        factory = GoLiveViewModel.Factory(
                            streamRepository = container.streamRepository,
                            tokenRepository = container.streamingTokenRepository
                        )
                    )
                    GoLiveScreen(
                        viewModel = goLiveViewModel,
                        currentUser = currentUser,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = KodaxRoutes.WATCH_STREAM,
                    arguments = listOf(navArgument("streamId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val streamId = backStackEntry.arguments?.getString("streamId") ?: ""
                    val viewerViewModel: LiveViewerViewModel = viewModel(
                        factory = LiveViewerViewModel.Factory(
                            streamId = streamId,
                            streamRepository = container.streamRepository,
                            userRepository = container.userRepository,
                            chatRepository = container.chatRepository,
                            tokenRepository = container.streamingTokenRepository,
                            zegoEngineManager = container.zegoEngineManager
                        )
                    )
                    LiveViewerScreen(
                        viewModel = viewerViewModel,
                        currentUser = currentUser,
                        onBack = { navController.popBackStack() },
                        onOpenAuth = { navController.navigate(KodaxRoutes.AUTH) }
                    )
                }

                composable(
                    route = KodaxRoutes.CHAT_THREAD,
                    arguments = listOf(navArgument("conversationId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val convId = backStackEntry.arguments?.getString("conversationId") ?: ""
                    ChatThreadScreen(
                        conversationId = convId,
                        viewModel = chatViewModel,
                        currentUser = currentUser,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(KodaxRoutes.EDIT_PROFILE) {
                    EditProfileScreen(
                        viewModel = profileViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(KodaxRoutes.SETTINGS) {
                    SettingsScreen(
                        viewModel = profileViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}

@Composable
private fun KodaxGlassBottomBar(
    tabs: List<TopTab>,
    currentRoute: String?,
    unreadChatCount: Long,
    isBroadcasting: Boolean,
    onSelectTab: (TopTab) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xE6121212))
                .border(1.dp, KodaxGlassBorderStrong, RoundedCornerShape(22.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) Color(0x1FFFFFFF) else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) KodaxWhite else KodaxTextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        if (tab == TopTab.Chat && unreadChatCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(KodaxWhite)
                            )
                        }
                        if (tab == TopTab.Live && isBroadcasting) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(KodaxWhite)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) KodaxWhite else KodaxTextMuted
                    )
                }
            }
        }
    }
}
