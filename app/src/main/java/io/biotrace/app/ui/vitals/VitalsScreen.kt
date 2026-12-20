package io.biotrace.app.ui.vitals

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.biotrace.app.data.healthconnect.HealthConnectAvailability
import io.biotrace.app.data.healthconnect.HealthConnectManager
import io.biotrace.app.domain.model.ContinuousHeartRateHeroData
import io.biotrace.app.domain.model.HealthOverview
import io.biotrace.app.domain.model.VitalMetricType
import io.biotrace.app.domain.model.VitalSummaryCardModel
import io.biotrace.app.ui.theme.BioTraceTokens
import io.biotrace.app.ui.theme.appBackgroundGradient
import io.biotrace.app.ui.theme.CardBorder
import io.biotrace.app.ui.theme.CardSurface
import io.biotrace.app.ui.theme.CobaltBluePrimary
import io.biotrace.app.ui.theme.CobaltBlueSoftTint
import io.biotrace.app.ui.theme.CoralAlertPrimary
import io.biotrace.app.ui.theme.DividerSubtle
import io.biotrace.app.ui.theme.HeartRateRedPrimary
import io.biotrace.app.ui.theme.HeartRateRedSoftTint
import io.biotrace.app.ui.theme.IndigoSleepPrimary
import io.biotrace.app.ui.theme.IndigoSleepSoftTint
import io.biotrace.app.ui.theme.InnerWellSurface
import io.biotrace.app.ui.theme.NumericFontFeature
import io.biotrace.app.ui.theme.SleepDeepColor
import io.biotrace.app.ui.theme.SleepLightColor
import io.biotrace.app.ui.theme.SleepRemColor
import io.biotrace.app.ui.theme.SolarAmberPrimary
import io.biotrace.app.ui.theme.SolarAmberSoftTint
import io.biotrace.app.ui.theme.TextMuted
import io.biotrace.app.ui.theme.TextPrimary
import io.biotrace.app.ui.theme.TextSecondary
import io.biotrace.app.ui.theme.TextWhite
import io.biotrace.app.ui.theme.VitalMintAccent
import io.biotrace.app.ui.theme.VitalMintSoft
import io.biotrace.app.ui.theme.VitalTealPrimary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VitalsScreen(
    onNavigateToDetail: (VitalMetricType) -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToPermissions: () -> Unit = {},
    viewModel: VitalsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.checkStatusAndRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val healthConnectPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) {
        viewModel.checkStatusAndRefresh()
    }

    val bodyWritePermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) {
        viewModel.onBodyWritePermissionResult()
    }

    LaunchedEffect(uiState.requestBodyWritePermission) {
        if (uiState.requestBodyWritePermission) {
            bodyWritePermissionLauncher.launch(HealthConnectManager(context).bodyWritePermissions)
        }
    }

    if (uiState.showEditBodyDialog) {
        EditBodyMetricsDialog(
            initialWeightKg = uiState.latestWeightKg,
            initialHeightCm = uiState.latestHeightCm,
            isSaving = uiState.isSavingBodyMetrics,
            errorMessage = uiState.bodyMetricsError,
            onDismiss = { viewModel.dismissEditBodyDialog() },
            onSave = { weightKg, heightCm -> viewModel.saveBodyMetrics(weightKg, heightCm) }
        )
    }

    val cardByType = uiState.cards.associateBy { it.metricType }
    val stepsCard = cardByType[VitalMetricType.STEPS]
    val sleepCard = cardByType[VitalMetricType.SLEEP]
    val caloriesCard = cardByType[VitalMetricType.CALORIES_DISTANCE]
    val spo2Card = cardByType[VitalMetricType.SPO2]
    val rhrCard = cardByType[VitalMetricType.RESTING_HEART_RATE]
    val bodyCard = cardByType[VitalMetricType.BODY_METRICS]

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.appBackgroundGradient()
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refreshDashboard() },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 6.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Minimal Brand Header
                item {
                    VitalSyncHeader(
                        lastSyncTime = uiState.lastSyncTime,
                        hasPermissions = uiState.hasHealthConnectPermissions,
                        onSyncBadgeClick = {
                            if (!uiState.hasHealthConnectPermissions) {
                                onNavigateToPermissions()
                            } else {
                                viewModel.refreshDashboard()
                            }
                        },
                        onSettingsClick = onNavigateToSettings
                    )
                }

                // 2. Health Connect Banner (only when missing permissions or unavailable)
                if (uiState.availability != HealthConnectAvailability.AVAILABLE || !uiState.hasHealthConnectPermissions) {
                    item {
                        HealthConnectPromptCard(
                            availability = uiState.availability,
                            onRequestPermissions = {
                                val manager = HealthConnectManager(context)
                                healthConnectPermissionLauncher.launch(manager.requiredPermissions)
                            },
                            onInstall = {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("market://details?id=com.google.android.apps.healthdata")
                                )
                                context.startActivity(intent)
                            }
                        )
                    }
                }

                // 3. Health Overview Card (AI summary above Heart Rate)
                item {
                    HealthOverviewCard(
                        overview = uiState.healthOverview,
                        isLoading = uiState.isLoadingOverview,
                        isGeminiConfigured = uiState.isGeminiConfigured,
                        hasHealthData = uiState.hasHealthDataForOverview,
                        errorMessage = uiState.overviewError,
                        onRefresh = { viewModel.refreshHealthOverview() },
                        onOpenSettings = onNavigateToSettings
                    )
                }

                // 4. Heart Rate Hero Card
                item {
                    HeartRateHeroCard(
                        heroData = uiState.heroHeartRate,
                        rhrFallback = rhrCard?.primaryValue?.toIntOrNull(),
                        onClick = { onNavigateToDetail(VitalMetricType.HEART_RATE) }
                    )
                }

                // 4. Row 1: Sleep + Steps
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SleepMetricCard(
                            sleepSplit = uiState.sleepSplit,
                            sleepCard = sleepCard,
                            onClick = { onNavigateToDetail(VitalMetricType.SLEEP) },
                            modifier = Modifier.weight(1f)
                        )
                        StepsMetricCard(
                            card = stepsCard,
                            onClick = { onNavigateToDetail(VitalMetricType.STEPS) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 5. Row 2: HRV + SpO2
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HrvMetricCard(
                            hrv = uiState.hrvSparkline,
                            onClick = { onNavigateToDetail(VitalMetricType.RESTING_HEART_RATE) },
                            modifier = Modifier.weight(1f)
                        )
                        SimpleMetricCard(
                            title = "Blood Oxygen",
                            value = spo2Card?.primaryValue ?: "--",
                            unit = if (spo2Card?.primaryValue?.contains("%") == true) "" else "%",
                            subtitle = spo2Card?.secondaryText?.takeIf { it != "No readings logged" },
                            icon = Icons.Default.Air,
                            accentColor = CobaltBluePrimary,
                            tintColor = CobaltBlueSoftTint,
                            onClick = { onNavigateToDetail(VitalMetricType.SPO2) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 6. Row 3: Calories + Weight
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SimpleMetricCard(
                            title = "Calories",
                            value = caloriesCard?.primaryValue ?: "--",
                            unit = "kcal",
                            subtitle = caloriesCard?.secondaryText?.takeIf { it != "0.00 km" },
                            icon = Icons.Default.LocalFireDepartment,
                            accentColor = SolarAmberPrimary,
                            tintColor = SolarAmberSoftTint,
                            onClick = { onNavigateToDetail(VitalMetricType.CALORIES_DISTANCE) },
                            modifier = Modifier.weight(1f)
                        )
                        SimpleMetricCard(
                            title = "Weight",
                            value = bodyCard?.primaryValue ?: "--",
                            unit = "kg",
                            subtitle = bodyCard?.badgeText?.takeIf { it != "NO DATA" },
                            icon = Icons.Default.Scale,
                            accentColor = VitalTealPrimary,
                            tintColor = VitalMintSoft,
                            onClick = { onNavigateToDetail(VitalMetricType.BODY_METRICS) },
                            onEditClick = { viewModel.openEditBodyDialog() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VitalSyncHeader(
    lastSyncTime: Instant?,
    hasPermissions: Boolean,
    onSyncBadgeClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "VitalSync",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = TextWhite,
            letterSpacing = (-0.6).sp
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val pillText = when {
                !hasPermissions -> "Connect"
                lastSyncTime != null -> {
                    val time = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
                        .format(lastSyncTime.atZone(ZoneId.systemDefault()))
                    time
                }
                else -> "Health Connect"
            }

            Surface(
                color = if (hasPermissions) VitalMintSoft else SolarAmberSoftTint,
                shape = BioTraceTokens.PillShape,
                modifier = Modifier.clickable(onClick = onSyncBadgeClick)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (hasPermissions) VitalMintAccent else SolarAmberPrimary)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = pillText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasPermissions) VitalTealPrimary else SolarAmberPrimary
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CardSurface)
                    .clickable(onClick = onSettingsClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun HealthConnectPromptCard(
    availability: HealthConnectAvailability,
    onRequestPermissions: () -> Unit,
    onInstall: () -> Unit
) {
    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Health Connect",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Text(
                    text = when (availability) {
                        HealthConnectAvailability.NOT_INSTALLED -> "Install to sync"
                        HealthConnectAvailability.NOT_SUPPORTED -> "Not supported"
                        HealthConnectAvailability.AVAILABLE -> "Permission needed"
                    },
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }

            if (availability != HealthConnectAvailability.NOT_SUPPORTED) {
                Button(
                    onClick = if (availability == HealthConnectAvailability.NOT_INSTALLED) onInstall else onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VitalTealPrimary,
                        contentColor = TextWhite
                    ),
                    shape = BioTraceTokens.PillShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (availability == HealthConnectAvailability.NOT_INSTALLED) "Install" else "Allow",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun HealthOverviewCard(
    overview: HealthOverview?,
    isLoading: Boolean,
    isGeminiConfigured: Boolean,
    hasHealthData: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(VitalMintSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = VitalTealPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Health Overview",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (overview != null && overview.statusLabel.isNotBlank()) {
                        Surface(
                            color = VitalMintSoft,
                            shape = BioTraceTokens.PillShape
                        ) {
                            Text(
                                text = overview.statusLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VitalTealPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (isGeminiConfigured && hasHealthData) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(InnerWellSurface)
                                .clickable(enabled = !isLoading, onClick = onRefresh),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = VitalTealPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Health Overview",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when {
                !isGeminiConfigured && overview == null -> {
                    Text(
                        text = "Add your Gemini API key in Settings to generate a short overview of your Health Connect data.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onOpenSettings,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VitalTealPrimary,
                            contentColor = TextWhite
                        ),
                        shape = BioTraceTokens.PillShape,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Configure Key",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                !hasHealthData && overview == null -> {
                    Text(
                        text = "Sync Health Connect data to generate a short health overview.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = TextSecondary
                    )
                }

                isLoading && overview == null -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = VitalTealPrimary
                        )
                        Text(
                            text = "Summarizing your Health Connect vitals...",
                            fontSize = 13.sp,
                            color = TextSecondary
                        )
                    }
                }

                errorMessage != null && overview == null -> {
                    Text(
                        text = errorMessage,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = CoralAlertPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onRefresh,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Retry",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VitalTealPrimary
                        )
                    }
                }

                overview != null -> {
                    Text(
                        text = overview.summary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = TextPrimary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val updatedLabel = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
                        .format(overview.generatedAt.atZone(ZoneId.systemDefault()))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Updated $updatedLabel · AI summary, not medical advice",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Refresh failed: $errorMessage",
                            fontSize = 11.sp,
                            color = CoralAlertPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeartRateHeroCard(
    heroData: ContinuousHeartRateHeroData,
    rhrFallback: Int?,
    onClick: () -> Unit
) {
    val bpmText = heroData.latestBpm?.toString() ?: "--"
    val rhr = heroData.restingHrBpm ?: rhrFallback

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(HeartRateRedSoftTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = HeartRateRedPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Heart Rate",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                }

                if (rhr != null) {
                    Surface(
                        color = InnerWellSurface,
                        shape = BioTraceTokens.PillShape
                    ) {
                        Text(
                            text = "RHR $rhr bpm",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = bpmText,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        letterSpacing = (-1).sp,
                        style = TextStyle(fontFeatureSettings = NumericFontFeature)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "bpm",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 7.dp)
                    )
                }

                if (heroData.dailyMinBpm != null && heroData.dailyMaxBpm != null) {
                    Text(
                        text = "${heroData.dailyMinBpm}–${heroData.dailyMaxBpm} bpm",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted,
                        modifier = Modifier.padding(bottom = 7.dp)
                    )
                }
            }

            if (heroData.samples.size >= 2) {
                Spacer(modifier = Modifier.height(14.dp))
                HeartRateMiniChart(
                    values = heroData.samples.map { it.value },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                )
            }
        }
    }
}

@Composable
private fun HeartRateMiniChart(
    values: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 1f
        val span = (max - min).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1)
        val padY = 6.dp.toPx()
        val usableH = (size.height - padY * 2).coerceAtLeast(1f)

        val points = values.mapIndexed { index, v ->
            val x = index * stepX
            val y = padY + usableH * (1f - (v - min) / span)
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val curr = points[i]
                val midX = (prev.x + curr.x) / 2f
                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    VitalMintAccent.copy(alpha = 0.22f),
                    VitalMintAccent.copy(alpha = 0.0f)
                )
            )
        )

        drawPath(
            path = linePath,
            color = VitalTealPrimary,
            style = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        val last = points.last()
        drawCircle(
            color = VitalMintAccent,
            radius = 4.dp.toPx(),
            center = last
        )
    }
}

@Composable
private fun SleepMetricCard(
    sleepSplit: DashboardSleepSplit,
    sleepCard: VitalSummaryCardModel?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayValue = when {
        sleepSplit.durationFormatted != "--" -> sleepSplit.durationFormatted
        !sleepCard?.badgeText.isNullOrBlank() && sleepCard?.badgeText != "No Session" -> sleepCard!!.badgeText!!
        else -> "--"
    }

    MetricCardShell(
        title = "Sleep",
        icon = Icons.Default.Nightlight,
        accentColor = IndigoSleepPrimary,
        tintColor = IndigoSleepSoftTint,
        onClick = onClick,
        modifier = modifier
    ) {
        Text(
            text = displayValue,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (sleepSplit.totalMinutes > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(BioTraceTokens.PillShape)
                    .background(InnerWellSurface),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (sleepSplit.deepPercentage > 0) {
                    Box(
                        modifier = Modifier
                            .weight(sleepSplit.deepPercentage.toFloat())
                            .fillMaxHeight()
                            .background(SleepDeepColor)
                    )
                }
                if (sleepSplit.remPercentage > 0) {
                    Box(
                        modifier = Modifier
                            .weight(sleepSplit.remPercentage.toFloat())
                            .fillMaxHeight()
                            .background(SleepRemColor)
                    )
                }
                if (sleepSplit.lightPercentage > 0) {
                    Box(
                        modifier = Modifier
                            .weight(sleepSplit.lightPercentage.toFloat())
                            .fillMaxHeight()
                            .background(SleepLightColor)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(BioTraceTokens.PillShape)
                    .background(InnerWellSurface)
            )
        }
    }
}

@Composable
private fun StepsMetricCard(
    card: VitalSummaryCardModel?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val value = card?.primaryValue ?: "--"
    val progress = (card?.progress ?: 0f).coerceIn(0f, 1f)

    MetricCardShell(
        title = "Steps",
        icon = Icons.AutoMirrored.Filled.DirectionsWalk,
        accentColor = VitalTealPrimary,
        tintColor = VitalMintSoft,
        onClick = onClick,
        modifier = modifier
    ) {
        Text(
            text = value,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFeatureSettings = NumericFontFeature)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(BioTraceTokens.PillShape)
                .background(InnerWellSurface)
        ) {
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(BioTraceTokens.PillShape)
                        .background(VitalTealPrimary)
                )
            }
        }
    }
}

@Composable
private fun HrvMetricCard(
    hrv: DashboardHrvSparkline,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val valueText = hrv.latestHrvMs?.let { "${it.roundToInt()}" } ?: "--"

    MetricCardShell(
        title = "HRV",
        icon = Icons.Default.MonitorHeart,
        accentColor = VitalTealPrimary,
        tintColor = VitalMintSoft,
        onClick = onClick,
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = valueText,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                style = TextStyle(fontFeatureSettings = NumericFontFeature)
            )
            if (hrv.latestHrvMs != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "ms",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (hrv.points.size >= 2) {
            SparklineCanvas(
                points = hrv.points,
                color = VitalTealPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(DividerSubtle)
            )
        }
    }
}

@Composable
private fun SimpleMetricCard(
    title: String,
    value: String,
    unit: String,
    subtitle: String?,
    icon: ImageVector,
    accentColor: Color,
    tintColor: Color,
    onClick: () -> Unit,
    onEditClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    MetricCardShell(
        title = title,
        icon = icon,
        accentColor = accentColor,
        tintColor = tintColor,
        onClick = onClick,
        onEditClick = onEditClick,
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = NumericFontFeature)
            )
            if (unit.isNotBlank() && value != "--") {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = unit,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = subtitle ?: " ",
            fontSize = 11.sp,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MetricCardShell(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    tintColor: Color,
    onClick: () -> Unit,
    onEditClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, CardBorder),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(tintColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onEditClick != null) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onEditClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Weight & Height",
                            tint = TextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            content()
        }
    }
}

@Composable
private fun SparklineCanvas(
    points: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val min = points.minOrNull() ?: 0f
        val max = points.maxOrNull() ?: 1f
        val span = (max - min).coerceAtLeast(1f)
        val stepX = size.width / (points.size - 1)

        val path = Path()
        points.forEachIndexed { index, v ->
            val x = index * stepX
            val y = size.height * (1f - (v - min) / span)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
