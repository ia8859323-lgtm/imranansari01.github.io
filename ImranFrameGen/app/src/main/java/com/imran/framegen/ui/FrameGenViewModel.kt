package com.imran.framegen.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.imran.framegen.engine.ClipDurationCap
import com.imran.framegen.engine.DeviceStats
import com.imran.framegen.engine.InterpolationMode
import com.imran.framegen.engine.InterpolationProgress
import com.imran.framegen.engine.OutputResolution
import com.imran.framegen.engine.SavedClip
import com.imran.framegen.engine.VideoInterpolationEngine
import com.imran.framegen.engine.VideoMeta
import com.imran.framegen.util.DeviceMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class StudioTab { LAB, STUDIO, RECORD, MONITOR }

data class FrameGenUiState(
    val isHindi: Boolean = true,
    val activeTab: StudioTab = StudioTab.LAB,
    val selectedVideo: VideoMeta? = null,
    val mode: InterpolationMode = InterpolationMode.MOTION_COMP,
    val resolution: OutputResolution = OutputResolution.P720,
    val durationCap: ClipDurationCap = ClipDurationCap.SEC_10,
    val isProcessing: Boolean = false,
    val progress: InterpolationProgress = InterpolationProgress(),
    val lastOutputUri: Uri? = null,
    val savedClips: List<SavedClip> = emptyList(),
    val deviceStats: DeviceStats = DeviceStats(),
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val recordFps: Int = 60,
    val recordShortSide: Int = 720,
    val recordAudio: Boolean = false
)

class FrameGenViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = VideoInterpolationEngine(application)
    private val _state = MutableStateFlow(FrameGenUiState())
    val state: StateFlow<FrameGenUiState> = _state.asStateFlow()

    private var processJob: Job? = null

    init {
        refreshDeviceStats()
        refreshSavedClips()
    }

    fun toggleLang() {
        _state.update { it.copy(isHindi = !it.isHindi) }
    }

    fun selectTab(tab: StudioTab) {
        _state.update { it.copy(activeTab = tab) }
        if (tab == StudioTab.MONITOR) refreshDeviceStats()
        if (tab == StudioTab.RECORD) refreshSavedClips()
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null, isError = false) }
    }

    fun showMessage(msg: String, isError: Boolean = false) {
        _state.update { it.copy(statusMessage = msg, isError = isError) }
    }

    fun setMode(mode: InterpolationMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun setResolution(res: OutputResolution) {
        _state.update { it.copy(resolution = res) }
    }

    fun setDurationCap(cap: ClipDurationCap) {
        _state.update { it.copy(durationCap = cap) }
    }

    fun setRecordFps(fps: Int) {
        _state.update { it.copy(recordFps = fps) }
    }

    fun setRecordShortSide(shortSide: Int) {
        _state.update { it.copy(recordShortSide = shortSide) }
    }

    fun setRecordAudio(enabled: Boolean) {
        _state.update { it.copy(recordAudio = enabled) }
    }

    fun onVideoPicked(uri: Uri, jumpToStudio: Boolean = true) {
        viewModelScope.launch {
            val meta = withContext(Dispatchers.IO) { engine.inspectVideo(uri) }
            if (meta == null) {
                showMessage(
                    if (_state.value.isHindi) "यह वीडियो पढ़ा नहीं जा सका। कोई दूसरा MP4 वीडियो चुनें।"
                    else "Could not inspect this video. Pick another MP4 clip.",
                    isError = true
                )
            } else {
                _state.update {
                    it.copy(
                        selectedVideo = meta,
                        lastOutputUri = null,
                        progress = InterpolationProgress(),
                        activeTab = if (jumpToStudio) StudioTab.STUDIO else it.activeTab
                    )
                }
            }
        }
    }

    fun startInterpolation() {
        val meta = _state.value.selectedVideo ?: return
        if (_state.value.isProcessing) return
        val mode = _state.value.mode
        val res = _state.value.resolution
        val cap = _state.value.durationCap

        processJob?.cancel()
        processJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    isProcessing = true,
                    lastOutputUri = null,
                    progress = InterpolationProgress(phase = "${meta.sourceFps} → ${meta.targetFps} FPS")
                )
            }
            val result = engine.interpolateVideo(meta, mode, res, cap) { prog ->
                _state.update { it.copy(progress = prog) }
            }
            result.onSuccess { outUri ->
                refreshSavedClips()
                _state.update {
                    it.copy(
                        isProcessing = false,
                        lastOutputUri = outUri,
                        statusMessage = if (it.isHindi) {
                            "✓ ${meta.targetFps} FPS वीडियो गैलरी (Movies/ImranFrameGen) में सेव हो गया!"
                        } else {
                            "✓ Saved ${meta.targetFps} FPS video to Movies/ImranFrameGen!"
                        },
                        isError = false
                    )
                }
            }.onFailure { err ->
                val isCancel = err.message?.contains("CANCELLED", true) == true
                _state.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = if (isCancel) {
                            if (it.isHindi) "प्रोसेसिंग रद्द की गई।" else "Processing cancelled."
                        } else {
                            "Error: ${err.message ?: "Interpolation failed"}"
                        },
                        isError = !isCancel
                    )
                }
            }
        }
    }

    fun cancelInterpolation() {
        processJob?.cancel()
        _state.update { it.copy(isProcessing = false) }
    }

    fun refreshDeviceStats() {
        _state.update { it.copy(deviceStats = DeviceMonitor.collectDeviceStats(getApplication())) }
    }

    fun refreshSavedClips() {
        viewModelScope.launch {
            val clips = withContext(Dispatchers.IO) { DeviceMonitor.listSavedClips(getApplication()) }
            _state.update { it.copy(savedClips = clips) }
        }
    }

    fun deleteClip(clip: SavedClip) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.delete(clip.uri, null, null) > 0
                }.getOrDefault(false)
            }
            if (ok) {
                refreshSavedClips()
                showMessage(if (_state.value.isHindi) "क्लिप डिलीट हो गई।" else "Clip deleted.")
            } else {
                showMessage(if (_state.value.isHindi) "डिलीट करने में समस्या आई।" else "Failed to delete clip.", true)
            }
        }
    }
}
