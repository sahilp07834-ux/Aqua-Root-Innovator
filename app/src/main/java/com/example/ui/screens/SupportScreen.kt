package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalAquaRootColors

private data class FaqItem(
    val id: String,
    val question: String,
    val answer: String
)

private val TroubleshootingFaqs = listOf(
    FaqItem(
        id = "faq_hotspot",
        question = "NodeMCU hotspot 'AquaRoot-Setup' does not appear",
        answer = "Hold the RST button on your NodeMCU ESP8266 for 3 seconds or verify 5V USB / Dual 18650 power. The AP broadcasts on 2.4 GHz channel 1 at 192.168.4.1."
    ),
    FaqItem(
        id = "faq_sensor",
        question = "Soil moisture stays at 0% or 100%",
        answer = "Ensure the Capacitive Soil Sensor v1.2 3-pin plug is firmly seated (VCC -> 3.3V, GND -> GND, AOUT -> A0). Avoid submerging the top PCB electronics."
    ),
    FaqItem(
        id = "faq_pump",
        question = "Water pump won't start when Moisture < Threshold",
        answer = "Check the Water Tank Level first—dry-run safety protection disables the pump if tank level is below 15%. Also verify Auto-Irrigation Mode is toggled ON."
    ),
    FaqItem(
        id = "faq_rtdb",
        question = "Firebase RTDB sync shows Offline",
        answer = "Verify your Realtime Database URL starts with https:// and matches paths /sensors/* and /control/*. Clear the URL in the Connect tab anytime to test in Demo Simulation Mode."
    )
)

@Composable
fun SupportScreen(
    onOpenAquaBotChat: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalAquaRootColors.current
    var expandedFaqId by rememberSaveable { mutableStateOf<String?>(TroubleshootingFaqs.first().id) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Brand Hero Card
            item {
                GlassCard(highlightBorder = true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.aqua_root_icon),
                            contentDescription = "AQUA ROOT INNOVATOR emblem",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.brand_full_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Smart IoT Precision Drip Irrigation",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            StatusPill(
                                label = "IP65 Eco-Tech • ESP8266 Powered",
                                dotColor = ext.optimalGreen,
                                containerColor = ext.optimalContainer,
                                contentColor = ext.optimalGreen
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Built for urban balconies, polyhouses, and sustainable home gardens. AQUA ROOT INNOVATOR combines capacitive moisture sensing, ultrasonic reservoir protection, and cloud telemetry so every root receives exact hydration with zero water waste.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onOpenAquaBotChat,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("support_open_aquabot_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ask AquaBot AI Support")
                    }
                }
            }

            // 2. Quick Troubleshooting Guide
            item {
                Text(
                    text = "Quick Troubleshooting Guide",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            items(TroubleshootingFaqs, key = { it.id }) { faq ->
                val expanded = expandedFaqId == faq.id
                GlassCard(
                    modifier = Modifier
                        .clickable { expandedFaqId = if (expanded) null else faq.id }
                        .testTag("faq_card_${faq.id}")
                ) {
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
                                imageVector = Icons.Filled.HelpOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = faq.question,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Icon(
                            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand"
                        )
                    }
                    AnimatedVisibility(visible = expanded) {
                        Column {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text(
                                text = faq.answer,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 3. Direct Contact Links
            item {
                GlassCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Direct Contact & Support",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:ARI.Official.in@gmail.com"))
                            runCatching { context.startActivity(intent) }
                                .onFailure { onShowSnackbar("Email: ARI.Official.in@gmail.com") }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("contact_official_email_button")
                    ) {
                        Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ARI.Official.in@gmail.com")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:ARI.Delivery.in@gmail.com"))
                            runCatching { context.startActivity(intent) }
                                .onFailure { onShowSnackbar("Orders Desk: ARI.Delivery.in@gmail.com") }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("contact_delivery_email_button")
                    ) {
                        Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Orders: ARI.Delivery.in@gmail.com")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://www.instagram.com/ari.official.in")
                            )
                            runCatching { context.startActivity(intent) }
                                .onFailure { onShowSnackbar("Instagram: @ari.official.in") }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("contact_instagram_button")
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Instagram @ari.official.in")
                    }
                }
            }
        }
    }
}
