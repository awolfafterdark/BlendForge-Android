package com.blendforge.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.blendforge.data.BitmapUtils
import com.blendforge.data.MagicCutoutProcessor
import com.blendforge.data.ProjectRepository
import com.blendforge.data.SettingsRepository
import com.blendforge.data.StampRepository
import com.blendforge.engine.CanvasRenderer
import com.blendforge.engine.LayerRuntimeBuffers
import com.blendforge.engine.NativeBridge
import com.blendforge.engine.OffscreenExporter
import com.blendforge.model.BrushSettings
import com.blendforge.model.EditorToolMode
import com.blendforge.model.FacingAngle
import com.blendforge.model.LayerAdjustments
import com.blendforge.model.LayerData
import com.blendforge.model.LayerTransform
import com.blendforge.model.ProjectState
import com.blendforge.model.ProjectSummary
import com.blendforge.model.StampItem
import com.blendforge.model.UndoManager
import com.blendforge.model.UserSettings
import com.blendforge.model.ViewOverlayMode
import com.blendforge.model.WorkspaceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

data class EditorUiState(
    val projects: List<ProjectSummary> = emptyList(),
    val stamps: List<StampItem> = emptyList(),
    val project: ProjectState = ProjectState(),
    val toolMode: EditorToolMode = EditorToolMode.MOVE_TOP,
    val viewOverlayMode: ViewOverlayMode = ViewOverlayMode.NORMAL,
    val transparentViewOpacity: Float = 0.65f,
    val brush: BrushSettings = BrushSettings(),
    val showFaceAxisGuide: Boolean = false,
    val isFullScreenChromeHidden: Boolean = false,
    val isComparingOriginal: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isBusy: Boolean = false,
    val statusToast: String? = null,
    val stagedBgBitmap: Bitmap? = null,
    val stagedTopBitmap: Bitmap? = null,
    val cutoutSourceBitmap: Bitmap? = null,
    val cutoutMaskBytes: ByteArray? = null,
    val cutoutTargetLayerId: String? = null,
    val cutoutVersion: Int = 0,
    val isBrushing: Boolean = false,
    val pointerLayerX: Float = 0f,
    val pointerLayerY: Float = 0f,
    val pointerScreenX: Float = 0f,
    val pointerScreenY: Float = 0f,
    val furSourceX: Float? = null,
    val furSourceY: Float? = null
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    val projectRepo = ProjectRepository(application)
    val stampRepo = StampRepository(application)
    val settingsRepo = SettingsRepository(application)

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UserSettings()
    )

    internal val _ui = MutableStateFlow(EditorUiState())
    val ui: StateFlow<EditorUiState> = _ui.asStateFlow()

    val renderer = CanvasRenderer()
    var requestRender: (() -> Unit)? = null

    internal val buffers = HashMap<String, LayerRuntimeBuffers>()
    internal val undoManager = UndoManager(maxHistory = 25)

    internal var strokeStartX = 0f
    internal var strokeStartY = 0f
    internal var lastStrokeX = 0f
    internal var lastStrokeY = 0f
    internal var strokeSeed = 1
    internal var bgHealTempMask: ByteArray? = null
    internal var flowSynthGapMask: ByteArray? = null

    init {
        refreshHomeLists()
        viewModelScope.launch {
            settings.collect { s ->
                renderer.dimOutOfBounds = s.outOfBoundsDimming
                requestRender?.invoke()
            }
        }
    }

    fun refreshHomeLists() {
        viewModelScope.launch {
            val projects = projectRepo.listProjects()
            val stamps = stampRepo.listStamps()
            _ui.update { it.copy(projects = projects, stamps = stamps) }
        }
    }

    fun clearToast() {
        _ui.update { it.copy(statusToast = null) }
    }

    internal fun postToast(msg: String) {
        _ui.update { it.copy(statusToast = msg) }
    }

    // --- Clipboard Paste Helper ---

    fun readClipboardBitmap(): Bitmap? {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val uri = clip.getItemAt(0).uri ?: return null
        return BitmapUtils.loadBitmapFromUri(getApplication(), uri)
    }

    // --- New Session Staging ---

    fun clearStagedSession() {
        _ui.update { it.copy(stagedBgBitmap = null, stagedTopBitmap = null) }
    }

    fun stageBackgroundFromUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { BitmapUtils.loadBitmapFromUri(getApplication(), uri) }
            if (bmp != null) _ui.update { it.copy(stagedBgBitmap = bmp) }
            else postToast("Couldn't load background photo")
        }
    }

    fun stageTopFromUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { BitmapUtils.loadBitmapFromUri(getApplication(), uri) }
            if (bmp != null) _ui.update { it.copy(stagedTopBitmap = bmp) }
            else postToast("Couldn't load top photo")
        }
    }

    fun stageBackgroundBitmap(bmp: Bitmap) {
        _ui.update { it.copy(stagedBgBitmap = bmp.copy(Bitmap.Config.ARGB_8888, true)) }
    }

    fun stageTopBitmap(bmp: Bitmap) {
        _ui.update { it.copy(stagedTopBitmap = bmp.copy(Bitmap.Config.ARGB_8888, true)) }
    }

    fun startSessionFromStaged(onNeedsCutout: () -> Unit, onReadyForEditor: () -> Unit) {
        val bgBmp = _ui.value.stagedBgBitmap ?: return
        val topBmp = _ui.value.stagedTopBitmap ?: return

        val projectId = UUID.randomUUID().toString()
        val bgId = UUID.randomUUID().toString()
        val topId = UUID.randomUUID().toString()

        val bgLayer = LayerData(
            id = bgId,
            name = "Background",
            imageFileName = "bg_$bgId.png",
            isBackground = true
        )
        val topLayer = LayerData(
            id = topId,
            name = "Top Image",
            imageFileName = "layer_$topId.png",
            maskFileName = "mask_$topId.bin",
            shadeFileName = "shade_$topId.png",
            isBackground = false
        )

        val defaultMode = settings.value.defaultWorkspaceMode
        val project = ProjectState(
            id = projectId,
            title = "Session",
            canvasWidth = bgBmp.width,
            canvasHeight = bgBmp.height,
            workspaceMode = defaultMode,
            layers = listOf(bgLayer, topLayer),
            activeLayerId = topId
        )

        buffers.clear()
        renderer.clearAllBuffers()
        undoManager.clear()

        val bgBuf = LayerRuntimeBuffers(bgId, bgBmp, null, null)
        val topBuf = LayerRuntimeBuffers(
            layerId = topId,
            sourceBitmap = topBmp,
            maskBytes = BitmapUtils.createSolidMask(topBmp.width, topBmp.height),
            shadeBitmap = BitmapUtils.createNeutralShadeBitmap(topBmp.width, topBmp.height)
        )
        buffers[bgId] = bgBuf
        buffers[topId] = topBuf
        renderer.setLayerBuffer(bgBuf)
        renderer.setLayerBuffer(topBuf)
        syncRendererWithProject(project)

        _ui.update {
            it.copy(
                project = project,
                toolMode = EditorToolMode.MOVE_TOP,
                viewOverlayMode = ViewOverlayMode.NORMAL,
                canUndo = false,
                canRedo = false,
                cutoutSourceBitmap = topBmp,
                cutoutMaskBytes = null,
                cutoutTargetLayerId = topId,
                cutoutVersion = 0
            )
        }
        resetViewport()

        if (settings.value.showMagicCutoutOnLoad) {
            onNeedsCutout()
            runMagicCutout(cropRect = null)
        } else {
            autoSaveProject()
            onReadyForEditor()
        }
    }

    // --- Magic Cutout & In-Cutout Refinement ---

    fun prepareMagicCutoutForActiveLayer(): Boolean {
        val active = _ui.value.project.activeLayer ?: return false
        val buf = buffers[active.id] ?: return false
        _ui.update {
            it.copy(
                cutoutSourceBitmap = buf.sourceBitmap,
                cutoutMaskBytes = buf.maskBytes?.copyOf(),
                cutoutTargetLayerId = active.id,
                cutoutVersion = it.cutoutVersion + 1
            )
        }
        return true
    }

    fun runMagicCutout(cropRect: RectF? = null) {
        val bmp = _ui.value.cutoutSourceBitmap ?: return
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true) }
            val mask = MagicCutoutProcessor.extractForegroundMask(bmp, cropRect)
            _ui.update {
                it.copy(
                    cutoutMaskBytes = mask,
                    cutoutVersion = it.cutoutVersion + 1,
                    isBusy = false
                )
            }
        }
    }

    fun refineCutoutStroke(normX0: Float, normY0: Float, normX1: Float, normY1: Float, keepMode: Boolean) {
        val bmp = _ui.value.cutoutSourceBitmap ?: return
        val mask = _ui.value.cutoutMaskBytes ?: BitmapUtils.createSolidMask(bmp.width, bmp.height)
        val radius = (minOf(bmp.width, bmp.height) * 0.045f).coerceIn(8f, 96f)
        NativeBridge.applyBrushStroke(
            maskArray = mask,
            sourceBitmap = bmp,
            width = bmp.width,
            height = bmp.height,
            x0 = normX0 * bmp.width,
            y0 = normY0 * bmp.height,
            x1 = normX1 * bmp.width,
            y1 = normY1 * bmp.height,
            radius = radius,
            softness = 0.35f,
            opacity = 1.0f,
            tipType = 1,
            eraseMode = !keepMode,
            edgeSnap = true,
            seed = strokeSeed++
        )
        _ui.update { it.copy(cutoutMaskBytes = mask, cutoutVersion = it.cutoutVersion + 1) }
    }

    fun applyCutoutMaskAndFinish(autoDefringe: Boolean = true, featherPx: Int = 1, onDone: () -> Unit) {
        val layerId = _ui.value.cutoutTargetLayerId
        val mask = _ui.value.cutoutMaskBytes
        if (layerId != null && mask != null) {
            val buf = buffers[layerId]
            if (buf != null) {
                pushUndoSnapshot()
                val finalMask = mask.copyOf()
                if (featherPx > 0) {
                    NativeBridge.applyMaskMorphology(finalMask, buf.sourceBitmap.width, buf.sourceBitmap.height, 0, featherPx)
                }
                if (autoDefringe) {
                    NativeBridge.applyEdgeDefringe(buf.sourceBitmap, finalMask, 0.75f, 8)
                    buf.sourceDirty = true
                }
                buf.maskBytes = finalMask
                buf.maskDirty = true
                renderer.setLayerBuffer(buf)
                requestRender?.invoke()
            }
        }
        autoSaveProject()
        onDone()
    }

    fun skipCutout(onDone: () -> Unit) {
        autoSaveProject()
        onDone()
    }

    // --- Sessions Management ---

    fun openProject(projectId: String, onLoaded: () -> Unit) {
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true) }
            val loaded = projectRepo.loadProject(projectId)
            if (loaded != null) {
                val (state, loadedBufs) = loaded
                val effectiveMode = if (settings.value.rememberModePerProject) {
                    state.workspaceMode
                } else {
                    settings.value.defaultWorkspaceMode
                }
                val finalState = state.copy(workspaceMode = effectiveMode)
                buffers.clear()
                renderer.clearAllBuffers()
                undoManager.clear()
                loadedBufs.forEach { (id, buf) ->
                    buffers[id] = buf
                    renderer.setLayerBuffer(buf)
                }
                syncRendererWithProject(finalState)
                resetViewport()
                _ui.update {
                    it.copy(
                        project = finalState,
                        toolMode = EditorToolMode.MOVE_TOP,
                        viewOverlayMode = ViewOverlayMode.NORMAL,
                        canUndo = false,
                        canRedo = false,
                        isBusy = false
                    )
                }
                onLoaded()
            } else {
                _ui.update { it.copy(isBusy = false) }
                postToast("Could not open session")
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            projectRepo.deleteProject(projectId)
            refreshHomeLists()
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            val loaded = projectRepo.loadProject(projectId) ?: return@launch
            val (orig, origBufs) = loaded
            val copyId = UUID.randomUUID().toString()
            val copyState = orig.copy(
                id = copyId,
                title = "${orig.title} Copy",
                updatedAtMillis = System.currentTimeMillis()
            )
            projectRepo.saveProject(copyState, origBufs)
            refreshHomeLists()
            postToast("Session duplicated")
        }
    }

    fun saveCurrentSession(showToast: Boolean = true) {
        val state = _ui.value.project
        if (state.layers.isEmpty()) return
        viewModelScope.launch {
            projectRepo.saveProject(state, buffers.toMap())
            refreshHomeLists()
            if (showToast) postToast("Session saved")
        }
    }

    internal fun autoSaveProject() {
        saveCurrentSession(showToast = false)
    }

    // --- Workspace, Pinning & View Controls ---

    fun setWorkspaceMode(mode: WorkspaceMode) {
        val updated = _ui.value.project.copy(workspaceMode = mode)
        val currentTool = _ui.value.toolMode
        val safeTool = if (currentTool.minTier.ordinal > mode.ordinal &&
            !settings.value.pinnedMediumTools.contains(currentTool)
        ) {
            EditorToolMode.ERASE
        } else {
            currentTool
        }
        _ui.update { it.copy(project = updated, toolMode = safeTool) }
        autoSaveProject()
    }

    fun togglePinnedMediumTool(tool: EditorToolMode) {
        updateSettings { s ->
            val current = s.pinnedMediumTools.toMutableList()
            if (current.contains(tool)) current.remove(tool) else current.add(tool)
            s.copy(pinnedMediumTools = current)
        }
        postToast("Updated Medium toolbar pins")
    }

    fun setCompareOriginal(comparing: Boolean) {
        _ui.update { it.copy(isComparingOriginal = comparing) }
        val proj = _ui.value.project
        renderer.layers = if (comparing) {
            proj.layers.filter { it.isBackground }
        } else {
            proj.layers
        }
        requestRender?.invoke()
    }

    fun setToolMode(mode: EditorToolMode) {
        _ui.update { it.copy(toolMode = mode) }
    }

    fun toggleDoubleTapMode() {
        if (!settings.value.doubleTapModeSwitch) return
        val next = when (_ui.value.toolMode) {
            EditorToolMode.ERASE -> EditorToolMode.UNERASE
            EditorToolMode.UNERASE -> EditorToolMode.ERASE
            EditorToolMode.CHANGE_VIEW -> EditorToolMode.MOVE_TOP
            EditorToolMode.MOVE_TOP -> EditorToolMode.CHANGE_VIEW
            else -> return
        }
        _ui.update { it.copy(toolMode = next) }
    }

    fun toggleFullScreenChrome() {
        if (!settings.value.fullScreenEnabled) return
        _ui.update { it.copy(isFullScreenChromeHidden = !it.isFullScreenChromeHidden) }
    }

    fun setViewOverlayMode(mode: ViewOverlayMode) {
        renderer.viewOverlayMode = mode
        _ui.update { it.copy(viewOverlayMode = mode) }
        requestRender?.invoke()
    }

    fun setTransparentViewOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.15f, 0.95f)
        renderer.transparentViewOpacity = clamped
        _ui.update { it.copy(transparentViewOpacity = clamped) }
        requestRender?.invoke()
    }

    fun toggleFaceAxisGuide() {
        _ui.update { it.copy(showFaceAxisGuide = !it.showFaceAxisGuide) }
    }

    fun updateBrush(transform: (BrushSettings) -> BrushSettings) {
        _ui.update { it.copy(brush = transform(it.brush)) }
    }

    fun resetViewport() {
        renderer.viewPanX = 0f
        renderer.viewPanY = 0f
        renderer.viewZoom = 1f
        requestRender?.invoke()
    }

    fun panAndZoomViewport(panDxNorm: Float, panDyNorm: Float, zoomFactor: Float) {
        renderer.viewZoom = (renderer.viewZoom * zoomFactor).coerceIn(0.4f, 12f)
        renderer.viewPanX = (renderer.viewPanX + panDxNorm).coerceIn(-4f, 4f)
        renderer.viewPanY = (renderer.viewPanY + panDyNorm).coerceIn(-4f, 4f)
        requestRender?.invoke()
    }

}
