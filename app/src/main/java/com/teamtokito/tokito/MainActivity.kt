package com.teamtokito.tokito

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.teamtokito.tokito.automation.ActionExecutor
import com.teamtokito.tokito.automation.AppLauncher
import com.teamtokito.tokito.automation.AssistantIntentDispatcher
import com.teamtokito.tokito.automation.ReminderScheduler
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.services.TtsEngine
import com.teamtokito.tokito.ui.TokitoTabBar
import com.teamtokito.tokito.ui.Tab
import com.teamtokito.tokito.ui.TabBarHeight
import com.teamtokito.tokito.ui.DockedBarHeight
import com.teamtokito.tokito.ui.components.GlassEnvironment
import com.teamtokito.tokito.ui.components.glassBackdrop
import com.teamtokito.tokito.ui.components.LocalBottomChrome
import com.teamtokito.tokito.ui.components.LocalGlass
import com.teamtokito.tokito.ui.components.LocalTabBarScrollConnection
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.teamtokito.tokito.ui.components.floatingtabbar.FloatingTabBarInlineBehavior
import com.teamtokito.tokito.ui.components.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.teamtokito.tokito.ui.components.rememberReducedMotion
import com.teamtokito.tokito.security.AppLock
import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.components.AppMenuActions
import com.teamtokito.tokito.ui.components.LocalAppMenu
import com.teamtokito.tokito.ui.screens.TokitoSplash
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.teamtokito.tokito.ui.screens.BackupScreen
import com.teamtokito.tokito.ui.screens.LockScreen
import com.teamtokito.tokito.ui.settings.DocumentViewerScreen
import androidx.compose.runtime.LaunchedEffect
import com.teamtokito.tokito.ui.screens.AppearanceScreen
import com.teamtokito.tokito.ui.screens.AskScreen
import com.teamtokito.tokito.ui.screens.ClearActions
import com.teamtokito.tokito.ui.screens.AuthScreen
import com.teamtokito.tokito.ui.screens.KnowsScreen
import com.teamtokito.tokito.ui.screens.LibraryActions
import com.teamtokito.tokito.ui.screens.LibraryScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamtokito.tokito.ui.screens.OnboardingStepperScreen
import com.teamtokito.tokito.ui.screens.PermissionsOnboardingScreen
import com.teamtokito.tokito.ui.screens.SettingsScreen
import com.teamtokito.tokito.ui.screens.StoredCounts
import com.teamtokito.tokito.ui.screens.TodayScreen
import com.teamtokito.tokito.ui.screens.UrgentScreen
import com.teamtokito.tokito.ui.settings.ProfileScreen
import com.teamtokito.tokito.ui.theme.LocalThemeController
import com.teamtokito.tokito.ui.theme.ThemeMode
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoTheme
import com.teamtokito.tokito.ui.theme.rememberTokitoThemeController
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Every destination. Three are tabs; the rest are pushed on top of one. */
object Routes {
    const val TODAY = "today"
    const val ASK = "ask"
    const val LIBRARY = "library"
    const val URGENT = "today/urgent"
    const val SETTINGS = "settings"
    const val APPEARANCE = "settings/appearance"
    const val PROFILE = "settings/profile"
    const val EMAIL = "library/email"
    const val SYNC = "settings/sync"
    const val ROLES = "settings/roles"
    const val PROTECTION = "settings/protection"

    const val BACKUP = "settings/backup"
    const val DOCUMENT = "settings/profile/doc/{id}"
    fun document(id: Long) = "settings/profile/doc/$id"
    const val KNOWS = "library/knows"

    val roots = setOf(TODAY, ASK, LIBRARY)
    fun tabOf(route: String?): Tab? = when {
        route == null -> null
        route == TODAY -> Tab.Today
        route == ASK -> Tab.Ask
        route == LIBRARY -> Tab.Library
        route.startsWith("$TODAY/") -> Tab.Today
        route.startsWith("$ASK/") -> Tab.Ask
        route.startsWith("$LIBRARY/") -> Tab.Library
        else -> null
    }
}

// FragmentActivity (a ComponentActivity) because BiometricPrompt needs one for the app lock.
class MainActivity : FragmentActivity() {
    private var ttsEngine: TtsEngine? = null
    private var widgetActionState by mutableStateOf<String?>(null)
    /** An emailed reset or verification link waiting for the sign-in screen. */
    private var authLinkState by mutableStateOf<android.net.Uri?>(null)
    /** Sign-in stays up after the link itself is used, for example to choose the new password. */
    private var authOpen by mutableStateOf(false)

    private fun readAuthLink(intent: Intent?) {
        intent?.data?.takeIf { it.scheme == "com.teamtokito.tokito" && it.host == "auth" }?.let { authLinkState = it; authOpen = true }
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.teamtokito.tokito.ui.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The system starting window (brand-dark, no icon) hands over to TokitoSplash.
        installSplashScreen()
        // Content draws behind the status and navigation bars; the glass bars sit over it.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After setContent has run (this is posted), so the overlay is added on top of the screen.
        window.decorView.post { com.teamtokito.tokito.ui.components.installMessageHost(this) }
        widgetActionState = intent?.getStringExtra(TokitoWidgetProvider.EXTRA_WIDGET_ACTION)
        readAuthLink(intent)


        // A lost Keystore key makes the vault, and so the database passphrase, unreadable. Offer a
        // clean start instead of crashing on every launch.
        if (runCatching { (application as TokitoApp).database }.isFailure) {
            setContent { com.teamtokito.tokito.ui.screens.VaultRecoveryScreen(this) }
            return
        }

        val tts = TtsEngine(this)
        ttsEngine = tts

        setContent {
            val themeController = rememberTokitoThemeController(this)
            val themeConfig = themeController.config
            CompositionLocalProvider(LocalThemeController provides themeController) {
            TokitoTheme(config = themeConfig) {
                val navController = rememberNavController()
                val scope = rememberCoroutineScope()
                val context = LocalContext.current
                val app = application as TokitoApp

                val appLauncher = remember { AppLauncher(context) }
                val actionExecutor = remember { ActionExecutor(context, app.database) }
                val dispatcher = remember { AssistantIntentDispatcher(context, appLauncher, tts, actionExecutor) }

                val db = app.database

                // ----- Voice mode (the orb to the right of the tab bar)
                val voiceEvents by remember(db) { db.eventDao().getAllEvents() }.collectAsStateWithLifecycle(initialValue = emptyList())
                val voiceMemories by remember(db) { db.memoryDao().getAllMemories() }.collectAsStateWithLifecycle(initialValue = emptyList())
                var voiceOpen by remember { mutableStateOf(false) }
                val micLauncher = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) voiceOpen = true else android.widget.Toast.makeText(context, context.getString(R.string.vm_no_mic), android.widget.Toast.LENGTH_LONG).show()
                }
                fun openVoice() {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) voiceOpen = true
                    else micLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                }

                // ----- Profile header name (minimal global observer)
                val profile by remember { db.userProfileDao().getUserProfile() }.collectAsStateWithLifecycle(initialValue = null)
                val profileName = profile?.let { listOf(it.firstName, it.lastName).filter(String::isNotBlank).joinToString(" ") }?.takeIf { it.isNotBlank() }

                // ----- Preferences
                val prefs = remember { context.getSharedPreferences("tokito_prefs", MODE_PRIVATE) }
                var onboarded by remember { mutableStateOf(prefs.getBoolean("permissions_seen", false)) }
                // No sign-in on first launch: Tokito works without an account, and Backup asks for one only
                // when it is used. Right after signing in: restore the account's backup, or set one up.
                var offerBackup by rememberSaveable { mutableStateOf(false) }
                var stepperOnboarded by remember {
                    mutableStateOf(prefs.getBoolean("onboarding_stepper_completed", false))
                }


                // ----- App lock
                var locked by remember { mutableStateOf(AppLock.appNeedsUnlock(context)) }

                // ----- Splash: once per launch. The full wake-up plays on the first launch after
                // install, a short one after that.
                var showSplash by rememberSaveable { mutableStateOf(true) }
                val fullSplash = remember { !prefs.getBoolean("splash_full_seen", false) }
                // The app is composed only once the splash says so (see TokitoSplash).
                var contentReady by rememberSaveable { mutableStateOf(!showSplash) }
                // Light status-bar icons over the dark splash, then back to following the theme.
                val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
                val darkTheme = when (themeConfig.themeMode) {
                    ThemeMode.SYSTEM -> systemDark
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                LaunchedEffect(showSplash, darkTheme) {
                    if (showSplash) {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        )
                    } else if (darkTheme) {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        )
                    } else {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                        )
                    }
                }

                fun gated(p: com.teamtokito.tokito.security.Permission, go: () -> Unit) {
                    if (com.teamtokito.tokito.security.Rbac.require(context, p)) go()
                    else android.widget.Toast.makeText(context, context.getString(R.string.rl_forbidden), android.widget.Toast.LENGTH_SHORT).show()
                }

                val menuActions = remember(navController, profileName) {
                    AppMenuActions(
                        profileName = profileName,
                        onPersonalDetails = { gated(com.teamtokito.tokito.security.Permission.ViewPersonalData) { navController.navigate(Routes.PROFILE) { launchSingleTop = true } } },
                        onBackup = { gated(com.teamtokito.tokito.security.Permission.ChangeSettings) { navController.navigate(Routes.BACKUP) { launchSingleTop = true } } },
                        onAppearance = { navController.navigate(Routes.APPEARANCE) { launchSingleTop = true } },
                        onSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } }
                    )
                }

                val libraryActions = remember {
                    LibraryActions(
                        onMarkHandled = { n -> scope.launch { db.notificationDao().markProcessed(n.id) } },
                        onDeleteNotification = { n -> scope.launch { db.notificationDao().deleteNotification(n) } },
                        onSaveMemory = { existing, key, value, category ->
                            scope.launch {
                                val dao = db.memoryDao()
                                if (existing != null) {
                                    dao.updateMemory(existing.copy(key = key, value = value, category = category, updatedAt = System.currentTimeMillis()))
                                } else {
                                    val same = dao.findMemory(key, category)
                                    if (same != null) dao.updateMemory(same.copy(value = value, updatedAt = System.currentTimeMillis()))
                                    else dao.insertMemory(Memory(key = key, value = value, category = category))
                                }
                            }
                        },
                        onDeleteMemory = { m -> scope.launch { db.memoryDao().deleteMemory(m) } }
                    )
                }

                // Done removes the item, so an accidental tap or swipe can be taken back.
                fun finishEvents(items: List<com.teamtokito.tokito.db.CapturedEvent>) {
                    scope.launch {
                        items.forEach { db.eventDao().deleteEvent(it) }
                        com.teamtokito.tokito.ui.components.Messages.show(
                            context.getString(R.string.td_done_msg),
                            context.getString(R.string.c_undo) to { scope.launch { items.forEach { db.eventDao().insertEvent(it) } } }
                        )
                    }
                }

                val clearActions = remember {
                    ClearActions(
                        found = { scope.launch { db.notificationDao().deleteAllNotifications() } },
                        known = { scope.launch { db.memoryDao().deleteAllMemories() } },
                        messages = { scope.launch { app.clearChatHistorySync() } },
                        did = { scope.launch { db.automationHistoryDao().deleteAllHistory() } },
                        everything = {
                            scope.launch {
                                db.eventDao().deleteAllEvents()
                                db.notificationDao().deleteAllNotifications()
                                app.clearChatHistorySync()
                                db.automationHistoryDao().deleteAllHistory()
                                // Cancel armed alarms before dropping their rows.
                                db.reminderDao().getUpcoming(0L).forEach { ReminderScheduler.cancel(context, it.taskId) }
                                db.reminderDao().deleteAll()
                                db.taskDao().deleteAllTasks()
                                db.memoryDao().deleteAllMemories()
                            }
                        }
                    )
                }

                // ----- Glass: permanent window backdrop + haze for the floating tab bar.
                val hazeState = rememberHazeState()
                val layerBackdrop = rememberLayerBackdrop()
                val glass = remember(hazeState, layerBackdrop) { GlassEnvironment(hazeState, layerBackdrop) }

                val tabScrollConnection = rememberFloatingTabBarScrollConnection(
                    inlineBehavior = if (themeConfig.glass.floatingNavBar && themeConfig.glass.collapseNavBarOnScroll) {
                        FloatingTabBarInlineBehavior.OnScrollDown
                    } else {
                        FloatingTabBarInlineBehavior.Never
                    }
                )

                val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val layoutDirection = LocalLayoutDirection.current
                val startCutoutInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Start).asPaddingValues().calculateStartPadding(layoutDirection)
                val rail = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840
                val railWidth = 88.dp
                val bottomChrome = when {
                    rail || !stepperOnboarded || !onboarded -> navInset
                    themeConfig.glass.floatingNavBar -> navInset + TabBarHeight + Space.xxl
                    else -> navInset + DockedBarHeight
                }

                CompositionLocalProvider(
                    LocalGlass provides glass,
                    LocalBottomChrome provides bottomChrome,
                    LocalTabBarScrollConnection provides tabScrollConnection,
                    LocalAppMenu provides menuActions
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Tokito.colors.background)) {
                        if (!contentReady) {
                            // Nothing yet: the splash covers the screen.
                        } else if (authOpen) {
                            AuthScreen(
                                link = authLinkState,
                                onLinkConsumed = { authLinkState = null },
                                onAuthenticated = {
                                    authOpen = false
                                    offerBackup = !com.teamtokito.tokito.backup.BackupManager.hasPassword(context)
                                },
                                onSkip = { authOpen = false },
                                onBack = { authOpen = false }
                            )
                        } else if (offerBackup) {
                            androidx.activity.compose.BackHandler { offerBackup = false }
                            BackupScreen(onSkip = { offerBackup = false })
                        } else if (!stepperOnboarded) {
                            OnboardingStepperScreen(
                                onFinished = {
                                    prefs.edit().putBoolean("onboarding_stepper_completed", true).apply()
                                    stepperOnboarded = true
                                }
                            )
                        } else if (!onboarded) {
                            PermissionsOnboardingScreen(onAllPermissionsGranted = {
                                prefs.edit().putBoolean("permissions_seen", true).apply()
                                onboarded = true
                            })
                        } else {
                            // Collect core streams once above NavHost so tab/subscreen transitions
                            // never flash null-loading skeletons or jump layout height mid-animation.
                            val allEventsOrNull by remember(db) { db.eventDao().getAllEvents() }
                                .collectAsStateWithLifecycle(initialValue = null as List<com.teamtokito.tokito.db.CapturedEvent>?)
                            val allMemoriesOrNull by remember(db) { db.memoryDao().getAllMemories() }
                                .collectAsStateWithLifecycle(initialValue = null as List<Memory>?)
                            val memoryCategories by remember(db) { db.memoryDao().getCategories() }
                                .collectAsStateWithLifecycle(initialValue = emptyList())
                            val allNotificationsOrNull by remember(db) { db.notificationDao().getAllNotifications() }
                                .collectAsStateWithLifecycle(initialValue = null as List<com.teamtokito.tokito.db.entities.NotificationEntity>?)
                            val allChatHistory by remember(db) { db.chatHistoryDao().getAllMessages() }
                                .collectAsStateWithLifecycle(initialValue = emptyList())

                            Box(modifier = Modifier.fillMaxSize().glassBackdrop()) {
                                Box(Modifier.fillMaxSize().padding(start = if (rail) railWidth + startCutoutInset else 0.dp)) {
                                TokitoNavHost(navController = navController) {
                                composable(Routes.TODAY) {
                                    TodayScreen(
                                        events = allEventsOrNull.orEmpty(),
                                        loading = allEventsOrNull == null,
                                        onDone = { e -> finishEvents(listOf(e)) },
                                        onOpenUrgent = { navController.navigate(Routes.URGENT) { launchSingleTop = true } },
                                        onOpenProtection = { navController.navigate(Routes.PROTECTION) { launchSingleTop = true } },
                                        onOpenAsk = { navController.selectTab(Tab.Ask, Routes.TODAY) },
                                        onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } }
                                    )
                                }
                                composable(Routes.URGENT) { entry ->
                                    UrgentScreen(
                                        events = allEventsOrNull.orEmpty(),
                                        loading = allEventsOrNull == null,
                                        onDone = { e -> finishEvents(listOf(e)) },
                                        onMarkAllDone = { items -> finishEvents(items) },
                                        onOpenAsk = { navController.selectTab(Tab.Ask, entry.destination.route) },
                                        onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                                        onBack = { navController.safePopFrom(entry) }
                                    )
                                }
                                composable(Routes.ASK) {
                                    AskScreen(
                                        events = allEventsOrNull.orEmpty(),
                                        notifications = allNotificationsOrNull.orEmpty(),
                                        chatHistory = allChatHistory,
                                        memories = allMemoriesOrNull.orEmpty(),
                                        dispatcher = dispatcher,
                                        onSaveMessage = { m -> scope.launch { app.writeMessageSync(m) } },
                                        onClearChatHistory = { scope.launch { app.clearChatHistorySync() } },
                                        onDeleteThread = { tid -> scope.launch { db.chatHistoryDao().deleteThread(tid) } },
                                        onDeleteMessagesFrom = { tid, ts -> scope.launch { db.chatHistoryDao().deleteMessagesFrom(tid, ts) } },
                                        onSaveMemory = { key, value -> libraryActions.onSaveMemory(null, key, value, "General") },
                                        ttsEngine = tts
                                    )
                                }
                                composable(Routes.LIBRARY) {
                                    LibraryScreen(
                                        memories = allMemoriesOrNull.orEmpty(),
                                        categories = memoryCategories,
                                        actions = libraryActions,
                                        onOpenKnows = { navController.navigate(Routes.KNOWS) { launchSingleTop = true } },
                                        onOpenVault = { navController.navigate(Routes.PROFILE) { launchSingleTop = true } },
                                        onOpenEmail = { navController.navigate(Routes.EMAIL) { launchSingleTop = true } },
                                        loading = allMemoriesOrNull == null
                                    )
                                }
                                composable(Routes.KNOWS) { entry ->
                                    KnowsScreen(
                                        memories = allMemoriesOrNull.orEmpty(),
                                        categories = memoryCategories,
                                        actions = libraryActions,
                                        loading = allMemoriesOrNull == null,
                                        onBack = { navController.safePopFrom(entry) }
                                    )
                                }
                                composable(Routes.SETTINGS) { entry ->
                                    val commitments by remember { db.eventDao().observeCount() }.collectAsStateWithLifecycle(initialValue = 0)
                                    val tasks by remember { db.taskDao().observeCount() }.collectAsStateWithLifecycle(initialValue = 0)
                                    val found by remember { db.notificationDao().observeCount() }.collectAsStateWithLifecycle(initialValue = 0)
                                    val known by remember { db.memoryDao().observeCount() }.collectAsStateWithLifecycle(initialValue = 0)
                                    val messages by remember { db.chatHistoryDao().observeCount() }.collectAsStateWithLifecycle(initialValue = 0)
                                    val did by remember { db.automationHistoryDao().observeCount() }.collectAsStateWithLifecycle(initialValue = 0)
                                    SettingsScreen(
                                        profileName = profileName,
                                        counts = StoredCounts(
                                            commitments = commitments,
                                            tasks = tasks,
                                            found = found,
                                            known = known,
                                            messages = messages,
                                            did = did
                                        ),
                                        clear = clearActions,
                                        ttsEngine = tts,
                                        onOpenProfile = { navController.navigate(Routes.PROFILE) { launchSingleTop = true } },
                                        onOpenBackup = { navController.navigate(Routes.BACKUP) { launchSingleTop = true } },
                                        onOpenAppearance = { navController.navigate(Routes.APPEARANCE) { launchSingleTop = true } },
                                        onOpenEmail = { navController.navigate(Routes.EMAIL) { launchSingleTop = true } },
                                        onOpenSync = { navController.navigate(Routes.SYNC) { launchSingleTop = true } },
                                        onOpenRoles = { navController.navigate(Routes.ROLES) { launchSingleTop = true } },
                                        onOpenProtection = { navController.navigate(Routes.PROTECTION) { launchSingleTop = true } },
                                        onReplayOnboarding = {
                                            prefs.edit().putBoolean("onboarding_stepper_completed", false).apply()
                                            stepperOnboarded = false
                                        },
                                        onBack = { navController.safePopFrom(entry) }
                                    )
                                }
                                composable(Routes.APPEARANCE) { entry ->
                                    AppearanceScreen(onBack = { navController.safePopFrom(entry) })
                                }
                                composable(Routes.PROFILE) { entry ->
                                    ProfileScreen(
                                        onOpenDocument = { id -> navController.navigate(Routes.document(id)) },
                                        onBack = { navController.safePopFrom(entry) }
                                    )
                                }
                                composable(Routes.DOCUMENT) { entry ->
                                    val id = entry.arguments?.getString("id")?.toLongOrNull() ?: -1L
                                    DocumentViewerScreen(
                                        documentId = id,
                                        onDeleted = { navController.safePopFrom(entry) },
                                        onBack = { navController.safePopFrom(entry) }
                                    )
                                }
                                composable(Routes.BACKUP) { entry ->
                                    BackupScreen(onBack = { navController.safePopFrom(entry) })
                                }
                                composable(Routes.SYNC) { entry ->
                                    com.teamtokito.tokito.ui.screens.DeviceSyncScreen(onBack = { navController.safePopFrom(entry) })
                                }
                                composable(Routes.PROTECTION) { entry ->
                                    com.teamtokito.tokito.ui.screens.ProtectionScreen(onBack = { navController.safePopFrom(entry) })
                                }
                                composable(Routes.ROLES) { entry ->
                                    com.teamtokito.tokito.ui.screens.RolesScreen(onBack = { navController.safePopFrom(entry) })
                                }
                                composable(Routes.EMAIL) { entry ->
                                    com.teamtokito.tokito.ui.screens.EmailHubScreen(onBack = { navController.safePopFrom(entry) })
                                }

                            }
                            }

                            }
                            val backStack by navController.currentBackStackEntryAsState()
                            val route = backStack?.destination?.route
                            var lastRootTab by rememberSaveable { mutableStateOf(Tab.Today) }
                            val currentRootTab = Routes.tabOf(route)
                            if (currentRootTab != null) {
                                lastRootTab = currentRootTab
                            }
                            if (rail) {
                                val railColors = Tokito.colors
                                androidx.compose.material3.NavigationRail(
                                    containerColor = railColors.surface,
                                    contentColor = railColors.textHigh,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .background(railColors.surface)
                                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                                        .width(railWidth)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .verticalScroll(rememberScrollState())
                                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                                            .padding(vertical = Space.s),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Tab.entries.forEach { tab ->
                                            val isSelected = lastRootTab == tab
                                            androidx.compose.material3.NavigationRailItem(
                                                selected = isSelected,
                                                onClick = { navController.selectTab(tab, route) },
                                                icon = {
                                                    androidx.compose.material3.Icon(
                                                        if (isSelected) tab.activeIcon else tab.icon,
                                                        contentDescription = null
                                                    )
                                                },
                                                label = { androidx.compose.material3.Text(tab.label, maxLines = 1) },
                                                colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                                    selectedIconColor = railColors.accent,
                                                    selectedTextColor = railColors.accent,
                                                    indicatorColor = railColors.accentWash,
                                                    unselectedIconColor = railColors.textMid,
                                                    unselectedTextColor = railColors.textMid
                                                )
                                            )
                                        }
                                        androidx.compose.material3.HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                            color = railColors.separator
                                        )
                                        androidx.compose.material3.NavigationRailItem(
                                            selected = false,
                                            onClick = { com.teamtokito.tokito.security.ScanGuardActivity.open(context) },
                                            icon = { androidx.compose.material3.Icon(com.teamtokito.tokito.ui.components.AppleSymbols.QrCode, null) },
                                            label = { androidx.compose.material3.Text(com.teamtokito.tokito.ui.T.s(R.string.tb_scan), maxLines = 1) },
                                            colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                                unselectedIconColor = railColors.textMid,
                                                unselectedTextColor = railColors.textMid
                                            )
                                        )
                                        androidx.compose.material3.NavigationRailItem(
                                            selected = false,
                                            onClick = { openVoice() },
                                            icon = { androidx.compose.material3.Icon(com.teamtokito.tokito.ui.components.AppleSymbols.Mic, null) },
                                            label = { androidx.compose.material3.Text(com.teamtokito.tokito.ui.T.s(R.string.vm_orb_cd), maxLines = 1) },
                                            colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                                unselectedIconColor = railColors.accent,
                                                unselectedTextColor = railColors.textMid
                                            )
                                        )
                                    }
                                }
                            }
                            val reduceOverlayMotion = rememberReducedMotion()
                            // Only the tabs have the bar; a pushed screen gets the whole height.
                            if (!rail) AnimatedVisibility(
                                visible = route == null || route in Routes.roots,
                                modifier = Modifier.align(Alignment.BottomCenter),
                                enter = if (reduceOverlayMotion) fadeIn(Motion.fade(130)) else slideInVertically(Motion.standard()) { it },
                                exit = if (reduceOverlayMotion) fadeOut(Motion.fade(100)) else slideOutVertically(Motion.standard()) { it }
                            ) {
                                TokitoTabBar(
                                    selected = lastRootTab,
                                    onSelect = { tab ->
                                        tabScrollConnection.expand()
                                        navController.selectTab(tab, route)
                                    },
                                    onScan = { com.teamtokito.tokito.security.ScanGuardActivity.open(context) },
                                    onMic = { openVoice() }
                                )
                            }
                            AnimatedVisibility(
                                visible = voiceOpen,
                                enter = if (reduceOverlayMotion) fadeIn(Motion.fade(150))
                                    else fadeIn(Motion.fade(220)) + slideInVertically(Motion.standard()) { it / 10 } + scaleIn(initialScale = 0.96f, animationSpec = Motion.standard()),
                                exit = if (reduceOverlayMotion) fadeOut(Motion.fade(120))
                                    else fadeOut(Motion.fade(160)) + slideOutVertically(Motion.snappy()) { it / 10 } + scaleOut(targetScale = 0.96f, animationSpec = Motion.snappy())
                            ) {
                                com.teamtokito.tokito.ui.components.VoiceModeOverlay(
                                    dispatcher = dispatcher,
                                    data = { voiceEvents to voiceMemories },
                                    onClose = { voiceOpen = false }
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = locked && !showSplash,
                            enter = fadeIn(Motion.fade(160)),
                            exit = fadeOut(Motion.fade(180))
                        ) {
                            LockScreen(onUnlocked = { locked = false })
                        }
                        if (showSplash) {
                            TokitoSplash(full = fullSplash, onReadyForContent = { contentReady = true }, onFinished = {
                                prefs.edit().putBoolean("splash_full_seen", true).apply()
                                showSplash = false
                            })
                        }
                    }
                }

                LaunchedEffect(widgetActionState, showSplash, locked, contentReady, stepperOnboarded, onboarded) {
                    val action = widgetActionState
                    if (action != null && !showSplash && !locked && contentReady && stepperOnboarded && onboarded) {
                        widgetActionState = null
                        when (action) {
                            TokitoWidgetProvider.VALUE_ASK -> {
                                navController.selectTab(Tab.Ask, navController.currentBackStackEntry?.destination?.route)
                            }
                            TokitoWidgetProvider.VALUE_EMAIL -> navController.navigate(Routes.EMAIL) { launchSingleTop = true }
                        }
                    }
                }

                // Leaving the app mid-sentence stops the microphone rather than listening in the background.
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_STOP) {
                            AppLock.onAppBackgrounded()
                            com.teamtokito.tokito.documents.IdentityStore.invalidate()
                        }
                        if (event == Lifecycle.Event.ON_START && AppLock.onAppForegrounded(context)) locked = true
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
            }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        widgetActionState = intent.getStringExtra(TokitoWidgetProvider.EXTRA_WIDGET_ACTION)
        readAuthLink(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        ttsEngine?.shutdown()
    }


}

/**
 * Tab behaviour as on iOS: switching tabs keeps each tab's own stack; tapping the tab you are
 * already in pops back to its root.
 */
private fun NavHostController.selectTab(tab: Tab, currentRoute: String?) {
    if (currentRoute == tab.route) return
    val popped = popBackStack(tab.route, inclusive = false)
    if (!popped) {
        navigate(tab.route) {
            popUpTo(graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
}

private fun NavHostController.safePopFrom(entry: NavBackStackEntry) {
    if (currentBackStackEntry?.id == entry.id) {
        popBackStack()
    }
}

private fun isRoot(entry: NavBackStackEntry) = entry.destination.route in Routes.roots

/**
 * Transitions follow "enter and exit along the same path" across both button taps and system back:
 *  - between tabs, a soft directional glide + cross-fade;
 *  - a pushed screen slides in cleanly from the right edge while the one beneath shifts a quarter left,
 *    and both popExit and predictivePopExit retrace that exact horizontal slide (never DefaultNavTransitions'
 *    scaleOut minimize). Under reduced motion every change is a plain cross-fade.
 */
@Composable
private fun TokitoNavHost(
    navController: NavHostController,
    builder: androidx.navigation.NavGraphBuilder.() -> Unit
) {
    val reduce = rememberReducedMotion()
    val tabOrder = remember { listOf(Routes.TODAY, Routes.ASK, Routes.LIBRARY) }
    val appleEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val appleNavSpring = remember { spring<IntOffset>(dampingRatio = 1f, stiffness = 400f) }
    val navScaleSpring = remember { spring<Float>(dampingRatio = 1f, stiffness = 400f) }
    val tabSlideSpring = remember { spring<IntOffset>(dampingRatio = 1f, stiffness = 440f) }
    val tabScaleSpring = remember { spring<Float>(dampingRatio = 1f, stiffness = 440f) }
    val gestureSlideSpec = remember { tween<IntOffset>(300, easing = LinearEasing) }
    val gestureFloatSpec = remember { tween<Float>(300, easing = LinearEasing) }

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeIn(Motion.fade(130))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) 1 else -1
                slideInHorizontally(tabSlideSpring) { dir * (it / 5) } +
                    scaleIn(initialScale = 0.985f, animationSpec = tabScaleSpring) +
                    fadeIn(tween(200, easing = appleEase))
            }
            isRoot(targetState) -> {
                slideInHorizontally(appleNavSpring) { -it / 4 } +
                    scaleIn(initialScale = 0.965f, animationSpec = navScaleSpring) +
                    fadeIn(tween(220, easing = appleEase), initialAlpha = 0.84f)
            }
            else -> {
                slideInHorizontally(appleNavSpring) { it } +
                    fadeIn(tween(180, easing = appleEase), initialAlpha = 0.92f)
            }
        }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeOut(Motion.fade(100))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) -1 else 1
                slideOutHorizontally(tabSlideSpring) { dir * (it / 5) } +
                    scaleOut(targetScale = 0.985f, animationSpec = tabScaleSpring) +
                    fadeOut(tween(170, easing = appleEase))
            }
            isRoot(targetState) -> {
                slideOutHorizontally(appleNavSpring) { it } +
                    fadeOut(tween(200, easing = appleEase))
            }
            else -> {
                slideOutHorizontally(appleNavSpring) { -it / 4 } +
                    scaleOut(targetScale = 0.965f, animationSpec = navScaleSpring) +
                    fadeOut(tween(220, easing = appleEase), targetAlpha = 0.84f)
            }
        }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeIn(Motion.fade(130))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) -1 else 1
                slideInHorizontally(tabSlideSpring) { dir * (it / 5) } +
                    scaleIn(initialScale = 0.985f, animationSpec = tabScaleSpring) +
                    fadeIn(tween(200, easing = appleEase))
            }
            else -> {
                slideInHorizontally(appleNavSpring) { -it / 4 } +
                    scaleIn(initialScale = 0.965f, animationSpec = navScaleSpring) +
                    fadeIn(tween(220, easing = appleEase), initialAlpha = 0.84f)
            }
        }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeOut(Motion.fade(100))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) 1 else -1
                slideOutHorizontally(tabSlideSpring) { dir * (it / 5) } +
                    scaleOut(targetScale = 0.985f, animationSpec = tabScaleSpring) +
                    fadeOut(tween(170, easing = appleEase))
            }
            else -> {
                slideOutHorizontally(appleNavSpring) { it } +
                    fadeOut(tween(180, easing = appleEase))
            }
        }
    }
    val predictivePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = { edge ->
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        val underSign = if (edge == 1) 1 else -1
        when {
            reduce -> fadeIn(Motion.fade(130))
            fromIdx >= 0 && toIdx >= 0 -> {
                slideInHorizontally(gestureSlideSpec) { underSign * it / 8 } +
                    fadeIn(gestureFloatSpec, initialAlpha = 0.88f)
            }
            else -> {
                slideInHorizontally(gestureSlideSpec) { underSign * it / 4 } +
                    scaleIn(initialScale = 0.965f, animationSpec = gestureFloatSpec) +
                    fadeIn(gestureFloatSpec, initialAlpha = 0.84f)
            }
        }
    }
    val predictivePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = { edge ->
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        val dragSign = if (edge == 1) -1 else 1
        when {
            reduce -> fadeOut(Motion.fade(100))
            fromIdx >= 0 && toIdx >= 0 -> {
                fadeOut(gestureFloatSpec) +
                    slideOutHorizontally(gestureSlideSpec) { dragSign * it / 3 } +
                    scaleOut(targetScale = 0.96f, animationSpec = gestureFloatSpec)
            }
            else -> {
                slideOutHorizontally(gestureSlideSpec) { dragSign * it } +
                    fadeOut(gestureFloatSpec, targetAlpha = 0.92f)
            }
        }
    }
    NavHost(
        navController = navController,
        startDestination = Routes.TODAY,
        modifier = Modifier.fillMaxSize(),
        enterTransition = enter,
        exitTransition = exit,
        popEnterTransition = popEnter,
        popExitTransition = popExit,
        predictivePopEnterTransition = predictivePopEnter,
        predictivePopExitTransition = predictivePopExit,
        sizeTransform = { null },
        builder = builder
    )
}
