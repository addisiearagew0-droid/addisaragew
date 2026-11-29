package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.UserProfileRepository
import com.example.model.AiSpeedProfile
import com.example.model.VoiceOrbState
import com.example.service.VoiceAssistantForegroundService
import com.example.ui.AssistantViewModel
import com.example.ui.UserProfileUiState
import com.example.ui.UserProfileViewModel
import com.example.ui.components.AllActionsBottomSheet
import com.example.ui.components.CreatorSupportAdDialog
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.QuickActionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SelamVoiceTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val ROUTE_ASSISTANT = "assistant"
const val ROUTE_ACTIONS = "actions"
const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {

    private var pendingQuickListen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        pendingQuickListen = intent?.getBooleanExtra(
            VoiceAssistantForegroundService.EXTRA_QUICK_LISTEN,
            false
        ) == true

        enableEdgeToEdge()
        setContent {
            AppRoot(
                pendingQuickListen = pendingQuickListen,
                onConsumeQuickListen = { pendingQuickListen = false }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(VoiceAssistantForegroundService.EXTRA_QUICK_LISTEN, false)) {
            pendingQuickListen = true
        }
    }
}

@Composable
private fun AppRoot(
    pendingQuickListen: Boolean,
    onConsumeQuickListen: () -> Unit
) {
    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        SelamVoiceTheme(darkTheme = true) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                AuthScreen(
                    onAuthSuccess = {
                        currentUser = auth.currentUser
                    }
                )
            }
        }
    } else {
        key(user.uid) {
            val uid = user.uid
            val assistantViewModel: AssistantViewModel = viewModel(key = uid)
            val profileViewModel: UserProfileViewModel = viewModel(
                key = "profile_$uid",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        UserProfileViewModel(UserProfileRepository(db), uid)
                    }
                }
            )
            val uiState by assistantViewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(pendingQuickListen, uid) {
                if (pendingQuickListen) {
                    onConsumeQuickListen()
                    assistantViewModel.startListening()
                }
            }

            SelamVoiceTheme(darkTheme = uiState.settings.darkHighContrast) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SelamVoiceApp(
                        uid = uid,
                        viewModel = assistantViewModel,
                        profileViewModel = profileViewModel,
                        authEmail = user.email,
                        authPhone = user.phoneNumber
                    )
                }
            }
        }
    }
}

@Composable
private fun SelamVoiceApp(
    uid: String,
    viewModel: AssistantViewModel,
    profileViewModel: UserProfileViewModel,
    authEmail: String?,
    authPhone: String?
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val profileState by profileViewModel.profileState.collectAsStateWithLifecycle()
    val accountMessage by profileViewModel.actionMessage.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val navController = rememberNavController()
    val currentBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStack?.destination?.route ?: ROUTE_ASSISTANT
    var showAllActionsHub by rememberSaveable { mutableStateOf(false) }
    var showCreatorSupportAd by rememberSaveable { mutableStateOf(false) }
    var isAppInForeground by remember { mutableStateOf(true) }

    val loadedProfile = (profileState as? UserProfileUiState.Success)?.profile
    val hasSupportedCreator = (loadedProfile?.creatorSupported == true) ||
        (uid in uiState.supportedCreatorUids)

    val markCreatorSupported: () -> Unit = {
        showCreatorSupportAd = false
        viewModel.markCreatorSupportedLocal(uid)
        profileViewModel.markCreatorSupported()
    }

    LaunchedEffect(hasSupportedCreator) {
        if (hasSupportedCreator) {
            showCreatorSupportAd = false
        }
    }

    LaunchedEffect(
        hasSupportedCreator,
        showCreatorSupportAd,
        isAppInForeground,
        profileState is UserProfileUiState.Loading
    ) {
        if (!hasSupportedCreator &&
            !showCreatorSupportAd &&
            isAppInForeground &&
            profileState !is UserProfileUiState.Loading
        ) {
            delay(15_000L)
            showCreatorSupportAd = true
        }
    }

    val accountLabel = loadedProfile?.displayName
        ?: loadedProfile?.email
        ?: authEmail
        ?: loadedProfile?.phoneNumber
        ?: authPhone
        ?: "Selam User"

    val performSignOut: () -> Unit = {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    Firebase.auth.signOut()
                }
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME -> {
                    isAppInForeground = true
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.refreshPermissionsAndDevice()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    isAppInForeground = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val singlePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionsAndDevice()
    }

    val multiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionsAndDevice()
    }

    val micBeforeListenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissionsAndDevice()
        if (granted) {
            viewModel.startListening()
        }
    }

    val notificationBeforeServiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionsAndDevice()
        viewModel.setBackgroundServiceEnabled(true)
    }

    val navItems = listOf(
        Triple(ROUTE_ASSISTANT, stringResource(R.string.nav_assistant), Pair(Icons.Filled.Mic, Icons.Outlined.Mic)),
        Triple(ROUTE_ACTIONS, stringResource(R.string.nav_actions), Pair(Icons.Filled.Build, Icons.Outlined.Build)),
        Triple(ROUTE_SETTINGS, stringResource(R.string.nav_settings), Pair(Icons.Filled.Settings, Icons.Outlined.Settings))
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val overlayColor = MaterialTheme.colorScheme.background

        Image(
            painter = painterResource(id = R.drawable.img_app_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            overlayColor.copy(alpha = 0.68f),
                            overlayColor.copy(alpha = 0.54f),
                            overlayColor.copy(alpha = 0.82f)
                        )
                    )
                )
        )

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    ) {
                        navItems.forEach { (route, label, icons) ->
                            val selected = currentRoute == route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(route) {
                                            popUpTo(ROUTE_ASSISTANT) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_$route")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    ) {
                        navItems.forEach { (route, label, icons) ->
                            val selected = currentRoute == route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(route) {
                                            popUpTo(ROUTE_ASSISTANT) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_$route")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_ASSISTANT,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(ROUTE_ASSISTANT) {
                        BackHandler(enabled = uiState.settings.backgroundServiceEnabled && !showAllActionsHub) {
                            (context as? ComponentActivity)?.moveTaskToBack(true)
                        }
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            AssistantScreen(
                                uiState = uiState,
                                onMicPrimaryTap = {
                                    when (uiState.orbState) {
                                        VoiceOrbState.LISTENING -> viewModel.stopListening()
                                        VoiceOrbState.LIVE_CONNECTING,
                                        VoiceOrbState.LIVE_ACTIVE -> viewModel.stopLiveConversation()
                                        VoiceOrbState.SPEAKING -> viewModel.stopSpeaking()
                                        VoiceOrbState.THINKING -> Unit
                                        VoiceOrbState.IDLE -> {
                                            val micGranted = uiState.permissions
                                                .firstOrNull { it.permission == Manifest.permission.RECORD_AUDIO }
                                                ?.granted == true
                                            if (micGranted) {
                                                viewModel.startListening()
                                            } else {
                                                micBeforeListenLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    }
                                },
                                onOpenAllActionsHub = { showAllActionsHub = true },
                                onSpeakEncouragement = viewModel::speakCurrentEncouragement,
                                onRefreshEncouragement = { viewModel.refreshEncouragement(speakAloud = true) },
                                onEnableFullVoiceControl = viewModel::openAccessibilityControlSettings,
                                onSpeakCreatorInfo = viewModel::speakCreatorSupportInfo,
                                hasSupportedCreator = hasSupportedCreator,
                                onMarkCreatorSupported = markCreatorSupported,
                                onStopLiveConversation = viewModel::stopLiveConversation,
                                onSubmitTextCommand = viewModel::submitTextCommand,
                                onConfirmPending = viewModel::confirmPendingAction,
                                onCancelPending = viewModel::cancelPendingAction,
                                onSelectCandidateContact = viewModel::selectCandidateContact,
                                onDismissError = viewModel::clearMessages
                            )
                        }
                    }

                    composable(ROUTE_ACTIONS) {
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            QuickActionsScreen(
                                uiState = uiState,
                                onOpenAllActionsHub = { showAllActionsHub = true },
                                onCallContact = { contact ->
                                    viewModel.callContactQuick(contact)
                                    if (uiState.settings.confirmSensitiveActions) {
                                        navController.navigate(ROUTE_ASSISTANT) {
                                            popUpTo(ROUTE_ASSISTANT) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                onLaunchApp = viewModel::launchInstalledApp,
                                onCloseInstalledApp = viewModel::closeInstalledApp,
                                onOpenSocialApp = viewModel::openSocialApp,
                                onCloseSocialApp = viewModel::closeSocialApp
                            )
                        }
                    }

                    composable(ROUTE_SETTINGS) {
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            SettingsScreen(
                                uiState = uiState,
                                profileState = profileState,
                                accountMessage = accountMessage,
                                fallbackEmail = authEmail,
                                fallbackPhone = authPhone,
                                onSaveAccountProfile = profileViewModel::updateProfile,
                                onSignOut = performSignOut,
                                onEnableFullVoiceControl = viewModel::openAccessibilityControlSettings,
                                onSpeakCreatorInfo = viewModel::speakCreatorSupportInfo,
                                hasSupportedCreator = hasSupportedCreator,
                                onMarkCreatorSupported = markCreatorSupported,
                                onToggleBackgroundService = { enable ->
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val notifGranted = uiState.permissions
                                            .firstOrNull { it.permission == Manifest.permission.POST_NOTIFICATIONS }
                                            ?.granted == true
                                        if (!notifGranted) {
                                            notificationBeforeServiceLauncher.launch(
                                                Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        } else {
                                            viewModel.setBackgroundServiceEnabled(true)
                                        }
                                    } else {
                                        viewModel.setBackgroundServiceEnabled(enable)
                                    }
                                },
                                onToggleShakeToWake = viewModel::setShakeToWakeEnabled,
                                onShakeSensitivityChanged = viewModel::setShakeSensitivity,
                                onToggleVoiceFeedback = viewModel::setVoiceFeedbackEnabled,
                                onSpeechRateChanged = viewModel::setSpeechRate,
                                onToggleConfirmSensitive = viewModel::setConfirmSensitiveActions,
                                onToggleDarkContrast = viewModel::setDarkHighContrast,
                                onSelectLanguage = viewModel::setPreferredLanguage,
                                onSelectSpeedProfile = viewModel::setAiSpeedProfile,
                                onToggleAutoStopOnSilence = viewModel::setAutoStopOnSilence,
                                onRequestPermission = { perm ->
                                    singlePermLauncher.launch(perm)
                                },
                                onRequestAllMissingPermissions = { perms ->
                                    multiPermLauncher.launch(perms.toTypedArray())
                                },
                                onOpenBatterySettings = viewModel::openBatteryOptimizationSettings
                            )
                        }
                    }
                }
            }
        }

        if (showAllActionsHub) {
            AllActionsBottomSheet(
                uiState = uiState,
                accountLabel = accountLabel,
                onDismiss = { showAllActionsHub = false },
                onStartLiveConversation = {
                    val micGranted = uiState.permissions
                        .firstOrNull { it.permission == Manifest.permission.RECORD_AUDIO }
                        ?.granted == true
                    if (micGranted) {
                        viewModel.startLiveConversation()
                    } else {
                        micBeforeListenLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    navController.navigate(ROUTE_ASSISTANT) {
                        popUpTo(ROUTE_ASSISTANT) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onStopLiveConversation = viewModel::stopLiveConversation,
                onSelectListeningMode = viewModel::setListeningMode,
                onToggleSpeedProfile = {
                    val next = if (uiState.settings.aiSpeedProfile == AiSpeedProfile.ULTRA_FAST) {
                        AiSpeedProfile.BALANCED
                    } else {
                        AiSpeedProfile.ULTRA_FAST
                    }
                    viewModel.setAiSpeedProfile(next)
                },
                onToggleVoiceFeedback = {
                    viewModel.setVoiceFeedbackEnabled(!uiState.settings.voiceFeedbackEnabled)
                },
                onToggleTorchQuick = viewModel::toggleFlashlightQuick,
                onReadLatestSms = {
                    viewModel.triggerReadSmsQuick()
                    navController.navigate(ROUTE_ASSISTANT) {
                        popUpTo(ROUTE_ASSISTANT) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onSubmitTextCommand = { cmd ->
                    viewModel.submitTextCommand(cmd)
                    navController.navigate(ROUTE_ASSISTANT) {
                        popUpTo(ROUTE_ASSISTANT) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onCloseAllApps = viewModel::closeAllApps,
                onOpenSocialApp = viewModel::openSocialApp,
                onCloseSocialApp = viewModel::closeSocialApp,
                onRefreshDevice = viewModel::refreshPermissionsAndDevice,
                onClearHistory = viewModel::clearHistory,
                onOpenToolsTab = {
                    navController.navigate(ROUTE_ACTIONS) {
                        popUpTo(ROUTE_ASSISTANT) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenSettingsTab = {
                    navController.navigate(ROUTE_SETTINGS) {
                        popUpTo(ROUTE_ASSISTANT) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onToggleBackgroundService = { enable ->
                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val notifGranted = uiState.permissions
                            .firstOrNull { it.permission == Manifest.permission.POST_NOTIFICATIONS }
                            ?.granted == true
                        if (!notifGranted) {
                            notificationBeforeServiceLauncher.launch(
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        } else {
                            viewModel.setBackgroundServiceEnabled(true)
                        }
                    } else {
                        viewModel.setBackgroundServiceEnabled(enable)
                    }
                },
                onActivateAlwaysBackground = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val notifGranted = uiState.permissions
                            .firstOrNull { it.permission == Manifest.permission.POST_NOTIFICATIONS }
                            ?.granted == true
                        if (!notifGranted) {
                            notificationBeforeServiceLauncher.launch(
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        } else {
                            viewModel.activateAlwaysBackgroundProcess()
                        }
                    } else {
                        viewModel.activateAlwaysBackgroundProcess()
                    }
                },
                onOpenBatterySettings = viewModel::openBatteryOptimizationSettings,
                onEnableFullVoiceControl = viewModel::openAccessibilityControlSettings,
                onRefreshEncouragement = {
                    viewModel.refreshEncouragement(speakAloud = true)
                    navController.navigate(ROUTE_ASSISTANT) {
                        popUpTo(ROUTE_ASSISTANT) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onSpeakCreatorInfo = viewModel::speakCreatorSupportInfo,
                hasSupportedCreator = hasSupportedCreator,
                onMarkCreatorSupported = markCreatorSupported,
                onSignOut = performSignOut
            )
        }

        if (showCreatorSupportAd && !hasSupportedCreator) {
            CreatorSupportAdDialog(
                onMarkSupported = markCreatorSupported,
                onDismissForNow = { showCreatorSupportAd = false },
                onSpeakCreatorInfo = viewModel::speakCreatorSupportInfo
            )
        }
    }
}
