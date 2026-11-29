package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiSpeedProfile
import com.example.model.ListeningMode
import com.example.model.LiveSessionStatus
import com.example.model.SocialAppEntry
import com.example.ui.AssistantUiState

private val HubQuickCommands = listOf(
    "ማበረታቻ ስጠኝ" to "Encourage Me",
    "ተመለስ" to "Go Back",
    "መነሻ ገጽ" to "Go Home",
    "ወደ ታች ሸብልል" to "Scroll Down",
    "ስክሪኑን አንብብ" to "Read Screen",
    "ድምፅ ጨምር" to "Volume Up",
    "ማሳወቂያ ክፈት" to "Notifications",
    "ቲክቶክ ክፈት" to "Open TikTok",
    "ቲክቶክ ዝጋ" to "Close TikTok",
    "ሁሉንም አፖች ዝጋ" to "Close All Apps",
    "ባትሪ አብራ" to "Flashlight on",
    "መልዕክቶቼን አንብብ" to "Read SMS",
    "ማበረታቻ ላክ" to "Support Addisie"
)

@Composable
fun AllInOneHubButton(
    uiState: AssistantUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLive = uiState.liveStatus != LiveSessionStatus.DISCONNECTED
    val speedLabel = uiState.settings.aiSpeedProfile.labelEn
    val latency = uiState.lastLatencyMs?.let { " • ${it}ms" }.orEmpty()
    val bgLabel = if (uiState.serviceRunning || uiState.settings.backgroundServiceEnabled) "BG Active" else "BG Off"
    val modeText = if (isLive) "Live 3.8" else uiState.settings.listeningMode.labelEn

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("all_actions_hub_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Widgets,
                    contentDescription = stringResource(R.string.cd_open_all_actions),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ሁሉም አዝራሮች • All Actions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$modeText • $speedLabel$latency • $bgLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Rounded.ExpandLess,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AllActionsBottomSheet(
    uiState: AssistantUiState,
    accountLabel: String,
    onDismiss: () -> Unit,
    onStartLiveConversation: () -> Unit,
    onStopLiveConversation: () -> Unit,
    onSelectListeningMode: (ListeningMode) -> Unit,
    onToggleSpeedProfile: () -> Unit,
    onToggleVoiceFeedback: () -> Unit,
    onToggleTorchQuick: () -> Unit,
    onReadLatestSms: () -> Unit,
    onSubmitTextCommand: (String) -> Unit,
    onCloseAllApps: (socialMediaOnly: Boolean) -> Unit,
    onOpenSocialApp: (SocialAppEntry) -> Unit,
    onCloseSocialApp: (SocialAppEntry) -> Unit,
    onRefreshDevice: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenToolsTab: () -> Unit,
    onOpenSettingsTab: () -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onActivateAlwaysBackground: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onEnableFullVoiceControl: () -> Unit,
    onRefreshEncouragement: () -> Unit,
    onSpeakCreatorInfo: () -> Unit,
    hasSupportedCreator: Boolean = false,
    onMarkCreatorSupported: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLive = uiState.liveStatus != LiveSessionStatus.DISCONNECTED

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ሁሉም መቆጣጠሪያዎች • All Actions Hub",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Voice AI, device tools, social media & app controls in one place",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onRefreshDevice()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("hub_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Section 1: Voice & Gemini AI Controls
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "ድምፅ እና Gemini AI • Voice & AI",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Button(
                            onClick = {
                                if (isLive) onStopLiveConversation() else onStartLiveConversation()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isLive) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("hub_live_toggle")
                        ) {
                            Icon(
                                imageVector = if (isLive) Icons.Rounded.CallEnd else Icons.Rounded.GraphicEq,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isLive) {
                                    "ቀጥታ ውይይት አቁም • End Live 3.8"
                                } else {
                                    "ቀጥታ ውይይት ጀምር • Start Gemini 3.8 Live"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ListeningMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = uiState.settings.listeningMode == mode,
                                    onClick = { onSelectListeningMode(mode) },
                                    label = { Text(mode.labelAm) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("mode_${mode.name.lowercase()}")
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val speed = uiState.settings.aiSpeedProfile
                            val latencySuffix = uiState.lastLatencyMs?.let { " • ${it}ms" } ?: ""
                            HubPillButton(
                                icon = Icons.Rounded.Bolt,
                                label = "${speed.labelEn} AI$latencySuffix",
                                active = speed == AiSpeedProfile.ULTRA_FAST,
                                onClick = onToggleSpeedProfile,
                                testTag = "hub_speed_toggle"
                            )
                            HubPillButton(
                                icon = if (uiState.settings.voiceFeedbackEnabled) {
                                    Icons.Outlined.VolumeUp
                                } else {
                                    Icons.Outlined.VolumeOff
                                },
                                label = if (uiState.settings.voiceFeedbackEnabled) "Voice Reply ON" else "Voice Reply OFF",
                                active = uiState.settings.voiceFeedbackEnabled,
                                onClick = onToggleVoiceFeedback,
                                testTag = "voice_feedback_toggle"
                            )
                            HubPillButton(
                                icon = Icons.Outlined.NotificationsActive,
                                label = if (uiState.serviceRunning || uiState.settings.backgroundServiceEnabled) {
                                    "Background Run: ON (Won't Close)"
                                } else {
                                    "Keep Running in Background"
                                },
                                active = uiState.serviceRunning || uiState.settings.backgroundServiceEnabled,
                                onClick = {
                                    val currentlyOn = uiState.serviceRunning || uiState.settings.backgroundServiceEnabled
                                    onToggleBackgroundService(!currentlyOn)
                                },
                                testTag = "hub_background_keep_alive"
                            )
                            HubPillButton(
                                icon = Icons.Rounded.Vibration,
                                label = if (uiState.serviceRunning && uiState.settings.shakeToWakeEnabled) {
                                    "Shake-to-Wake ON"
                                } else {
                                    "Shake Wake Setup"
                                },
                                active = uiState.serviceRunning && uiState.settings.shakeToWakeEnabled,
                                onClick = {
                                    onDismiss()
                                    onOpenSettingsTab()
                                },
                                testTag = "hub_shake_setup"
                            )
                            HubPillButton(
                                icon = Icons.Rounded.Bolt,
                                label = "Battery Unrestricted",
                                active = false,
                                onClick = {
                                    onDismiss()
                                    onOpenBatterySettings()
                                },
                                testTag = "hub_battery_settings"
                            )
                            if (uiState.turns.isNotEmpty()) {
                                HubPillButton(
                                    icon = Icons.Outlined.DeleteOutline,
                                    label = "Clear History",
                                    active = false,
                                    onClick = {
                                        onClearHistory()
                                        onDismiss()
                                    },
                                    testTag = "clear_history_button"
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Device & Close All App Actions
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "የስልክ እና የአፕ መቆጣጠሪያዎች • Device & App Actions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HubActionTile(
                                titleAm = if (uiState.deviceStatus.torchEnabled) "ባትሪ አጥፋ" else "ባትሪ አብራ",
                                subtitleEn = if (uiState.deviceStatus.torchEnabled) "Flashlight ON" else "Flashlight OFF",
                                icon = if (uiState.deviceStatus.torchEnabled) {
                                    Icons.Rounded.FlashlightOn
                                } else {
                                    Icons.Rounded.FlashlightOff
                                },
                                highlighted = uiState.deviceStatus.torchEnabled,
                                onClick = onToggleTorchQuick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("header_torch_button")
                            )
                            HubActionTile(
                                titleAm = "መልዕክት አንብብ",
                                subtitleEn = "Read Latest SMS",
                                icon = Icons.Rounded.Sms,
                                highlighted = false,
                                onClick = {
                                    onDismiss()
                                    onReadLatestSms()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_read_sms_button")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HubActionTile(
                                titleAm = "ማህበራዊ ሚዲያ ዝጋ",
                                subtitleEn = "Close Social Apps",
                                icon = Icons.Rounded.Cancel,
                                highlighted = false,
                                onClick = {
                                    onDismiss()
                                    onCloseAllApps(true)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("close_social_apps_button")
                            )
                            HubActionTile(
                                titleAm = "ሁሉንም አፖች ዝጋ",
                                subtitleEn = "Close All Apps",
                                icon = Icons.Rounded.ClearAll,
                                highlighted = false,
                                onClick = {
                                    onDismiss()
                                    onCloseAllApps(false)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("close_all_apps_button")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HubActionTile(
                                titleAm = if (uiState.deviceStatus.wifiConnected) "ዋይፋይ ዝግጁ" else "ዋይፋይ ጠፍቷል",
                                subtitleEn = "Check Wi-Fi",
                                icon = if (uiState.deviceStatus.wifiConnected) {
                                    Icons.Rounded.Wifi
                                } else {
                                    Icons.Rounded.WifiOff
                                },
                                highlighted = uiState.deviceStatus.wifiConnected,
                                onClick = {
                                    onDismiss()
                                    onSubmitTextCommand("ዋይፋይ ተገናኝቷል?")
                                },
                                modifier = Modifier.weight(1f)
                            )
                            HubActionTile(
                                titleAm = "ሰዓት እና ባትሪ",
                                subtitleEn = "${uiState.deviceStatus.batteryPercent.takeIf { it >= 0 } ?: "--"}% • Time",
                                icon = Icons.Rounded.Schedule,
                                highlighted = false,
                                onClick = {
                                    onDismiss()
                                    onSubmitTextCommand("ሰዓት ስንት ነው?")
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        HubActionTile(
                            titleAm = "ሁልጊዜ በጀርባ ይስራ • Always Working Background",
                            subtitleEn = if (uiState.serviceRunning) {
                                "Running in background • Shake, Torch & Close Apps ready"
                            } else {
                                "Tap to lock Selam Voice active in background process"
                            },
                            icon = Icons.Outlined.NotificationsActive,
                            highlighted = uiState.serviceRunning || uiState.settings.backgroundServiceEnabled,
                            onClick = {
                                onActivateAlwaysBackground()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hub_always_background_action")
                        )

                        HubActionTile(
                            titleAm = "ሙሉ ስልክ በድምፅ ቁጥጥር • Full Voice Control",
                            subtitleEn = if (uiState.accessibilityControlEnabled) {
                                "Active • Say Back, Home, Scroll, Tap <text>, Read Screen"
                            } else {
                                "Tap to turn ON full screen & app control by voice"
                            },
                            icon = Icons.Rounded.GraphicEq,
                            highlighted = uiState.accessibilityControlEnabled,
                            onClick = {
                                onEnableFullVoiceControl()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hub_full_voice_control_action")
                        )

                        HubActionTile(
                            titleAm = "የዕለቱ ማበረታቻ • Daily Encouragement",
                            subtitleEn = "Get & hear an uplifting Amharic motivational boost",
                            icon = Icons.Rounded.AutoAwesome,
                            highlighted = false,
                            onClick = {
                                onRefreshEncouragement()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hub_encouragement_action")
                        )
                    }
                }
            }

            item {
                CreatorSupportCard(
                    onSpeakCreatorInfo = onSpeakCreatorInfo,
                    hasSupportedCreator = hasSupportedCreator,
                    onMarkSupported = onMarkCreatorSupported
                )
            }

            // Section 3: Quick Social Media Open & Close
            if (uiState.socialApps.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "ማህበራዊ ሚዲያ • Quick Social Media",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(uiState.socialApps, key = { "hub_social_${it.id}" }) { entry ->
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${entry.nameAm} • ${entry.nameEn}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilledTonalButton(
                                                onClick = {
                                                    onDismiss()
                                                    onOpenSocialApp(entry)
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                    contentDescription = "Open ${entry.nameEn}",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (entry.isInstalled) "ክፈት" else "Web")
                                            }
                                            if (entry.isInstalled) {
                                                OutlinedButton(
                                                    onClick = {
                                                        onDismiss()
                                                        onCloseSocialApp(entry)
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = MaterialTheme.colorScheme.error
                                                    ),
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Close ${entry.nameEn}",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("ዝጋ")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 4: Quick Sample Commands
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ፈጣን ትዕዛዞች • Try Voice Commands",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HubQuickCommands.forEach { (am, en) ->
                            AssistChip(
                                onClick = {
                                    onDismiss()
                                    onSubmitTextCommand(am)
                                },
                                label = { Text("$am • $en") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }

            // Section 5: Screen Navigation
            item {
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onOpenToolsTab()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("hub_open_tools_tab")
                    ) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("All Apps (${uiState.installedApps.size})")
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenSettingsTab()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("hub_open_settings_tab")
                    ) {
                        Icon(
                            Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Setup & Perms")
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSignOut()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("hub_sign_out_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = stringResource(R.string.cd_sign_out),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Sign Out • ውጣ ($accountLabel)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun HubPillButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (active) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (active) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun HubActionTile(
    titleAm: String,
    subtitleEn: String,
    icon: ImageVector,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
        ),
        border = if (highlighted) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleAm,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleEn,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
