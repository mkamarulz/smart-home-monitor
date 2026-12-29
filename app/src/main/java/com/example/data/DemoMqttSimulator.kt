package com.example.data

import com.example.model.BrokerConfig
import com.example.model.ConnectionState
import com.example.model.DeviceType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.sin

/**
 * Simulates an MQTT broker and ESP32-style home node so every app feature (live chart,
 * retained initial states, confirmation round-trip delay, alert threshold) can be demonstrated
 * without physical hardware.
 */
class DemoMqttSimulator(
    private val scope: CoroutineScope,
) : MqttTransport {
    private var sensorJob: Job? = null
    private var connectJob: Job? = null
    private var activeConfig: BrokerConfig? = null
    private var activeListener: MqttEventListener? = null
    private val deviceStates = mutableMapOf<DeviceType, Boolean>()
    private var tick = 0

    override fun connect(config: BrokerConfig, listener: MqttEventListener) {
        stopJobs()
        activeConfig = config
        activeListener = listener
        tick = 0
        deviceStates[DeviceType.LIGHT] = true
        deviceStates[DeviceType.FAN] = false
        deviceStates[DeviceType.SOCKET] = false

        listener.onConnectionChanged(ConnectionState.CONNECTING, "Starting demo simulator…")

        connectJob = scope.launch {
            delay(650L)
            if (activeListener !== listener) return@launch
            listener.onConnectionChanged(
                ConnectionState.CONNECTED,
                "Demo Broker · ${config.sanitizedRootTopic}",
            )

            // Simulate retained initial state messages arriving shortly after subscribe.
            delay(850L)
            if (activeListener !== listener) return@launch
            DeviceType.entries.forEach { device ->
                val stateStr = if (deviceStates[device] == true) "ON" else "OFF"
                listener.onMessageReceived(device.stateTopic(config.sanitizedRootTopic), stateStr)
            }
        }

        sensorJob = scope.launch {
            delay(900L)
            while (activeListener === listener) {
                val root = config.sanitizedRootTopic
                val readingJson = buildSimulatedSensorJson(tick)
                listener.onMessageReceived("$root/sensor", readingJson)
                tick++
                delay(2_200L)
            }
        }
    }

    override fun publishCommand(device: DeviceType, turnOn: Boolean) {
        val config = activeConfig ?: return
        val listener = activeListener ?: return
        val setTopic = device.setTopic(config.sanitizedRootTopic)
        val stateTopic = device.stateTopic(config.sanitizedRootTopic)
        val payload = if (turnOn) "ON" else "OFF"

        listener.onPublishResult(setTopic, payload, true)

        scope.launch {
            // Realistic hardware round-trip delay before confirming on /state.
            delay(620L)
            if (activeListener !== listener) return@launch
            deviceStates[device] = turnOn
            listener.onMessageReceived(stateTopic, payload)
        }
    }

    override fun disconnect() {
        val listener = activeListener
        stopJobs()
        activeListener = null
        listener?.onConnectionChanged(ConnectionState.DISCONNECTED, "Demo stopped")
    }

    override fun release() {
        stopJobs()
        activeListener = null
    }

    private fun stopJobs() {
        connectJob?.cancel()
        connectJob = null
        sensorJob?.cancel()
        sensorJob = null
    }

    private fun buildSimulatedSensorJson(step: Int): String {
        val fanCoolingOffset = if (deviceStates[DeviceType.FAN] == true) -1.4 else 0.0
        val tempBase = 30.8 + sin(step * 0.42) * 3.8 + fanCoolingOffset
        val tempSpike = if (step % 14 in 9..11) 3.1 else 0.0
        val temp = (tempBase + tempSpike).coerceIn(22.0, 40.5)
        val humidity = (66.0 + sin(step * 0.29 + 1.4) * 9.5).coerceIn(42.0, 88.0)
        return String.format(Locale.US, """{"t":%.1f,"h":%.0f}""", temp, humidity)
    }
}
