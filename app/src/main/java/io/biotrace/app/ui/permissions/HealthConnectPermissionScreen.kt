package io.biotrace.app.ui.permissions

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.hilt.navigation.compose.hiltViewModel
import io.biotrace.app.R
import io.biotrace.app.data.healthconnect.HealthConnectAvailability
import io.biotrace.app.ui.common.BioTraceTopBar
import io.biotrace.app.ui.theme.BioTraceTokens
import io.biotrace.app.ui.theme.CardBorder
import io.biotrace.app.ui.theme.CardSurface
import io.biotrace.app.ui.theme.CoralAlertPrimary
import io.biotrace.app.ui.theme.CoralAlertSoftTint
import io.biotrace.app.ui.theme.TextMuted
import io.biotrace.app.ui.theme.TextPrimary
import io.biotrace.app.ui.theme.TextSecondary
import io.biotrace.app.ui.theme.TextWhite
import io.biotrace.app.ui.theme.VitalTealPrimary
import io.biotrace.app.ui.theme.appBackgroundGradient

@Composable
fun HealthConnectPermissionScreen(
    onDone: () -> Unit,
    viewModel: PermissionsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        viewModel.onPermissionsResult(granted)
    }

    LaunchedEffect(Unit) {
        viewModel.checkPermissions()
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.appBackgroundGradient(),
        topBar = {
            BioTraceTopBar(title = stringResource(R.string.hc_title), onBackClick = onDone)
        }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (uiState.availability) {
                HealthConnectAvailability.NOT_SUPPORTED -> {
                    Surface(
                        color = CoralAlertSoftTint,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "Health Connect Not Supported",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CoralAlertPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Android 14+ required.",
                                fontSize = 13.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }

                HealthConnectAvailability.NOT_INSTALLED -> {
                    Surface(
                        color = CardSurface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "Health Connect Required",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.hc_not_available),
                                fontSize = 13.sp,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("market://details?id=com.google.android.apps.healthdata")
                                    )
                                    context.startActivity(intent)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VitalTealPrimary,
                                    contentColor = TextWhite
                                ),
                                shape = BioTraceTokens.PillShape
                            ) {
                                Text("Install")
                            }
                        }
                    }
                }

                HealthConnectAvailability.AVAILABLE -> {
                    Surface(
                        color = CardSurface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.HealthAndSafety,
                                    contentDescription = null,
                                    tint = VitalTealPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.hc_title),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (uiState.hasAllPermissions) {
                                            stringResource(R.string.hc_permissions_granted)
                                        } else {
                                            stringResource(R.string.hc_permission_required)
                                        },
                                        fontSize = 12.sp,
                                        color = if (uiState.hasAllPermissions) VitalTealPrimary else CoralAlertPrimary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = {
                                    if (uiState.requiredPermissions.isNotEmpty()) {
                                        permissionLauncher.launch(uiState.requiredPermissions)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VitalTealPrimary,
                                    contentColor = TextWhite
                                ),
                                shape = BioTraceTokens.PillShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (uiState.hasAllPermissions) "Manage Access" else stringResource(R.string.hc_grant_permissions),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    val permissionsList = listOf(
                        "Heart Rate" to "android.permission.health.READ_HEART_RATE",
                        "Resting Heart Rate" to "android.permission.health.READ_RESTING_HEART_RATE",
                        "HRV" to "android.permission.health.READ_HEART_RATE_VARIABILITY",
                        "Steps" to "android.permission.health.READ_STEPS",
                        "Sleep" to "android.permission.health.READ_SLEEP",
                        "Active Calories" to "android.permission.health.READ_ACTIVE_CALORIES_BURNED",
                        "Blood Oxygen" to "android.permission.health.READ_OXYGEN_SATURATION",
                        "Weight (Read)" to "android.permission.health.READ_WEIGHT",
                        "Weight (Write)" to "android.permission.health.WRITE_WEIGHT",
                        "Height (Read)" to "android.permission.health.READ_HEIGHT",
                        "Height (Write)" to "android.permission.health.WRITE_HEIGHT"
                    )

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(permissionsList) { (title, permKey) ->
                            val isGranted = uiState.grantedPermissions.contains(permKey)
                            Surface(
                                color = CardSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (isGranted) VitalTealPrimary else TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = title,
                                        fontSize = 14.sp,
                                        fontWeight = if (isGranted) FontWeight.Medium else FontWeight.Normal,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onDone,
                        shape = BioTraceTokens.PillShape,
                        border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.close), color = TextPrimary)
                    }
                }
            }
        }
    }
}
