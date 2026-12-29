package com.example.model

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR,
}

enum class DeviceType(
    val id: String,
    val displayName: String,
    val subtitle: String,
) {
    LIGHT(id = "light", displayName = "Light", subtitle = "Ceiling & ambient"),
    FAN(id = "fan", displayName = "Fan", subtitle = "Circulation fan"),
    SOCKET(id = "socket", displayName = "Appliance Socket", subtitle = "Smart wall outlet");

    fun setTopic(rootTopic: String): String = "${rootTopic.trim().trimEnd('/')}/$id/set"

    fun stateTopic(rootTopic: String): String = "${rootTopic.trim().trimEnd('/')}/$id/state"
}

data class BrokerConfig(
    val host: String = DEFAULT_HOST,
    val port: Int = DEFAULT_PORT,
    val useTls: Boolean = DEFAULT_USE_TLS,
    val username: String = "",
    val password: String = "",
    val rootTopic: String = DEFAULT_ROOT_TOPIC,
    val tempAlertLimitC: Float = DEFAULT_TEMP_ALERT_LIMIT_C,
    val demoMode: Boolean = false,
) {
    val sanitizedRootTopic: String
        get() = rootTopic.trim().trimEnd('/').ifEmpty { DEFAULT_ROOT_TOPIC }

    val sensorTopic: String
        get() = "$sanitizedRootTopic/sensor"

    val brokerUri: String
        get() = "${if (useTls) "ssl" else "tcp"}://${host.trim()}:$port"

    val endpointDisplay: String
        get() = "${if (useTls) "TLS" else "TCP"} · ${host.trim()}:$port"

    companion object {
        const val DEFAULT_HOST = "broker.hivemq.com"
        const val DEFAULT_PORT = 1883
        const val DEFAULT_TLS_PORT = 8883
        const val DEFAULT_USE_TLS = false
        const val DEFAULT_ROOT_TOPIC = "myhome-8421"
        const val DEFAULT_TEMP_ALERT_LIMIT_C = 35.0f
    }
}

data class SensorReading(
    val temperatureC: Double,
    val humidityPct: Double,
    val timestampMillis: Long,
)

/**
 * Tracks a device switch whose visual state only flips after MQTT state confirmation.
 *
 * [confirmedState] is null until the first valid "ON"/"OFF" state arrives ("Waiting").
 * [pendingTarget] is non-null while a publish to `/set` awaits matching confirmation on `/state`.
 */
data class DeviceControlState(
    val type: DeviceType,
    val confirmedState: Boolean? = null,
    val pendingTarget: Boolean? = null,
    val lastUpdatedMillis: Long? = null,
    val lastError: String? = null,
) {
    val isWaitingForInitialState: Boolean
        get() = confirmedState == null

    val isPendingConfirmation: Boolean
        get() = pendingTarget != null
}

enum class LogSeverity {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
}

data class ActivityLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val topic: String,
    val message: String,
    val severity: LogSeverity,
)

enum class ChartSeriesFilter(val label: String) {
    BOTH("Both"),
    TEMP("Temp"),
    HUMIDITY("Humidity"),
}

enum class AppTab(val label: String) {
    DASHBOARD("Dashboard"),
    CONTROLS("Controls"),
    SETTINGS("Settings"),
}

data class SmartHomeUiState(
    val activeTab: AppTab = AppTab.DASHBOARD,
    val config: BrokerConfig = BrokerConfig(),
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val connectionDetail: String = "Not connected",
    val readings: List<SensorReading> = emptyList(),
    val currentTimeMillis: Long = System.currentTimeMillis(),
    val devices: Map<DeviceType, DeviceControlState> = DeviceType.entries.associateWith {
        DeviceControlState(type = it)
    },
    val invalidMessageCount: Int = 0,
    val activityLog: List<ActivityLogEntry> = emptyList(),
    val chartFilter: ChartSeriesFilter = ChartSeriesFilter.BOTH,
    val passwordEncryptedOnDevice: Boolean = false,
    val settingsFeedback: String? = null,
) {
    val latestReading: SensorReading?
        get() = readings.lastOrNull()

    val secondsSinceLastReading: Long?
        get() = latestReading?.let { ((currentTimeMillis - it.timestampMillis).coerceAtLeast(0L)) / 1000L }

    val isReadingStale: Boolean
        get() = latestReading != null &&
            (currentTimeMillis - latestReading!!.timestampMillis) >= STALE_THRESHOLD_MILLIS

    val isTempAlertActive: Boolean
        get() = latestReading?.let {
            it.temperatureC > config.tempAlertLimitC && !isReadingStale
        } ?: false

    val isConnected: Boolean
        get() = connectionState == ConnectionState.CONNECTED

    val switchesEnabled: Boolean
        get() = isConnected

    companion object {
        const val MAX_HISTORY_SIZE = 30
        const val STALE_THRESHOLD_MILLIS = 30_000L
        const val CONFIRM_TIMEOUT_MILLIS = 10_000L
        const val MAX_LOG_SIZE = 25
    }
}
