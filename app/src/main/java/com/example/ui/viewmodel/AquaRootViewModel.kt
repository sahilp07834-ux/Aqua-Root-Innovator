package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiAgronomyRepository
import com.example.data.firebase.FirestoreSyncRepository
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AquaRootDao
import com.example.data.local.OrderEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.remote.FirebaseRtdbRestClient
import com.example.model.AiInsightResult
import com.example.model.CartItem
import com.example.model.ChatMessage
import com.example.model.CloudProvider
import com.example.model.DefaultPlantProfiles
import com.example.model.DeviceConnectionState
import com.example.model.PaymentMethod
import com.example.model.PlantProfile
import com.example.model.PowerSource
import com.example.model.SensorTelemetry
import com.example.model.StoreCatalog
import com.example.model.StoreProduct
import com.example.data.remote.LiveTelemetrySnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TAG = "AquaRootVM"

sealed interface ProvisioningState {
    data object Idle : ProvisioningState
    data object Sending : ProvisioningState
    data class Success(val message: String) : ProvisioningState
    data class Error(val message: String) : ProvisioningState
}

class AquaRootViewModel(
    private val prefsRepo: PreferencesRepository,
    private val dao: AquaRootDao,
    private val firestoreRepo: FirestoreSyncRepository?,
    private val aiRepository: AiAgronomyRepository,
    private val currentUserId: String = "local"
) : ViewModel() {

    private val rtdbClient = FirebaseRtdbRestClient()

    val settings: StateFlow<UserSettings> = prefsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserSettings()
    )

    // Cloud Firestore live activity logs (falls back to Room in Local Mode)
    val activityLogs: StateFlow<List<ActivityLogEntity>> = (
        firestoreRepo?.observeActivityLogs(currentUserId)
            ?.map { docs ->
                docs.mapIndexed { idx, doc ->
                    ActivityLogEntity(
                        id = doc.id.hashCode().toLong().let { if (it == 0L) idx.toLong() + 1 else it },
                        title = doc.title,
                        detail = doc.detail,
                        eventType = doc.eventType,
                        timestampMs = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
            }
            ?.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing Firestore activity logs", rootError)
                _toastMessage.value = "Firestore sync warning: ${rootError.message ?: "Unable to load logs"}"
                emit(dao.observeActivityLogs().first())
            }
            ?: dao.observeActivityLogs()
        )
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    // Cloud Firestore live orders (falls back to Room in Local Mode)
    val orders: StateFlow<List<OrderEntity>> = (
        firestoreRepo?.observeOrders(currentUserId)
            ?.map { docs ->
                docs.map { doc ->
                    OrderEntity(
                        orderId = doc.orderCode.ifBlank { "#${doc.id}" },
                        customerName = doc.customerName,
                        phone = doc.phone,
                        deliveryAddress = doc.deliveryAddress,
                        paymentMethod = doc.paymentMethod,
                        itemsSummary = doc.itemsSummary,
                        totalInr = doc.totalInr.toInt(),
                        status = doc.status,
                        createdAtMs = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
            }
            ?.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing Firestore orders", rootError)
                _toastMessage.value = "Firestore orders sync warning: ${rootError.message ?: "Unable to load orders"}"
                emit(dao.observeOrders().first())
            }
            ?: dao.observeOrders()
        )
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private val _telemetry = MutableStateFlow(SensorTelemetry())
    val telemetry: StateFlow<SensorTelemetry> = _telemetry.asStateFlow()

    private val _pumpElapsedSeconds = MutableStateFlow(0L)
    val pumpElapsedSeconds: StateFlow<Long> = _pumpElapsedSeconds.asStateFlow()

    private val _cloudSyncStatus = MutableStateFlow(
        if (firestoreRepo != null) {
            "Cloud Firestore Connected • Demo Sensor Sim"
        } else {
            "Local Mode • Demo Sensor Sim (Blynk/RTDB Ready)"
        }
    )
    val cloudSyncStatus: StateFlow<String> = _cloudSyncStatus.asStateFlow()

    private val _provisioningState = MutableStateFlow<ProvisioningState>(ProvisioningState.Idle)
    val provisioningState: StateFlow<ProvisioningState> = _provisioningState.asStateFlow()

    private var lastObservedHeartbeat: Long? = null
    private var lastHeartbeatChangeAtMs: Long = 0L

    // Store & Cart
    private val _cartQuantities = MutableStateFlow<Map<String, Int>>(emptyMap())
    val cartQuantities: StateFlow<Map<String, Int>> = _cartQuantities.asStateFlow()

    private val _lastPlacedOrder = MutableStateFlow<OrderEntity?>(null)
    val lastPlacedOrder: StateFlow<OrderEntity?> = _lastPlacedOrder.asStateFlow()

    // Gemini AI Insight & Multi-Turn Chat
    private val _deepThinkingEnabled = MutableStateFlow(false)
    val deepThinkingEnabled: StateFlow<Boolean> = _deepThinkingEnabled.asStateFlow()

    private val _aiInsight = MutableStateFlow<AiInsightResult?>(null)
    val aiInsight: StateFlow<AiInsightResult?> = _aiInsight.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _isAiInsightLoading = MutableStateFlow(false)
    val isAiInsightLoading: StateFlow<Boolean> = _isAiInsightLoading.asStateFlow()

    private var aiInsightJob: Job? = null

    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                id = "welcome",
                isUser = false,
                text = "Hello! I'm AquaBot powered by Gemini AI. Ask me about plant moisture thresholds, capacitive sensor calibration, or NodeMCU ESP8266 Wi-Fi setup.",
                isSampleNotice = false
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _streamingChatReply = MutableStateFlow<String?>(null)
    val streamingChatReply: StateFlow<String?> = _streamingChatReply.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _isChatSending = MutableStateFlow(false)
    val isChatSending: StateFlow<Boolean> = _isChatSending.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val initialSettings = prefsRepo.settingsFlow.first()
            val hasCloud = initialSettings.blynkAuthToken.isNotBlank() || initialSettings.firebaseRtdbUrl.isNotBlank()
            val simActive = initialSettings.isSimulationMode || !hasCloud || initialSettings.cloudProvider == CloudProvider.SIMULATION
            _telemetry.update {
                it.copy(
                    autoMode = initialSettings.autoMode,
                    minThreshold = initialSettings.minThreshold,
                    maxThreshold = initialSettings.maxThreshold,
                    isSimulationMode = simActive,
                    connectionState = if (simActive) DeviceConnectionState.SIMULATION else DeviceConnectionState.DEVICE_OFFLINE,
                    isOnline = false,
                    powerSource = initialSettings.powerSource
                )
            }
            seedCloudProfileAndLogsIfEmpty(initialSettings)
            refreshAiInsight()
        }

        // Hydrate profile from Cloud Firestore for multi-device sync (when configured)
        val repo = firestoreRepo
        if (repo != null) {
            viewModelScope.launch {
                repo.observeProfile(currentUserId)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Profile sync warning", firestoreError ?: error)
                    }
                    .collect { doc ->
                        if (doc != null) {
                            val power = PowerSource.entries.firstOrNull { it.name == doc.powerSource }
                                ?: PowerSource.DUAL_18650
                            prefsRepo.setPlantProfile(
                                doc.selectedPlantId,
                                doc.minThreshold.toInt(),
                                doc.maxThreshold.toInt()
                            )
                            prefsRepo.setAutoIrrigation(
                                doc.autoMode,
                                doc.minThreshold.toInt(),
                                doc.maxThreshold.toInt()
                            )
                            prefsRepo.setPowerSource(power)
                        }
                    }
            }
        }

        viewModelScope.launch {
            settings.collect { s ->
                val hasCloud = s.blynkAuthToken.isNotBlank() || s.firebaseRtdbUrl.isNotBlank()
                val simActive = s.isSimulationMode || !hasCloud || s.cloudProvider == CloudProvider.SIMULATION
                _telemetry.update { prev ->
                    prev.copy(
                        autoMode = s.autoMode,
                        minThreshold = s.minThreshold,
                        maxThreshold = s.maxThreshold,
                        isSimulationMode = simActive,
                        connectionState = if (simActive) DeviceConnectionState.SIMULATION else prev.connectionState,
                        isOnline = if (simActive) false else prev.isOnline,
                        powerSource = s.powerSource
                    )
                }
            }
        }

        // Pump live running timer
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val current = _telemetry.value
                if (current.isPumpOn && current.pumpStartTimeMs != null) {
                    _pumpElapsedSeconds.value =
                        ((System.currentTimeMillis() - current.pumpStartTimeMs) / 1000L).coerceAtLeast(0L)
                } else {
                    _pumpElapsedSeconds.value = 0L
                }
            }
        }

        // Live 1.5s Sensor Telemetry Engine (Blynk Cloud V0-V7 / Firebase RTDB / Simulation)
        viewModelScope.launch {
            while (isActive) {
                pollCurrentSource()
                delay(1_500L)
            }
        }
    }

    private suspend fun pollCurrentSource() {
        val currentSettings = settings.value
        val current = _telemetry.value
        val hasBlynk = currentSettings.blynkAuthToken.isNotBlank()
        val hasRtdb = currentSettings.firebaseRtdbUrl.isNotBlank()
        val useSimulation = currentSettings.isSimulationMode ||
            currentSettings.cloudProvider == CloudProvider.SIMULATION ||
            (!hasBlynk && !hasRtdb)

        if (useSimulation) {
            runSimulationTick(current)
            return
        }

        val useBlynk = (currentSettings.cloudProvider == CloudProvider.BLYNK && hasBlynk) ||
            (!hasRtdb && hasBlynk)

        if (useBlynk) {
            pollBlynkCloud(currentSettings.blynkAuthToken)
        } else {
            pollFirebaseRtdb(currentSettings.firebaseRtdbUrl, currentSettings.firebaseApiKey)
        }
    }

    private suspend fun seedCloudProfileAndLogsIfEmpty(initialSettings: UserSettings) {
        val repo = firestoreRepo
        if (repo == null) {
            if (dao.observeActivityLogs().first().isEmpty()) {
                logEvent(
                    "AQUA ROOT INNOVATOR Ready",
                    "Local Mode active • Blynk V0–V7, RTDB & Demo Sim ready",
                    "CLOUD_SYNC"
                )
            }
            return
        }

        val existingLogs = repo.observeActivityLogs(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .first()

        if (existingLogs.isEmpty()) {
            repo.upsertProfile(
                userId = currentUserId,
                selectedPlantId = initialSettings.selectedPlantId,
                autoMode = initialSettings.autoMode,
                minThreshold = initialSettings.minThreshold,
                maxThreshold = initialSettings.maxThreshold,
                powerSource = initialSettings.powerSource.name,
                wifiSsid = initialSettings.wifiSsid,
                rtdbUrl = initialSettings.firebaseRtdbUrl
            )
            logEvent(
                "NodeMCU ESP8266 Heartbeat",
                "Cloud Firestore connected • Tank 75% • Dual 18650 (86%)",
                "CLOUD_SYNC"
            )
        }
    }

    private suspend fun runSimulationTick(current: SensorTelemetry) {
        _cloudSyncStatus.value = if (firestoreRepo != null) {
            "Firestore Synced • Sensor Sim Mode"
        } else {
            "Local Mode • Sensor Sim (Blynk/RTDB Ready)"
        }
        var nextMoisture = current.moisture
        var nextTank = current.tankLevel
        var nextPump = current.isPumpOn
        var nextStart = current.pumpStartTimeMs
        val nextTemp = (current.temperatureC + Random.nextFloat() * 0.4f - 0.2f).coerceIn(21.0f, 34.5f)
        val nextHumidity = (current.humidity + Random.nextInt(-1, 2)).coerceIn(38, 84)

        if (current.isPumpOn) {
            if (current.tankLevel <= 8) {
                nextPump = false
                nextStart = null
                logEvent("Pump Safety Cutoff", "Tank fell below 10% during simulation", "LOW_WATER")
            } else {
                nextMoisture = (current.moisture + 3).coerceAtMost(96)
                nextTank = (current.tankLevel - 1).coerceAtLeast(0)
            }
        } else {
            if (Random.nextInt(100) < 30) {
                nextMoisture = (current.moisture - 1).coerceAtLeast(8)
            }
        }

        if (current.autoMode) {
            if (!nextPump && nextMoisture < current.minThreshold && nextTank >= 15) {
                nextPump = true
                nextStart = System.currentTimeMillis()
                logEvent(
                    "Auto-Irrigation Started",
                    "Moisture $nextMoisture% dropped below ${current.minThreshold}%",
                    "AUTO_TRIGGER"
                )
            } else if (nextPump && nextMoisture >= current.maxThreshold) {
                val durationSec = nextStart?.let { ((System.currentTimeMillis() - it) / 1000L).coerceAtLeast(1L) } ?: 0L
                nextPump = false
                nextStart = null
                logEvent(
                    "Auto-Irrigation Stopped",
                    "Reached target $nextMoisture% (ran ${durationSec}s)",
                    "PUMP_OFF"
                )
            }
        }

        _telemetry.update {
            it.copy(
                moisture = nextMoisture,
                tankLevel = nextTank,
                temperatureC = (nextTemp * 10f).roundToInt() / 10f,
                humidity = nextHumidity,
                isOnline = false,
                connectionState = DeviceConnectionState.SIMULATION,
                isPumpOn = nextPump,
                pumpStartTimeMs = nextStart,
                isSimulationMode = true,
                lastSyncedAtMs = System.currentTimeMillis()
            )
        }
    }

    private suspend fun pollBlynkCloud(authToken: String) {
        rtdbClient.fetchBlynkSnapshot(authToken)
            .onSuccess { snap ->
                applyLiveSnapshot(snap, sourceLabel = "Blynk Cloud (V0–V7)")
            }
            .onFailure { err ->
                handlePollFailure(sourceLabel = "Blynk", errorMessage = err.message)
            }
    }

    private suspend fun pollFirebaseRtdb(rtdbUrl: String, apiKey: String) {
        rtdbClient.fetchSnapshot(rtdbUrl, apiKey)
            .onSuccess { snap ->
                applyLiveSnapshot(snap, sourceLabel = "Firebase RTDB")
            }
            .onFailure { err ->
                handlePollFailure(sourceLabel = "RTDB", errorMessage = err.message)
            }
    }

    private fun applyLiveSnapshot(snap: LiveTelemetrySnapshot, sourceLabel: String) {
        val now = System.currentTimeMillis()
        val hb = snap.heartbeatCounter
        if (hb != null) {
            if (lastObservedHeartbeat == null || hb != lastObservedHeartbeat) {
                lastObservedHeartbeat = hb
                lastHeartbeatChangeAtMs = now
            }
        } else if (snap.hardwareReportedConnected == true) {
            lastHeartbeatChangeAtMs = now
        }

        val heartbeatFresh = lastHeartbeatChangeAtMs > 0L && (now - lastHeartbeatChangeAtMs) <= 8_000L
        val isLive = if (snap.hardwareReportedConnected == false && hb == null) {
            false
        } else {
            heartbeatFresh
        }

        val connState = if (isLive) DeviceConnectionState.LIVE_CONNECTED else DeviceConnectionState.DEVICE_OFFLINE
        _cloudSyncStatus.value = if (isLive) {
            "$sourceLabel • LIVE CONNECTED (1.5s poll)"
        } else {
            "$sourceLabel • DEVICE OFFLINE (No heartbeat >8s)"
        }

        _telemetry.update { prev ->
            val newPump = if (prev.isPumpSyncing) prev.isPumpOn else (snap.pumpOn ?: prev.isPumpOn)
            val newStart = when {
                newPump && !prev.isPumpOn -> now
                !newPump -> null
                else -> prev.pumpStartTimeMs
            }
            prev.copy(
                moisture = snap.moisture ?: prev.moisture,
                temperatureC = snap.temperatureC ?: prev.temperatureC,
                humidity = snap.humidity ?: prev.humidity,
                tankLevel = snap.tankLevel ?: prev.tankLevel,
                isPumpOn = newPump,
                pumpStartTimeMs = newStart,
                autoMode = snap.autoMode ?: prev.autoMode,
                minThreshold = snap.minThreshold ?: prev.minThreshold,
                maxThreshold = snap.maxThreshold ?: prev.maxThreshold,
                heartbeatCounter = hb ?: prev.heartbeatCounter,
                lastHeartbeatUpdatedAtMs = lastHeartbeatChangeAtMs,
                isOnline = isLive,
                connectionState = connState,
                isSimulationMode = false,
                lastSyncedAtMs = now
            )
        }
    }

    private fun handlePollFailure(sourceLabel: String, errorMessage: String?) {
        val now = System.currentTimeMillis()
        val heartbeatStillWithin8s = lastHeartbeatChangeAtMs > 0L && (now - lastHeartbeatChangeAtMs) <= 8_000L
        _cloudSyncStatus.value = if (heartbeatStillWithin8s) {
            "$sourceLabel retrying • ${errorMessage ?: "Network hiccup"}"
        } else {
            "$sourceLabel DEVICE OFFLINE • ${errorMessage ?: "Sync error"}"
        }
        if (!heartbeatStillWithin8s) {
            _telemetry.update {
                it.copy(
                    isOnline = false,
                    connectionState = DeviceConnectionState.DEVICE_OFFLINE,
                    isSimulationMode = false
                )
            }
        }
    }

    private suspend fun syncProfileToFirestore() {
        val repo = firestoreRepo ?: return
        val s = settings.value
        repo.upsertProfile(
            userId = currentUserId,
            selectedPlantId = s.selectedPlantId,
            autoMode = s.autoMode,
            minThreshold = s.minThreshold,
            maxThreshold = s.maxThreshold,
            powerSource = s.powerSource.name,
            wifiSsid = s.wifiSsid,
            rtdbUrl = s.firebaseRtdbUrl
        )
    }

    fun toggleDarkMode() {
        viewModelScope.launch {
            prefsRepo.setDarkMode(!settings.value.isDarkMode)
        }
    }

    fun selectPlantProfile(profile: PlantProfile) {
        viewModelScope.launch {
            prefsRepo.setPlantProfile(profile.id, profile.minMoisture, profile.maxMoisture)
            syncProfileToFirestore()
            val s = settings.value
            if (!s.isSimulationMode && s.cloudProvider != CloudProvider.SIMULATION) {
                if (s.blynkAuthToken.isNotBlank()) {
                    rtdbClient.writeBlynkPin(s.blynkAuthToken, "V6", profile.minMoisture.toString())
                }
                if (s.firebaseRtdbUrl.isNotBlank()) {
                    rtdbClient.putThresholds(s.firebaseRtdbUrl, s.firebaseApiKey, profile.minMoisture, profile.maxMoisture)
                }
            }
            logEvent(
                "Plant Profile: ${profile.name}",
                "Target moisture ${profile.minMoisture}%–${profile.maxMoisture}%",
                "CLOUD_SYNC"
            )
            refreshAiInsight()
        }
    }

    fun toggleSimulationMode(enabled: Boolean) {
        viewModelScope.launch {
            val s = settings.value
            val hasBlynk = s.blynkAuthToken.isNotBlank()
            val hasRtdb = s.firebaseRtdbUrl.isNotBlank()
            if (!enabled && !hasBlynk && !hasRtdb) {
                _toastMessage.value = "Add a Blynk Auth Token or Firebase RTDB URL in the Connect tab for Live Cloud Mode."
                return@launch
            }
            if (!enabled && s.cloudProvider == CloudProvider.SIMULATION) {
                val nextProvider = if (hasBlynk) CloudProvider.BLYNK else CloudProvider.FIREBASE_RTDB
                prefsRepo.saveCloudConfig(s.wifiSsid, s.blynkAuthToken, s.firebaseRtdbUrl, s.firebaseApiKey, nextProvider)
            } else {
                prefsRepo.setSimulationMode(enabled)
            }
            _cloudSyncStatus.value = if (enabled) {
                "Firestore Synced • Sensor Sim Mode"
            } else {
                "Connecting to NodeMCU Cloud..."
            }
        }
    }

    fun cyclePowerSource() {
        viewModelScope.launch {
            val next = if (settings.value.powerSource == PowerSource.DUAL_18650) {
                PowerSource.ADAPTER_5V
            } else {
                PowerSource.DUAL_18650
            }
            prefsRepo.setPowerSource(next)
            syncProfileToFirestore()
        }
    }

    fun setSimulatedMoisture(value: Int) {
        if (!_telemetry.value.isSimulationMode) return
        _telemetry.update { it.copy(moisture = value.coerceIn(0, 100)) }
    }

    fun setSimulatedTankLevel(value: Int) {
        if (!_telemetry.value.isSimulationMode) return
        val clamped = value.coerceIn(0, 100)
        val wasAbove20 = _telemetry.value.tankLevel >= 20
        _telemetry.update { it.copy(tankLevel = clamped) }
        if (wasAbove20 && clamped < 20) {
            viewModelScope.launch {
                logEvent("Low Water Alert", "Tank dropped to $clamped% — refill needed", "LOW_WATER")
            }
        }
    }

    fun toggleManualPump(turnOn: Boolean) {
        viewModelScope.launch {
            val current = _telemetry.value
            if (turnOn && current.tankLevel < 10) {
                _toastMessage.value = "Tank critically low (${current.tankLevel}%). Refill water before starting pump."
                return@launch
            }
            val now = System.currentTimeMillis()
            val prevStart = current.pumpStartTimeMs
            val s = settings.value
            val isLiveCloud = !s.isSimulationMode &&
                s.cloudProvider != CloudProvider.SIMULATION &&
                (s.blynkAuthToken.isNotBlank() || s.firebaseRtdbUrl.isNotBlank())

            _telemetry.update {
                it.copy(
                    isPumpOn = turnOn,
                    isPumpSyncing = isLiveCloud,
                    pumpStartTimeMs = if (turnOn) now else null
                )
            }

            try {
                if (isLiveCloud) {
                    var writeFailure: Throwable? = null
                    if (s.blynkAuthToken.isNotBlank()) {
                        rtdbClient.writeBlynkPin(s.blynkAuthToken, "V4", if (turnOn) "1" else "0")
                            .onFailure { writeFailure = it }
                    }
                    if (s.firebaseRtdbUrl.isNotBlank()) {
                        rtdbClient.putPumpState(s.firebaseRtdbUrl, s.firebaseApiKey, turnOn)
                            .onFailure { writeFailure = it }
                    }
                    if (writeFailure != null) {
                        _telemetry.update {
                            it.copy(
                                isPumpOn = current.isPumpOn,
                                pumpStartTimeMs = prevStart
                            )
                        }
                        _toastMessage.value = "Pump sync failed: ${writeFailure?.message}"
                        return@launch
                    }
                }

                if (turnOn) {
                    logEvent("Manual Pump ON", "Started watering at ${current.moisture}% soil moisture (V4=1)", "PUMP_ON")
                } else {
                    val secs = prevStart?.let { ((now - it) / 1000L).coerceAtLeast(1L) } ?: 0L
                    logEvent("Manual Pump OFF", "Stopped after ${secs}s • Moisture ${current.moisture}% (V4=0)", "PUMP_OFF")
                }
            } finally {
                _telemetry.update { it.copy(isPumpSyncing = false) }
            }
        }
    }

    fun setAutoIrrigation(enabled: Boolean) {
        viewModelScope.launch {
            val minT = _telemetry.value.minThreshold
            val maxT = _telemetry.value.maxThreshold
            prefsRepo.setAutoIrrigation(enabled, minT, maxT)
            syncProfileToFirestore()
            val s = settings.value
            if (!s.isSimulationMode && s.cloudProvider != CloudProvider.SIMULATION) {
                if (s.blynkAuthToken.isNotBlank()) {
                    rtdbClient.writeBlynkPin(s.blynkAuthToken, "V5", if (enabled) "1" else "0")
                }
                if (s.firebaseRtdbUrl.isNotBlank()) {
                    rtdbClient.putAutoMode(s.firebaseRtdbUrl, s.firebaseApiKey, enabled)
                }
            }
            logEvent(
                if (enabled) "Auto-Irrigation Armed" else "Auto-Irrigation Paused",
                "Range: Start < $minT%, Stop >= $maxT% (V5=${if (enabled) 1 else 0})",
                "AUTO_TRIGGER"
            )
        }
    }

    fun updateThresholds(min: Int, max: Int) {
        val safeMin = min.coerceIn(10, 80)
        val safeMax = max.coerceIn(safeMin + 5, 95)
        viewModelScope.launch {
            prefsRepo.setAutoIrrigation(settings.value.autoMode, safeMin, safeMax)
            syncProfileToFirestore()
            val s = settings.value
            if (!s.isSimulationMode && s.cloudProvider != CloudProvider.SIMULATION) {
                if (s.blynkAuthToken.isNotBlank()) {
                    rtdbClient.writeBlynkPin(s.blynkAuthToken, "V6", safeMin.toString())
                }
                if (s.firebaseRtdbUrl.isNotBlank()) {
                    rtdbClient.putThresholds(s.firebaseRtdbUrl, s.firebaseApiKey, safeMin, safeMax)
                }
            }
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            firestoreRepo?.clearActivityLogs(currentUserId)
                ?.onFailure { err -> _toastMessage.value = "Failed to clear logs: ${err.message}" }
            dao.clearActivityLogs()
        }
    }

    private suspend fun logEvent(title: String, detail: String, eventType: String) {
        dao.insertActivityLog(ActivityLogEntity(title = title, detail = detail, eventType = eventType))
        firestoreRepo?.addActivityLog(currentUserId, title, detail, eventType)
    }

    // Connect / Provisioning (192.168.4.1/wifisave + Blynk/RTDB)
    fun provisionNodeMcu(
        ssid: String,
        password: String,
        blynkToken: String,
        rtdbUrl: String,
        apiKey: String,
        provider: CloudProvider
    ) {
        if (ssid.isBlank()) {
            _provisioningState.value = ProvisioningState.Error("Enter your Home 2.4 GHz Wi-Fi SSID first.")
            return
        }
        viewModelScope.launch {
            _provisioningState.value = ProvisioningState.Sending
            prefsRepo.saveCloudConfig(ssid, blynkToken, rtdbUrl, apiKey, provider)
            syncProfileToFirestore()
            rtdbClient.provisionNodeMcuHotspot(ssid, password, blynkToken, rtdbUrl, apiKey)
                .onSuccess { msg ->
                    _provisioningState.value = ProvisioningState.Success(
                        "Wi-Fi saved to http://192.168.4.1/wifisave: $msg"
                    )
                    logEvent("ESP8266 Provisioned", "Wi-Fi SSID '$ssid' pushed to AquaRoot-Setup", "CLOUD_SYNC")
                }
                .onFailure {
                    _provisioningState.value = ProvisioningState.Error(
                        "Could not reach http://192.168.4.1/wifisave. Join 'AquaRoot-Setup' Wi-Fi first or tap 'Open 192.168.4.1 in Browser'."
                    )
                }
        }
    }

    fun saveCloudConfig(
        ssid: String,
        blynkToken: String,
        rtdbUrl: String,
        apiKey: String,
        provider: CloudProvider
    ) {
        viewModelScope.launch {
            lastObservedHeartbeat = null
            lastHeartbeatChangeAtMs = 0L
            val effectiveProvider = when {
                provider == CloudProvider.SIMULATION -> CloudProvider.SIMULATION
                provider == CloudProvider.BLYNK && blynkToken.isBlank() && rtdbUrl.isNotBlank() -> CloudProvider.FIREBASE_RTDB
                provider == CloudProvider.FIREBASE_RTDB && rtdbUrl.isBlank() && blynkToken.isNotBlank() -> CloudProvider.BLYNK
                blynkToken.isBlank() && rtdbUrl.isBlank() -> CloudProvider.SIMULATION
                else -> provider
            }
            prefsRepo.saveCloudConfig(ssid, blynkToken, rtdbUrl, apiKey, effectiveProvider)
            syncProfileToFirestore()
            if (effectiveProvider != CloudProvider.SIMULATION) {
                prefsRepo.setSimulationMode(false)
                _cloudSyncStatus.value = "Connecting to ${effectiveProvider.label}..."
                pollCurrentSource()
                logEvent("Cloud Config Saved", "${effectiveProvider.label} active (1.5s poll)", "CLOUD_SYNC")
                _toastMessage.value = "${effectiveProvider.label} saved locally & syncing live"
            } else {
                prefsRepo.setSimulationMode(true)
                _cloudSyncStatus.value = "Firestore Synced • Sensor Sim Mode"
                _toastMessage.value = "Switched to Sensor Sim Mode"
            }
        }
    }

    fun clearCloudConfig() {
        viewModelScope.launch {
            lastObservedHeartbeat = null
            lastHeartbeatChangeAtMs = 0L
            prefsRepo.saveCloudConfig(settings.value.wifiSsid, "", "", "", CloudProvider.SIMULATION)
            prefsRepo.setSimulationMode(true)
            syncProfileToFirestore()
            _cloudSyncStatus.value = "Firestore Synced • Sensor Sim Mode"
            _toastMessage.value = "Cloud tokens cleared • Sensor Sim Mode active"
        }
    }

    // Store & Cart
    fun addToCart(product: StoreProduct) {
        _cartQuantities.update { current ->
            val qty = (current[product.id] ?: 0) + 1
            current + (product.id to qty)
        }
        _toastMessage.value = "Added ${product.name} to cart"
    }

    fun updateCartQuantity(productId: String, delta: Int) {
        _cartQuantities.update { current ->
            val next = (current[productId] ?: 0) + delta
            if (next <= 0) current - productId else current + (productId to next)
        }
    }

    fun getCartItems(): List<CartItem> {
        val map = _cartQuantities.value
        return StoreCatalog.mapNotNull { product ->
            val qty = map[product.id] ?: 0
            if (qty > 0) CartItem(product, qty) else null
        }
    }

    fun placeOrder(
        customerName: String,
        phone: String,
        address: String,
        paymentMethod: PaymentMethod
    ): OrderEntity {
        val items = getCartItems()
        val total = items.sumOf { it.product.priceInr * it.quantity }
        val summary = items.joinToString(", ") { "${it.quantity}x ${it.product.name}" }
        val code = (1000..9999).random()
        val orderCode = "#ARI-$code"
        val status = if (paymentMethod == PaymentMethod.UPI) "Awaiting UPI Confirmation" else "Confirmed (COD)"
        val order = OrderEntity(
            orderId = orderCode,
            customerName = customerName.trim(),
            phone = phone.trim(),
            deliveryAddress = address.trim(),
            paymentMethod = paymentMethod.label,
            itemsSummary = summary,
            totalInr = total,
            status = status
        )
        viewModelScope.launch {
            dao.insertOrder(order)
            firestoreRepo?.createOrder(
                userId = currentUserId,
                orderCode = orderCode,
                customerName = order.customerName,
                phone = order.phone,
                deliveryAddress = order.deliveryAddress,
                paymentMethod = order.paymentMethod,
                itemsSummary = order.itemsSummary,
                totalInr = order.totalInr,
                status = order.status
            )?.onFailure { err ->
                _toastMessage.value = "Order saved locally; cloud sync error: ${err.message}"
            }
            _cartQuantities.value = emptyMap()
            _lastPlacedOrder.value = order
        }
        return order
    }

    fun dismissLastOrderDialog() {
        _lastPlacedOrder.value = null
    }

    // Gemini AI Agronomy & Multi-Turn Streaming Chat
    fun toggleDeepThinking(enabled: Boolean) {
        _deepThinkingEnabled.value = enabled
        refreshAiInsight()
    }

    fun refreshAiInsight() {
        aiInsightJob?.cancel()
        lateinit var launchedJob: Job
        launchedJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            _isAiInsightLoading.value = true
            _aiError.value = null
            try {
                val plant = getActivePlantProfile()
                val result = aiRepository.analyzeIrrigationPlan(
                    telemetry = _telemetry.value,
                    plant = plant,
                    deepThinking = _deepThinkingEnabled.value
                )
                result.onSuccess { insight ->
                    if (aiInsightJob === launchedJob) {
                        _aiInsight.value = insight
                    }
                }.onFailure { err ->
                    if (aiInsightJob === launchedJob) {
                        _aiError.value = err.localizedMessage ?: "Gemini analysis failed."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (aiInsightJob === launchedJob) {
                    _isAiInsightLoading.value = false
                }
            }
        }
        aiInsightJob = launchedJob
        launchedJob.start()
    }

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _isChatSending.value) return
        val historySnapshot = _chatMessages.value
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = trimmed
        )
        _chatMessages.update { it + userMsg }
        _chatError.value = null
        _streamingChatReply.value = ""

        viewModelScope.launch {
            _isChatSending.value = true
            try {
                val plant = getActivePlantProfile()
                val deep = _deepThinkingEnabled.value
                var latestText = ""
                aiRepository.streamChatReply(
                    history = historySnapshot,
                    userMessage = trimmed,
                    telemetry = _telemetry.value,
                    plant = plant,
                    deepThinking = deep
                ).collect { accumulated ->
                    latestText = accumulated
                    _streamingChatReply.value = accumulated
                }

                if (latestText.isNotBlank()) {
                    _chatMessages.update {
                        it + ChatMessage(
                            id = UUID.randomUUID().toString(),
                            isUser = false,
                            text = latestText,
                            isDeepThinking = deep,
                            isSampleNotice = false
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini chat failed", e)
                _chatError.value = e.localizedMessage ?: "Gemini chat failed. Check network and App Check."
            } finally {
                _streamingChatReply.value = null
                _isChatSending.value = false
            }
        }
    }

    fun getActivePlantProfile(): PlantProfile {
        val id = settings.value.selectedPlantId
        return DefaultPlantProfiles.firstOrNull { it.id == id } ?: DefaultPlantProfiles.first()
    }

    fun consumeToast() {
        _toastMessage.value = null
    }
}
