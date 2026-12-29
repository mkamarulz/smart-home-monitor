package com.example.data

import com.example.model.BrokerConfig
import com.example.model.ConnectionState
import com.example.model.DeviceType

interface MqttEventListener {
    fun onConnectionChanged(state: ConnectionState, detail: String)
    fun onMessageReceived(topic: String, payload: String)
    fun onPublishResult(topic: String, payload: String, success: Boolean, detail: String? = null)
}

interface MqttTransport {
    fun connect(config: BrokerConfig, listener: MqttEventListener)
    fun publishCommand(device: DeviceType, turnOn: Boolean)
    fun disconnect()
    fun release()
}
