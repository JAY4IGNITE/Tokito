package com.teamtokito.tokito

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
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
import com.teamtokito.tokito.automation.AssistantResponse
import com.teamtokito.tokito.automation.ChatAttachment
import com.teamtokito.tokito.automation.ReminderScheduler
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.services.SpeechToTextManager
import com.teamtokito.tokito.services.TtsEngine
import com.teamtokito.tokito.ui.TokitoTabBar
import com.teamtokito.tokito.ui.Tab
import com.teamtokito.tokito.ui.TabBarHeight
import com.teamtokito.tokito.ui.components.GlassEnvironment
import com.teamtokito.tokito.ui.components.glassBackdrop
import com.teamtokito.tokito.ui.components.LocalBottomChrome
import com.teamtokito.tokito.ui.components.LocalGlass
import com.teamtokito.tokito.ui.components.LocalTabBarScrollConnection
import com.teamtokito.tokito.ui.components.PaperConfetti
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.TokitoCameraSheet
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
import com.teamtokito.tokito.ui.screens.AuthScreen
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.ui.screens.HistoryScreen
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
import com.teamtokito.tokito.automation.PermissionChecker
import com.teamtokito.tokito.ui.settings.ProfileScreen
import com.teamtokito.tokito.ui.theme.LocalThemeController
import com.teamtokito.tokito.ui.theme.ThemeMode
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoTheme
import com.teamtokito.tokito.ui.theme.rememberTokitoThemeController
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Every destination. Three are tabs; the rest are pushed on top of one. */
object Routes {
    const val TODAY = "today"
    const val ASK = "ask"
    const val LIBRARY = "library"
    const val HISTORY = "today/history"
    const val URGENT = "today/urgent"
    const val SETTINGS = "settings"
    const val APPEARANCE = "settings/appearance"
    const val PROFILE = "settings/profile"
    const val MODELS = "settings/models"
    const val EMAIL = "library/email"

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
    private var widgetActionState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // The system starting window (brand-dark, no icon) hands over to TokitoSplash.
        installSplashScreen()
        // Content draws behind the status and navigation bars; the glass bars sit over it.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        widgetActionState = intent?.getStringExtra(TokitoWidgetProvider.EXTRA_WIDGET_ACTION)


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

                // ----- Voice state (isolated in a Stable holder so 60Hz RMS/transcript ticks never recompose NavHost tabs)
                val voiceUi = remember { VoiceUiHolder() }
                var queryGen by remember { mutableIntStateOf(0) }
                var queryJob by remember { mutableStateOf<Job?>(null) }

                // Camera bottom sheet & captured visual frame handles
                var showCameraSheet by remember { mutableStateOf(false) }
                var cameraForAsk by remember { mutableStateOf(false) }
                var pendingAskFrame by remember { mutableStateOf<Bitmap?>(null) }
                var pendingAskAttachment by remember { mutableStateOf<ChatAttachment?>(null) }

                fun runVoiceQuery(finalQuery: String) {
                    sttManager?.stopListening()
                    voiceUi.transcript = finalQuery
                    voiceUi.voiceState = VoiceAssistantState.THINKING
                    val gen = ++queryGen
                    queryJob?.cancel()

                    val frameToProcess = voiceUi.pendingFrame
                    voiceUi.pendingFrame = null
                    val attachmentToSend = voiceUi.pendingAttachment
                    voiceUi.pendingAttachment = null

                    queryJob = scope.launch {
                        val response = try {
                            val (voiceEvents, voiceMemories) = withContext(Dispatchers.IO) {
                                db.eventDao().getAllEventsSync() to db.memoryDao().getAllMemoriesSync()
                            }
                            dispatcher.processChatTurn(
                                query = finalQuery,
                                history = emptyList(),
                                events = voiceEvents,
                                memories = voiceMemories,
                                attachment = attachmentToSend,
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
                        voiceUi.voiceResponse = response
                        voiceUi.voiceState = if (tts.isSpeaking) VoiceAssistantState.SPEAKING else VoiceAssistantState.RESULT
                    }
                }

                val stt = remember {
                    SpeechToTextManager(
                        context = context,
                        onPartialResult = { partial ->
                            voiceUi.transcript = partial
                        },
                        onFinalResult = { finalQuery -> runVoiceQuery(finalQuery) },
                        onRmsLevel = { rms -> voiceUi.rmsLevel = rms },
                        onErrorMessage = { errMsg ->
                            Log.w("TokitoMain", "STT Error: $errMsg")
                            // Errors can arrive after end-of-speech (e.g. NO_MATCH), when we are
                            // already THINKING; a real result never follows those.
                            if (voiceUi.voiceState == VoiceAssistantState.LISTENING || voiceUi.voiceState == VoiceAssistantState.THINKING) {
                                voiceUi.voiceState = VoiceAssistantState.RESULT
                                voiceUi.voiceResponse = AssistantResponse(message = errMsg, spokenText = errMsg, actionSuccess = false)
                            }
                        },
                        onStateChange = { state ->
                            when (state) {
                                SpeechToTextManager.SpeechState.READY,
                                SpeechToTextManager.SpeechState.LISTENING -> voiceUi.voiceState = VoiceAssistantState.LISTENING
                                SpeechToTextManager.SpeechState.PROCESSING -> {
                                    if (voiceUi.voiceState == VoiceAssistantState.LISTENING) voiceUi.voiceState = VoiceAssistantState.THINKING
                                }
                                SpeechToTextManager.SpeechState.IDLE -> {
                                    if (voiceUi.voiceState == VoiceAssistantState.LISTENING ||
                                        (voiceUi.voiceState == VoiceAssistantState.THINKING && voiceUi.transcript.isBlank())
                                    ) {
                                        voiceUi.rmsLevel = 0f
                                        voiceUi.voiceState = VoiceAssistantState.RESULT
                                    }
                                }
                                else -> {}
                            }
                        }
                    )
                }
                SideEffect { sttManager = stt }
                DisposableEffect(tts) {
                    tts.onSpeechFinished = {
                        if (voiceUi.voiceState == VoiceAssistantState.SPEAKING) voiceUi.voiceState = VoiceAssistantState.RESULT
                    }
                    onDispose { tts.onSpeechFinished = null }
                }

                var lastListenStartMs by remember { mutableStateOf(0L) }

                fun beginListening() {
                    lastListenStartMs = android.os.SystemClock.uptimeMillis()
                    voiceUi.transcript = ""
                    voiceUi.voiceResponse = null
                    voiceUi.rmsLevel = 0f
                    voiceUi.voiceState = VoiceAssistantState.LISTENING
                    stt.startListening()
                }

                val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) {
                        beginListening()
                    } else {
                        voiceUi.voiceState = VoiceAssistantState.RESULT
                        voiceUi.voiceResponse = AssistantResponse(
                            message = "Tokito needs the microphone to hear you.",
                            spokenText = "Tokito needs the microphone to hear you.",
                            actionSuccess = false
                        )
                    }
                }

                val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) {
                        showCameraSheet = true
                    } else {
                        showCameraSheet = false
                        Toast.makeText(context, "Camera permission needed to capture photos", Toast.LENGTH_SHORT).show()
                    }
                }

                fun openCameraSheet(forAsk: Boolean) {
                    cameraForAsk = forAsk
                    val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (hasPerm) {
                        showCameraSheet = true
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }

                fun startVoiceInput() {
                    if (voiceUi.voiceState == VoiceAssistantState.LISTENING) {
                        // Debounce accidental double-tap within 400ms; otherwise toggle active mic cleanly to paused.
                        if (android.os.SystemClock.uptimeMillis() - lastListenStartMs < 400L) return
                        stt.stopListening()
                        voiceUi.rmsLevel = 0f
                        voiceUi.voiceState = VoiceAssistantState.RESULT
                        return
                    }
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
                    voiceUi.voiceState = VoiceAssistantState.IDLE
                    voiceUi.pendingAttachment = null
                    voiceUi.pendingFrame?.let { if (!it.isRecycled) it.recycle() }
                    voiceUi.pendingFrame = null
                }

                // ----- Profile header name (minimal global observer)
                val profile by remember { db.userProfileDao().getUserProfile() }.collectAsStateWithLifecycle(initialValue = null)
                val profileName = profile?.let { listOf(it.firstName, it.lastName).filter(String::isNotBlank).joinToString(" ") }?.takeIf { it.isNotBlank() }

                // ----- Preferences
                val prefs = remember { context.getSharedPreferences("tokito_prefs", MODE_PRIVATE) }
                var onboarded by remember { mutableStateOf(prefs.getBoolean("permissions_seen", false)) }
                var entryComplete by remember {
                    mutableStateOf(prefs.getBoolean("guest_allowed", prefs.getBoolean("google_signin_completed", false)) ||
                        com.teamtokito.tokito.account.SessionManager.verified)
                }
                var showSignupConfetti by remember { mutableStateOf(false) }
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

                val menuActions = remember(navController, profileName) {
                    AppMenuActions(
                        profileName = profileName,
                        onPersonalDetails = { navController.navigate(Routes.PROFILE) { launchSingleTop = true } },
                        onBackup = { navController.navigate(Routes.BACKUP) { launchSingleTop = true } },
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
                glass.suspended = voiceUi.voiceState != VoiceAssistantState.IDLE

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
                val bottomChrome = if (!rail && entryComplete && stepperOnboarded && onboarded) navInset + TabBarHeight + Space.xxl else navInset

                CompositionLocalProvider(
                    LocalGlass provides glass,
                    LocalBottomChrome provides bottomChrome,
                    LocalTabBarScrollConnection provides tabScrollConnection,
                    LocalAppMenu provides menuActions
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Tokito.colors.background)) {
                        if (!contentReady) {
                            // Nothing yet: the splash covers the screen.
                        } else if (!entryComplete) {
                            AuthScreen(
                                onAuthenticated = { isSignup ->
                                    prefs.edit().putBoolean("guest_allowed", true).apply()
                                    entryComplete = true
                                    if (isSignup) showSignupConfetti = true
                                },
                                onSkip = {
                                    prefs.edit().putBoolean("guest_allowed", true).apply()
                                    entryComplete = true
                                }
                            )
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
                            val recentHistoryOrNull by remember(db) { db.automationHistoryDao().getRecentHistory(100) }
                                .collectAsStateWithLifecycle(initialValue = null as List<com.teamtokito.tokito.db.entities.AutomationHistory>?)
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
                                        history = recentHistoryOrNull.orEmpty(),
                                        loading = allEventsOrNull == null,
                                        onDone = { e -> scope.launch { db.eventDao().deleteEvent(e) } },
                                        onOpenHistory = { navController.navigate(Routes.HISTORY) { launchSingleTop = true } },
                                        onOpenUrgent = { navController.navigate(Routes.URGENT) { launchSingleTop = true } },
                                        onOpenAsk = { navController.selectTab(Tab.Ask, Routes.TODAY) },
                                        onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } }
                                    )
                                }
                                composable(Routes.URGENT) { entry ->
                                    UrgentScreen(
                                        events = allEventsOrNull.orEmpty(),
                                        loading = allEventsOrNull == null,
                                        onDone = { e -> scope.launch { db.eventDao().deleteEvent(e) } },
                                        onMarkAllDone = { items ->
                                            scope.launch {
                                                items.forEach { db.eventDao().deleteEvent(it) }
                                            }
                                        },
                                        onOpenAsk = { navController.selectTab(Tab.Ask, entry.destination.route) },
                                        onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                                        onBack = { navController.safePopFrom(entry) }
                                    )
                                }
                                composable(Routes.HISTORY) { entry ->
                                    HistoryScreen(
                                        history = recentHistoryOrNull.orEmpty(),
                                        loading = recentHistoryOrNull == null,
                                        onClearHistory = clearActions.did,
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
                                        onOpenModelManager = { navController.navigate(Routes.MODELS) { launchSingleTop = true } },
                                        onOpenLiveCamera = { openCameraSheet(forAsk = true) },
                                        cameraCapturedFrame = pendingAskFrame,
                                        cameraCapturedAttachment = pendingAskAttachment,
                                        onConsumeCameraCapture = {
                                            pendingAskFrame = null
                                            pendingAskAttachment = null
                                        },
                                        ttsEngine = tts
                                    )
                                }
                                composable(Routes.LIBRARY) {
                                    LibraryScreen(
                                        notifications = allNotificationsOrNull.orEmpty(),
                                        memories = allMemoriesOrNull.orEmpty(),
                                        categories = memoryCategories,
                                        actions = libraryActions,
                                        onOpenFound = { navController.navigate(Routes.FOUND) { launchSingleTop = true } },
                                        onOpenKnows = { navController.navigate(Routes.KNOWS) { launchSingleTop = true } },
                                        onOpenVault = { navController.navigate(Routes.PROFILE) { launchSingleTop = true } },
                                        onOpenEmail = { navController.navigate(Routes.EMAIL) { launchSingleTop = true } },
                                        onOpenScanGuard = { com.teamtokito.tokito.security.ScanGuardActivity.open(context) },
                                        loading = allNotificationsOrNull == null || allMemoriesOrNull == null
                                    )
                                }
                                composable(Routes.FOUND) { entry ->
                                    FoundScreen(
                                        notifications = allNotificationsOrNull.orEmpty(),
                                        actions = libraryActions,
                                        loading = allNotificationsOrNull == null,
                                        onClearAll = clearActions.found,
                                        onBack = { navController.safePopFrom(entry) }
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
                                        onOpenModels = { navController.navigate(Routes.MODELS) { launchSingleTop = true } },
                                        onOpenEmail = { navController.navigate(Routes.EMAIL) { launchSingleTop = true } },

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
                                composable(Routes.MODELS) { entry ->
                                    ModelManagerScreen(onBack = { navController.safePopFrom(entry) })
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
                                            label = { androidx.compose.material3.Text("Scan", maxLines = 1) },
                                            colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                                unselectedIconColor = railColors.textMid,
                                                unselectedTextColor = railColors.textMid
                                            )
                                        )
                                        androidx.compose.material3.NavigationRailItem(
                                            selected = false,
                                            onClick = { startVoiceInput() },
                                            icon = { androidx.compose.material3.Icon(com.teamtokito.tokito.ui.components.AppleSymbols.Mic, null) },
                                            label = { androidx.compose.material3.Text("Voice", maxLines = 1) },
                                            colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                                unselectedIconColor = railColors.accent,
                                                unselectedTextColor = railColors.accent
                                            )
                                        )
                                        androidx.compose.material3.NavigationRailItem(
                                            selected = false,
                                            onClick = { openCameraSheet(forAsk = false) },
                                            icon = { androidx.compose.material3.Icon(com.teamtokito.tokito.ui.components.AppleSymbols.Camera, null) },
                                            label = { androidx.compose.material3.Text("Camera", maxLines = 1) },
                                            colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                                unselectedIconColor = railColors.textMid,
                                                unselectedTextColor = railColors.textMid
                                            )
                                        )
                                    }
                                }
                            } else TokitoTabBar(
                                selected = lastRootTab,
                                onSelect = { tab ->
                                    tabScrollConnection.expand()
                                    navController.selectTab(tab, route)
                                },
                                onMic = { startVoiceInput() },
                                onScan = { com.teamtokito.tokito.security.ScanGuardActivity.open(context) },
                                onMicLongPress = {
                                    openCameraSheet(forAsk = false)
                                    if (voiceUi.voiceState == VoiceAssistantState.IDLE) {
                                        voiceUi.transcript = ""
                                        voiceUi.voiceResponse = null
                                        voiceUi.voiceState = VoiceAssistantState.RESULT
                                    }
                                },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }

                        VoiceOverlayHost(
                            voiceUi = voiceUi,
                            onMicClick = { startVoiceInput() },
                            onDismiss = {
                                cancelVoice()
                                showCameraSheet = false
                            },
                            onStopSpeech = {
                                tts.stop()
                                voiceUi.voiceState = VoiceAssistantState.RESULT
                            },
                            onOpenCamera = { openCameraSheet(forAsk = false) },
                            onQuickQuery = { q -> runVoiceQuery(q) }
                        )

                        TokitoCameraSheet(
                            visible = showCameraSheet,
                            onDismiss = { showCameraSheet = false },
                            onPhotoConfirmed = { bitmap, attachment ->
                                showCameraSheet = false
                                if (cameraForAsk) {
                                    pendingAskFrame?.let { if (!it.isRecycled) it.recycle() }
                                    pendingAskFrame = bitmap
                                    pendingAskAttachment = attachment
                                } else {
                                    voiceUi.pendingFrame?.let { if (!it.isRecycled) it.recycle() }
                                    voiceUi.pendingFrame = bitmap
                                    if (attachment != null) {
                                        voiceUi.pendingAttachment = attachment
                                    }
                                    if (voiceUi.voiceState == VoiceAssistantState.IDLE) {
                                        voiceUi.transcript = ""
                                        voiceUi.voiceResponse = null
                                        voiceUi.voiceState = VoiceAssistantState.RESULT
                                    }
                                }
                            }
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
                        if (showSignupConfetti) {
                            PaperConfetti(
                                onFinished = { showSignupConfetti = false }
                            )
                        }
                    }
                }

                LaunchedEffect(widgetActionState, showSplash, locked, contentReady, entryComplete, stepperOnboarded, onboarded) {
                    val action = widgetActionState
                    if (action != null && !showSplash && !locked && contentReady && entryComplete && stepperOnboarded && onboarded) {
                        widgetActionState = null
                        when (action) {
                            TokitoWidgetProvider.VALUE_ASK -> {
                                navController.selectTab(Tab.Ask, navController.currentBackStackEntry?.destination?.route)
                            }
                            TokitoWidgetProvider.VALUE_VOICE -> startVoiceInput()
                        }
                    }
                }

                // Leaving the app mid-sentence stops the microphone rather than listening in the background.
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_STOP) {
                            if (voiceUi.voiceState == VoiceAssistantState.LISTENING) cancelVoice()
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
    }

    override fun onDestroy() {
        super.onDestroy()
        sttManager?.destroy()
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
@Stable
private class VoiceUiHolder {
    var voiceState by mutableStateOf(VoiceAssistantState.IDLE)
    var transcript by mutableStateOf("")
    var rmsLevel by mutableFloatStateOf(0f)
    var voiceResponse by mutableStateOf<AssistantResponse?>(null)
    var pendingFrame by mutableStateOf<Bitmap?>(null)
    var pendingAttachment by mutableStateOf<ChatAttachment?>(null)
}

@Composable
private fun VoiceOverlayHost(
    voiceUi: VoiceUiHolder,
    onMicClick: () -> Unit,
    onDismiss: () -> Unit,
    onStopSpeech: () -> Unit,
    onOpenCamera: () -> Unit,
    onQuickQuery: (String) -> Unit
) {
    VoiceOverlay(
        state = voiceUi.voiceState,
        transcript = voiceUi.transcript,
        rmsLevel = voiceUi.rmsLevel,
        assistantResponse = voiceUi.voiceResponse,
        onMicClick = onMicClick,
        onDismiss = onDismiss,
        onStopSpeech = onStopSpeech,
        onOpenCamera = onOpenCamera,
        hasCapturedFrame = voiceUi.pendingFrame != null,
        onClearCapturedFrame = {
            voiceUi.pendingFrame?.let { if (!it.isRecycled) it.recycle() }
            voiceUi.pendingFrame = null
        },
        pendingAttachment = voiceUi.pendingAttachment,
        onAttachmentChange = { voiceUi.pendingAttachment = it },
        onQuickQuery = onQuickQuery
    )
}

@Composable
private fun TokitoNavHost(
    navController: NavHostController,
    builder: androidx.navigation.NavGraphBuilder.() -> Unit
) {
    val reduce = rememberReducedMotion()
    val tabOrder = remember { listOf(Routes.TODAY, Routes.ASK, Routes.LIBRARY) }
    val appleEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val appleNavSpring = remember { spring<IntOffset>(dampingRatio = 1f, stiffness = 380f) }
    val tabSlideSpring = remember { spring<IntOffset>(dampingRatio = 1f, stiffness = 420f) }
    val tabScaleSpring = remember { spring<Float>(dampingRatio = 1f, stiffness = 420f) }
    val gestureSlideSpec = remember { tween<IntOffset>(300, easing = LinearEasing) }
    val gestureFloatSpec = remember { tween<Float>(300, easing = LinearEasing) }

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeIn(Motion.fade(130))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) 1 else -1
                fadeIn(tween(210, easing = appleEase)) +
                    slideInHorizontally(tabSlideSpring) { dir * it / 20 } +
                    scaleIn(initialScale = 0.985f, animationSpec = tabScaleSpring)
            }
            isRoot(targetState) -> fadeIn(tween(210, easing = appleEase))
            else -> slideInHorizontally(appleNavSpring) { it }
        }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeOut(Motion.fade(100))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) -1 else 1
                // Keep exiting tab 100% opaque while the entering tab dissolves over it
                // so Porter-Duff compositing never dips through the black backdrop.
                fadeOut(tween(1, delayMillis = 220)) +
                    slideOutHorizontally(tabSlideSpring) { dir * it / 40 }
            }
            isRoot(targetState) -> fadeOut(tween(1, delayMillis = 220))
            else -> slideOutHorizontally(appleNavSpring) { -it / 4 }
        }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeIn(Motion.fade(130))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) 1 else -1
                // Destination sits underneath popExit; keep it 100% opaque on frame 0.
                slideInHorizontally(tabSlideSpring) { dir * it / 40 }
            }
            else -> slideInHorizontally(appleNavSpring) { -it / 4 }
        }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        when {
            reduce -> fadeOut(Motion.fade(100))
            fromIdx >= 0 && toIdx >= 0 -> {
                val dir = if (toIdx >= fromIdx) -1 else 1
                fadeOut(tween(200, easing = FastOutSlowInEasing)) +
                    slideOutHorizontally(tabSlideSpring) { dir * it / 20 } +
                    scaleOut(targetScale = 0.985f, animationSpec = tween(200, easing = FastOutSlowInEasing))
            }
            else -> slideOutHorizontally(appleNavSpring) { it }
        }
    }
    val predictivePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = { edge ->
        val fromIdx = tabOrder.indexOf(initialState.destination.route)
        val toIdx = tabOrder.indexOf(targetState.destination.route)
        val underSign = if (edge == 1) 1 else -1
        when {
            reduce -> fadeIn(Motion.fade(130))
            fromIdx >= 0 && toIdx >= 0 -> slideInHorizontally(gestureSlideSpec) { underSign * it / 8 }
            else -> slideInHorizontally(gestureSlideSpec) { underSign * it / 4 }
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
                    slideOutHorizontally(gestureSlideSpec) { dragSign * it / 2 } +
                    scaleOut(targetScale = 0.94f, animationSpec = gestureFloatSpec)
            }
            else -> slideOutHorizontally(gestureSlideSpec) { dragSign * it }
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
