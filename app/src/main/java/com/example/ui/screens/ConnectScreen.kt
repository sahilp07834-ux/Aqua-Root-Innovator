package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.UserSettings
import com.example.model.CloudProvider
import com.example.model.NodeMcuFirmware
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAquaRootColors
import com.example.ui.viewmodel.ProvisioningState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectScreen(
    settings: UserSettings,
    cloudSyncStatus: String,
    provisioningState: ProvisioningState,
    onProvisionNodeMcu: (
        ssid: String,
        password: String,
        blynkToken: String,
        rtdbUrl: String,
        apiKey: String,
        provider: CloudProvider
    ) -> Unit,
    onSaveCloudConfig: (
        ssid: String,
        blynkToken: String,
        rtdbUrl: String,
        apiKey: String,
        provider: CloudProvider
    ) -> Unit,
    onClearCloudConfig: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ext = LocalAquaRootColors.current

    var wizardStep by rememberSaveable { mutableIntStateOf(1) }
    var ssid by rememberSaveable(settings.wifiSsid) { mutableStateOf(settings.wifiSsid) }
    var wifiPassword by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    var blynkToken by rememberSaveable(settings.blynkAuthToken) { mutableStateOf(settings.blynkAuthToken) }
    var rtdbUrl by rememberSaveable(settings.firebaseRtdbUrl) { mutableStateOf(settings.firebaseRtdbUrl) }
    var apiKey by rememberSaveable(settings.firebaseApiKey) { mutableStateOf(settings.firebaseApiKey) }
    var selectedProvider by rememberSaveable(settings.cloudProvider) {
        mutableStateOf(
            if (settings.cloudProvider == CloudProvider.SIMULATION && settings.blynkAuthToken.isNotBlank()) {
                CloudProvider.BLYNK
            } else {
                settings.cloudProvider
            }
        )
    }

    var codeCardExpanded by rememberSaveable { mutableStateOf(false) }
    var showCodeModal by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. NodeMCU Wi-Fi Connection Setup (Blynk-Style 3-Step Provisioning)
            item {
                GlassCard(highlightBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Router,
                                contentDescription = "ESP8266 Provisioning",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "NodeMCU Wi-Fi Setup",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        StatusPill(
                            label = "Step $wizardStep / 3",
                            dotColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Step selector tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("1. Hotspot", "2. Wi-Fi", "3. Cloud").forEachIndexed { idx, label ->
                            val stepNum = idx + 1
                            val active = wizardStep == stepNum
                            Surface(
                                onClick = { wizardStep = stepNum },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("wizard_step_$stepNum"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    when (wizardStep) {
                        1 -> {
                            Text(
                                text = "Step 1: Connect to \"AquaRoot-Setup\"",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Power on your NodeMCU ESP8266 kit. Connect your phone Wi-Fi to the device hotspot below before pushing your router credentials:",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Hotspot SSID: AquaRoot-Setup",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Portal URL: http://192.168.4.1/wifisave",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                                        }.onFailure {
                                            onShowSnackbar("Open system Wi-Fi settings and join AquaRoot-Setup")
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("open_wifi_settings_button")
                                ) {
                                    Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Wi-Fi Settings")
                                }
                                Button(
                                    onClick = { wizardStep = 2 },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("wizard_next_step_button")
                                ) {
                                    Text("Next: Home Wi-Fi")
                                }
                            }
                        }

                        2 -> {
                            Text(
                                text = "Step 2: Send Home Wi-Fi to 192.168.4.1/wifisave",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = ssid,
                                onValueChange = { ssid = it },
                                label = { Text("Home 2.4 GHz Wi-Fi SSID") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_ssid_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = wifiPassword,
                                onValueChange = { wifiPassword = it },
                                label = { Text("Wi-Fi Password") },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = "Toggle password visibility"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_password_input")
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    val targetProvider = if (selectedProvider == CloudProvider.SIMULATION) {
                                        CloudProvider.BLYNK
                                    } else {
                                        selectedProvider
                                    }
                                    onProvisionNodeMcu(ssid, wifiPassword, blynkToken, rtdbUrl, apiKey, targetProvider)
                                },
                                enabled = provisioningState !is ProvisioningState.Sending,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("send_provision_button")
                            ) {
                                if (provisioningState is ProvisioningState.Sending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text("Send to 192.168.4.1/wifisave")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse("http://192.168.4.1"))
                                            )
                                        }.onFailure {
                                            onShowSnackbar("Connect to AquaRoot-Setup and browse to http://192.168.4.1")
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("open_ap_browser_button")
                                ) {
                                    Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open 192.168.4.1")
                                }
                                Button(
                                    onClick = { wizardStep = 3 },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("wizard_step2_next_button")
                                ) {
                                    Text("Step 3: Token")
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            when (provisioningState) {
                                is ProvisioningState.Success -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = ext.optimalContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ext.optimalGreen)
                                            Text(
                                                text = provisioningState.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ext.optimalGreen
                                            )
                                        }
                                    }
                                }
                                is ProvisioningState.Error -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = ext.dryContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = provisioningState.message,
                                            modifier = Modifier.padding(12.dp),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ext.dryWarning
                                        )
                                    }
                                }
                                else -> Unit
                            }
                        }

                        3 -> {
                            Text(
                                text = "Step 3: Save Blynk Token or Firebase URL",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Switch your phone back to Home Wi-Fi, then save your Blynk Auth Token (V0–V7) or Firebase RTDB URL below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = blynkToken,
                                onValueChange = {
                                    blynkToken = it
                                    if (it.isNotBlank()) selectedProvider = CloudProvider.BLYNK
                                },
                                label = { Text("Blynk Auth Token (e.g. XyZ123...)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wizard_blynk_token_input")
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val providerToUse = if (blynkToken.isNotBlank()) {
                                        CloudProvider.BLYNK
                                    } else if (rtdbUrl.isNotBlank()) {
                                        CloudProvider.FIREBASE_RTDB
                                    } else {
                                        CloudProvider.SIMULATION
                                    }
                                    selectedProvider = providerToUse
                                    onSaveCloudConfig(ssid, blynkToken, rtdbUrl, apiKey, providerToUse)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("wizard_save_token_button")
                            ) {
                                Text("Save & Start 1.5s Live Sync")
                            }
                        }
                    }
                }
            }

            // 2. Live Cloud Engine (Blynk Cloud V0-V7 + Firebase RTDB)
            item {
                GlassCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudDone,
                            contentDescription = "Live Cloud Engine",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "Live Cloud Engine (1.5s Poll)",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Status: $cloudSyncStatus",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CloudProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = selectedProvider == provider,
                                onClick = { selectedProvider = provider },
                                label = { Text(provider.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("provider_chip_${provider.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = blynkToken,
                        onValueChange = { blynkToken = it },
                        label = { Text("Blynk Cloud Auth Token") },
                        placeholder = { Text("Paste 32-char Blynk Auth Token") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("blynk_token_input")
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Pins: V0 Moisture • V1 Tank • V2 Temp • V3 Humidity • V4 Pump • V5 Auto • V6 Threshold • V7 Heartbeat",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = rtdbUrl,
                        onValueChange = { rtdbUrl = it },
                        label = { Text("Firebase Realtime Database URL (Optional)") },
                        placeholder = { Text("https://your-project-default-rtdb.firebaseio.com") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rtdb_url_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("Firebase RTDB Auth Secret (Optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rtdb_api_key_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                blynkToken = ""
                                rtdbUrl = ""
                                apiKey = ""
                                selectedProvider = CloudProvider.SIMULATION
                                onClearCloudConfig()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("clear_rtdb_button")
                        ) {
                            Text("Sim Mode")
                        }
                        Button(
                            onClick = {
                                val resolvedProvider = when {
                                    selectedProvider == CloudProvider.SIMULATION && blynkToken.isNotBlank() -> CloudProvider.BLYNK
                                    selectedProvider == CloudProvider.SIMULATION && rtdbUrl.isNotBlank() -> CloudProvider.FIREBASE_RTDB
                                    else -> selectedProvider
                                }
                                selectedProvider = resolvedProvider
                                onSaveCloudConfig(ssid, blynkToken, rtdbUrl, apiKey, resolvedProvider)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_rtdb_button")
                        ) {
                            Text("Save & Sync")
                        }
                    }
                }
            }

            // 3. Collapsible NodeMCU Arduino C++ Code Card + Modal (WiFiManager + Blynk V0-V7)
            item {
                GlassCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Code,
                                contentDescription = "Arduino C++ code",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "ESP8266 Sketch (WiFiManager + V0–V7)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(NodeMcuFirmware.arduinoCode))
                                onShowSnackbar("ESP8266 WiFiManager + Blynk V0–V7 sketch copied!")
                            },
                            modifier = Modifier.testTag("copy_arduino_code_icon")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy C++ code")
                        }

                        IconButton(
                            onClick = { codeCardExpanded = !codeCardExpanded },
                            modifier = Modifier.testTag("expand_arduino_code_button")
                        ) {
                            Icon(
                                imageVector = if (codeCardExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = "Toggle code preview"
                            )
                        }
                    }

                    Text(
                        text = "Includes WiFiManager (AquaRoot-Setup @ 192.168.4.1/wifisave) + Blynk Cloud HTTP sync for V0–V7 every 1.5s.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    AnimatedVisibility(visible = codeCardExpanded) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ext.codeBackground,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = NodeMcuFirmware.arduinoCode.lines().take(36).joinToString("\n") + "\n// ... (tap Full Code for complete sketch)",
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .horizontalScroll(rememberScrollState()),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = ext.optimalGreen
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCodeModal = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_code_modal_button")
                        ) {
                            Icon(Icons.Filled.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Full Code")
                        }
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(NodeMcuFirmware.arduinoCode))
                                onShowSnackbar("Complete ESP8266 WiFiManager + Blynk C++ sketch copied!")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("copy_arduino_code_button")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Sketch")
                        }
                    }
                }
            }
        }
    }

    if (showCodeModal) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCodeModal = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ESP8266_AquaRoot_Blynk.ino",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                    )
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(NodeMcuFirmware.arduinoCode))
                            onShowSnackbar("Copied ESP8266_AquaRoot_Blynk.ino!")
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy All")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.codeBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text(
                            text = NodeMcuFirmware.arduinoCode,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Normal
                            ),
                            color = ext.optimalGreen
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}
