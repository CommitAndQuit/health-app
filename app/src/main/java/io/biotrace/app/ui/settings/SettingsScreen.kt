package io.biotrace.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import io.biotrace.app.R
import io.biotrace.app.data.healthconnect.LastSyncStore
import io.biotrace.app.ui.common.BioTraceTopBar
import io.biotrace.app.ui.theme.BioTraceTokens
import io.biotrace.app.ui.theme.CardBorder
import io.biotrace.app.ui.theme.CardSurface
import io.biotrace.app.ui.theme.CoralAlertPrimary
import io.biotrace.app.ui.theme.PureWhite
import io.biotrace.app.ui.theme.SolarAmberPrimary
import io.biotrace.app.ui.theme.SolarAmberSoftTint
import io.biotrace.app.ui.theme.TextMuted
import io.biotrace.app.ui.theme.TextPrimary
import io.biotrace.app.ui.theme.TextSecondary
import io.biotrace.app.ui.theme.TextWhite
import io.biotrace.app.ui.theme.VitalMintSoft
import io.biotrace.app.ui.theme.VitalTealPrimary
import io.biotrace.app.ui.theme.appBackgroundGradient
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SettingsScreen(
    onNavigateToPermissions: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lastSyncMillis = remember(uiState.isSyncing) { LastSyncStore.lastSyncMillis(context) }
    val lastSyncLabel = remember(lastSyncMillis) {
        if (lastSyncMillis != null) {
            val instant = Instant.ofEpochMilli(lastSyncMillis)
            val formatter = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault())
                .withZone(ZoneId.systemDefault())
            "Last sync ${formatter.format(instant)}"
        } else {
            "Not synced yet"
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.appBackgroundGradient(),
        topBar = {
            BioTraceTopBar(title = "Settings", onBackClick = onNavigateBack)
        }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Health Connect Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CardSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = VitalTealPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.hc_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = lastSyncLabel,
                        fontSize = 12.sp,
                        color = TextSecondary
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { viewModel.syncNow() },
                            enabled = !uiState.isSyncing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VitalTealPrimary,
                                contentColor = TextWhite
                            ),
                            shape = BioTraceTokens.PillShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = TextWhite
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sync", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        OutlinedButton(
                            onClick = onNavigateToPermissions,
                            shape = BioTraceTokens.PillShape,
                            border = BorderStroke(1.dp, CardBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Permissions",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary
                            )
                        }
                    }

                    if (uiState.statusMessage != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = uiState.statusMessage!!,
                            fontSize = 12.sp,
                            color = VitalTealPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Gemini AI Key Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CardSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = VitalTealPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Gemini AI",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                        }
                        Surface(
                            color = if (uiState.hasGeminiKey) VitalMintSoft else SolarAmberSoftTint,
                            shape = BioTraceTokens.PillShape
                        ) {
                            Text(
                                text = if (uiState.hasGeminiKey) "Configured" else "Not set",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (uiState.hasGeminiKey) VitalTealPrimary else SolarAmberPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Used to generate your short Health Overview on the home screen.",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = uiState.geminiKeyInput,
                        onValueChange = { viewModel.onGeminiKeyInputChanged(it) },
                        label = { Text("Gemini API key", fontSize = 12.sp) },
                        placeholder = {
                            Text(
                                if (uiState.hasGeminiKey) "Enter new key to replace" else "AIza...",
                                fontSize = 13.sp,
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VitalTealPrimary,
                            unfocusedBorderColor = CardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { viewModel.saveAndTestGeminiKey() },
                            enabled = !uiState.isTestingGeminiKey,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VitalTealPrimary,
                                contentColor = TextWhite
                            ),
                            shape = BioTraceTokens.PillShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (uiState.isTestingGeminiKey) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = TextWhite
                                )
                            } else {
                                Text("Save & Test", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (uiState.hasGeminiKey) {
                            OutlinedButton(
                                onClick = { viewModel.clearGeminiKey() },
                                enabled = !uiState.isTestingGeminiKey,
                                shape = BioTraceTokens.PillShape,
                                border = BorderStroke(1.dp, CardBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Clear Key",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary
                                )
                            }
                        }
                    }

                    if (uiState.geminiKeyStatusMessage != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = uiState.geminiKeyStatusMessage!!,
                            fontSize = 12.sp,
                            color = VitalTealPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (uiState.geminiKeyError != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = uiState.geminiKeyError!!,
                            fontSize = 12.sp,
                            color = CoralAlertPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Data Management Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CardSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.settings_data_section),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { viewModel.showClearConfirm(true) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralAlertPrimary),
                        border = BorderStroke(1.dp, CoralAlertPrimary.copy(alpha = 0.35f)),
                        shape = BioTraceTokens.PillShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_clear_data), fontSize = 13.sp)
                    }
                }
            }

            // Minimal Brand Footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "VitalSync v1.0.0",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.app_description),
                    fontSize = 11.sp,
                    color = TextPrimary.copy(alpha = 0.78f)
                )
            }
        }

        if (uiState.showClearConfirmDialog) {
            AlertDialog(
                onDismissRequest = { viewModel.showClearConfirm(false) },
                containerColor = PureWhite,
                title = { Text(stringResource(R.string.settings_clear_data_confirm_title), color = TextPrimary) },
                text = { Text(stringResource(R.string.settings_clear_data_confirm_message), color = TextSecondary) },
                confirmButton = {
                    TextButton(
                        onClick = { viewModel.clearAllData() },
                        colors = ButtonDefaults.textButtonColors(contentColor = CoralAlertPrimary)
                    ) {
                        Text(stringResource(R.string.confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.showClearConfirm(false) }) {
                        Text(stringResource(R.string.cancel), color = TextSecondary)
                    }
                }
            )
        }
    }
}
