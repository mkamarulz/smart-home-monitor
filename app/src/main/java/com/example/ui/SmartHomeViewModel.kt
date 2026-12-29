package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.DemoMqttSimulator
import com.example.data.DeviceStateParseResult
import com.example.data.MqttEventListener
import com.example.data.MqttPayloadParser
import com.example.data.MqttTransport
import com.example.data.PahoMqttClient
import com.example.data.SensorParseResult
import com.example.data.SettingsRepository
import com.example.model.ActivityLogEntry
import com.example.model.AppTab
import com.example.model.BrokerConfig
import com.example.model.ChartSeriesFilter
import com.example.model.ConnectionState
import com.example.model.DeviceControlState
import com.example.model.DeviceType
import com.example.model.LogSeverity
import com.example.model.SmartHomeUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SmartHomeViewModel(
    private val settingsRepository: SettingsRepository,
    private val liveTransport: MqttTransport = PahoMqttClient(),
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    autoConnect: Boolean = true,
) : ViewModel() {

    private val demoTransport: MqttTransport = DemoMqttSimulator(viewModelScope)
    private var currentTransport: MqttTransport? = null
    private val confirmationTimeoutJobs = mutableMapOf<DeviceType, Job>()
    private var nextLogId = 1L

    private val initialConfig = settingsRepository.load()
    private val _uiState = MutableStateFlow(
        SmartHomeUiState(
            config = initialConfig,
            currentTimeMillis = timeProvider(),
            passwordEncryptedOnDevice = settingsRepository.isPasswordEncrypted &&
                settingsRepository.hasEncryptedPasswordStored(),
        ),
    )
    val uiState: StateFlow<SmartHomeUiState> = _uiState.asStateFlow()

    private val eventListener = object : MqttEventListener {
        override fun onConnectionChanged(state: ConnectionState, detail: String) {
            handleConnectionChanged(state, detail)
        }

        override fun onMessageReceived(topic: String, payload: String) {
            handleIncomingMessage(topic, payload)
        }

        override fun onPublishResult(
            topic: String,
            payload: String,
            success: Boolean,
            detail: String?,
        ) {
            if (success) {
                appendLog(topic, "Published $payload (awaiting confirmation)", LogSeverity.INFO)
            } else {
                appendLog(
                    topic,
                    "Publish failed: ${detail ?: "unknown error"}",
                    LogSeverity.ERROR,
                )
                val device = DeviceType.entries.firstOrNull {
                    it.setTopic(_uiState.value.config.sanitizedRootTopic) == topic
                }
                if (device != null) {
                    clearPending(device, detail ?: "Publish failed")
                }
            }
        }
    }

    init {
        startClockTicker()
        if (autoConnect) {
            connectActiveTransport()
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setChartFilter(filter: ChartSeriesFilter) {
        _uiState.update { it.copy(chartFilter = filter) }
    }

    fun toggleDemoMode(enabled: Boolean) {
        val updated = _uiState.value.config.copy(demoMode = enabled)
        settingsRepository.save(updated)
        resetForNewSession(updated)
        appendLog(
            topic = updated.sanitizedRootTopic,
            message = if (enabled) "Switched to Demo Mode simulator" else "Switched to Live MQTT broker",
            severity = LogSeverity.INFO,
        )
        connectActiveTransport()
    }

    fun reconnect() {
        connectActiveTransport()
    }

    fun toggleDevice(device: DeviceType, desiredOn: Boolean) {
        val state = _uiState.value
        if (!state.switchesEnabled) return
        val deviceState = state.devices[device] ?: return
        if (deviceState.isPendingConfirmation) return

        // Visual switch stays at confirmedState until the matching /state message arrives.
        _uiState.update { current ->
            val updatedDevice = current.devices.getValue(device).copy(
                pendingTarget = desiredOn,
                lastError = null,
            )
            current.copy(devices = current.devices + (device to updatedDevice))
        }

        scheduleConfirmationTimeout(device, desiredOn)
        currentTransport?.publishCommand(device, desiredOn)
    }

    fun saveSettingsAndConnect(newConfig: BrokerConfig) {
        val saved = settingsRepository.save(newConfig)
        if (!saved) {
            _uiState.update {
                it.copy(settingsFeedback = "Failed to encrypt password on device. Please try again.")
            }
            return
        }
        val persisted = settingsRepository.load()
        resetForNewSession(persisted)
        _uiState.update {
            it.copy(
                passwordEncryptedOnDevice = settingsRepository.isPasswordEncrypted &&
                    settingsRepository.hasEncryptedPasswordStored(),
                settingsFeedback = if (persisted.demoMode) {
                    "Settings saved. Running Demo Mode."
                } else {
                    "Settings saved securely. Connecting to ${persisted.endpointDisplay}…"
                },
            )
        }
        appendLog(
            topic = persisted.sanitizedRootTopic,
            message = "Saved broker settings (${persisted.endpointDisplay})",
            severity = LogSeverity.SUCCESS,
        )
        connectActiveTransport()
    }

    fun clearSettingsFeedback() {
        _uiState.update { it.copy(settingsFeedback = null) }
    }

    fun clearActivityLog() {
        _uiState.update { it.copy(activityLog = emptyList(), invalidMessageCount = 0) }
    }

    /**
     * Exposed internally for deterministic unit/Robolectric tests.
     */
    internal fun handleConnectionChanged(state: ConnectionState, detail: String) {
        if (state != ConnectionState.CONNECTED) {
            cancelAllConfirmationTimeouts()
            _uiState.update { current ->
                current.copy(
                    connectionState = state,
                    connectionDetail = detail,
                    devices = current.devices.mapValues { (_, d) ->
                        d.copy(pendingTarget = null)
                    },
                )
            }
        } else {
            _uiState.update { current ->
                current.copy(
                    connectionState = state,
                    connectionDetail = detail,
                )
            }
        }

        val severity = when (state) {
            ConnectionState.CONNECTED -> LogSeverity.SUCCESS
            ConnectionState.RECONNECTING -> LogSeverity.WARNING
            ConnectionState.ERROR -> LogSeverity.ERROR
            else -> LogSeverity.INFO
        }
        appendLog(_uiState.value.config.sanitizedRootTopic, detail, severity)
    }

    /**
     * Exposed internally for deterministic unit/Robolectric tests.
     */
    internal fun handleIncomingMessage(topic: String, payload: String) {
        val root = _uiState.value.config.sanitizedRootTopic
        val now = timeProvider()

        if (topic == _uiState.value.config.sensorTopic) {
            when (val result = MqttPayloadParser.parseSensorJson(payload, now)) {
                is SensorParseResult.Valid -> {
                    _uiState.update { current ->
                        val updatedHistory = (current.readings + result.reading)
                            .takeLast(SmartHomeUiState.MAX_HISTORY_SIZE)
                        current.copy(
                            readings = updatedHistory,
                            currentTimeMillis = now,
                        )
                    }
                }
                is SensorParseResult.Invalid -> {
                    _uiState.update { it.copy(invalidMessageCount = it.invalidMessageCount + 1) }
                    appendLog(topic, "Ignored invalid sensor JSON: ${result.reason}", LogSeverity.WARNING)
                }
            }
            return
        }

        val device = MqttPayloadParser.resolveDeviceStateTopic(topic, root) ?: return
        when (val result = MqttPayloadParser.parseDeviceState(payload)) {
            is DeviceStateParseResult.Valid -> {
                val confirmedOn = result.isOn
                confirmationTimeoutJobs.remove(device)?.cancel()
                _uiState.update { current ->
                    val prev = current.devices.getValue(device)
                    val updated = prev.copy(
                        confirmedState = confirmedOn,
                        pendingTarget = if (prev.pendingTarget == confirmedOn) null else prev.pendingTarget,
                        lastUpdatedMillis = now,
                        lastError = null,
                    )
                    current.copy(
                        devices = current.devices + (device to updated),
                        currentTimeMillis = now,
                    )
                }
                val label = if (confirmedOn) "ON" else "OFF"
                appendLog(topic, "Confirmed ${device.displayName} is $label", LogSeverity.SUCCESS)
            }
            is DeviceStateParseResult.Invalid -> {
                _uiState.update { it.copy(invalidMessageCount = it.invalidMessageCount + 1) }
                appendLog(topic, "Ignored invalid state: ${result.reason}", LogSeverity.WARNING)
            }
        }
    }

    internal fun tickClock(nowMillis: Long = timeProvider()) {
        _uiState.update { it.copy(currentTimeMillis = nowMillis) }
    }

    private fun connectActiveTransport() {
        cancelAllConfirmationTimeouts()
        currentTransport?.disconnect()

        val config = _uiState.value.config
        val targetTransport = if (config.demoMode) demoTransport else liveTransport
        currentTransport = targetTransport
        targetTransport.connect(config, eventListener)
    }

    private fun resetForNewSession(config: BrokerConfig) {
        cancelAllConfirmationTimeouts()
        _uiState.update { current ->
            current.copy(
                config = config,
                readings = emptyList(),
                devices = DeviceType.entries.associateWith { DeviceControlState(type = it) },
                connectionState = ConnectionState.DISCONNECTED,
                connectionDetail = "Resetting session…",
                invalidMessageCount = 0,
            )
        }
    }

    private fun scheduleConfirmationTimeout(device: DeviceType, desiredOn: Boolean) {
        confirmationTimeoutJobs.remove(device)?.cancel()
        confirmationTimeoutJobs[device] = viewModelScope.launch {
            delay(SmartHomeUiState.CONFIRM_TIMEOUT_MILLIS)
            val current = _uiState.value.devices[device] ?: return@launch
            if (current.pendingTarget == desiredOn) {
                val targetStr = if (desiredOn) "ON" else "OFF"
                clearPending(device, "No confirmation received for $targetStr")
                appendLog(
                    device.stateTopic(_uiState.value.config.sanitizedRootTopic),
                    "Timed out waiting for ${device.displayName} confirmation",
                    LogSeverity.WARNING,
                )
            }
        }
    }

    private fun clearPending(device: DeviceType, error: String?) {
        confirmationTimeoutJobs.remove(device)?.cancel()
        _uiState.update { current ->
            val updated = current.devices.getValue(device).copy(
                pendingTarget = null,
                lastError = error,
            )
            current.copy(devices = current.devices + (device to updated))
        }
    }

    private fun cancelAllConfirmationTimeouts() {
        confirmationTimeoutJobs.values.forEach { it.cancel() }
        confirmationTimeoutJobs.clear()
    }

    private fun appendLog(topic: String, message: String, severity: LogSeverity) {
        val entry = ActivityLogEntry(
            id = nextLogId++,
            timestampMillis = timeProvider(),
            topic = topic,
            message = message,
            severity = severity,
        )
        _uiState.update { current ->
            current.copy(
                activityLog = (listOf(entry) + current.activityLog)
                    .take(SmartHomeUiState.MAX_LOG_SIZE),
            )
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                _uiState.update { it.copy(currentTimeMillis = timeProvider()) }
            }
        }
    }

    override fun onCleared() {
        cancelAllConfirmationTimeouts()
        liveTransport.release()
        demoTransport.release()
        super.onCleared()
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SmartHomeViewModel(
                settingsRepository = SettingsRepository(application.applicationContext),
            ) as T
        }
    }
}
