package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiSpeedProfile
import com.example.model.AssistantLanguage
import com.example.ui.AssistantUiState
import com.example.ui.UserProfileUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: AssistantUiState,
    profileState: UserProfileUiState,
    accountMessage: String?,
    fallbackEmail: String?,
    fallbackPhone: String?,
    onSaveAccountProfile: (displayName: String, phoneNumber: String?) -> Unit,
    onSignOut: () -> Unit,
    onEnableFullVoiceControl: () -> Unit,
    onSpeakCreatorInfo: () -> Unit,
    hasSupportedCreator: Boolean = false,
    onMarkCreatorSupported: () -> Unit = {},
    onToggleBackgroundService: (Boolean) -> Unit,
    onToggleShakeToWake: (Boolean) -> Unit,
    onShakeSensitivityChanged: (Float) -> Unit,
    onToggleVoiceFeedback: (Boolean) -> Unit,
    onSpeechRateChanged: (Float) -> Unit,
    onToggleConfirmSensitive: (Boolean) -> Unit,
    onToggleDarkContrast: (Boolean) -> Unit,
    onSelectLanguage: (AssistantLanguage) -> Unit,
    onSelectSpeedProfile: (AiSpeedProfile) -> Unit,
    onToggleAutoStopOnSilence: (Boolean) -> Unit,
    onRequestPermission: (String) -> Unit,
    onRequestAllMissingPermissions: (List<String>) -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val missingPermissions = uiState.permissions.filter { !it.granted }.map { it.permission }
    val loadedProfile = (profileState as? UserProfileUiState.Success)?.profile
    var editName by remember(loadedProfile?.displayName) {
        mutableStateOf(loadedProfile?.displayName.orEmpty())
    }
    var editPhone by remember(loadedProfile?.phoneNumber, fallbackPhone) {
        mutableStateOf(loadedProfile?.phoneNumber ?: fallbackPhone.orEmpty())
    }
    LaunchedEffect(loadedProfile) {
        if (loadedProfile != null) {
            if (editName.isBlank()) editName = loadedProfile.displayName
            if (editPhone.isBlank() && !loadedProfile.phoneNumber.isNullOrBlank()) {
                editPhone = loadedProfile.phoneNumber
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "ቅንብሮች እና ፈቃዶች",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Account, background shake-to-wake, AI speed & permissions",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Account Profile & Sign Out Card
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "መለያ • Account Profile",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val identitySummary = buildString {
                                val method = loadedProfile?.authMethod ?: if (!fallbackPhone.isNullOrBlank() && fallbackEmail.isNullOrBlank()) "PHONE" else "GOOGLE"
                                append(if (method == "PHONE") "Mobile OTP" else "Gmail")
                                val contactLine = loadedProfile?.email ?: fallbackEmail ?: loadedProfile?.phoneNumber ?: fallbackPhone
                                if (!contactLine.isNullOrBlank()) {
                                    append(" • ")
                                    append(contactLine)
                                }
                            }
                            Text(
                                text = identitySummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (profileState is UserProfileUiState.Error) {
                        Text(
                            text = profileState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("ስም / Display Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_name_input")
                    )

                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it },
                        label = { Text("ስልክ ቁጥር / Mobile Number") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_phone_input")
                    )

                    if (!accountMessage.isNullOrBlank()) {
                        Text(
                            text = accountMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val nameToSave = editName.trim().ifBlank { "Selam User" }
                                onSaveAccountProfile(nameToSave, editPhone.trim().ifBlank { null })
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_account_profile_button")
                        ) {
                            Text("Save Profile")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("settings_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.cd_sign_out)
                            )
                            Text(" Sign Out", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Full Phone Voice Control (Accessibility) & Creator Support
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "🎙️ ሙሉ ስልክ በድምፅ ቁጥጥር • Full Phone Voice Control",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (uiState.accessibilityControlEnabled) {
                            "Active: Back, Home, Recents, Notifications, Scroll, Tap by text & Read Screen work hands-free."
                        } else {
                            "Enable Selam Full Voice Control in Android Accessibility Settings to control every app, scroll, tap buttons, and read screens by voice."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (uiState.accessibilityControlEnabled) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Button(
                        onClick = onEnableFullVoiceControl,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_enable_accessibility_button")
                    ) {
                        Text(
                            text = if (uiState.accessibilityControlEnabled) {
                                "Accessibility Active (Settings)"
                            } else {
                                "Enable Full Phone Voice Control • አንቃ"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            com.example.ui.components.CreatorSupportCard(
                onSpeakCreatorInfo = onSpeakCreatorInfo,
                hasSupportedCreator = hasSupportedCreator,
                onMarkSupported = onMarkCreatorSupported
            )
        }

        // Fast Gemini AI Speed Card
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "⚡ ፈጣን የGemini AI ግንዛቤ • AI Speed",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiSpeedProfile.entries.forEach { profile ->
                            FilterChip(
                                selected = uiState.settings.aiSpeedProfile == profile,
                                onClick = { onSelectSpeedProfile(profile) },
                                label = { Text("${profile.labelAm} (${profile.labelEn})") },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("speed_${profile.name.lowercase()}")
                            )
                        }
                    }
                    SettingSwitchRow(
                        title = "Auto-Stop on Silence (VAD)",
                        subtitle = "Instantly sends Amharic voice to Gemini when you finish speaking",
                        checked = uiState.settings.autoStopOnSilence,
                        onCheckedChange = onToggleAutoStopOnSilence,
                        testTag = "auto_stop_silence_switch"
                    )
                }
            }
        }

        // Background Quick-Listen & Shake-to-Wake Card
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "ፈጣን ማዳመጥ እና ንቅናቄ • Background Service",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SettingSwitchRow(
                        title = "Keep Running in Background (Always Active)",
                        subtitle = if (uiState.serviceRunning) {
                            "Running continuously in background (does not close)"
                        } else {
                            "Stays alive in background with Quick-Listen & Shake Wake"
                        },
                        checked = uiState.serviceRunning || uiState.settings.backgroundServiceEnabled,
                        onCheckedChange = onToggleBackgroundService,
                        testTag = "service_toggle_switch"
                    )

                    SettingSwitchRow(
                        title = "Shake-to-Wake (ስልኩን ሲያነቃንቁ)",
                        subtitle = "Shake device twice firmly to start listening",
                        checked = uiState.settings.shakeToWakeEnabled,
                        onCheckedChange = onToggleShakeToWake,
                        testTag = "shake_toggle_switch"
                    )

                    Column {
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
                                    imageVector = Icons.Rounded.Vibration,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Shake Sensitivity",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                            Text(
                                text = "${(uiState.settings.shakeSensitivity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = uiState.settings.shakeSensitivity,
                            onValueChange = onShakeSensitivityChanged,
                            valueRange = 0.1f..1.0f,
                            modifier = Modifier.testTag("shake_sensitivity_slider")
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("battery_unrestricted_button")
                    ) {
                        Text("Allow Unrestricted Battery (Keep App Alive)")
                    }
                }
            }
        }

        // Voice & Accessibility Settings Card
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ድምፅ እና ገጽታ • Accessibility Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Preferred Assistant Language",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistantLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = uiState.settings.preferredLanguage == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text("${lang.labelAm} (${lang.labelEn})") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }

                    SettingSwitchRow(
                        title = "Speak Replies Aloud (TTS)",
                        subtitle = "Read Amharic/English assistant responses out loud",
                        checked = uiState.settings.voiceFeedbackEnabled,
                        onCheckedChange = onToggleVoiceFeedback,
                        testTag = "tts_toggle_switch"
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Speech Speed", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "${(uiState.settings.speechRate * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = uiState.settings.speechRate,
                            onValueChange = onSpeechRateChanged,
                            valueRange = 0.6f..1.5f
                        )
                    }

                    SettingSwitchRow(
                        title = "Confirm Before Calling or Sending SMS",
                        subtitle = "Shows a high-contrast Confirm / Cancel prompt first",
                        checked = uiState.settings.confirmSensitiveActions,
                        onCheckedChange = onToggleConfirmSensitive,
                        testTag = "confirm_sensitive_switch"
                    )

                    SettingSwitchRow(
                        title = "High-Contrast Obsidian Dark Theme",
                        subtitle = "Turn off for Warm Ivory Light mode",
                        checked = uiState.settings.darkHighContrast,
                        onCheckedChange = onToggleDarkContrast,
                        testTag = "dark_theme_switch"
                    )
                }
            }
        }

        // Permissions Checklist Section
        item {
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
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "ፈቃዶች • Permissions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (missingPermissions.isNotEmpty()) {
                    Button(
                        onClick = { onRequestAllMissingPermissions(missingPermissions) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("grant_all_permissions_button")
                    ) {
                        Text("ሁሉንም ፍቀድ / Grant All")
                    }
                }
            }
        }

        items(uiState.permissions, key = { it.permission }) { item ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = item.titleAm,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = item.titleEn,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (item.granted) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Granted",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Granted",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onRequestPermission(item.permission) },
                            modifier = Modifier
                                .height(48.dp)
                                .minimumInteractiveComponentSize()
                        ) {
                            Text("ፍቀድ / Grant")
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
