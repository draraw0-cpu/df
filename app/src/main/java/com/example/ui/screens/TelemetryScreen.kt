package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DeviceTelemetry
import com.example.data.FpsLockIssue
import com.example.data.LockSeverity
import com.example.data.SystemActionType
import com.example.ui.components.FpsMotionComparator
import com.example.ui.components.ReadinessArcGauge
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalCard

@Composable
fun TelemetryScreen(
    telemetry: DeviceTelemetry,
    onRefresh: () -> Unit,
    onNavigateToOptimizer: () -> Unit,
    onLaunchDeltaForce: () -> Intent?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    fun openSystemAction(actionType: SystemActionType) {
        val intent = when (actionType) {
            SystemActionType.DISPLAY_SETTINGS -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            SystemActionType.BATTERY_SETTINGS -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            SystemActionType.DEVELOPER_OPTIONS -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            SystemActionType.LAUNCH_DELTA_FORCE -> onLaunchDeltaForce()
        }
        if (intent == null) {
            Toast.makeText(
                context,
                "Chưa tìm thấy Delta Force Garena trên thiết bị này.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(
                context,
                "Không thể mở mục cài đặt này trên thiết bị hiện tại.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Tactical Command Banner
            item {
                HeroTelemetryBanner(
                    telemetry = telemetry,
                    onRefresh = onRefresh,
                    onNavigateToOptimizer = onNavigateToOptimizer
                )
            }

            // 2x2 Real Hardware Metric Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryMetricCard(
                            icon = Icons.Default.Memory,
                            label = "CHIP XỬ LÝ (SoC)",
                            value = telemetry.socModel,
                            subtext = "${telemetry.cpuCores} nhân • ${telemetry.androidVersion}",
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMetricCard(
                            icon = Icons.Default.Speed,
                            label = "TẦN SỐ QUÉT",
                            value = "${telemetry.currentRefreshRateHz} Hz",
                            subtext = "Tối đa hỗ trợ ${telemetry.maxRefreshRateHz} Hz",
                            accent = if (telemetry.currentRefreshRateHz >= 90) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryMetricCard(
                            icon = Icons.Default.Thermostat,
                            label = "NHIỆT ĐỘ & PIN",
                            value = "${String.format("%.1f", telemetry.batteryTempCelsius)}°C",
                            subtext = "${telemetry.batteryPercent}% • ${telemetry.thermalStatusLabel}",
                            accent = if (telemetry.isThermalThrottling) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMetricCard(
                            icon = Icons.Default.Bolt,
                            label = "BỘ NHỚ RAM",
                            value = "${String.format("%.1f", telemetry.availableRamGb)} GB trống",
                            subtext = "Tổng ${String.format("%.1f", telemetry.totalRamGb)} GB RAM",
                            accent = if (telemetry.availableRamGb >= 2.2) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Live 25 FPS vs 60 FPS Motion Comparator
            item {
                FpsMotionComparator(maxRefreshRateHz = telemetry.maxRefreshRateHz)
            }

            // Detected FPS Lock Issues
            item {
                Text(
                    text = "NGUYÊN NHÂN KHÓA 25 FPS PHÁT HIỆN ĐƯỢC",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(telemetry.detectedIssues.size) { idx ->
                val issue = telemetry.detectedIssues[idx]
                IssueCard(
                    issue = issue,
                    onActionClick = { actionType -> openSystemAction(actionType) }
                )
            }

            // Quick Android System Deep Links + Launch Delta Force Garena
            item {
                QuickSystemShortcutsCard(
                    isGarenaInstalled = telemetry.isGarenaInstalled,
                    onAction = { openSystemAction(it) }
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun HeroTelemetryBanner(
    telemetry: DeviceTelemetry,
    onRefresh: () -> Unit,
    onNavigateToOptimizer: () -> Unit
) {
    TacticalCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_banner_1797436076072),
                contentDescription = "Ảnh nền chiến thuật DeltaFPS 60",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(MaterialTheme.shapes.large)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.45f)
                            )
                        )
                    )
            )

            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = "GARENA • 25 → 60 FPS",
                        accentColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                    )
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("refresh_telemetry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Đo lại thông số phần cứng",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = telemetry.deviceName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Ước tính sức mạnh phần cứng: ~${telemetry.estimatedCapableFps} FPS nặng",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Bị Garena khóa 25 FPS? Quét AI Tư Duy Sâu + Google Search để tìm cách mở khóa an toàn.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ReadinessArcGauge(score = telemetry.readinessScore)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onNavigateToOptimizer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("hero_go_optimizer_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "CHẨN ĐOÁN MỞ KHÓA 60 FPS NGAY",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    subtext: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    TacticalCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtext,
                style = MaterialTheme.typography.bodySmall,
                color = accent.copy(alpha = 0.9f),
                maxLines = 2
            )
        }
    }
}

@Composable
private fun IssueCard(
    issue: FpsLockIssue,
    onActionClick: (SystemActionType) -> Unit
) {
    val accent = when (issue.severity) {
        LockSeverity.CRITICAL -> MaterialTheme.colorScheme.error
        LockSeverity.WARNING -> MaterialTheme.colorScheme.secondary
        LockSeverity.INFO -> MaterialTheme.colorScheme.tertiary
    }
    val container = when (issue.severity) {
        LockSeverity.CRITICAL -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        LockSeverity.WARNING -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        LockSeverity.INFO -> MaterialTheme.colorScheme.surface
    }

    TacticalCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = 0.5f),
        containerColor = container
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = issue.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = issue.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (issue.actionLabel != null && issue.actionType != null) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onActionClick(issue.actionType) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("issue_action_${issue.id}"),
                    border = BorderStroke(1.dp, accent),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = issue.actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickSystemShortcutsCard(
    isGarenaInstalled: Boolean,
    onAction: (SystemActionType) -> Unit
) {
    TacticalCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "LỐI TẮT HỆ THỐNG ANDROID AN TOÀN",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ShortcutTile(
                    icon = Icons.Default.DisplaySettings,
                    label = "Tần số quét",
                    tag = "shortcut_display_settings",
                    onClick = { onAction(SystemActionType.DISPLAY_SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
                ShortcutTile(
                    icon = Icons.Default.BatteryChargingFull,
                    label = "Pin & Hiệu suất",
                    tag = "shortcut_battery_settings",
                    onClick = { onAction(SystemActionType.BATTERY_SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ShortcutTile(
                    icon = Icons.Default.DeveloperMode,
                    label = "Nhà phát triển",
                    tag = "shortcut_dev_options",
                    onClick = { onAction(SystemActionType.DEVELOPER_OPTIONS) },
                    modifier = Modifier.weight(1f)
                )
                ShortcutTile(
                    icon = Icons.Default.PlayCircle,
                    label = if (isGarenaInstalled) "Mở Delta Force" else "Delta Garena",
                    tag = "shortcut_launch_game",
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { onAction(SystemActionType.LAUNCH_DELTA_FORCE) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ShortcutTile(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.tertiary
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(54.dp)
            .testTag(tag),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
