package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.Display
import kotlin.math.roundToInt

enum class LockSeverity {
    CRITICAL,
    WARNING,
    INFO
}

enum class SystemActionType {
    DISPLAY_SETTINGS,
    BATTERY_SETTINGS,
    DEVELOPER_OPTIONS,
    LAUNCH_DELTA_FORCE
}

data class FpsLockIssue(
    val id: String,
    val title: String,
    val detail: String,
    val severity: LockSeverity,
    val actionLabel: String? = null,
    val actionType: SystemActionType? = null
)

data class DeviceTelemetry(
    val deviceName: String,
    val socModel: String,
    val androidVersion: String,
    val cpuCores: Int,
    val totalRamGb: Double,
    val availableRamGb: Double,
    val currentRefreshRateHz: Int,
    val maxRefreshRateHz: Int,
    val batteryTempCelsius: Float,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isPowerSaveMode: Boolean,
    val thermalStatusLabel: String,
    val isThermalThrottling: Boolean,
    val isGarenaInstalled: Boolean,
    val readinessScore: Int,
    val estimatedCapableFps: Int,
    val detectedIssues: List<FpsLockIssue>
)

class DeviceTelemetryReader(private val context: Context) {

    fun readSnapshot(): DeviceTelemetry {
        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        val deviceName = if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model"
        }

        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val soc = Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
            val socMfg = Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
            when {
                soc != null && socMfg != null -> "$socMfg $soc"
                soc != null -> soc
                else -> "${Build.HARDWARE.uppercase()} (${Build.BOARD})"
            }
        } else {
            "${Build.HARDWARE.uppercase()} (${Build.BOARD})"
        }

        val androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val cpuCores = Runtime.getRuntime().availableProcessors()

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availableRamGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)

        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val currentHz = display?.mode?.refreshRate?.roundToInt() ?: 60
        val maxHz = display?.supportedModes?.maxOfOrNull { it.refreshRate }?.roundToInt() ?: currentHz

        val batteryIntent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320
        val batteryTemp = tempTenths / 10f
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPercent = if (level >= 0 && scale > 0) (level * 100) / scale else 80
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isPowerSave = powerManager?.isPowerSaveMode == true

        var isThrottling = batteryTemp >= 40.0f
        val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            when (powerManager.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Mát mẻ (Ổn định)"
                PowerManager.THERMAL_STATUS_LIGHT -> "Ấm nhẹ (Bình thường)"
                PowerManager.THERMAL_STATUS_MODERATE -> {
                    isThrottling = true
                    "Nóng vừa (Bắt đầu giảm xung)"
                }
                PowerManager.THERMAL_STATUS_SEVERE,
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> {
                    isThrottling = true
                    "Quá nhiệt (Khóa 25-30 FPS)"
                }
                else -> "Ổn định"
            }
        } else {
            if (batteryTemp >= 40.0f) "Nóng cao (Dễ hạ FPS)" else "Ổn định"
        }

        val isGarenaInstalled = isPackageInstalled("com.garena.game.df") ||
            isPackageInstalled("com.proxima.dfm")

        val issues = mutableListOf<FpsLockIssue>()
        var score = 92

        if (isPowerSave) {
            score -= 28
            issues.add(
                FpsLockIssue(
                    id = "power_save",
                    title = "Đang bật Tiết kiệm pin Android",
                    detail = "Chế độ Tiết kiệm pin bóp xung CPU/GPU mạnh và thường ép game bắn súng xuống 25–30 FPS.",
                    severity = LockSeverity.CRITICAL,
                    actionLabel = "Tắt Tiết kiệm pin",
                    actionType = SystemActionType.BATTERY_SETTINGS
                )
            )
        }

        if (isThrottling || batteryTemp >= 39.5f) {
            score -= 22
            issues.add(
                FpsLockIssue(
                    id = "thermal_cap",
                    title = "Cảnh báo bóp xung nhiệt (${String.format("%.1f", batteryTemp)}°C)",
                    detail = "Khi nhiệt pin chạm ngưỡng 39–41°C, bộ điều tốc hệ thống tự khóa khung hình về 25 FPS để bảo vệ máy.",
                    severity = LockSeverity.CRITICAL
                )
            )
        }

        if (maxHz > currentHz) {
            score -= 12
            issues.add(
                FpsLockIssue(
                    id = "refresh_rate",
                    title = "Màn hình đang giới hạn ở ${currentHz}Hz (Hỗ trợ tối đa ${maxHz}Hz)",
                    detail = "Khóa màn hình ở tần số quét cao nhất giúp Delta Force Garena nhận diện đúng khung hình mục tiêu.",
                    severity = LockSeverity.WARNING,
                    actionLabel = "Mở Cài đặt Màn hình",
                    actionType = SystemActionType.DISPLAY_SETTINGS
                )
            )
        }

        if (availableRamGb < 2.2) {
            score -= 14
            issues.add(
                FpsLockIssue(
                    id = "low_ram",
                    title = "RAM trống còn thấp (${String.format("%.1f", availableRamGb)} GB)",
                    detail = "Nên đóng ứng dụng chạy nền trước khi vào trận để tránh giật khung hình và rơi về 25 FPS.",
                    severity = LockSeverity.WARNING
                )
            )
        }

        if (isCharging && batteryTemp >= 37.5f) {
            score -= 8
            issues.add(
                FpsLockIssue(
                    id = "charging_heat",
                    title = "Vừa sạc vừa chơi làm tăng nhiệt nhanh",
                    detail = "Nhiệt sạc kết hợp tải nặng khiến máy sớm kích hoạt giới hạn 25 FPS chỉ sau 5–10 phút.",
                    severity = LockSeverity.WARNING
                )
            )
        }

        // Core Delta Force Garena whitelist explanation when hardware is capable
        issues.add(
            FpsLockIssue(
                id = "garena_whitelist",
                title = "Khóa cấu hình Whitelist Garena (25 FPS Lock)",
                detail = "Nếu máy đủ sức chạy 60–65 FPS nhưng trong game vẫn chỉ hiện 25 FPS, nguyên nhân chính là chip $socModel chưa được mở khóa ở mức Đồ họa hiện tại. Hãy hạ Đồ họa về Mượt/Thấp hoặc dùng AI Chẩn Đoán bên dưới.",
                severity = LockSeverity.INFO
            )
        )

        val estimatedFps = when {
            totalRamGb >= 7.0 && cpuCores >= 8 -> 65
            totalRamGb >= 5.0 && cpuCores >= 8 -> 60
            totalRamGb >= 3.5 -> 50
            else -> 40
        }

        return DeviceTelemetry(
            deviceName = deviceName,
            socModel = socModel,
            androidVersion = androidVersion,
            cpuCores = cpuCores,
            totalRamGb = totalRamGb,
            availableRamGb = availableRamGb,
            currentRefreshRateHz = currentHz,
            maxRefreshRateHz = maxHz,
            batteryTempCelsius = batteryTemp,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            isPowerSaveMode = isPowerSave,
            thermalStatusLabel = thermalLabel,
            isThermalThrottling = isThrottling,
            isGarenaInstalled = isGarenaInstalled,
            readinessScore = score.coerceIn(25, 100),
            estimatedCapableFps = estimatedFps,
            detectedIssues = issues
        )
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getLaunchIntentForPackage(packageName) != null
        } catch (_: Exception) {
            false
        }
    }

    fun getDeltaForceLaunchIntent(): Intent? {
        return context.packageManager.getLaunchIntentForPackage("com.garena.game.df")
            ?: context.packageManager.getLaunchIntentForPackage("com.proxima.dfm")
    }
}
