package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.alarm.MedicationAlarmScheduler
import com.example.auth.signOutUser
import com.example.data.local.LocalCareStore
import com.example.data.model.MedicationLogStatus
import com.example.data.model.MobilityState
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.CareRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ElderWelcomeTourDialog
import com.example.ui.screens.EventsScreen
import com.example.ui.screens.FamilyScreen
import com.example.ui.screens.HelpGuideScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MedicationsScreen
import com.example.ui.screens.RoleOnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.GuvenliAdimTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.util.NetworkMonitor
import com.example.util.rememberSeniorVoiceGuide
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Ana Ekran", Icons.Filled.Home, Icons.Outlined.Home),
    MEDICATIONS("İlaçlarım", Icons.Filled.Medication, Icons.Outlined.Medication),
    EVENTS("Bildirimler", Icons.Filled.Notifications, Icons.Outlined.Notifications),
    FAMILY("Ailem", Icons.Filled.FamilyRestroom, Icons.Outlined.FamilyRestroom),
    SETTINGS("Ayarlar", Icons.Filled.Settings, Icons.Outlined.Settings),
    HELP("Yardım", Icons.AutoMirrored.Filled.HelpOutline, Icons.AutoMirrored.Outlined.HelpOutline)
}

@Composable
fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var showLaunchSplash by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(1500L)
        showLaunchSplash = false
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val user = currentUser
        if (user == null) {
            GuvenliAdimTheme {
                AuthScreen(
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                )
            }
        } else {
            key(user.uid) {
                AuthenticatedAppShell(
                    currentUserId = user.uid,
                    userDisplayName = user.displayName ?: "",
                    userEmail = user.email ?: "",
                    onSignedOut = { currentUser = Firebase.auth.currentUser }
                )
            }
        }

        AnimatedVisibility(
            visible = showLaunchSplash,
            exit = fadeOut(animationSpec = tween(durationMillis = 380))
        ) {
            GuvenliAdimTheme {
                BrandLaunchSplash()
            }
        }
    }
}

@Composable
private fun BrandLaunchSplash() {
    val scale = remember { Animatable(0.76f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        alpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF073E37),
                        Color(0xFF095956),
                        Color(0xFF137A6E)
                    )
                )
            )
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value)
        ) {
            Surface(
                shape = RoundedCornerShape(36.dp),
                color = Color(0xFF095956),
                shadowElevation = 14.dp,
                modifier = Modifier.size(144.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_brand_logo),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(36.dp))
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "İlaçlarınız ve Güvenceniz Tek Yerde",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(14.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(30.dp),
                color = Color.White.copy(alpha = 0.9f),
                strokeWidth = 3.dp
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repository = CareRepository(db, Firebase.auth)
                val localStore = LocalCareStore(app)
                val alarmScheduler = MedicationAlarmScheduler(app)
                val networkMonitor = NetworkMonitor(app)
                MainViewModel(
                    appContext = app,
                    repository = repository,
                    localStore = localStore,
                    alarmScheduler = alarmScheduler,
                    networkMonitor = networkMonitor,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val linkedElderState by viewModel.linkedElderProfileState.collectAsStateWithLifecycle()
    val mobilityStatusState by viewModel.mobilityStatusState.collectAsStateWithLifecycle()
    val medicationsState by viewModel.medicationsState.collectAsStateWithLifecycle()
    val medicationLogsState by viewModel.medicationLogsState.collectAsStateWithLifecycle()
    val eventsState by viewModel.eventsState.collectAsStateWithLifecycle()
    val caregiversState by viewModel.caregiversState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val liveTelemetry by viewModel.liveTelemetry.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val darkTheme = profile?.darkThemeMode ?: false
    val highContrast = profile?.highContrastMode ?: false
    val largeText = profile?.largeTextMode ?: true

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    val requestNeededPermissions = {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms.toTypedArray())
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    GuvenliAdimTheme(
        darkTheme = darkTheme,
        highContrast = highContrast,
        largeTextMode = largeText
    ) {
        when (val state = profileState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onBeforeSignOut = { viewModel.prepareSignOutCleanup() },
                                    onSignOutComplete = onSignedOut
                                )
                            },
                            modifier = Modifier.padding(top = 16.dp)
                        ) {
                            Text("Çıkış Yap ve Tekrar Dene")
                        }
                    }
                }
            }

            is UiState.Success -> {
                val userProfile = state.data
                if (userProfile == null) {
                    RoleOnboardingScreen(
                        initialName = userDisplayName,
                        email = userEmail,
                        isBusy = isBusy,
                        onConfirmRole = { name, role, relation ->
                            requestNeededPermissions()
                            viewModel.createRoleProfile(name, userEmail, role, relation)
                        },
                        onSignOut = {
                            signOutUser(
                                credentialManager = credentialManager,
                                scope = scope,
                                onBeforeSignOut = { viewModel.prepareSignOutCleanup() },
                                onSignOutComplete = onSignedOut
                            )
                        }
                    )
                } else {
                    MainDashboardScaffold(
                        profile = userProfile,
                        linkedElderProfile = (linkedElderState as? UiState.Success)?.data,
                        mobilityStatus = (mobilityStatusState as? UiState.Success)?.data,
                        medications = (medicationsState as? UiState.Success)?.data ?: emptyList(),
                        medicationLogs = (medicationLogsState as? UiState.Success)?.data ?: emptyList(),
                        events = (eventsState as? UiState.Success)?.data ?: emptyList(),
                        caregivers = (caregiversState as? UiState.Success)?.data ?: emptyList(),
                        isOnline = isOnline,
                        liveTelemetry = liveTelemetry,
                        isBusy = isBusy,
                        snackbarHostState = snackbarHostState,
                        viewModel = viewModel,
                        onRequestPermissions = requestNeededPermissions,
                        onSignOut = {
                            signOutUser(
                                credentialManager = credentialManager,
                                scope = scope,
                                onBeforeSignOut = { viewModel.prepareSignOutCleanup() },
                                onSignOutComplete = onSignedOut
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MainDashboardScaffold(
    profile: UserProfile,
    linkedElderProfile: UserProfile?,
    mobilityStatus: com.example.data.model.MobilityStatus?,
    medications: List<com.example.data.model.Medication>,
    medicationLogs: List<com.example.data.model.MedicationLog>,
    events: List<com.example.data.model.MobilityEvent>,
    caregivers: List<com.example.data.model.CaregiverLink>,
    isOnline: Boolean,
    liveTelemetry: com.example.service.LiveSensorTelemetry,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    viewModel: MainViewModel,
    onRequestPermissions: () -> Unit,
    onSignOut: () -> Unit
) {
    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    val isElderly = profile.roleEnum() == com.example.data.model.UserRole.ELDERLY
    val navTabs = remember(isElderly) {
        if (isElderly) listOf(AppTab.HOME, AppTab.MEDICATIONS, AppTab.FAMILY)
        else listOf(AppTab.HOME, AppTab.MEDICATIONS, AppTab.EVENTS, AppTab.FAMILY, AppTab.SETTINGS)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localStore = remember(context) { LocalCareStore(context.applicationContext) }
    val elderHelpTourSeen by produceState<Boolean?>(initialValue = null, localStore) {
        localStore.elderHelpTourSeenFlow.collect { value = it }
    }
    var forceShowWelcomeTour by remember { mutableStateOf(false) }
    val voiceGuide = rememberSeniorVoiceGuide()

    LaunchedEffect(currentTab) {
        voiceGuide.stop()
    }

    if (currentTab != AppTab.HOME) {
        BackHandler { currentTab = AppTab.HOME }
    }

    if (isElderly && (elderHelpTourSeen == false || forceShowWelcomeTour)) {
        ElderWelcomeTourDialog(
            voiceGuide = voiceGuide,
            onDismiss = {
                forceShowWelcomeTour = false
                scope.launch { localStore.setElderHelpTourSeen(true) }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        navTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) }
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
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .fillMaxHeight()
                    ) {
                        when (currentTab) {
                            AppTab.HOME -> HomeScreen(
                                profile = profile,
                                linkedElderProfile = linkedElderProfile,
                                mobilityStatus = mobilityStatus,
                                liveTelemetry = liveTelemetry,
                                medications = medications,
                                medicationLogs = medicationLogs,
                                events = events,
                                caregivers = caregivers,
                                isOnline = isOnline,
                                onStartMonitoring = {
                                    onRequestPermissions()
                                    viewModel.startMonitoring()
                                },
                                onStopMonitoring = viewModel::stopMonitoring,
                                onConfirmOkay = viewModel::confirmUserIsOkay,
                                onMarkMedicationTaken = viewModel::markMedicationTaken,
                                onNavigateToMedications = { currentTab = AppTab.MEDICATIONS },
                                onNavigateToEvents = { currentTab = AppTab.EVENTS },
                                onNavigateToFamily = { currentTab = AppTab.FAMILY },
                                onNavigateToSettings = { currentTab = AppTab.SETTINGS },
                                voiceUnavailable = voiceGuide.unavailable,
                                isSpeaking = voiceGuide.isSpeaking,
                                onSpeakScreenSummary = {
                                    if (voiceGuide.isSpeaking) {
                                        voiceGuide.stop()
                                    } else {
                                        val effectiveState = if (isElderly && liveTelemetry.serviceRunning) {
                                            liveTelemetry.state
                                        } else {
                                            mobilityStatus?.stateEnum()
                                                ?: if (profile.monitoringEnabled) MobilityState.ACTIVE else MobilityState.PAUSED
                                        }
                                        val monitoringActive = liveTelemetry.serviceRunning || (mobilityStatus?.monitoringActive == true)
                                        val todayKey = CareRepository.todayDateKey()
                                        val activeMeds = medications.filter { it.active }
                                        val takenTodayIds = medicationLogs
                                            .filter { it.scheduledDateKey == todayKey && it.statusEnum() == MedicationLogStatus.TAKEN }
                                            .map { it.medicationId }
                                            .toSet()
                                        val pendingMeds = activeMeds.filter { it.id !in takenTodayIds }

                                        val statusSpeech = when {
                                            effectiveState == MobilityState.CHECK_IN_SENT ->
                                                "İyi misiniz? Uzun süredir hareket olmadı. İyiseniz ekrandaki büyük yeşil İyiyim tuşuna basın."
                                            effectiveState == MobilityState.ALERT_TRIGGERED ->
                                                "Ailenize haber verildi. İyiseniz büyük yeşil İyiyim tuşuna basabilirsiniz."
                                            monitoringActive ->
                                                "Merhaba ${profile.displayName}. Hareket takibiniz açık ve her şey yolunda."
                                            else ->
                                                "Merhaba ${profile.displayName}. Hareket takibiniz şu anda kapalı. Açmak için üstteki Takibi Başlat tuşuna basabilirsiniz."
                                        }
                                        val medSpeech = when {
                                            activeMeds.isEmpty() -> "Bugün için kayıtlı ilacınız bulunmuyor."
                                            pendingMeds.isEmpty() -> "Bugünkü tüm ilaçlarınızı aldınız, tebrikler."
                                            else -> "Bugün alınacak ${pendingMeds.size} ilacınız var: ${pendingMeds.joinToString(", ") { it.name }}."
                                        }
                                        voiceGuide.speak("$statusSpeech $medSpeech Yardıma ihtiyacınız olursa Nasıl Kullanılır tuşuna basabilirsiniz.")
                                    }
                                },
                                onNavigateToHelp = { currentTab = AppTab.HELP }
                            )

                            AppTab.MEDICATIONS -> MedicationsScreen(
                                profile = profile,
                                medications = medications,
                                medicationLogs = medicationLogs,
                                onAddMedication = viewModel::addMedication,
                                onToggleMedicationActive = viewModel::toggleMedicationActive,
                                onDeleteMedication = viewModel::deleteMedication,
                                onMarkTaken = viewModel::markMedicationTaken
                            )

                            AppTab.EVENTS -> EventsScreen(
                                profile = profile,
                                events = events,
                                onAcknowledgeEvent = viewModel::acknowledgeEvent,
                                onBackToHome = if (isElderly) ({ currentTab = AppTab.HOME }) else null
                            )

                            AppTab.FAMILY -> FamilyScreen(
                                profile = profile,
                                linkedElderProfile = linkedElderProfile,
                                linkedElderStatus = mobilityStatus,
                                caregivers = caregivers,
                                isBusy = isBusy,
                                onRegenerateCode = viewModel::regeneratePairingCode,
                                onPairWithCode = viewModel::pairWithElderCode,
                                onRemoveCaregiver = { viewModel.removeCaregiver(it, isSelfUnpair = false) },
                                onUnpairSelf = viewModel::unpairSelfFromElder
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                profile = profile,
                                isBusy = isBusy,
                                onSaveSettings = viewModel::updateSettings,
                                onRequestPermissions = onRequestPermissions,
                                onSignOut = onSignOut,
                                onBackToHome = if (isElderly) ({ currentTab = AppTab.HOME }) else null
                            )

                            AppTab.HELP -> HelpGuideScreen(
                                voiceGuide = voiceGuide,
                                onBackToHome = { currentTab = AppTab.HOME },
                                onReplayWelcomeTour = { forceShowWelcomeTour = true }
                            )
                        }
                    }
                }
            }
        }
    }
}
