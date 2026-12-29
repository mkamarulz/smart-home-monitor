package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CryptoProvider
import com.example.data.DeviceStateParseResult
import com.example.data.MqttEventListener
import com.example.data.MqttPayloadParser
import com.example.data.MqttTransport
import com.example.data.SensorParseResult
import com.example.data.SettingsRepository
import com.example.model.BrokerConfig
import com.example.model.ConnectionState
import com.example.model.DeviceType
import com.example.model.SmartHomeUiState
import com.example.ui.SmartHomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartHomeLogicTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context

    private class FakeCryptoProvider : CryptoProvider {
        override val isHardwareKeystoreBacked: Boolean = true
        override fun encrypt(plainText: String): String =
            if (plainText.isEmpty()) "" else "enc:${plainText.reversed()}"
        override fun decrypt(cipherText: String): String =
            if (cipherText.startsWith("enc:")) cipherText.removePrefix("enc:").reversed() else ""
    }

    private class FakeTransport : MqttTransport {
        val publishedCommands = mutableListOf<Pair<DeviceType, Boolean>>()
        var lastListener: MqttEventListener? = null
        var connectCount = 0

        override fun connect(config: BrokerConfig, listener: MqttEventListener) {
            connectCount++
            lastListener = listener
        }

        override fun publishCommand(device: DeviceType, turnOn: Boolean) {
            publishedCommands.add(device to turnOn)
        }

        override fun disconnect() = Unit
        override fun release() = Unit
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(SettingsRepository.SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences(SettingsRepository.SECURE_PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `parser accepts valid sensor json and rejects invalid payloads`() {
        val valid = MqttPayloadParser.parseSensorJson("""{"t":29.4,"h":71}""", 1000L)
        assertTrue(valid is SensorParseResult.Valid)
        val reading = (valid as SensorParseResult.Valid).reading
        assertEquals(29.4, reading.temperatureC, 0.001)
        assertEquals(71.0, reading.humidityPct, 0.001)

        assertTrue(MqttPayloadParser.parseSensorJson("{bad json") is SensorParseResult.Invalid)
        assertTrue(MqttPayloadParser.parseSensorJson("""{"t":25.0}""") is SensorParseResult.Invalid)
        assertTrue(MqttPayloadParser.parseSensorJson("""{"t":180,"h":50}""") is SensorParseResult.Invalid)
        assertTrue(MqttPayloadParser.parseSensorJson("""{"t":25,"h":120}""") is SensorParseResult.Invalid)
        assertTrue(MqttPayloadParser.parseSensorJson("") is SensorParseResult.Invalid)
    }

    @Test
    fun `parser accepts ON and OFF states and rejects malformed states`() {
        val on = MqttPayloadParser.parseDeviceState("on")
        val off = MqttPayloadParser.parseDeviceState(" OFF ")
        assertEquals(DeviceStateParseResult.Valid(true), on)
        assertEquals(DeviceStateParseResult.Valid(false), off)
        assertTrue(MqttPayloadParser.parseDeviceState("MAYBE") is DeviceStateParseResult.Invalid)
        assertTrue(MqttPayloadParser.parseDeviceState("") is DeviceStateParseResult.Invalid)
    }

    @Test
    fun `settings repository encrypts password separately on device`() {
        val repo = SettingsRepository(context, FakeCryptoProvider())
        val original = BrokerConfig(
            host = "test.broker.local",
            port = 8883,
            useTls = true,
            username = "homeuser",
            password = "super-secret-password",
            rootTopic = "home-9999",
            tempAlertLimitC = 33.5f,
        )

        assertTrue(repo.save(original))

        val rawCipher = context
            .getSharedPreferences(SettingsRepository.SECURE_PREFS_NAME, Context.MODE_PRIVATE)
            .getString("broker_password_encrypted", "")
        assertNotEquals("super-secret-password", rawCipher)
        assertTrue(rawCipher!!.startsWith("enc:"))

        val reloaded = repo.load()
        assertEquals(original.host, reloaded.host)
        assertEquals(original.port, reloaded.port)
        assertTrue(reloaded.useTls)
        assertEquals("super-secret-password", reloaded.password)
        assertEquals("home-9999", reloaded.rootTopic)
        assertEquals(33.5f, reloaded.tempAlertLimitC, 0.01f)
    }

    @Test
    fun `switch waits for initial state, flips only after MQTT confirmation, disables offline`() {
        var now = 10_000L
        val transport = FakeTransport()
        val repo = SettingsRepository(context, FakeCryptoProvider())
        val vm = SmartHomeViewModel(
            settingsRepository = repo,
            liveTransport = transport,
            timeProvider = { now },
            autoConnect = false,
        )

        // Initially waiting and disconnected -> switches disabled
        val initialLight = vm.uiState.value.devices.getValue(DeviceType.LIGHT)
        assertNull(initialLight.confirmedState)
        assertTrue(initialLight.isWaitingForInitialState)
        assertFalse(vm.uiState.value.switchesEnabled)

        // Connect and verify switch is still Waiting until retained state arrives
        vm.reconnect()
        vm.handleConnectionChanged(ConnectionState.CONNECTED, "Connected")
        assertTrue(vm.uiState.value.switchesEnabled)
        assertTrue(vm.uiState.value.devices.getValue(DeviceType.LIGHT).isWaitingForInitialState)

        // Receive retained initial OFF state
        vm.handleIncomingMessage("myhome-8421/light/state", "OFF")
        assertEquals(false, vm.uiState.value.devices.getValue(DeviceType.LIGHT).confirmedState)

        // User toggles ON -> publishes command, but confirmedState MUST remain false until confirmed
        vm.toggleDevice(DeviceType.LIGHT, true)
        assertEquals(listOf(DeviceType.LIGHT to true), transport.publishedCommands)
        assertEquals(false, vm.uiState.value.devices.getValue(DeviceType.LIGHT).confirmedState)
        assertEquals(true, vm.uiState.value.devices.getValue(DeviceType.LIGHT).pendingTarget)

        // Device confirms ON on /state -> confirmedState flips and pending clears
        vm.handleIncomingMessage("myhome-8421/light/state", "ON")
        assertEquals(true, vm.uiState.value.devices.getValue(DeviceType.LIGHT).confirmedState)
        assertNull(vm.uiState.value.devices.getValue(DeviceType.LIGHT).pendingTarget)

        // Disconnecting disables switches
        vm.handleConnectionChanged(ConnectionState.RECONNECTING, "Connection lost")
        assertFalse(vm.uiState.value.switchesEnabled)
    }

    @Test
    fun `sensor history caps at 30, detects stale after 30s, triggers high temp alert`() {
        var now = 1_000L
        val repo = SettingsRepository(context, FakeCryptoProvider())
        val vm = SmartHomeViewModel(
            settingsRepository = repo,
            liveTransport = FakeTransport(),
            timeProvider = { now },
            autoConnect = false,
        )

        repeat(35) { i ->
            now += 1_000L
            vm.handleIncomingMessage("myhome-8421/sensor", """{"t":${30 + (i % 4)},"h":65}""")
        }
        assertEquals(SmartHomeUiState.MAX_HISTORY_SIZE, vm.uiState.value.readings.size)
        assertFalse(vm.uiState.value.isReadingStale)
        assertFalse(vm.uiState.value.isTempAlertActive)

        // Exceed default 35 °C alert limit
        now += 1_000L
        vm.handleIncomingMessage("myhome-8421/sensor", """{"t":36.2,"h":60}""")
        assertTrue(vm.uiState.value.isTempAlertActive)

        // Invalid message does not crash or overwrite latest reading
        vm.handleIncomingMessage("myhome-8421/sensor", "not-json")
        assertEquals(1, vm.uiState.value.invalidMessageCount)
        assertEquals(36.2, vm.uiState.value.latestReading!!.temperatureC, 0.01)

        // Advance past 30 seconds -> reading marked stale, active alert clears
        now += 31_000L
        vm.tickClock(now)
        assertTrue(vm.uiState.value.isReadingStale)
        assertFalse(vm.uiState.value.isTempAlertActive)
    }
}
