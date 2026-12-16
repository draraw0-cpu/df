package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "DeltaAiRepository"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 32_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class GroundingSource(
    val title: String,
    val url: String
)

data class AiStreamResult(
    val text: String,
    val sources: List<GroundingSource>,
    val usedFallback: Boolean
)

enum class StudioResolution(val label: String, val detail: String, val sdkSize: ImageSize) {
    RES_1K("1K", "1024px • Nhanh", ImageSize.SIZE_1K),
    RES_2K("2K", "2048px • Sắc nét", ImageSize.SIZE_2K),
    RES_4K("4K", "4096px • Siêu nét", ImageSize.SIZE_4K)
}

enum class StudioAspect(val label: String, val sdkRatio: AspectRatio) {
    PORTRAIT_9_16("9:16 Dọc", AspectRatio.PORTRAIT_9x16),
    LANDSCAPE_16_9("16:9 Ngang", AspectRatio.LANDSCAPE_16x9),
    SQUARE_1_1("1:1 Thẻ FPS", AspectRatio.SQUARE_1x1)
}

class DeltaAiRepository {

    private val systemPrompt = content {
        text(
            """
            Bạn là kỹ sư tối ưu hiệu năng Android chuyên sâu về tựa game Delta Force Mobile (đặc biệt là phiên bản Garena tại Việt Nam / Đông Nam Á).
            Nhiệm vụ: Giải thích rõ ràng, thực tế, bằng tiếng Việt tự nhiên, vì sao máy có phần cứng khỏe (chịu được 60-65 FPS nặng) nhưng Delta Force Garena lại khóa cứng ở 25 FPS, và cung cấp các bước mở khóa lên 60 FPS AN TOÀN, KHÔNG KHÓA TÀI KHOẢN.
            Nguyên tắc bắt buộc:
            1. Luôn tách bạch rõ: (A) Cách an toàn 100% không cần Root / không rủi ro Anti-Cheat (như hạ Chất lượng Đồ họa về Mượt/Thấp để mở khóa nấc Khung hình Cao/Cực cao, tắt Khử răng cưa/Bóng đổ/Hiệu ứng nặng, tắt Tiết kiệm pin, ép tần số quét 90/120Hz, chỉnh Game Turbo / Game Space / Game Dashboard, kiểm soát nhiệt độ dưới 39°C, cập nhật bản vá Garena mới nhất).
            2. (B) Giải thích minh bạch về cơ chế Whitelist SoC của Garena và cảnh báo rõ rủi ro bị khóa tài khoản (ban) nếu dùng tool sửa file / mod APK / giả lập thiết bị trái phép.
            3. Trình bày gọn gàng, có tiêu đề mục rõ ràng, gạch đầu dòng dễ làm theo ngay trên điện thoại.
            """.trimIndent()
        )
    }

    // High Thinking + Google Search Grounding (no maxOutputTokens cap for High Thinking)
    private val deepSearchPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            tools = listOf(Tool.googleSearch()),
            systemInstruction = systemPrompt
        )
    }

    // Fast Google Search Grounding (LOW thinking)
    private val fastSearchPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            tools = listOf(Tool.googleSearch()),
            systemInstruction = systemPrompt
        )
    }

    // High Thinking without Search (no maxOutputTokens cap)
    private val deepThinkingOnlyModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = systemPrompt
        )
    }

    // General Multimodal / Fast primary model
    private val generalPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = systemPrompt
        )
    }

    // Automatic Flash-Lite fallback (with search)
    private val fallbackSearchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            tools = listOf(Tool.googleSearch()),
            systemInstruction = systemPrompt
        )
    }

    // Automatic Flash-Lite fallback (without search)
    private val fallbackGeneralModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemPrompt
        )
    }

    private fun selectModels(
        useSearch: Boolean,
        useHighThinking: Boolean
    ): Pair<GenerativeModel, GenerativeModel> {
        val primary = when {
            useSearch && useHighThinking -> deepSearchPrimaryModel
            useSearch && !useHighThinking -> fastSearchPrimaryModel
            !useSearch && useHighThinking -> deepThinkingOnlyModel
            else -> generalPrimaryModel
        }
        val fallback = if (useSearch) fallbackSearchModel else fallbackGeneralModel
        return primary to fallback
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, Boolean) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, false) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, true) }
    }

    suspend fun streamUnlockDiagnosis(
        telemetry: DeviceTelemetry,
        customDeviceNote: String,
        useSearch: Boolean,
        useHighThinking: Boolean,
        onChunk: (String) -> Unit
    ): AiStreamResult {
        val targetDevice = customDeviceNote.ifBlank {
            "${telemetry.deviceName} | Chip: ${telemetry.socModel} | RAM: ${String.format("%.1f", telemetry.totalRamGb)}GB (trống ${String.format("%.1f", telemetry.availableRamGb)}GB) | Màn hình: ${telemetry.currentRefreshRateHz}Hz/${telemetry.maxRefreshRateHz}Hz | Nhiệt pin: ${String.format("%.1f", telemetry.batteryTempCelsius)}°C | Tiết kiệm pin: ${if (telemetry.isPowerSaveMode) "ĐANG BẬT" else "Tắt"}"
        }

        val promptText = """
            Người chơi đang chơi Delta Force Mobile (Bản Garena) trên Android.
            Vấn đề thực tế: Game khóa cứng ở mức 25 FPS và không cho bật lên cao hơn dù máy có thể gánh tới ~65 FPS nặng!
            Thông số thiết bị cần chẩn đoán: $targetDevice

            Hãy thực hiện phân tích chi tiết:
            1. **Nguyên nhân cốt lõi khóa 25 FPS trên Bản Garena**: Giải thích cụ thể vì sao máy mạnh/chip này lại bị ghìm 25 FPS (whitelist thiết bị Garena, xung đột giữa mức Chất lượng Đồ họa Cao/HD với thanh chọn FPS, giới hạn tần số quét hệ thống, hay điều tốc nhiệt OEM).
            2. **Lộ trình mở khóa 60 FPS an toàn (Từng bước cụ thể)**:
               - Thứ tự thao tác chuẩn trong mục Cài đặt Đồ họa & Âm thanh của Delta Force Garena (chỉnh Đồ họa nào trước để mở nấc FPS 60/Cao/Cực cao).
               - Cài đặt hệ thống Android & Game Booster (Game Turbo / Game Space / Game Plugins / Tần số quét) dành riêng cho hãng máy này.
               - Cập nhật mới nhất từ Google Search (nếu bật tìm kiếm) về tình trạng Garena mở rộng danh sách thiết bị hỗ trợ 60 FPS.
            3. **Cảnh báo An toàn Anti-Cheat**: Phân biệt rõ thao tác an toàn tuyệt đối vs các tool bên thứ ba/sửa file config có nguy cơ khóa tài khoản Garena.
        """.trimIndent()

        val (primary, fallback) = selectModels(useSearch, useHighThinking)

        return runWithFallback(primary, fallback) { model, isFallback ->
            val buffer = StringBuilder()
            val sourcesMap = linkedMapOf<String, GroundingSource>()

            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
                val chunks = chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks
                chunks?.forEach { gc ->
                    val web = gc.web
                    val uri = web?.uri
                    val title = web?.title
                    if (!uri.isNullOrBlank()) {
                        sourcesMap[uri] = GroundingSource(
                            title = title?.takeIf { it.isNotBlank() } ?: uri,
                            url = uri
                        )
                    }
                }
            }

            AiStreamResult(
                text = buffer.toString(),
                sources = sourcesMap.values.toList(),
                usedFallback = isFallback
            )
        }
    }

    suspend fun streamScreenshotAnalysis(
        bitmap: Bitmap,
        telemetry: DeviceTelemetry,
        customDeviceNote: String,
        onChunk: (String) -> Unit
    ): AiStreamResult {
        val scaledBitmap = scaleDownIfNeeded(bitmap, maxDimension = 1280)
        val deviceInfo = customDeviceNote.ifBlank { "${telemetry.deviceName} (${telemetry.socModel})" }

        val input = content {
            image(scaledBitmap)
            text(
                """
                Đây là ảnh chụp màn hình cài đặt (hoặc màn hình game) Delta Force Mobile Bản Garena trên máy: $deviceInfo.
                Người dùng báo game đang bị khóa ở 25 FPS dù máy đủ sức gánh 65 FPS.
                Hãy soi kỹ từng tùy chọn hiển thị trong ảnh:
                1. Liệt kê các mục đang bật/chọn hiện tại có khả năng đang khóa hoặc ghìm FPS xuống 25 FPS.
                2. Chỉ rõ chính xác từng dòng cần đổi sang mức nào (ví dụ: Đồ họa -> Mượt/Chuẩn, Khung hình -> Cao/Cực cao, Khử răng cưa -> Tắt, v.v.).
                3. Nếu ô 60 FPS bị ẩn/xám trong ảnh, giải thích lý do và hướng xử lý an toàn nhất cho bản Garena.
                """.trimIndent()
            )
        }

        return runWithFallback(generalPrimaryModel, fallbackGeneralModel) { model, isFallback ->
            val buffer = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            AiStreamResult(
                text = buffer.toString(),
                sources = emptyList(),
                usedFallback = isFallback
            )
        }
    }

    suspend fun streamChatTurn(
        history: List<Content>,
        userMessage: String,
        telemetry: DeviceTelemetry,
        useSearch: Boolean,
        useHighThinking: Boolean,
        onChunk: (String) -> Unit
    ): AiStreamResult {
        val enrichedMessage = if (history.isEmpty()) {
            "[Ngữ cảnh máy người dùng: ${telemetry.deviceName}, Chip ${telemetry.socModel}, RAM ${String.format("%.1f", telemetry.totalRamGb)}GB, Màn ${telemetry.currentRefreshRateHz}Hz/${telemetry.maxRefreshRateHz}Hz, Nhiệt ${String.format("%.1f", telemetry.batteryTempCelsius)}°C, Delta Force Garena]\n\n$userMessage"
        } else {
            userMessage
        }

        val (primary, fallback) = selectModels(useSearch, useHighThinking)

        return runWithFallback(primary, fallback) { model, isFallback ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            val sourcesMap = linkedMapOf<String, GroundingSource>()

            chat.sendMessageStream(enrichedMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
                val chunks = chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks
                chunks?.forEach { gc ->
                    val web = gc.web
                    val uri = web?.uri
                    val title = web?.title
                    if (!uri.isNullOrBlank()) {
                        sourcesMap[uri] = GroundingSource(
                            title = title?.takeIf { it.isNotBlank() } ?: uri,
                            url = uri
                        )
                    }
                }
            }

            AiStreamResult(
                text = buffer.toString(),
                sources = sourcesMap.values.toList(),
                usedFallback = isFallback
            )
        }
    }

    suspend fun generateStudioImage(
        prompt: String,
        resolution: StudioResolution,
        aspect: StudioAspect
    ): Bitmap {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(aspect.sdkRatio)
                .setImageSize(resolution.sdkSize)
                .build()
        }

        val model = Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )

        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = model.generateContent(prompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image
                ?: throw IllegalStateException("Mô hình không trả về dữ liệu hình ảnh. Vui lòng thử lại với mô tả khác.")
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / maxOf(width, height).toFloat()
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
