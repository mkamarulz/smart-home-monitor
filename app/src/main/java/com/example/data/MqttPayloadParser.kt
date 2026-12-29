package com.example.data

import com.example.model.DeviceType
import com.example.model.SensorReading
import org.json.JSONObject

sealed interface SensorParseResult {
    data class Valid(val reading: SensorReading) : SensorParseResult
    data class Invalid(val reason: String) : SensorParseResult
}

sealed interface DeviceStateParseResult {
    data class Valid(val isOn: Boolean) : DeviceStateParseResult
    data class Invalid(val reason: String) : DeviceStateParseResult
}

/**
 * Defensive parser for incoming MQTT payloads. Never throws on malformed data.
 */
object MqttPayloadParser {
    private const val MIN_VALID_TEMP_C = -50.0
    private const val MAX_VALID_TEMP_C = 100.0
    private const val MIN_VALID_HUMIDITY_PCT = 0.0
    private const val MAX_VALID_HUMIDITY_PCT = 100.0

    fun parseSensorJson(
        payload: String,
        timestampMillis: Long = System.currentTimeMillis(),
    ): SensorParseResult {
        val trimmed = payload.trim()
        if (trimmed.isEmpty()) {
            return SensorParseResult.Invalid("Empty sensor payload")
        }
        return runCatching {
            val json = JSONObject(trimmed)
            if (!json.has("t") || !json.has("h")) {
                return SensorParseResult.Invalid("Missing 't' or 'h' field")
            }
            val rawTemp = json.opt("t")
            val rawHum = json.opt("h")
            val temp = when (rawTemp) {
                is Number -> rawTemp.toDouble()
                is String -> rawTemp.trim().toDoubleOrNull()
                else -> null
            }
            val humidity = when (rawHum) {
                is Number -> rawHum.toDouble()
                is String -> rawHum.trim().toDoubleOrNull()
                else -> null
            }

            if (temp == null || !temp.isFinite()) {
                return SensorParseResult.Invalid("Invalid temperature value")
            }
            if (humidity == null || !humidity.isFinite()) {
                return SensorParseResult.Invalid("Invalid humidity value")
            }
            if (temp !in MIN_VALID_TEMP_C..MAX_VALID_TEMP_C) {
                return SensorParseResult.Invalid("Temperature out of range ($temp °C)")
            }
            if (humidity !in MIN_VALID_HUMIDITY_PCT..MAX_VALID_HUMIDITY_PCT) {
                return SensorParseResult.Invalid("Humidity out of range ($humidity%)")
            }

            SensorParseResult.Valid(
                SensorReading(
                    temperatureC = temp,
                    humidityPct = humidity,
                    timestampMillis = timestampMillis,
                ),
            )
        }.getOrElse { error ->
            SensorParseResult.Invalid(error.message ?: "Malformed JSON payload")
        }
    }

    fun parseDeviceState(payload: String): DeviceStateParseResult {
        return when (payload.trim().uppercase()) {
            "ON" -> DeviceStateParseResult.Valid(true)
            "OFF" -> DeviceStateParseResult.Valid(false)
            "" -> DeviceStateParseResult.Invalid("Empty state payload")
            else -> DeviceStateParseResult.Invalid("Expected ON/OFF, got '${payload.trim().take(24)}'")
        }
    }

    fun resolveDeviceStateTopic(topic: String, rootTopic: String): DeviceType? {
        val cleanRoot = rootTopic.trim().trimEnd('/')
        return DeviceType.entries.firstOrNull { it.stateTopic(cleanRoot) == topic }
    }
}
