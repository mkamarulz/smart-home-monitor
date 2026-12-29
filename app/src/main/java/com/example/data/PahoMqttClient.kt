package com.example.data

import com.example.model.BrokerConfig
import com.example.model.ConnectionState
import com.example.model.DeviceType
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.UUID
import java.util.concurrent.Executors
import javax.net.ssl.SSLSocketFactory

/**
 * Eclipse Paho MQTTv3 transport wrapper.
 *
 * Uses [MqttConnectOptions.isAutomaticReconnect] = true and [MqttCallbackExtended.connectComplete]
 * to resubscribe to the sensor and all device state topics automatically after every reconnect.
 */
class PahoMqttClient : MqttTransport {
    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    private var client: MqttAsyncClient? = null

    @Volatile
    private var activeConfig: BrokerConfig? = null

    @Volatile
    private var activeListener: MqttEventListener? = null

    @Volatile
    private var manuallyDisconnected: Boolean = false

    override fun connect(config: BrokerConfig, listener: MqttEventListener) {
        executor.execute {
            disconnectInternal()
            manuallyDisconnected = false
            activeConfig = config
            activeListener = listener

            val clientId = "SmartHomeMonitor-${UUID.randomUUID().toString().take(8)}"
            listener.onConnectionChanged(
                ConnectionState.CONNECTING,
                "Connecting to ${config.endpointDisplay}",
            )

            try {
                val mqttClient = MqttAsyncClient(config.brokerUri, clientId, MemoryPersistence())
                mqttClient.setCallback(createCallback(config, listener))
                client = mqttClient

                val options = MqttConnectOptions().apply {
                    isCleanSession = true
                    isAutomaticReconnect = true
                    connectionTimeout = CONNECT_TIMEOUT_SECONDS
                    keepAliveInterval = KEEP_ALIVE_SECONDS
                    maxReconnectDelay = MAX_RECONNECT_DELAY_MILLIS
                    if (config.username.isNotBlank()) {
                        userName = config.username.trim()
                    }
                    if (config.password.isNotEmpty()) {
                        password = config.password.toCharArray()
                    }
                    if (config.useTls) {
                        socketFactory = SSLSocketFactory.getDefault()
                    }
                }

                mqttClient.connect(
                    options,
                    null,
                    object : IMqttActionListener {
                        override fun onSuccess(asyncActionToken: IMqttToken?) {
                            // Subscription happens inside connectComplete callback for both
                            // initial connects and automatic reconnects.
                        }

                        override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                            if (manuallyDisconnected || activeListener !== listener) return
                            val reason = exception?.localizedMessage
                                ?.takeIf { it.isNotBlank() }
                                ?: "Unable to reach broker"
                            listener.onConnectionChanged(ConnectionState.ERROR, reason)
                        }
                    },
                )
            } catch (e: Exception) {
                val reason = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "MQTT setup failed"
                listener.onConnectionChanged(ConnectionState.ERROR, reason)
            }
        }
    }

    override fun publishCommand(device: DeviceType, turnOn: Boolean) {
        executor.execute {
            val mqttClient = client
            val config = activeConfig
            val listener = activeListener
            if (mqttClient == null || config == null || listener == null) return@execute

            val topic = device.setTopic(config.sanitizedRootTopic)
            val payload = if (turnOn) "ON" else "OFF"

            if (!mqttClient.isConnected) {
                listener.onPublishResult(topic, payload, false, "Broker disconnected")
                return@execute
            }

            try {
                val message = MqttMessage(payload.toByteArray(Charsets.UTF_8)).apply {
                    qos = COMMAND_QOS
                    isRetained = false
                }
                mqttClient.publish(
                    topic,
                    message,
                    null,
                    object : IMqttActionListener {
                        override fun onSuccess(asyncActionToken: IMqttToken?) {
                            if (activeListener === listener) {
                                listener.onPublishResult(topic, payload, true)
                            }
                        }

                        override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                            if (activeListener === listener) {
                                listener.onPublishResult(
                                    topic,
                                    payload,
                                    false,
                                    exception?.localizedMessage ?: "Publish failed",
                                )
                            }
                        }
                    },
                )
            } catch (e: Exception) {
                listener.onPublishResult(topic, payload, false, e.localizedMessage ?: "Publish error")
            }
        }
    }

    override fun disconnect() {
        executor.execute {
            manuallyDisconnected = true
            val listener = activeListener
            disconnectInternal()
            listener?.onConnectionChanged(ConnectionState.DISCONNECTED, "Disconnected")
        }
    }

    override fun release() {
        executor.execute {
            manuallyDisconnected = true
            disconnectInternal()
        }
        executor.shutdown()
    }

    private fun disconnectInternal() {
        val existing = client
        client = null
        activeListener = null
        if (existing != null) {
            runCatching {
                if (existing.isConnected) {
                    existing.disconnectForcibly(DISCONNECT_QUIESCE_MS, DISCONNECT_TIMEOUT_MS)
                }
            }
            runCatching { existing.close(true) }
        }
    }

    private fun createCallback(
        config: BrokerConfig,
        listener: MqttEventListener,
    ): MqttCallbackExtended = object : MqttCallbackExtended {
        override fun connectComplete(reconnect: Boolean, serverURI: String?) {
            if (manuallyDisconnected || activeListener !== listener) return
            val label = if (reconnect) {
                "Reconnected to ${config.endpointDisplay}"
            } else {
                "Connected to ${config.endpointDisplay}"
            }
            listener.onConnectionChanged(ConnectionState.CONNECTED, label)
            subscribeAll(config, listener)
        }

        override fun connectionLost(cause: Throwable?) {
            if (manuallyDisconnected || activeListener !== listener) return
            val detail = cause?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Connection lost"
            listener.onConnectionChanged(
                ConnectionState.RECONNECTING,
                "$detail · retrying…",
            )
        }

        override fun messageArrived(topic: String?, message: MqttMessage?) {
            if (activeListener !== listener || topic == null) return
            val payload = message?.payload?.toString(Charsets.UTF_8) ?: ""
            listener.onMessageReceived(topic, payload)
        }

        override fun deliveryComplete(token: IMqttDeliveryToken?) {
            // Command confirmation is driven strictly by subscribed /state topics.
        }
    }

    private fun subscribeAll(config: BrokerConfig, listener: MqttEventListener) {
        val mqttClient = client ?: return
        val topics = buildList {
            add(config.sensorTopic)
            DeviceType.entries.forEach { add(it.stateTopic(config.sanitizedRootTopic)) }
        }.toTypedArray()
        val qos = IntArray(topics.size) { SUBSCRIBE_QOS }

        runCatching {
            mqttClient.subscribe(
                topics,
                qos,
                null,
                object : IMqttActionListener {
                    override fun onSuccess(asyncActionToken: IMqttToken?) {
                        // Ready to receive telemetry and retained device states.
                    }

                    override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                        if (activeListener === listener) {
                            listener.onConnectionChanged(
                                ConnectionState.ERROR,
                                exception?.localizedMessage ?: "Subscription failed",
                            )
                        }
                    }
                },
            )
        }.onFailure { error ->
            if (activeListener === listener) {
                listener.onConnectionChanged(
                    ConnectionState.ERROR,
                    error.localizedMessage ?: "Subscription error",
                )
            }
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_SECONDS = 10
        private const val KEEP_ALIVE_SECONDS = 25
        private const val MAX_RECONNECT_DELAY_MILLIS = 15_000
        private const val SUBSCRIBE_QOS = 1
        private const val COMMAND_QOS = 1
        private const val DISCONNECT_QUIESCE_MS = 300L
        private const val DISCONNECT_TIMEOUT_MS = 500L
    }
}
