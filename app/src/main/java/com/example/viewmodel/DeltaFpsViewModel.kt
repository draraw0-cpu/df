package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DeltaAiRepository
import com.example.data.DeviceTelemetry
import com.example.data.DeviceTelemetryReader
import com.example.data.GroundingSource
import com.example.data.ImageExportHelper
import com.example.data.PreferencesRepository
import com.example.data.StudioAspect
import com.example.data.StudioResolution
import com.example.data.UserOptimizerPrefs
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "DeltaFpsViewModel"

sealed interface DiagnosisUiState {
    data object Idle : DiagnosisUiState
    data object Loading : DiagnosisUiState
    data class Streaming(val text: String) : DiagnosisUiState
    data class Success(
        val text: String,
        val sources: List<GroundingSource>,
        val usedFallback: Boolean
    ) : DiagnosisUiState
    data class Error(val message: String) : DiagnosisUiState
}

sealed interface ScreenshotUiState {
    data object Idle : ScreenshotUiState
    data object Loading : ScreenshotUiState
    data class Streaming(val text: String) : ScreenshotUiState
    data class Success(val text: String) : ScreenshotUiState
    data class Error(val message: String) : ScreenshotUiState
}

data class ChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val sources: List<GroundingSource> = emptyList(),
    val isStreaming: Boolean = false
)

enum class StudioMode(val label: String) {
    WALLPAPER("Hình Nền Chiến Thuật"),
    FPS_CARD("Thẻ Cấu Hình 60 FPS")
}

sealed interface StudioImageUiState {
    data object Idle : StudioImageUiState
    data class Loading(val resolution: StudioResolution) : StudioImageUiState
    data class Success(
        val bitmap: Bitmap,
        val resolution: StudioResolution,
        val aspect: StudioAspect,
        val promptUsed: String,
        val savedMessage: String? = null
    ) : StudioImageUiState
    data class Error(val message: String) : StudioImageUiState
}

data class OptimizationStep(
    val id: String,
    val title: String,
    val description: String,
    val impactTag: String,
    val isSafe100: Boolean = true
)

class DeltaFpsViewModel(application: Application) : AndroidViewModel(application) {

    private val telemetryReader = DeviceTelemetryReader(application)
    private val prefsRepo = PreferencesRepository(application)
    private val aiRepo = DeltaAiRepository()
    private val exportHelper = ImageExportHelper(application)

    private val _telemetry = MutableStateFlow(telemetryReader.readSnapshot())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    val prefs: StateFlow<UserOptimizerPrefs> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserOptimizerPrefs()
    )

    private val _diagnosisState = MutableStateFlow<DiagnosisUiState>(DiagnosisUiState.Idle)
    val diagnosisState: StateFlow<DiagnosisUiState> = _diagnosisState.asStateFlow()

    private val _screenshotState = MutableStateFlow<ScreenshotUiState>(ScreenshotUiState.Idle)
    val screenshotState: StateFlow<ScreenshotUiState> = _screenshotState.asStateFlow()

    private val _selectedScreenshot = MutableStateFlow<Bitmap?>(null)
    val selectedScreenshot: StateFlow<Bitmap?> = _selectedScreenshot.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _isChatBusy = MutableStateFlow(false)
    val isChatBusy: StateFlow<Boolean> = _isChatBusy.asStateFlow()

    private val chatHistory = mutableListOf<Content>()
    private var nextMessageId = 1L

    private val _studioMode = MutableStateFlow(StudioMode.WALLPAPER)
    val studioMode: StateFlow<StudioMode> = _studioMode.asStateFlow()

    private val _studioResolution = MutableStateFlow(StudioResolution.RES_2K)
    val studioResolution: StateFlow<StudioResolution> = _studioResolution.asStateFlow()

    private val _studioAspect = MutableStateFlow(StudioAspect.PORTRAIT_9_16)
    val studioAspect: StateFlow<StudioAspect> = _studioAspect.asStateFlow()

    private val _studioState = MutableStateFlow<StudioImageUiState>(StudioImageUiState.Idle)
    val studioState: StateFlow<StudioImageUiState> = _studioState.asStateFlow()

    val checklistItems: List<OptimizationStep> = listOf(
        OptimizationStep(
            id = "step_smooth_graphics",
            title = "Hạ Đồ họa về Mượt (Smooth) trước khi chỉnh FPS",
            description = "Trên bản Garena, để Đồ họa HD/Cực cao sẽ ẩn hoặc khóa mức 60 FPS về 25–30 FPS. Hãy đổi sang Mượt rồi mở lại mục Khung hình.",
            impactTag = "+25~35 FPS"
        ),
        OptimizationStep(
            id = "step_disable_effects",
            title = "Tắt Khử răng cưa, Bóng đổ và Làm mờ chuyển động",
            description = "Các hiệu ứng hậu kỳ tạo tải GPU giả khiến engine Garena tự hạ giới hạn khung hình khi giao tranh đông người.",
            impactTag = "Ổn định 60 FPS"
        ),
        OptimizationStep(
            id = "step_disable_power_save",
            title = "Tắt hoàn toàn Tiết kiệm pin & Tối ưu pin nền",
            description = "Chế độ Tiết kiệm pin Android ép xung CPU/GPU xuống ngưỡng tối thiểu, gây khóa cứng 25 FPS.",
            impactTag = "Gỡ khóa xung"
        ),
        OptimizationStep(
            id = "step_refresh_rate",
            title = "Ép tần số quét màn hình lên 90Hz / 120Hz cố định",
            description = "Tắt tần số quét thích ứng (Dynamic) để hệ thống không tự hạ cửa sổ game về 60Hz hoặc 30Hz/25Hz.",
            impactTag = "Khớp nhịp hình"
        ),
        OptimizationStep(
            id = "step_game_turbo",
            title = "Bật chế độ Hiệu suất cao trong Game Space / Game Turbo",
            description = "Thêm Delta Force Garena vào trình tăng tốc game của hãng máy (Xiaomi/Samsung/OPPO/Vivo) và bật ưu tiên GPU.",
            impactTag = "Ưu tiên GPU"
        ),
        OptimizationStep(
            id = "step_thermal_cool",
            title = "Giữ nhiệt độ pin dưới 39°C & không vừa sạc vừa chơi",
            description = "Khi máy nóng trên 40°C, Android kích hoạt Thermal Throttling khóa FPS đột ngột về 25 FPS.",
            impactTag = "Chống tụt FPS"
        )
    )

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                _telemetry.value = telemetryReader.readSnapshot()
            }
        }
    }

    fun refreshTelemetry() {
        _telemetry.value = telemetryReader.readSnapshot()
    }

    fun getDeltaForceLaunchIntent() = telemetryReader.getDeltaForceLaunchIntent()

    fun toggleChecklistItem(itemId: String) {
        viewModelScope.launch {
            prefsRepo.toggleChecklistItem(itemId)
        }
    }

    fun resetChecklist() {
        viewModelScope.launch {
            prefsRepo.resetChecklist()
        }
    }

    fun updateCustomDeviceProfile(profile: String) {
        viewModelScope.launch {
            prefsRepo.setCustomDeviceProfile(profile)
        }
    }

    fun setUseGoogleSearch(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setUseGoogleSearch(enabled)
        }
    }

    fun setUseHighThinking(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setUseHighThinking(enabled)
        }
    }

    fun runUnlockDiagnosis() {
        val currentTelemetry = telemetryReader.readSnapshot()
        _telemetry.value = currentTelemetry
        val currentPrefs = prefs.value

        viewModelScope.launch {
            _diagnosisState.value = DiagnosisUiState.Loading
            try {
                val result = aiRepo.streamUnlockDiagnosis(
                    telemetry = currentTelemetry,
                    customDeviceNote = currentPrefs.customDeviceProfile,
                    useSearch = currentPrefs.useGoogleSearch,
                    useHighThinking = currentPrefs.useHighThinking,
                    onChunk = { accumulated ->
                        _diagnosisState.value = DiagnosisUiState.Streaming(accumulated)
                    }
                )
                if (result.text.isNotBlank()) {
                    _diagnosisState.value = DiagnosisUiState.Success(
                        text = result.text,
                        sources = result.sources,
                        usedFallback = result.usedFallback
                    )
                } else {
                    _diagnosisState.value = DiagnosisUiState.Error(
                        "AI không trả về nội dung chẩn đoán. Vui lòng thử lại."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Unlock diagnosis timed out", e)
                _diagnosisState.value = DiagnosisUiState.Error(
                    "Quá thời gian phản hồi từ AI. Hãy thử lại hoặc tạm tắt Tư Duy Sâu để nhận kết quả nhanh hơn."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unlock diagnosis failed", e)
                _diagnosisState.value = DiagnosisUiState.Error(
                    e.localizedMessage ?: "Không thể kết nối AI chẩn đoán lúc này."
                )
            }
        }
    }

    fun analyzeSettingsScreenshot(bitmap: Bitmap) {
        _selectedScreenshot.value = bitmap
        val currentTelemetry = _telemetry.value
        val customNote = prefs.value.customDeviceProfile

        viewModelScope.launch {
            _screenshotState.value = ScreenshotUiState.Loading
            try {
                val result = aiRepo.streamScreenshotAnalysis(
                    bitmap = bitmap,
                    telemetry = currentTelemetry,
                    customDeviceNote = customNote,
                    onChunk = { accumulated ->
                        _screenshotState.value = ScreenshotUiState.Streaming(accumulated)
                    }
                )
                if (result.text.isNotBlank()) {
                    _screenshotState.value = ScreenshotUiState.Success(result.text)
                } else {
                    _screenshotState.value = ScreenshotUiState.Error(
                        "Không đọc được nội dung cài đặt từ ảnh. Hãy chọn ảnh rõ nét hơn."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Screenshot analysis timed out", e)
                _screenshotState.value = ScreenshotUiState.Error(
                    "Phân tích ảnh bị quá thời gian. Vui lòng thử lại."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Screenshot analysis failed", e)
                _screenshotState.value = ScreenshotUiState.Error(
                    e.localizedMessage ?: "Lỗi khi phân tích ảnh cài đặt game."
                )
            }
        }
    }

    fun sendChatMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _isChatBusy.value) return

        val currentTelemetry = _telemetry.value
        val currentPrefs = prefs.value
        val userMsgId = nextMessageId++
        val assistantMsgId = nextMessageId++

        _chatError.value = null
        _isChatBusy.value = true
        _chatMessages.value = _chatMessages.value + listOf(
            ChatMessage(id = userMsgId, isUser = true, text = prompt),
            ChatMessage(id = assistantMsgId, isUser = false, text = "", isStreaming = true)
        )

        viewModelScope.launch {
            try {
                val result = aiRepo.streamChatTurn(
                    history = chatHistory.toList(),
                    userMessage = prompt,
                    telemetry = currentTelemetry,
                    useSearch = currentPrefs.useGoogleSearch,
                    useHighThinking = currentPrefs.useHighThinking,
                    onChunk = { accumulated ->
                        _chatMessages.value = _chatMessages.value.map { msg ->
                            if (msg.id == assistantMsgId) {
                                msg.copy(text = accumulated, isStreaming = true)
                            } else {
                                msg
                            }
                        }
                    }
                )

                if (result.text.isNotBlank()) {
                    chatHistory.add(content("user") { text(prompt) })
                    chatHistory.add(content("model") { text(result.text) })
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == assistantMsgId) {
                            msg.copy(
                                text = result.text,
                                sources = result.sources,
                                isStreaming = false
                            )
                        } else {
                            msg
                        }
                    }
                } else {
                    removeStreamingPlaceholder(assistantMsgId)
                    _chatError.value = "AI trả về phản hồi trống. Vui lòng thử lại."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat request timed out", e)
                removeStreamingPlaceholder(assistantMsgId)
                _chatError.value = "Kết nối AI bị quá thời gian. Vui lòng gửi lại."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat request failed", e)
                removeStreamingPlaceholder(assistantMsgId)
                _chatError.value = e.localizedMessage ?: "Không thể gửi tin nhắn tới AI."
            } finally {
                _isChatBusy.value = false
            }
        }
    }

    private fun removeStreamingPlaceholder(assistantMsgId: Long) {
        _chatMessages.value = _chatMessages.value.filterNot { it.id == assistantMsgId }
    }

    fun clearChat() {
        if (_isChatBusy.value) return
        chatHistory.clear()
        _chatMessages.value = emptyList()
        _chatError.value = null
    }

    fun setStudioMode(mode: StudioMode) {
        _studioMode.value = mode
        if (mode == StudioMode.FPS_CARD) {
            _studioAspect.value = StudioAspect.SQUARE_1_1
        } else if (_studioAspect.value == StudioAspect.SQUARE_1_1) {
            _studioAspect.value = StudioAspect.PORTRAIT_9_16
        }
    }

    fun setStudioResolution(resolution: StudioResolution) {
        _studioResolution.value = resolution
    }

    fun setStudioAspect(aspect: StudioAspect) {
        _studioAspect.value = aspect
    }

    fun generateStudioArtwork(userPrompt: String) {
        val mode = _studioMode.value
        val resolution = _studioResolution.value
        val aspect = _studioAspect.value
        val currentTelemetry = _telemetry.value
        val customDevice = prefs.value.customDeviceProfile.ifBlank {
            "${currentTelemetry.deviceName} • ${currentTelemetry.socModel}"
        }

        val finalPrompt = when (mode) {
            StudioMode.WALLPAPER -> {
                val themeDetail = userPrompt.trim().ifBlank {
                    "Elite tactical special forces operator in stealth night-vision gear during an urban extraction mission at dusk, glowing cyber emerald tactical HUD visor reflections, cinematic lighting, ultra sharp military sci-fi realism"
                }
                "Ultra-detailed tactical military shooter smartphone wallpaper inspired by Delta Force atmosphere: $themeDetail. Dark obsidian slate atmosphere with crisp cyber emerald (#00E676) and signal amber (#FFB300) optical highlights, dramatic depth of field, studio-grade rendering, no watermarks."
            }
            StudioMode.FPS_CARD -> {
                val extraStyle = userPrompt.trim().ifBlank {
                    "Sleek futuristic esports hardware benchmark poster card"
                }
                "High-precision dark tactical esports configuration showcase card design: $extraStyle. Clean glowing cyber emerald HUD badge reading '60 FPS UNLOCKED' and subtle 'DELTA GARENA' tactical telemetry framing for device '$customDevice', metallic smoked titanium carbon-fiber backdrop, emerald radar rings and speedometer arc, razor-sharp typography, premium dark gaming UI poster."
            }
        }

        viewModelScope.launch {
            _studioState.value = StudioImageUiState.Loading(resolution)
            try {
                val bitmap = aiRepo.generateStudioImage(
                    prompt = finalPrompt,
                    resolution = resolution,
                    aspect = aspect
                )
                _studioState.value = StudioImageUiState.Success(
                    bitmap = bitmap,
                    resolution = resolution,
                    aspect = aspect,
                    promptUsed = userPrompt.ifBlank { mode.label }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _studioState.value = StudioImageUiState.Error(
                    "Quá thời gian tạo ảnh (${resolution.label}) sau 60 giây. Hãy thử lại hoặc chọn mức 1K/2K."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _studioState.value = StudioImageUiState.Error(
                    e.localizedMessage ?: "Không thể tạo ảnh lúc này. Vui lòng kiểm tra kết nối hoặc hạn mức Firebase."
                )
            }
        }
    }

    fun saveCurrentStudioImage() {
        val current = _studioState.value as? StudioImageUiState.Success ?: return
        viewModelScope.launch {
            val label = "${current.resolution.label}_${_studioMode.value.name}"
            val result = exportHelper.saveBitmapToGallery(current.bitmap, label)
            _studioState.value = result.fold(
                onSuccess = { path ->
                    current.copy(savedMessage = "Đã lưu vào Thư viện: $path")
                },
                onFailure = { err ->
                    current.copy(savedMessage = "Lỗi lưu ảnh: ${err.localizedMessage ?: "Không xác định"}")
                }
            )
        }
    }

    fun prepareShareUri(onReady: (Uri) -> Unit, onError: (String) -> Unit) {
        val current = _studioState.value as? StudioImageUiState.Success ?: return
        viewModelScope.launch {
            exportHelper.createShareUri(current.bitmap).fold(
                onSuccess = onReady,
                onFailure = { err -> onError(err.localizedMessage ?: "Không thể chuẩn bị ảnh chia sẻ.") }
            )
        }
    }
}
