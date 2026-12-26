package com.chatnova.app.ui.main

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.chatnova.app.data.LastSeenWriter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.net.Uri
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chatnova.app.data.MyAccount
import com.chatnova.app.data.Repositories
import com.chatnova.app.ui.admin.AdminScreen
import com.chatnova.app.ui.assistant.AssistantScreen
import com.chatnova.app.ui.chat.ChatScreen
import com.chatnova.app.ui.chat.ChatsListScreen
import com.chatnova.app.ui.channels.ChannelScreen
import com.chatnova.app.ui.channels.ChannelsListScreen
import com.chatnova.app.ui.contacts.ContactsScreen
import com.chatnova.app.ui.friends.FriendsScreen
import com.chatnova.app.ui.friends.UserProfileScreen
import com.chatnova.app.ui.funzone.FunZoneHubScreen
import com.chatnova.app.ui.funzone.GameScreen
import com.chatnova.app.ui.home.CreatePostScreen
import com.chatnova.app.ui.home.HomeScreen
import com.chatnova.app.ui.home.PostDetailScreen
import com.chatnova.app.ui.home.TagScreen
import com.chatnova.app.ui.notifications.NotificationsScreen
import com.chatnova.app.ui.reels.ReelsScreen
import com.chatnova.app.ui.groups.CreateGroupScreen
import com.chatnova.app.ui.groups.GroupChatScreen
import com.chatnova.app.ui.groups.GroupInfoScreen
import com.chatnova.app.ui.groups.GroupListScreen
import com.chatnova.app.ui.profile.ProfileEditorMode
import com.chatnova.app.ui.profile.ProfileEditorScreen
import com.chatnova.app.ui.search.SearchScreen
import com.chatnova.app.prefs.OnboardingPrefs
import com.chatnova.app.ui.scanner.ScannerScreen
import com.chatnova.app.ui.settings.SettingsScreen
import com.chatnova.app.ui.stories.StoriesScreen
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

object Routes {
    const val HOME = "home"
    const val CHATS = "chats"
    const val STORIES = "stories"
    const val FRIENDS = "friends"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    const val PROFILE_EDIT = "profile/edit"
    const val CHAT = "chat/{peerUid}"
    const val USER = "user/{peerUid}"
    const val GROUPS = "groups"
    const val GROUP_CREATE = "groups/create"
    const val GROUP = "group/{groupId}"
    const val GROUP_INFO = "group/{groupId}/info"
    const val ADMIN = "admin"
    const val CONTACTS = "contacts"
    const val CHANNELS = "channels"
    const val CHANNEL = "channel/{channelId}"
    const val ASSISTANT = "assistant"
    const val FUN = "fun"
    const val GAME = "fun/game/{gameId}"
    const val REELS = "reels"
    const val NOTIFICATIONS = "notifications"
    const val COMPOSE = "compose"
    const val POST = "post/{postId}"
    const val TAG = "tag/{tag}"
    const val SCANNER = "scanner"

    fun chat(peerUid: String): String = "chat/$peerUid"
    fun user(peerUid: String): String = "user/$peerUid"
    fun group(groupId: String): String = "group/$groupId"
    fun groupInfo(groupId: String): String = "group/$groupId/info"
    fun channel(channelId: String): String = "channel/$channelId"
    fun game(gameId: String): String = "fun/game/$gameId"
    fun post(postId: String): String = "post/$postId"
    fun tag(tag: String): String = "tag/${Uri.encode(tag)}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Filled.Home),
    Tab(Routes.CHATS, "Chats", Icons.Filled.Chat),
    Tab(Routes.FUN, "Fun Zone", Icons.Filled.Star),
    Tab(Routes.REELS, "Reels", Icons.Filled.PlayArrow),
    Tab(Routes.PROFILE, "Profile", Icons.Filled.Person),
)

private val tabRoutes = tabs.map { it.route }.toSet()

/** Only reached after sign-in and a loaded profile. */
@Composable
fun MainScaffold(
    repos: Repositories,
    account: MyAccount,
    onRefresh: () -> Unit,
) {
    val navController = rememberNavController()
    val uid = account.profile.uid

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Admin check: shows the admin entry only. Firestore rules decide what an admin can do.
    var isAdmin by remember(uid) { mutableStateOf(false) }
    LaunchedEffect(uid) {
        isAdmin = try {
            repos.admin.isAdmin(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    LaunchedEffect(uid) {
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            repos.users.saveFcmToken(uid, token)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Token is saved again on the next launch, so a failure here is not shown.
        }
    }

    // Last seen: written when the app comes to the front and when it goes to the background.
    // LastSeenWriter limits writes to one per 2 minutes.
    val lifecycleOwner = LocalLifecycleOwner.current
    val lastSeenScope = rememberCoroutineScope()
    DisposableEffect(lifecycleOwner, uid) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_STOP) {
                lastSeenScope.launch {
                    LastSeenWriter.touch(repos.users, uid)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val backEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backEntry?.destination?.route

    BackHandler(enabled = currentRoute != null && currentRoute in tabRoutes && currentRoute != Routes.HOME) {
        navigateTab(navController, Routes.HOME)
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = { navigateTab(navController, tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    repos = repos,
                    account = account,
                    onOpenSearch = { navController.navigate(Routes.SEARCH) },
                    onOpenAssistant = { navController.navigate(Routes.ASSISTANT) },
                    onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                    onOpenScanner = { navController.navigate(Routes.SCANNER) },
                    onCompose = { navController.navigate(Routes.COMPOSE) },
                    onOpenPost = { id -> navController.navigate(Routes.post(id)) },
                    onOpenAuthor = { peer -> navController.navigate(Routes.user(peer)) },
                    onOpenTag = { tag -> navController.navigate(Routes.tag(tag)) },
                )
            }
            composable(Routes.FUN) {
                FunZoneHubScreen(
                    repos = repos,
                    uid = uid,
                    onOpenGame = { id -> navController.navigate(Routes.game(id)) },
                )
            }
            composable(
                route = Routes.GAME,
                arguments = listOf(navArgument("gameId") { type = NavType.StringType }),
            ) { entry ->
                GameScreen(
                    repos = repos,
                    uid = uid,
                    gameId = entry.arguments?.getString("gameId").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.REELS) {
                ReelsScreen()
            }
            composable(Routes.NOTIFICATIONS) {
                NotificationsScreen(
                    repos = repos,
                    uid = uid,
                    onBack = { navController.popBackStack() },
                    onOpenPost = { id -> navController.navigate(Routes.post(id)) },
                    onOpenAuthor = { peer -> navController.navigate(Routes.user(peer)) },
                )
            }
            composable(Routes.COMPOSE) {
                CreatePostScreen(
                    repos = repos,
                    uid = uid,
                    onBack = { navController.popBackStack() },
                    onPosted = { navController.popBackStack() },
                )
            }
            composable(
                route = Routes.POST,
                arguments = listOf(navArgument("postId") { type = NavType.StringType }),
            ) { entry ->
                PostDetailScreen(
                    repos = repos,
                    uid = uid,
                    postId = entry.arguments?.getString("postId").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenAuthor = { peer -> navController.navigate(Routes.user(peer)) },
                    onOpenTag = { tag -> navController.navigate(Routes.tag(tag)) },
                )
            }
            composable(
                route = Routes.TAG,
                arguments = listOf(navArgument("tag") { type = NavType.StringType }),
            ) { entry ->
                TagScreen(
                    repos = repos,
                    uid = uid,
                    tag = entry.arguments?.getString("tag").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenPost = { id -> navController.navigate(Routes.post(id)) },
                    onOpenAuthor = { peer -> navController.navigate(Routes.user(peer)) },
                    onOpenTag = { tag -> navController.navigate(Routes.tag(tag)) },
                )
            }
            composable(Routes.ASSISTANT) {
                AssistantScreen(
                    repos = repos,
                    myUid = uid,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.CHATS) {
                ChatsListScreen(
                    repos = repos,
                    myUid = uid,
                    onOpenSearch = { navController.navigate(Routes.SEARCH) },
                    onOpenChat = { peer -> navController.navigate(Routes.chat(peer)) },
                    onOpenGroups = { navController.navigate(Routes.GROUPS) },
                    onOpenContacts = { navController.navigate(Routes.CONTACTS) },
                    onOpenChannels = { navController.navigate(Routes.CHANNELS) },
                )
            }
            composable(Routes.CONTACTS) {
                ContactsScreen(
                    repos = repos,
                    myUid = uid,
                    onBack = { navController.popBackStack() },
                    onOpenChat = { peer -> navController.navigate(Routes.chat(peer)) },
                    onOpenProfile = { peer -> navController.navigate(Routes.user(peer)) },
                )
            }
            composable(Routes.CHANNELS) {
                ChannelsListScreen(
                    repos = repos,
                    myUid = uid,
                    onBack = { navController.popBackStack() },
                    onOpenChannel = { id -> navController.navigate(Routes.channel(id)) },
                )
            }
            composable(
                route = Routes.CHANNEL,
                arguments = listOf(navArgument("channelId") { type = NavType.StringType }),
            ) { entry ->
                ChannelScreen(
                    repos = repos,
                    myUid = uid,
                    channelId = entry.arguments?.getString("channelId").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.GROUPS) {
                GroupListScreen(
                    repos = repos,
                    myUid = uid,
                    onBack = { navController.popBackStack() },
                    onOpenGroup = { id -> navController.navigate(Routes.group(id)) },
                    onCreate = { navController.navigate(Routes.GROUP_CREATE) },
                )
            }
            composable(Routes.GROUP_CREATE) {
                CreateGroupScreen(
                    repos = repos,
                    myUid = uid,
                    onBack = { navController.popBackStack() },
                    onCreated = { id ->
                        navController.navigate(Routes.group(id)) {
                            popUpTo(Routes.GROUPS) { inclusive = false }
                        }
                    },
                )
            }
            composable(
                route = Routes.GROUP,
                arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
            ) { entry ->
                GroupChatScreen(
                    repos = repos,
                    myUid = uid,
                    groupId = entry.arguments?.getString("groupId").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenInfo = {
                        navController.navigate(Routes.groupInfo(entry.arguments?.getString("groupId").orEmpty()))
                    },
                )
            }
            composable(
                route = Routes.GROUP_INFO,
                arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
            ) { entry ->
                GroupInfoScreen(
                    repos = repos,
                    myUid = uid,
                    groupId = entry.arguments?.getString("groupId").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.STORIES) {
                StoriesScreen(
                    repos = repos,
                    myUid = uid,
                    myName = account.profile.fullName,
                    myPhoto = account.profile.photoUrl,
                )
            }
            composable(Routes.FRIENDS) {
                FriendsScreen(
                    friendRepo = repos.friends,
                    users = repos.users,
                    selfUid = uid,
                    onOpenProfile = { peer -> navController.navigate(Routes.user(peer)) },
                )
            }
            composable(Routes.PROFILE) {
                var followers by remember(uid) { mutableStateOf<Long?>(null) }
                var following by remember(uid) { mutableStateOf<Long?>(null) }
                LaunchedEffect(uid) {
                    try {
                        followers = repos.social.followerCount(uid)
                        following = repos.social.followingCount(uid)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Counts stay as a dash when they cannot be loaded.
                    }
                }
                ProfileScreen(
                    account = account,
                    onEdit = { navController.navigate(Routes.PROFILE_EDIT) },
                    onSettings = { navController.navigate(Routes.SETTINGS) },
                    isAdmin = isAdmin,
                    onOpenAdmin = { navController.navigate(Routes.ADMIN) },
                    followers = followers,
                    following = following,
                    onOpenFriends = { navController.navigate(Routes.FRIENDS) },
                    onOpenStories = { navController.navigate(Routes.STORIES) },
                )
            }
            composable(Routes.ADMIN) {
                if (isAdmin) {
                    AdminScreen(
                        repos = repos,
                        myUid = uid,
                        onBack = { navController.popBackStack() },
                    )
                } else {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                }
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onSignOut = { repos.auth.signOut() },
                    onOpenBlocked = { navController.navigate(Routes.FRIENDS) },
                    onEditProfile = { navController.navigate(Routes.PROFILE_EDIT) },
                    onOpenScanner = { navController.navigate(Routes.SCANNER) },
                    onShowTour = { OnboardingPrefs.open() },
                    friends = repos.friends,
                    users = repos.users,
                    uid = uid,
                    phone = account.phone,
                )
            }
            composable(Routes.SCANNER) {
                ScannerScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SEARCH) {
                SearchScreen(
                    repos = repos,
                    uid = uid,
                    onBack = { navController.popBackStack() },
                    onOpenProfile = { profile -> navController.navigate(Routes.user(profile.uid)) },
                )
            }
            composable(
                route = Routes.USER,
                arguments = listOf(navArgument("peerUid") { type = NavType.StringType }),
            ) { entry ->
                UserProfileScreen(
                    friendRepo = repos.friends,
                    users = repos.users,
                    selfUid = uid,
                    peerUid = entry.arguments?.getString("peerUid").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenChat = { peer -> navController.navigate(Routes.chat(peer)) },
                )
            }
            composable(Routes.PROFILE_EDIT) {
                ProfileEditorScreen(
                    repos = repos,
                    mode = ProfileEditorMode.EDIT,
                    initial = account.profile,
                    onDone = {
                        onRefresh()
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = Routes.CHAT,
                arguments = listOf(navArgument("peerUid") { type = NavType.StringType }),
            ) { entry ->
                ChatScreen(
                    repos = repos,
                    peerUid = entry.arguments?.getString("peerUid").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenProfile = { peer -> navController.navigate(Routes.user(peer)) },
                )
            }
        }
    }
}

private fun navigateTab(navController: androidx.navigation.NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
