package com.teamtokito.tokito

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.teamtokito.tokito.automation.AssistantResponse
import com.teamtokito.tokito.automation.ReminderScheduler
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.services.SpeechToTextManager
import com.teamtokito.tokito.services.TtsEngine
import com.teamtokito.tokito.ui.TokitoTabBar
import com.teamtokito.tokito.ui.Tab
import com.teamtokito.tokito.ui.TabBarHeight
import com.teamtokito.tokito.ui.components.GlassEnvironment
import com.teamtokito.tokito.ui.components.LocalBottomChrome
import com.teamtokito.tokito.ui.components.LocalGlass
import com.teamtokito.tokito.ui.components.LocalTabBarScrollConnection
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.VoiceAssistantState
import com.teamtokito.tokito.ui.components.VoiceOverlay
import com.teamtokito.tokito.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.teamtokito.tokito.ui.components.floatingtabbar.FloatingTabBarInlineBehavior
import com.teamtokito.tokito.ui.components.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.teamtokito.tokito.ui.components.rememberReducedMotion
import com.teamtokito.tokito.security.AppLock
import com.teamtokito.tokito.ui.components.AppMenuActions
import com.teamtokito.tokito.ui.components.LocalAppMenu
import com.teamtokito.tokito.ui.screens.ModelManagerScreen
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
import com.teamtokito.tokito.ui.screens.FoundScreen
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.ui.screens.HistoryScreen
import com.teamtokito.tokito.ui.screens.KnowsScreen
import com.teamtokito.tokito.ui.screens.LibraryActions
import com.teamtokito.tokito.ui.screens.LibraryScreen
import com.teamtokito.tokito.ui.screens.ModelSetupScreen
import com.teamtokito.tokito.ui.screens.PermissionsOnboardingScreen
import com.teamtokito.tokito.ui.screens.SettingsScreen
import com.teamtokito.tokito.ui.screens.StoredCounts
import com.teamtokito.tokito.ui.screens.TodayScreen
import com.teamtokito.tokito.automation.PermissionChecker
import com.teamtokito.tokito.ui.settings.ProfileScreen
import com.teamtokito.tokito.ui.theme.LocalThemeController
import com.teamtokito.tokito.ui.theme.ThemeMode
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoTheme
import com.teamtokito.tokito.ui.theme.rememberTokitoThemeController
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Every destination. Three are tabs; the rest are pushed on top of one. */
object Routes {
    const val TODAY = "today"
    const val ASK = "ask"
    const val LIBRARY = "library"
    const val HISTORY = "today/history"
    const val SETTINGS = "settings"
    const val APPEARANCE = "settings/appearance"
    const val PROFILE = "settings/profile"
    const val MODELS = "settings/models"
    const val SETUP_MODELS = "settings/sentry_setup"
    const val BACKUP = "settings/backup"
    const val DOCUMENT = "settings/profile/doc/{id}"
    fun document(id: Long) = "settings/profile/doc/$id"
    const val FOUND = "library/found"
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
    private var sttManager: SpeechToTextManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        // The system starting window (brand-dark, no icon) hands over to TokitoSplash.
        installSplashScreen()
        // Content draws behind the status and navigation bars; the glass bars sit over it.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) requestBatteryOptimizationExemption()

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

                // ----- Voice state
                val latestEvents = remember { mutableStateOf<List<com.teamtokito.tokito.db.CapturedEvent>>(emptyList()) }
                val latestMemories = remember { mutableStateOf<List<Memory>>(emptyList()) }
                // Bumped on every new voice session and on dismiss; a query that finishes for an
                // older generation is dropped. The job itself is cancelled too.
                var queryGen by remember { mutableIntStateOf(0) }
                var queryJob by remember { mutableStateOf<Job?>(null) }
                var voiceState by remember { mutableStateOf(VoiceAssistantState.IDLE) }
                var transcript by remember { mutableStateOf("") }
                var rmsLevel by remember { mutableFloatStateOf(0f) }
                var voiceResponse by remember { mutableStateOf<AssistantResponse?>(null) }

                // Live Camera Vision state
                var isCameraActive by remember { mutableStateOf(false) }
                var cameraFrameProvider by remember { mutableStateOf<(() -> Bitmap?)?>(null) }
                var activeTurnFrame by remember { mutableStateOf<Bitmap?>(null) }

                val stt = remember {
                    SpeechToTextManager(
                        context = context,
                        onPartialResult = { partial ->
                            transcript = partial
                            if (isCameraActive && activeTurnFrame == null && partial.isNotBlank()) {
                                activeTurnFrame = cameraFrameProvider?.invoke()
                            }
                        },
                        onFinalResult = { finalQuery ->
                            transcript = finalQuery
                            voiceState = VoiceAssistantState.THINKING
                            val gen = ++queryGen
                            queryJob?.cancel()

                            val frameToProcess = activeTurnFrame ?: if (isCameraActive) cameraFrameProvider?.invoke() else null
                            activeTurnFrame = null

                            queryJob = scope.launch {
                                val response = try {
                                    dispatcher.processQuery(
                                        query = finalQuery,
                                        events = latestEvents.value,
                                        memories = latestMemories.value,
                                        shouldSpeak = true,
                                        capturedFrame = frameToProcess
                                    )
                                } catch (t: kotlinx.coroutines.CancellationException) {
                                    throw t
                                } catch (t: Throwable) {
                                    Log.e("TokitoMain", "processQuery failed: ${t.message}", t)
                                    AssistantResponse(
                                        message = "Something went wrong while doing that. Please try again.",
                                        actionSuccess = false,
                                        actionLabel = "Error"
                                    )
                                } finally {
                                    frameToProcess?.recycle()
                                }
                                if (gen != queryGen) {
                                    tts.stop()
                                    return@launch
                                }
                                voiceResponse = response
                                voiceState = if (tts.isSpeaking) VoiceAssistantState.SPEAKING else VoiceAssistantState.RESULT
                            }
                        },
                        onRmsLevel = { rms -> rmsLevel = rms },
                        onErrorMessage = { errMsg ->
                            Log.w("TokitoMain", "STT Error: $errMsg")
                            // Errors can arrive after end-of-speech (e.g. NO_MATCH), when we are
                            // already THINKING; a real result never follows those.
                            if (voiceState == VoiceAssistantState.LISTENING || voiceState == VoiceAssistantState.THINKING) {
                                voiceState = VoiceAssistantState.RESULT
                                voiceResponse = AssistantResponse(message = errMsg, spokenText = errMsg, actionSuccess = false)
                            }
                        },
                        onStateChange = { state ->
                            when (state) {
                                SpeechToTextManager.SpeechState.READY,
                                SpeechToTextManager.SpeechState.LISTENING -> voiceState = VoiceAssistantState.LISTENING
                                SpeechToTextManager.SpeechState.PROCESSING -> {
                                    if (voiceState == VoiceAssistantState.LISTENING) voiceState = VoiceAssistantState.THINKING
                                }
                                else -> {}
                            }
                        }
                    )
                }
                SideEffect { sttManager = stt }
                DisposableEffect(tts) {
                    tts.onSpeechFinished = {
                        if (voiceState == VoiceAssistantState.SPEAKING) voiceState = VoiceAssistantState.RESULT
                    }
                    onDispose { tts.onSpeechFinished = null }
                }

                fun beginListening() {
                    transcript = ""
                    voiceResponse = null
                    rmsLevel = 0f
                    voiceState = VoiceAssistantState.LISTENING
                    stt.startListening()
                }

                val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) {
                        beginListening()
                    } else {
                        voiceState = VoiceAssistantState.RESULT
                        voiceResponse = AssistantResponse(
                            message = "Tokito needs the microphone to hear you.",
                            spokenText = "Tokito needs the microphone to hear you.",
                            actionSuccess = false
                        )
                    }
                }

                val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) {
                        isCameraActive = true
                    } else {
                        isCameraActive = false
                        Toast.makeText(context, "Camera permission needed for live visual intelligence", Toast.LENGTH_SHORT).show()
                    }
                }

                fun toggleCamera() {
                    if (!isCameraActive) {
                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            isCameraActive = true
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    } else {
                        isCameraActive = false
                        activeTurnFrame?.recycle()
                        activeTurnFrame = null
                    }
                }

                fun startVoiceInput() {
                    queryGen++
                    queryJob?.cancel()
                    tts.stop()
                    val hasPerm = PermissionChecker.hasMicPermission(context)
                    if (hasPerm) beginListening() else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }

                fun cancelVoice() {
                    queryGen++
                    queryJob?.cancel()
                    queryJob = null
                    stt.stopListening()
                    tts.stop()
                    voiceState = VoiceAssistantState.IDLE
                    activeTurnFrame?.recycle()
                    activeTurnFrame = null
                }

                // ----- Data from Room
                val db = app.database
                val eventsOrNull by db.eventDao().getAllEvents().collectAsState(initial = null as List<com.teamtokito.tokito.db.CapturedEvent>?)
                val events = eventsOrNull.orEmpty()
                SideEffect { latestEvents.value = events }
                val tasks by db.taskDao().getAllTasks().collectAsState(initial = emptyList())
                val notificationsOrNull by db.notificationDao().getAllNotifications().collectAsState(initial = null as List<com.teamtokito.tokito.db.entities.NotificationEntity>?)
                val notifications = notificationsOrNull.orEmpty()
                val memoriesOrNull by db.memoryDao().getAllMemories().collectAsState(initial = null as List<Memory>?)
                val memories = memoriesOrNull.orEmpty()
                SideEffect { latestMemories.value = memories }
                val memoryCategories by db.memoryDao().getCategories().collectAsState(initial = emptyList())
                val historyOrNull by db.automationHistoryDao().getRecentHistory(100).collectAsState(initial = null as List<com.teamtokito.tokito.db.entities.AutomationHistory>?)
                val history = historyOrNull.orEmpty()
                val chatHistory by db.chatHistoryDao().getAllMessages().collectAsState(initial = emptyList())
                val profile by db.userProfileDao().getUserProfile().collectAsState(initial = null)
                val profileName = profile?.let { listOf(it.firstName, it.lastName).filter(String::isNotBlank).joinToString(" ") }?.takeIf { it.isNotBlank() }

                var onboarded by remember {
                    mutableStateOf(
                        PermissionChecker.hasMicPermission(context) &&
                            PermissionChecker.hasNotificationListenerPermission(context) &&
                            PermissionChecker.hasAccessibilityPermission(context)
                    )
                }

                // ----- Preferences
                val prefs = remember { context.getSharedPreferences("tokito_prefs", MODE_PRIVATE) }
                var modelsOnboarded by remember {
                    mutableStateOf(
                        prefs.getBoolean("models_onboarding_completed", false) ||
                        ModelCatalog.isSentryBundleInstalled(context)
                    )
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

                val menuActions = AppMenuActions(
                    onPersonalDetails = { navController.navigate(Routes.PROFILE) { launchSingleTop = true } },
                    onBackup = { navController.navigate(Routes.BACKUP) { launchSingleTop = true } },
                    onAppearance = { navController.navigate(Routes.APPEARANCE) { launchSingleTop = true } },
                    onSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } }
                )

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

                val clearActions = remember {
                    ClearActions(
                        found = { scope.launch { db.notificationDao().deleteAllNotifications() } },
                        known = { scope.launch { db.memoryDao().deleteAllMemories() } },
                        messages = { scope.launch { db.chatHistoryDao().deleteAllMessages() } },
                        did = { scope.launch { db.automationHistoryDao().deleteAllHistory() } },
                        everything = {
                            scope.launch {
                                db.eventDao().deleteAllEvents()
                                db.notificationDao().deleteAllNotifications()
                                db.chatHistoryDao().deleteAllMessages()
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

                // ----- Glass: one backdrop + haze for the whole window.
                val hazeState = rememberHazeState()
                val layerBackdrop = rememberLayerBackdrop()
                val glass = remember(hazeState, layerBackdrop) { GlassEnvironment(hazeState, layerBackdrop) }
                glass.suspended = voiceState != VoiceAssistantState.IDLE

                val tabScrollConnection = rememberFloatingTabBarScrollConnection(
                    inlineBehavior = if (themeConfig.glass.floatingNavBar && themeConfig.glass.collapseNavBarOnScroll) {
                        FloatingTabBarInlineBehavior.OnScrollDown
                    } else {
                        FloatingTabBarInlineBehavior.Never
                    }
                )

                val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val bottomChrome = if (onboarded && modelsOnboarded) navInset + TabBarHeight + Space.m else navInset

                CompositionLocalProvider(
                    LocalGlass provides glass,
                    LocalBottomChrome provides bottomChrome,
                    LocalTabBarScrollConnection provides tabScrollConnection,
                    LocalAppMenu provides menuActions
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Tokito.colors.background)) {
                        if (!contentReady) {
                            // Nothing yet: the splash covers the screen.
                        } else if (!onboarded) {
                            PermissionsOnboardingScreen(onAllPermissionsGranted = { onboarded = true })
                        } else if (!modelsOnboarded) {
                            ModelSetupScreen(onFinished = {
                                prefs.edit().putBoolean("models_onboarding_completed", true).apply()
                                modelsOnboarded = true
                            })
                        } else {
                            TokitoNavHost(navController = navController) {
                                composable(Routes.TODAY) {
                                    TodayScreen(
                                        events = events,
                                        history = history,
                                        loading = eventsOrNull == null,
                                        onDone = { e -> scope.launch { db.eventDao().deleteEvent(e) } },
                                        onOpenHistory = { navController.navigate(Routes.HISTORY) { launchSingleTop = true } },
                                        onOpenAsk = { navController.selectTab(Tab.Ask, Routes.TODAY) },
                                        onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } }
                                    )
                                }
                                composable(Routes.HISTORY) {
                                    HistoryScreen(
                                        history = history,
                                        loading = historyOrNull == null,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.ASK) {
                                    AskScreen(
                                        events = events,
                                        notifications = notifications,
                                        chatHistory = chatHistory,
                                        memories = memories,
                                        dispatcher = dispatcher,
                                        onSaveMessage = { m -> scope.launch { db.chatHistoryDao().insertMessage(m) } },
                                        onClearChatHistory = { scope.launch { db.chatHistoryDao().deleteAllMessages() } },
                                        onOpenModelManager = { navController.navigate(Routes.MODELS) { launchSingleTop = true } }
                                    )
                                }
                                composable(Routes.LIBRARY) {
                                    LibraryScreen(
                                        notifications = notifications,
                                        memories = memories,
                                        categories = memoryCategories,
                                        actions = libraryActions,
                                        onOpenFound = { navController.navigate(Routes.FOUND) { launchSingleTop = true } },
                                        onOpenKnows = { navController.navigate(Routes.KNOWS) { launchSingleTop = true } },
                                        onOpenVault = { navController.navigate(Routes.PROFILE) { launchSingleTop = true } },
                                        loading = notificationsOrNull == null || memoriesOrNull == null
                                    )
                                }
                                composable(Routes.FOUND) {
                                    FoundScreen(
                                        notifications = notifications,
                                        actions = libraryActions,
                                        loading = notificationsOrNull == null,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.KNOWS) {
                                    KnowsScreen(
                                        memories = memories,
                                        categories = memoryCategories,
                                        actions = libraryActions,
                                        loading = memoriesOrNull == null,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.SETTINGS) {
                                    SettingsScreen(
                                        profileName = profileName,
                                        counts = StoredCounts(
                                            commitments = events.size,
                                            tasks = tasks.size,
                                            found = notifications.size,
                                            known = memories.size,
                                            messages = chatHistory.size,
                                            did = history.size
                                        ),
                                        clear = clearActions,
                                        ttsEngine = tts,
                                        onOpenProfile = { navController.navigate(Routes.PROFILE) { launchSingleTop = true } },
                                        onOpenBackup = { navController.navigate(Routes.BACKUP) { launchSingleTop = true } },
                                        onOpenAppearance = { navController.navigate(Routes.APPEARANCE) { launchSingleTop = true } },
                                        onOpenModels = { navController.navigate(Routes.MODELS) { launchSingleTop = true } },
                                        onOpenSentrySetup = { navController.navigate(Routes.SETUP_MODELS) { launchSingleTop = true } },
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.APPEARANCE) {
                                    AppearanceScreen(onBack = { navController.popBackStack() })
                                }
                                composable(Routes.PROFILE) {
                                    ProfileScreen(
                                        onOpenDocument = { id -> navController.navigate(Routes.document(id)) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.DOCUMENT) { entry ->
                                    val id = entry.arguments?.getString("id")?.toLongOrNull() ?: -1L
                                    DocumentViewerScreen(
                                        documentId = id,
                                        onDeleted = { navController.popBackStack() },
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.BACKUP) {
                                    BackupScreen(onBack = { navController.popBackStack() })
                                }
                                composable(Routes.MODELS) {
                                    ModelManagerScreen(onBack = { navController.popBackStack() })
                                }
                                composable(Routes.SETUP_MODELS) {
                                    ModelSetupScreen(onFinished = { navController.popBackStack() })
                                }
                            }

                            val backStack by navController.currentBackStackEntryAsState()
                            val route = backStack?.destination?.route
                            var lastRootTab by rememberSaveable { mutableStateOf(Tab.Today) }
                            val currentRootTab = Routes.tabOf(route)
                            if (currentRootTab != null) {
                                lastRootTab = currentRootTab
                            }
                            TokitoTabBar(
                                selected = lastRootTab,
                                onSelect = { tab ->
                                    tabScrollConnection.expand()
                                    navController.selectTab(tab, route)
                                },
                                onMic = { startVoiceInput() },
                                onMicLongPress = {
                                    toggleCamera()
                                    startVoiceInput()
                                },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }

                        VoiceOverlay(
                            state = voiceState,
                            transcript = transcript,
                            rmsLevel = rmsLevel,
                            assistantResponse = voiceResponse,
                            onMicClick = { startVoiceInput() },
                            onDismiss = {
                                cancelVoice()
                                isCameraActive = false
                            },
                            onStopSpeech = {
                                tts.stop()
                                voiceState = VoiceAssistantState.RESULT
                            },
                            isCameraActive = isCameraActive,
                            onToggleCamera = { toggleCamera() },
                            onFrameProviderReady = { provider -> cameraFrameProvider = provider },
                            lastWordAt = { tts.lastWordAt }
                        )

                        if (locked && !showSplash) {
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

                // Leaving the app mid-sentence stops the microphone rather than listening in the background.
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_STOP) {
                            if (voiceState == VoiceAssistantState.LISTENING) cancelVoice()
                            AppLock.onAppBackgrounded()
                            com.teamtokito.tokito.documents.IdentityStore.invalidate()
                        }
                        if (event == Lifecycle.Event.ON_START && AppLock.appNeedsUnlock(context)) locked = true
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
            }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        sttManager?.destroy()
        ttsEngine?.shutdown()
    }

    private fun requestBatteryOptimizationExemption() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (pm.isIgnoringBatteryOptimizations(packageName)) return
        // Ask once per install, not on every launch/rotation: the system dialog is disruptive.
        val prefs = getSharedPreferences("tokito_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("battery_exemption_asked", false)) return
        prefs.edit().putBoolean("battery_exemption_asked", true).apply()
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            })
        } catch (e: Exception) {
            Log.w("TokitoMain", "Battery optimisation dialog unavailable: ${e.message}")
        }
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

private fun isRoot(entry: NavBackStackEntry) = entry.destination.route in Routes.roots

/**
 * Transitions follow "enter and exit along the same path":
 *  - between tabs, a quick cross-fade: tabs are peers, so there is no direction to imply;
 *  - a pushed screen slides in from the right edge while the one beneath shifts a quarter left,
 *    and going back retraces exactly that path (the system back gesture drives it predictively).
 * Under reduced motion every change is a plain cross-fade.
 */
@Composable
private fun TokitoNavHost(
    navController: NavHostController,
    builder: androidx.navigation.NavGraphBuilder.() -> Unit
) {
    val reduce = rememberReducedMotion()
    val tabOrder = remember { listOf(Routes.TODAY, Routes.ASK, Routes.LIBRARY) }
    val tabSpec = tween<androidx.compose.ui.unit.IntOffset>(280, easing = FastOutSlowInEasing)
    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeIn(Motion.fade(140))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) 1 else -1
                slideInHorizontally(tabSpec) { dir * it / 12 } + fadeIn(tween(220, easing = FastOutSlowInEasing))
            }
            isRoot(targetState) -> fadeIn(tween(220, easing = FastOutSlowInEasing)) + scaleIn(Motion.standard(), initialScale = 0.985f)
            else -> slideInHorizontally(Motion.standard()) { it }
        }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeOut(Motion.fade(110))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) -1 else 1
                slideOutHorizontally(tabSpec) { dir * it / 12 } + fadeOut(tween(180, easing = FastOutSlowInEasing))
            }
            isRoot(targetState) -> fadeOut(tween(150))
            else -> slideOutHorizontally(Motion.standard()) { -it / 4 } + fadeOut(Motion.fade(260, easing = FastOutSlowInEasing), 0.65f)
        }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when {
            reduce || (isRoot(initialState) && isRoot(targetState)) -> fadeIn(Motion.fade(160))
            else -> slideInHorizontally(Motion.standard()) { -it / 4 } + fadeIn(Motion.fade(260, easing = FastOutSlowInEasing), 0.65f)
        }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when {
            reduce || (isRoot(initialState) && isRoot(targetState)) -> fadeOut(Motion.fade(120))
            else -> slideOutHorizontally(Motion.standard()) { it }
        }
    }
    NavHost(
        navController = navController,
        startDestination = Routes.TODAY,
        enterTransition = enter,
        exitTransition = exit,
        popEnterTransition = popEnter,
        popExitTransition = popExit,
        builder = builder
    )
}
