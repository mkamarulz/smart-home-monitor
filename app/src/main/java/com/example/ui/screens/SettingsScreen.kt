package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BrokerConfig
import com.example.model.DeviceType
import com.example.model.SmartHomeUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.SmartHomeTheme
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: SmartHomeUiState,
    onSaveAndConnect: (BrokerConfig) -> Unit,
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = SmartHomeTheme.extendedColors
    val saved = uiState.config

    var host by remember(saved.host) { mutableStateOf(saved.host) }
    var portText by remember(saved.port) { mutableStateOf(saved.port.toString()) }
    var useTls by remember(saved.useTls) { mutableStateOf(saved.useTls) }
    var username by remember(saved.username) { mutableStateOf(saved.username) }
    var password by remember(saved.password) { mutableStateOf(saved.password) }
    var showPassword by remember { mutableStateOf(false) }
    var rootTopic by remember(saved.rootTopic) { mutableStateOf(saved.rootTopic) }
    var tempLimit by remember(saved.tempAlertLimitC) { mutableFloatStateOf(saved.tempAlertLimitC) }
    var demoMode by remember(saved.demoMode) { mutableStateOf(saved.demoMode) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val previewRoot = rootTopic.trim().trimEnd('/').ifEmpty { BrokerConfig.DEFAULT_ROOT_TOPIC }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Broker & Alerts",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Settings are saved on this device; passwords are encrypted with Android Keystore.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Demo mode toggle card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(
                    1.dp,
                    if (demoMode) extended.demo.copy(alpha = 0.5f) else extended.cardBorder,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                ) {
                    Surface(
                        color = extended.demo.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = null,
                            tint = extended.demo,
                            modifier = Modifier.padding(9.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Demo Mode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Simulate sensor readings & switch confirmations without hardware.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = demoMode,
                        onCheckedChange = {
                            demoMode = it
                            onClearFeedback()
                        },
                        modifier = Modifier.testTag("settings_demo_switch"),
                    )
                }
            }
        }

        // Broker configuration card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(18.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "MQTT Broker",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        StatusPill(
                            label = if (useTls) "TLS" else "Plain TCP",
                            accentColor = if (useTls) extended.connected else extended.warning,
                        )
                    }

                    OutlinedTextField(
                        value = host,
                        onValueChange = {
                            host = it
                            validationError = null
                            onClearFeedback()
                        },
                        label = { Text("Broker Host") },
                        placeholder = { Text(BrokerConfig.DEFAULT_HOST) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_broker_host"),
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { value ->
                                if (value.all { it.isDigit() } && value.length <= 5) {
                                    portText = value
                                    validationError = null
                                    onClearFeedback()
                                }
                            },
                            label = { Text("Port") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_broker_port"),
                        )

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = if (useTls) extended.connected else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "TLS",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                                Switch(
                                    checked = useTls,
                                    onCheckedChange = { enabled ->
                                        useTls = enabled
                                        if (enabled && portText == BrokerConfig.DEFAULT_PORT.toString()) {
                                            portText = BrokerConfig.DEFAULT_TLS_PORT.toString()
                                        } else if (!enabled && portText == BrokerConfig.DEFAULT_TLS_PORT.toString()) {
                                            portText = BrokerConfig.DEFAULT_PORT.toString()
                                        }
                                        onClearFeedback()
                                    },
                                    modifier = Modifier.testTag("switch_tls"),
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it
                            onClearFeedback()
                        },
                        label = { Text("Username (optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_username"),
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            onClearFeedback()
                        },
                        label = { Text("Password (optional)") },
                        singleLine = true,
                        visualTransformation = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showPassword = !showPassword },
                                modifier = Modifier.testTag("toggle_password_visibility"),
                            ) {
                                Icon(
                                    imageVector = if (showPassword) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = stringResource(R.string.cd_toggle_password),
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_password"),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = stringResource(R.string.cd_encrypted_badge),
                            tint = extended.connected,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (uiState.passwordEncryptedOnDevice) {
                                "Stored password is encrypted (AES-256-GCM · Android Keystore)."
                            } else {
                                "Passwords are encrypted on-device with Android Keystore."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Topics & alert limit card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(18.dp),
                ) {
                    Text(
                        text = "Topics & Alert Limit",
                        style = MaterialTheme.typography.titleLarge,
                    )

                    OutlinedTextField(
                        value = rootTopic,
                        onValueChange = {
                            rootTopic = it
                            onClearFeedback()
                        },
                        label = { Text("Root Topic") },
                        placeholder = { Text(BrokerConfig.DEFAULT_ROOT_TOPIC) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_root_topic"),
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Text(
                                text = "SUB  $previewRoot/sensor",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            DeviceType.entries.forEach { d ->
                                Text(
                                    text = "CTL  ${d.setTopic(previewRoot)}  ⇄  ${d.stateTopic(previewRoot)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Thermostat,
                                contentDescription = null,
                                tint = extended.tempAccent,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Temp Alert Limit",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        StatusPill(
                            label = String.format(Locale.US, "%.1f °C", tempLimit),
                            accentColor = MaterialTheme.colorScheme.error,
                            leadingDot = false,
                        )
                    }

                    Slider(
                        value = tempLimit,
                        onValueChange = { tempLimit = (it * 2f).roundToInt() / 2f },
                        valueRange = 15f..55f,
                        modifier = Modifier.testTag("slider_temp_limit"),
                    )
                }
            }
        }

        item {
            AnimatedVisibility(visible = validationError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            AnimatedVisibility(visible = uiState.settingsFeedback != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_feedback_banner"),
                ) {
                    Text(
                        text = uiState.settingsFeedback.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = {
                        host = BrokerConfig.DEFAULT_HOST
                        portText = BrokerConfig.DEFAULT_PORT.toString()
                        useTls = BrokerConfig.DEFAULT_USE_TLS
                        username = ""
                        password = ""
                        rootTopic = BrokerConfig.DEFAULT_ROOT_TOPIC
                        tempLimit = BrokerConfig.DEFAULT_TEMP_ALERT_LIMIT_C
                        demoMode = false
                        validationError = null
                        onClearFeedback()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reset_defaults_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Defaults")
                }

                Button(
                    onClick = {
                        val trimmedHost = host.trim()
                        val parsedPort = portText.toIntOrNull()
                        when {
                            !demoMode && trimmedHost.isEmpty() -> {
                                validationError = "Please enter a valid broker host."
                            }
                            parsedPort == null || parsedPort !in 1..65535 -> {
                                validationError = "Port must be between 1 and 65535."
                            }
                            else -> {
                                validationError = null
                                onSaveAndConnect(
                                    BrokerConfig(
                                        host = trimmedHost.ifEmpty { BrokerConfig.DEFAULT_HOST },
                                        port = parsedPort,
                                        useTls = useTls,
                                        username = username.trim(),
                                        password = password,
                                        rootTopic = previewRoot,
                                        tempAlertLimitC = tempLimit,
                                        demoMode = demoMode,
                                    ),
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("save_connect_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save & Connect")
                }
            }
        }

        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}
