package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.BrokerConfig

/**
 * Persists MQTT broker settings locally on the device.
 *
 * Non-sensitive parameters live in [SETTINGS_PREFS_NAME], while the encrypted password ciphertext
 * is stored separately in [SECURE_PREFS_NAME], which is excluded from Android Auto Backup.
 */
class SettingsRepository(
    context: Context,
    private val cryptoProvider: CryptoProvider = AndroidKeystoreCryptoProvider(),
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
    private val securePrefs: SharedPreferences =
        context.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE)

    val isPasswordEncrypted: Boolean
        get() = cryptoProvider.isHardwareKeystoreBacked

    fun load(): BrokerConfig {
        val host = prefs.getString(KEY_HOST, BrokerConfig.DEFAULT_HOST)
            ?.trim()
            .takeUnless { it.isNullOrEmpty() }
            ?: BrokerConfig.DEFAULT_HOST
        val port = prefs.getInt(KEY_PORT, BrokerConfig.DEFAULT_PORT)
            .takeIf { it in 1..65535 }
            ?: BrokerConfig.DEFAULT_PORT
        val useTls = prefs.getBoolean(KEY_USE_TLS, BrokerConfig.DEFAULT_USE_TLS)
        val username = prefs.getString(KEY_USERNAME, "") ?: ""
        val encryptedPassword = securePrefs.getString(KEY_PASSWORD_CIPHER, "") ?: ""
        val password = if (encryptedPassword.isNotEmpty()) {
            cryptoProvider.decrypt(encryptedPassword)
        } else {
            ""
        }
        val rootTopic = prefs.getString(KEY_ROOT_TOPIC, BrokerConfig.DEFAULT_ROOT_TOPIC)
            ?.trim()
            ?.trimEnd('/')
            .takeUnless { it.isNullOrEmpty() }
            ?: BrokerConfig.DEFAULT_ROOT_TOPIC
        val tempLimit = prefs.getFloat(KEY_TEMP_LIMIT, BrokerConfig.DEFAULT_TEMP_ALERT_LIMIT_C)
            .takeIf { it.isFinite() && it in 0f..100f }
            ?: BrokerConfig.DEFAULT_TEMP_ALERT_LIMIT_C
        val demoMode = prefs.getBoolean(KEY_DEMO_MODE, false)

        return BrokerConfig(
            host = host,
            port = port,
            useTls = useTls,
            username = username,
            password = password,
            rootTopic = rootTopic,
            tempAlertLimitC = tempLimit,
            demoMode = demoMode,
        )
    }

    fun save(config: BrokerConfig): Boolean {
        val sanitizedHost = config.host.trim().ifEmpty { BrokerConfig.DEFAULT_HOST }
        val sanitizedPort = config.port.coerceIn(1, 65535)
        val sanitizedRoot = config.sanitizedRootTopic
        val sanitizedTemp = config.tempAlertLimitC.coerceIn(0f, 100f)

        val cipherText = if (config.password.isEmpty()) {
            ""
        } else {
            runCatching { cryptoProvider.encrypt(config.password) }.getOrNull() ?: return false
        }

        prefs.edit()
            .putString(KEY_HOST, sanitizedHost)
            .putInt(KEY_PORT, sanitizedPort)
            .putBoolean(KEY_USE_TLS, config.useTls)
            .putString(KEY_USERNAME, config.username.trim())
            .putString(KEY_ROOT_TOPIC, sanitizedRoot)
            .putFloat(KEY_TEMP_LIMIT, sanitizedTemp)
            .putBoolean(KEY_DEMO_MODE, config.demoMode)
            .apply()

        securePrefs.edit()
            .putString(KEY_PASSWORD_CIPHER, cipherText)
            .apply()

        return true
    }

    fun hasEncryptedPasswordStored(): Boolean {
        return !securePrefs.getString(KEY_PASSWORD_CIPHER, "").isNullOrEmpty()
    }

    companion object {
        const val SETTINGS_PREFS_NAME = "smart_home_settings"
        const val SECURE_PREFS_NAME = "smart_home_secure_prefs"

        private const val KEY_HOST = "broker_host"
        private const val KEY_PORT = "broker_port"
        private const val KEY_USE_TLS = "broker_use_tls"
        private const val KEY_USERNAME = "broker_username"
        private const val KEY_ROOT_TOPIC = "root_topic"
        private const val KEY_TEMP_LIMIT = "temp_alert_limit"
        private const val KEY_DEMO_MODE = "demo_mode"
        private const val KEY_PASSWORD_CIPHER = "broker_password_encrypted"
    }
}
