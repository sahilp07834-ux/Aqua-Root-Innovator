package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.FirebaseAiAgronomyRepository
import com.example.data.firebase.FirestoreSyncRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.local.AquaRootDatabase
import com.example.data.local.PreferencesRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.components.AquaBotChatSheet
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.StoreScreen
import com.example.ui.screens.SupportScreen
import com.example.ui.theme.AquaRootTheme
import com.example.ui.viewmodel.AquaRootViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    CONNECT("Connect", Icons.Filled.Wifi, Icons.Outlined.Wifi),
    STORE("Store", Icons.Filled.ShoppingBag, Icons.Outlined.ShoppingBag),
    SUPPORT("Support", Icons.Filled.SupportAgent, Icons.Outlined.SupportAgent)
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            AppNavigation()
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val auth = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth else null
        }.getOrNull()
    }

    if (auth == null) {
        AquaRootTheme(darkTheme = true) {
            FirebaseConfigRequiredScreen()
        }
        return
    }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AquaRootTheme(darkTheme = true) {
            AuthScreen(onAuthSuccess = { })
        }
    } else {
        key(user.uid) {
            val viewModel: AquaRootViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        AquaRootViewModel(
                            prefsRepo = PreferencesRepository(app),
                            dao = AquaRootDatabase.getInstance(app).dao(),
                            firestoreRepo = FirestoreSyncRepository(db, auth),
                            aiRepository = FirebaseAiAgronomyRepository(),
                            currentUserId = user.uid
                        )
                    }
                }
            )
            AquaRootApp(
                viewModel = viewModel,
                userDisplayName = user.displayName ?: user.email ?: "Signed in"
            )
        }
    }
}

@Composable
private fun FirebaseConfigRequiredScreen() {
    val bgGradient = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
            MaterialTheme.colorScheme.background
        )
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgGradient)
            .systemBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.aqua_root_icon),
                contentDescription = "AQUA ROOT INNOVATOR Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Text(
                text = "AQUA ROOT INNOVATOR",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudOff,
                        contentDescription = "Firebase configuration missing",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Firebase Config Missing in This APK",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "This build was compiled without app/google-services.json, so Google Sign-In, Cloud Firestore, and AquaBot Gemini AI cannot start.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Fix: Add GOOGLE_SERVICES_JSON (and ANDROID_KEYSTORE_BASE64) in GitHub Settings → Secrets and variables → Actions, then re-run Build Native Android APK and reinstall.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Text(
                text = "Support: ARI.Official.in@gmail.com • @ari.official.in",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AquaRootApp(
    viewModel: AquaRootViewModel,
    userDisplayName: String
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val pumpElapsedSeconds by viewModel.pumpElapsedSeconds.collectAsStateWithLifecycle()
    val cloudSyncStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activityLogs.collectAsStateWithLifecycle()
    val orders by viewModel.orders.collectAsStateWithLifecycle()
    val lastPlacedOrder by viewModel.lastPlacedOrder.collectAsStateWithLifecycle()
    val cartQuantities by viewModel.cartQuantities.collectAsStateWithLifecycle()
    val provisioningState by viewModel.provisioningState.collectAsStateWithLifecycle()
    val aiInsight by viewModel.aiInsight.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val isAiLoading by viewModel.isAiInsightLoading.collectAsStateWithLifecycle()
    val deepThinkingEnabled by viewModel.deepThinkingEnabled.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val streamingChatReply by viewModel.streamingChatReply.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val isChatSending by viewModel.isChatSending.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var showChatSheet by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    BackHandler(enabled = currentTab != AppTab.DASHBOARD) {
        currentTab = AppTab.DASHBOARD
    }

    val cartTotalItems = cartQuantities.values.sum()
    val activePlant = viewModel.getActivePlantProfile()

    AquaRootTheme(darkTheme = settings.isDarkMode) {
        val bgGradient = Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (settings.isDarkMode) 0.18f else 0.35f),
                MaterialTheme.colorScheme.background
            )
        )

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(bgGradient),
            containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.0f),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.aqua_root_icon),
                                contentDescription = "Aqua Root Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text(
                                    text = "AQUA ROOT INNOVATOR",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${currentTab.label} • $userDisplayName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showChatSheet = true },
                            modifier = Modifier.testTag("topbar_aquabot_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Open AquaBot AI Assistant",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { viewModel.toggleDarkMode() },
                            modifier = Modifier.testTag("theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (settings.isDarkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = if (settings.isDarkMode) "Switch to Light Mode" else "Switch to Dark Mode"
                            )
                        }
                        IconButton(
                            onClick = { signOut(credentialManager, coroutineScope) },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign out"
                            )
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar(
                    windowInsets = WindowInsets.navigationBars,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            icon = {
                                if (tab == AppTab.STORE && cartTotalItems > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge { Text(cartTotalItems.toString()) }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                }
                            },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentTab) {
                    AppTab.DASHBOARD -> DashboardScreen(
                        telemetry = telemetry,
                        pumpElapsedSeconds = pumpElapsedSeconds,
                        cloudSyncStatus = cloudSyncStatus,
                        activePlant = activePlant,
                        activityLogs = activityLogs,
                        aiInsight = aiInsight,
                        aiError = aiError,
                        isAiLoading = isAiLoading,
                        deepThinkingEnabled = deepThinkingEnabled,
                        onSelectPlant = viewModel::selectPlantProfile,
                        onToggleSimulation = viewModel::toggleSimulationMode,
                        onCyclePowerSource = viewModel::cyclePowerSource,
                        onToggleManualPump = viewModel::toggleManualPump,
                        onToggleAutoMode = viewModel::setAutoIrrigation,
                        onUpdateThresholds = viewModel::updateThresholds,
                        onSimulateMoisture = viewModel::setSimulatedMoisture,
                        onSimulateTank = viewModel::setSimulatedTankLevel,
                        onClearLogs = viewModel::clearLogs,
                        onToggleDeepThinking = viewModel::toggleDeepThinking,
                        onRefreshAiInsight = viewModel::refreshAiInsight,
                        onOpenAquaBotChat = { showChatSheet = true }
                    )

                    AppTab.CONNECT -> ConnectScreen(
                        settings = settings,
                        cloudSyncStatus = cloudSyncStatus,
                        provisioningState = provisioningState,
                        onProvisionNodeMcu = viewModel::provisionNodeMcu,
                        onSaveCloudConfig = viewModel::saveCloudConfig,
                        onClearCloudConfig = viewModel::clearCloudConfig,
                        onShowSnackbar = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )

                    AppTab.STORE -> StoreScreen(
                        cartQuantities = cartQuantities,
                        orders = orders,
                        lastPlacedOrder = lastPlacedOrder,
                        onAddToCart = viewModel::addToCart,
                        onUpdateQuantity = viewModel::updateCartQuantity,
                        onPlaceOrder = { name, phone, address, payment ->
                            viewModel.placeOrder(name, phone, address, payment)
                        },
                        onDismissLastOrder = viewModel::dismissLastOrderDialog,
                        onShowSnackbar = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )

                    AppTab.SUPPORT -> SupportScreen(
                        onOpenAquaBotChat = { showChatSheet = true },
                        onShowSnackbar = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )
                }
            }
        }

        if (showChatSheet) {
            AquaBotChatSheet(
                messages = chatMessages,
                streamingReply = streamingChatReply,
                chatError = chatError,
                isSending = isChatSending,
                deepThinkingEnabled = deepThinkingEnabled,
                onToggleDeepThinking = viewModel::toggleDeepThinking,
                onSendMessage = viewModel::sendChatMessage,
                onDismiss = { showChatSheet = false }
            )
        }
    }
}
