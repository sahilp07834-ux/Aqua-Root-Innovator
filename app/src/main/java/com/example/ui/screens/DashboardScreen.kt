package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ActivityLogEntity
import com.example.model.AiInsightResult
import com.example.model.DefaultPlantProfiles
import com.example.model.DeviceConnectionState
import com.example.model.PlantProfile
import com.example.model.PowerSource
import com.example.model.SensorTelemetry
import com.example.ui.components.AnimatedWaterTankBar
import com.example.ui.components.GlassCard
import com.example.ui.components.MoistureCircularGauge
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAquaRootColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    telemetry: SensorTelemetry,
    pumpElapsedSeconds: Long,
    cloudSyncStatus: String,
    activePlant: PlantProfile,
    activityLogs: List<ActivityLogEntity>,
    aiInsight: AiInsightResult?,
    aiError: String?,
    isAiLoading: Boolean,
    deepThinkingEnabled: Boolean,
    onSelectPlant: (PlantProfile) -> Unit,
    onToggleSimulation: (Boolean) -> Unit,
    onCyclePowerSource: () -> Unit,
    onToggleManualPump: (Boolean) -> Unit,
    onToggleAutoMode: (Boolean) -> Unit,
    onUpdateThresholds: (Int, Int) -> Unit,
    onSimulateMoisture: (Int) -> Unit,
    onSimulateTank: (Int) -> Unit,
    onClearLogs: () -> Unit,
    onToggleDeepThinking: (Boolean) -> Unit,
    onRefreshAiInsight: () -> Unit,
    onOpenAquaBotChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAquaRootColors.current
    var showSimSliders by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Device Status Header + Power + Plant Selector
            item {
                GlassCard(highlightBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val (statusLabel, dotColor, boxColor, textColor, shouldPulse) = when (telemetry.connectionState) {
                            DeviceConnectionState.LIVE_CONNECTED -> listOf(
                                if (telemetry.heartbeatCounter > 0L) "LIVE CONNECTED • #${telemetry.heartbeatCounter}" else "LIVE CONNECTED",
                                ext.optimalGreen,
                                ext.optimalContainer,
                                ext.optimalGreen,
                                true
                            )
                            DeviceConnectionState.DEVICE_OFFLINE -> listOf(
                                "DEVICE OFFLINE",
                                ext.criticalAlert,
                                ext.criticalContainer,
                                ext.criticalAlert,
                                false
                            )
                            DeviceConnectionState.SIMULATION -> listOf(
                                "DEVICE OFFLINE • SIM",
                                ext.dryWarning,
                                ext.dryContainer,
                                ext.dryWarning,
                                false
                            )
                        }
                        @Suppress("UNCHECKED_CAST")
                        StatusPill(
                            label = statusLabel as String,
                            dotColor = dotColor as androidx.compose.ui.graphics.Color,
                            containerColor = boxColor as androidx.compose.ui.graphics.Color,
                            contentColor = textColor as androidx.compose.ui.graphics.Color,
                            pulse = shouldPulse as Boolean,
                            modifier = Modifier.testTag("device_connection_pill")
                        )

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onCyclePowerSource)
                                .testTag("power_source_chip"),
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (telemetry.powerSource == PowerSource.DUAL_18650) {
                                        Icons.Filled.BatteryChargingFull
                                    } else {
                                        Icons.Filled.Bolt
                                    },
                                    contentDescription = "Power source",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (telemetry.powerSource == PowerSource.DUAL_18650) {
                                        "Dual 18650 • ${telemetry.batteryPercent}%"
                                    } else {
                                        "5V Adapter"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active Plant Profile",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = cloudSyncStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Science,
                                contentDescription = "Simulation mode",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Sim",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Switch(
                                checked = telemetry.isSimulationMode,
                                onCheckedChange = onToggleSimulation,
                                modifier = Modifier.testTag("simulation_toggle")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DefaultPlantProfiles.forEach { profile ->
                            val selected = profile.id == activePlant.id
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectPlant(profile) },
                                label = { Text(profile.name) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Eco,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("plant_chip_${profile.id}")
                            )
                        }
                    }

                    if (telemetry.isSimulationMode) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showSimSliders = !showSimSliders }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showSimSliders) "Hide Hardware Test Sliders" else "Test Sensors Without Hardware (Tap to Adjust)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        AnimatedVisibility(visible = showSimSliders) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Test Moisture: ${telemetry.moisture}%",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Slider(
                                    value = telemetry.moisture.toFloat(),
                                    onValueChange = { onSimulateMoisture(it.toInt()) },
                                    valueRange = 0f..100f,
                                    modifier = Modifier.testTag("sim_moisture_slider")
                                )
                                Text(
                                    text = "Test Water Tank: ${telemetry.tankLevel}% (<20% triggers alert)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Slider(
                                    value = telemetry.tankLevel.toFloat(),
                                    onValueChange = { onSimulateTank(it.toInt()) },
                                    valueRange = 0f..100f,
                                    modifier = Modifier.testTag("sim_tank_slider")
                                )
                            }
                        }
                    }
                }
            }

            // 2. Low-Water Warning Alert Banner
            item {
                AnimatedVisibility(
                    visible = telemetry.tankLevel < 20,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("low_water_alert_banner"),
                        shape = MaterialTheme.shapes.medium,
                        color = ext.criticalContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = "Low water alert",
                                tint = ext.criticalAlert,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Low Water Tank Alert (${telemetry.tankLevel}%)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ext.criticalAlert,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Reservoir is below 20%. Refill soon to prevent dry-run pump lockout.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            // 3. Soil Moisture & Water Tank Level Cards
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassCard(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Soil Moisture",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            MoistureCircularGauge(
                                moisturePercent = telemetry.moisture,
                                status = telemetry.moistureStatus
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Target: ${telemetry.minThreshold}%–${telemetry.maxThreshold}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    GlassCard(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Water Tank",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedWaterTankBar(levelPercent = telemetry.tankLevel)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (telemetry.tankLevel < 20) "Refill Required" else "Reservoir Healthy",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (telemetry.tankLevel < 20) ext.criticalAlert else ext.waterAccent
                        )
                    }
                }
            }

            // 4. Temperature & Humidity Cards
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassCard(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ext.dryContainer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Thermostat,
                                        contentDescription = "Temperature",
                                        tint = ext.dryWarning,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Temperature",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${telemetry.temperatureC}°C",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    GlassCard(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ext.waterContainer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Opacity,
                                        contentDescription = "Humidity",
                                        tint = ext.waterAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Humidity",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${telemetry.humidity}%",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 5. Water Pump Control Card + Auto-Irrigation Dual-Range Threshold Slider
            item {
                GlassCard(highlightBorder = telemetry.isPumpOn) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (telemetry.isPumpOn) ext.optimalContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.WaterDrop,
                                        contentDescription = "Water pump",
                                        tint = if (telemetry.isPumpOn) ext.optimalGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Water Pump Control",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    if (telemetry.isPumpSyncing) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = ext.waterContainer,
                                            modifier = Modifier.testTag("pump_syncing_indicator")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(12.dp),
                                                    strokeWidth = 2.dp,
                                                    color = ext.waterAccent
                                                )
                                                Text(
                                                    text = "Syncing...",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.waterAccent
                                                )
                                            }
                                        }
                                    }
                                }
                                val mins = pumpElapsedSeconds / 60
                                val secs = pumpElapsedSeconds % 60
                                val timerStr = String.format(Locale.US, "%02d:%02d", mins, secs)
                                Text(
                                    text = when {
                                        telemetry.isPumpSyncing -> "Syncing V4=${if (telemetry.isPumpOn) 1 else 0} to Cloud..."
                                        telemetry.isPumpOn -> "ACTIVE • Running $timerStr (V4=1)"
                                        else -> "STANDBY • 5V Relay Off (V4=0)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        telemetry.isPumpSyncing -> ext.waterAccent
                                        telemetry.isPumpOn -> ext.optimalGreen
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        Button(
                            onClick = { onToggleManualPump(!telemetry.isPumpOn) },
                            enabled = !telemetry.isPumpSyncing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (telemetry.isPumpOn) ext.criticalAlert else MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("manual_pump_button")
                        ) {
                            if (telemetry.isPumpSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Syncing...")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.PowerSettingsNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (telemetry.isPumpOn) "STOP" else "PUMP ON")
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Irrigation Mode",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Auto-start pump below ${telemetry.minThreshold}% and stop at ${telemetry.maxThreshold}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = telemetry.autoMode,
                            onCheckedChange = onToggleAutoMode,
                            modifier = Modifier.testTag("auto_irrigation_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    RangeSlider(
                        value = telemetry.minThreshold.toFloat()..telemetry.maxThreshold.toFloat(),
                        onValueChange = { range ->
                            onUpdateThresholds(range.start.toInt(), range.endInclusive.toInt())
                        },
                        valueRange = 10f..95f,
                        modifier = Modifier.testTag("auto_threshold_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Start < ${telemetry.minThreshold}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.dryWarning
                        )
                        Text(
                            text = "Stop >= ${telemetry.maxThreshold}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.optimalGreen
                        )
                    }
                }
            }

            // 6. AI Agronomy Advisor Card (with High Thinking Toggle & Chat Launch)
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "AI Agronomy Advisor",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "AquaBot Agronomy AI",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        IconButton(
                            onClick = onRefreshAiInsight,
                            modifier = Modifier.testTag("refresh_ai_insight_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh AI recommendation"
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.ai_powered_gemini),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = "High Thinking mode",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "High Thinking Analysis",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Switch(
                            checked = deepThinkingEnabled,
                            onCheckedChange = onToggleDeepThinking,
                            modifier = Modifier.testTag("high_thinking_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (isAiLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = if (deepThinkingEnabled) "Gemini is reasoning with High Thinking..." else "Analyzing live telemetry with Gemini...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    } else if (aiError != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ext.criticalContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Gemini Error: $aiError",
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.criticalAlert
                            )
                        }
                    } else if (aiInsight != null) {
                        Text(
                            text = aiInsight.headline,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = aiInsight.recommendation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = aiInsight.irrigationWindow,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenAquaBotChat,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_aquabot_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Multi-Turn AquaBot Chat")
                    }
                }
            }

            // 7. Activity Log Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Watering Activity Log",
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (activityLogs.isNotEmpty()) {
                        IconButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("clear_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear activity log"
                            )
                        }
                    }
                }
            }

            if (activityLogs.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            text = "No watering events logged yet. Toggle the pump or simulation sliders to record events.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(activityLogs, key = { it.id }) { log ->
                    ActivityLogRow(log = log)
                }
            }
        }
    }
}

@Composable
private fun ActivityLogRow(log: ActivityLogEntity) {
    val ext = LocalAquaRootColors.current
    val formatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
    val badgeColor = when (log.eventType) {
        "PUMP_ON", "AUTO_TRIGGER" -> ext.optimalGreen
        "LOW_WATER" -> ext.criticalAlert
        "CLOUD_SYNC" -> ext.waterAccent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = ext.glassSurface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.title,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = log.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = formatter.format(Date(log.timestampMs)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
