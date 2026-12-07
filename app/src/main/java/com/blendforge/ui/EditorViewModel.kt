package com.blendforge.ui

import android.app.Application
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
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isBusy: Boolean = false,
    val statusToast: String? = null,
    val stagedBgBitmap: Bitmap? = null,
    val stagedTopBitmap: Bitmap? = null,
    val cutoutSourceBitmap: Bitmap? = null,
    val cutoutMaskBytes: ByteArray? = null,
    val cutoutTargetLayerId: String? = null,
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

    private val _ui = MutableStateFlow(EditorUiState())
    val ui: StateFlow<EditorUiState> = _ui.asStateFlow()

    val renderer = CanvasRenderer()
    var requestRender: (() -> Unit)? = null

    private val buffers = HashMap<String, LayerRuntimeBuffers>()
    private val undoManager = UndoManager(maxHistory = 25)

    private var lastStrokeX = 0f
    private var lastStrokeY = 0f
    private var strokeSeed = 1
    private var bgHealTempMask: ByteArray? = null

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

    private fun postToast(msg: String) {
        _ui.update { it.copy(statusToast = msg) }
    }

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
                cutoutTargetLayerId = topId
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

    fun prepareMagicCutoutForActiveLayer(): Boolean {
        val active = _ui.value.project.activeLayer ?: return false
        val buf = buffers[active.id] ?: return false
        _ui.update {
            it.copy(
                cutoutSourceBitmap = buf.sourceBitmap,
                cutoutMaskBytes = null,
                cutoutTargetLayerId = active.id
            )
        }
        return true
    }

    fun runMagicCutout(cropRect: RectF? = null) {
        val bmp = _ui.value.cutoutSourceBitmap ?: return
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true) }
            val mask = MagicCutoutProcessor.extractForegroundMask(bmp, cropRect)
            _ui.update { it.copy(cutoutMaskBytes = mask, isBusy = false) }
        }
    }

    fun applyCutoutMaskAndFinish(onDone: () -> Unit) {
        val layerId = _ui.value.cutoutTargetLayerId
        val mask = _ui.value.cutoutMaskBytes
        if (layerId != null && mask != null) {
            val buf = buffers[layerId]
            if (buf != null) {
                pushUndoSnapshot()
                buf.maskBytes = mask.copyOf()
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

    fun saveCurrentSession(showToast: Boolean = true) {
        val state = _ui.value.project
        if (state.layers.isEmpty()) return
        viewModelScope.launch {
            projectRepo.saveProject(state, buffers.toMap())
            refreshHomeLists()
            if (showToast) postToast("Session saved")
        }
    }

    private fun autoSaveProject() {
        saveCurrentSession(showToast = false)
    }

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

    fun transformActiveLayer(dxNorm: Float, dyNorm: Float, scaleFactor: Float, rotationDeltaDeg: Float) {
        val active = _ui.value.project.activeLayer ?: return
        if (active.locked || active.isBackground) return
        updateActiveLayerTransform { t ->
            t.copy(
                offsetX = (t.offsetX + dxNorm / renderer.viewZoom.coerceAtLeast(0.1f)).coerceIn(-3f, 3f),
                offsetY = (t.offsetY + dyNorm / renderer.viewZoom.coerceAtLeast(0.1f)).coerceIn(-3f, 3f),
                scale = (t.scale * scaleFactor).coerceIn(0.1f, 8f),
                rotationDeg = (t.rotationDeg + rotationDeltaDeg) % 360f
            )
        }
    }

    fun flipActiveLayerHorizontal() {
        pushUndoSnapshot()
        updateActiveLayerTransform { it.copy(flipHorizontal = !it.flipHorizontal) }
    }

    fun flipActiveLayerVertical() {
        pushUndoSnapshot()
        updateActiveLayerTransform { it.copy(flipVertical = !it.flipVertical) }
    }

    fun setAnchorPin(normX: Float, normY: Float) {
        updateActiveLayerTransform {
            it.copy(
                anchorPinX = normX.coerceIn(0f, 1f),
                anchorPinY = normY.coerceIn(0f, 1f),
                anchorPinActive = true
            )
        }
        postToast("Eye/Anchor pin locked")
    }

    fun clearAnchorPin() {
        updateActiveLayerTransform { it.copy(anchorPinActive = false) }
    }

    fun updateTilt(yaw: Float, pitch: Float) {
        updateActiveLayerTransform {
            it.copy(
                tiltYaw = yaw.coerceIn(-0.45f, 0.45f),
                tiltPitch = pitch.coerceIn(-0.45f, 0.45f)
            )
        }
    }

    fun updateWarpControlPoint(index: Int, newX: Float, newY: Float) {
        updateActiveLayerTransform { t ->
            val grid = t.warpGrid.toMutableList()
            if (index in grid.indices && !grid[index].locked) {
                grid[index] = grid[index].copy(
                    x = newX.coerceIn(-0.5f, 1.5f),
                    y = newY.coerceIn(-0.5f, 1.5f)
                )
            }
            t.copy(warpGrid = grid)
        }
    }

    fun toggleWarpPointLock(index: Int) {
        updateActiveLayerTransform { t ->
            val grid = t.warpGrid.toMutableList()
            if (index in grid.indices) {
                grid[index] = grid[index].copy(locked = !grid[index].locked)
            }
            t.copy(warpGrid = grid)
        }
    }

    fun resetWarpAndTilt() {
        pushUndoSnapshot()
        updateActiveLayerTransform {
            it.copy(tiltYaw = 0f, tiltPitch = 0f, warpGrid = LayerTransform.defaultWarpGrid())
        }
    }

    private fun updateActiveLayerTransform(block: (LayerTransform) -> LayerTransform) {
        val proj = _ui.value.project
        val active = proj.activeLayer ?: return
        val updatedLayers = proj.layers.map { l ->
            if (l.id == active.id) l.copy(transform = block(l.transform)) else l
        }
        val next = proj.copy(layers = updatedLayers)
        _ui.update { it.copy(project = next) }
        syncRendererWithProject(next)
    }

    fun beginStroke(screenX: Float, screenY: Float, viewW: Int, viewH: Int) {
        val mode = _ui.value.toolMode
        val proj = _ui.value.project
        val targetLayer = if (mode == EditorToolMode.BG_HEAL) proj.backgroundLayer else proj.activeLayer
        targetLayer ?: return
        if (targetLayer.locked) return
        val buf = buffers[targetLayer.id] ?: return

        val (lx, ly) = renderer.screenToLayerPixel(
            screenX, screenY, viewW, viewH, targetLayer,
            buf.sourceBitmap.width, buf.sourceBitmap.height
        )

        pushUndoSnapshot()
        lastStrokeX = lx
        lastStrokeY = ly
        strokeSeed += 37

        if (mode == EditorToolMode.BG_HEAL) {
            bgHealTempMask = ByteArray(buf.sourceBitmap.width * buf.sourceBitmap.height)
        }
        if (mode == EditorToolMode.FUR_EXTEND && _ui.value.furSourceX == null) {
            _ui.update { it.copy(furSourceX = lx, furSourceY = ly) }
            postToast("Fur source sampled — paint where you want to extend")
            return
        }

        _ui.update {
            it.copy(
                isBrushing = true,
                pointerLayerX = lx,
                pointerLayerY = ly,
                pointerScreenX = screenX,
                pointerScreenY = screenY
            )
        }
        applyStrokeSegment(targetLayer, buf, lx, ly, lx, ly)
    }

    fun continueStroke(screenX: Float, screenY: Float, viewW: Int, viewH: Int) {
        val mode = _ui.value.toolMode
        val proj = _ui.value.project
        val targetLayer = if (mode == EditorToolMode.BG_HEAL) proj.backgroundLayer else proj.activeLayer
        targetLayer ?: return
        val buf = buffers[targetLayer.id] ?: return

        val (lx, ly) = renderer.screenToLayerPixel(
            screenX, screenY, viewW, viewH, targetLayer,
            buf.sourceBitmap.width, buf.sourceBitmap.height
        )
        applyStrokeSegment(targetLayer, buf, lastStrokeX, lastStrokeY, lx, ly)
        lastStrokeX = lx
        lastStrokeY = ly
        _ui.update {
            it.copy(
                isBrushing = true,
                pointerLayerX = lx,
                pointerLayerY = ly,
                pointerScreenX = screenX,
                pointerScreenY = screenY
            )
        }
    }

    fun endStroke() {
        val mode = _ui.value.toolMode
        if (mode == EditorToolMode.BG_HEAL) {
            val bg = _ui.value.project.backgroundLayer
            val bgBuf = bg?.let { buffers[it.id] }
            val hMask = bgHealTempMask
            if (bgBuf != null && hMask != null) {
                NativeBridge.applyBackgroundHeal(bgBuf.sourceBitmap, hMask, 36)
                bgBuf.sourceDirty = true
                requestRender?.invoke()
            }
            bgHealTempMask = null
        }
        _ui.update { it.copy(isBrushing = false) }
        autoSaveProject()
    }

    fun setFurExtendSource(layerX: Float, layerY: Float) {
        _ui.update { it.copy(furSourceX = layerX, furSourceY = layerY) }
        postToast("Fur source point updated")
    }

    private fun applyStrokeSegment(
        layer: LayerData,
        buf: LayerRuntimeBuffers,
        x0: Float, y0: Float, x1: Float, y1: Float
    ) {
        val brush = _ui.value.brush
        val w = buf.sourceBitmap.width
        val h = buf.sourceBitmap.height
        val scaleToImage = (w.coerceAtLeast(h) / 1080f) / renderer.viewZoom.coerceAtLeast(0.4f)
        val radiusPx = (brush.sizePx * scaleToImage).coerceIn(2f, 360f)

        when (_ui.value.toolMode) {
            EditorToolMode.ERASE, EditorToolMode.UNERASE -> {
                val mask = buf.maskBytes ?: return
                NativeBridge.applyBrushStroke(
                    maskArray = mask,
                    sourceBitmap = buf.sourceBitmap,
                    width = w,
                    height = h,
                    x0 = x0, y0 = y0, x1 = x1, y1 = y1,
                    radius = radiusPx,
                    softness = brush.softness,
                    opacity = brush.opacity,
                    tipType = brush.tip.id,
                    eraseMode = (_ui.value.toolMode == EditorToolMode.ERASE),
                    edgeSnap = brush.edgeSnap,
                    seed = strokeSeed
                )
                buf.maskDirty = true
            }
            EditorToolMode.MASK_SMUDGE -> {
                val mask = buf.maskBytes ?: return
                NativeBridge.applyMaskSmudge(mask, w, h, x0, y0, x1, y1, radiusPx, brush.opacity)
                buf.maskDirty = true
            }
            EditorToolMode.SHADE -> {
                val shadeBmp = buf.shadeBitmap ?: BitmapUtils.createNeutralShadeBitmap(w, h).also {
                    buf.shadeBitmap = it
                }
                NativeBridge.applyShadeStroke(
                    shadeBitmap = shadeBmp,
                    x0 = x0, y0 = y0, x1 = x1, y1 = y1,
                    radius = radiusPx,
                    opacity = brush.opacity,
                    isHighlight = brush.shadeHighlight,
                    warmth = brush.shadeWarmth
                )
                buf.shadeDirty = true
            }
            EditorToolMode.FUR_EXTEND -> {
                val mask = buf.maskBytes ?: return
                val sx = _ui.value.furSourceX ?: x0
                val sy = _ui.value.furSourceY ?: y0
                NativeBridge.applyFurExtend(
                    rgbaBitmap = buf.sourceBitmap,
                    maskArray = mask,
                    srcX = sx, srcY = sy,
                    dstX0 = x0, dstY0 = y0, dstX1 = x1, dstY1 = y1,
                    radius = radiusPx,
                    opacity = brush.opacity,
                    seed = strokeSeed
                )
                buf.sourceDirty = true
                buf.maskDirty = true
            }
            EditorToolMode.SEAM_MELT -> {
                val mask = buf.maskBytes ?: return
                val bg = _ui.value.project.backgroundLayer?.let { buffers[it.id] } ?: return
                if (bg.sourceBitmap.width == w && bg.sourceBitmap.height == h) {
                    NativeBridge.applySeamMelt(
                        fgBitmap = buf.sourceBitmap,
                        fgMaskArray = mask,
                        bgBitmap = bg.sourceBitmap,
                        x0 = x0, y0 = y0, x1 = x1, y1 = y1,
                        radius = radiusPx,
                        strength = brush.opacity
                    )
                    buf.sourceDirty = true
                }
            }
            EditorToolMode.BG_HEAL -> {
                val hMask = bgHealTempMask ?: return
                NativeBridge.applyBrushStroke(
                    maskArray = hMask,
                    sourceBitmap = null,
                    width = w,
                    height = h,
                    x0 = x0, y0 = y0, x1 = x1, y1 = y1,
                    radius = radiusPx,
                    softness = 0.2f,
                    opacity = 1.0f,
                    tipType = 0,
                    eraseMode = false,
                    edgeSnap = false,
                    seed = strokeSeed
                )
            }
            else -> Unit
        }
        requestRender?.invoke()
    }

    fun updateLayerAdjustments(forBackground: Boolean, block: (LayerAdjustments) -> LayerAdjustments) {
        val proj = _ui.value.project
        val target = if (forBackground) proj.backgroundLayer else proj.activeLayer
        target ?: return

        val updatedLayers = proj.layers.map { l ->
            if (l.id == target.id) l.copy(adjustments = block(l.adjustments)) else l
        }
        val next = proj.copy(layers = updatedLayers)
        _ui.update { it.copy(project = next) }
        syncRendererWithProject(next)
    }

    fun applyEdgeDefringe(strength: Float) {
        val active = _ui.value.project.activeLayer ?: return
        val buf = buffers[active.id] ?: return
        val mask = buf.maskBytes ?: return
        pushUndoSnapshot()
        NativeBridge.applyEdgeDefringe(buf.sourceBitmap, mask, strength.coerceIn(0f, 1f), 8)
        buf.sourceDirty = true
        updateLayerAdjustments(forBackground = false) { it.copy(edgeDefringe = strength) }
        postToast("Edge defringe applied")
    }

    fun runAutoPatchColorMatch(intensity: Float = 0.85f) {
        val bg = _ui.value.project.backgroundLayer?.let { buffers[it.id] } ?: return
        val active = _ui.value.project.activeLayer?.let { buffers[it.id] } ?: return
        pushUndoSnapshot()

        val deltas = NativeBridge.computePatchColorMatch(
            bgBitmap = bg.sourceBitmap,
            bgCx = bg.sourceBitmap.width * 0.5f,
            bgCy = bg.sourceBitmap.height * 0.5f,
            bgRadius = minOf(bg.sourceBitmap.width, bg.sourceBitmap.height) * 0.28f,
            fgBitmap = active.sourceBitmap,
            fgMaskArray = active.maskBytes,
            fgCx = active.sourceBitmap.width * 0.5f,
            fgCy = active.sourceBitmap.height * 0.5f,
            fgRadius = minOf(active.sourceBitmap.width, active.sourceBitmap.height) * 0.28f
        )

        updateLayerAdjustments(forBackground = false) { adj ->
            adj.copy(
                brightness = (adj.brightness + deltas.brightnessDelta * intensity).coerceIn(-1f, 1f),
                contrast = (adj.contrast + deltas.contrastDelta * intensity).coerceIn(-1f, 1f),
                saturation = (adj.saturation + deltas.saturationDelta * intensity).coerceIn(-1f, 1f),
                colorTemp = (adj.colorTemp + deltas.colorTempDelta * intensity).coerceIn(-1f, 1f),
                tint = (adj.tint + deltas.tintDelta * intensity).coerceIn(-1f, 1f)
            )
        }
        postToast("Matched lighting & warmth to background")
    }

    fun runAutoGrainMatch() {
        val bg = _ui.value.project.backgroundLayer?.let { buffers[it.id] } ?: return
        val grain = NativeBridge.estimateGrainLevel(bg.sourceBitmap)
        updateLayerAdjustments(forBackground = false) { it.copy(grain = grain) }
        postToast("Matched camera grain (${(grain * 100).roundToInt()}%)")
    }

    fun addTopLayerFromUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { BitmapUtils.loadBitmapFromUri(getApplication(), uri) }
                ?: return@launch
            addTopLayerBitmap(bmp, "Layer ${_ui.value.project.layers.size}")
        }
    }

    fun addTopLayerBitmap(bmp: Bitmap, name: String) {
        pushUndoSnapshot()
        val id = UUID.randomUUID().toString()
        val layer = LayerData(
            id = id,
            name = name,
            imageFileName = "layer_$id.png",
            maskFileName = "mask_$id.bin",
            shadeFileName = "shade_$id.png",
            isBackground = false
        )
        val buf = LayerRuntimeBuffers(
            layerId = id,
            sourceBitmap = bmp,
            maskBytes = BitmapUtils.createSolidMask(bmp.width, bmp.height),
            shadeBitmap = BitmapUtils.createNeutralShadeBitmap(bmp.width, bmp.height)
        )
        buffers[id] = buf
        renderer.setLayerBuffer(buf)

        val proj = _ui.value.project
        val next = proj.copy(layers = proj.layers + layer, activeLayerId = id)
        _ui.update { it.copy(project = next) }
        syncRendererWithProject(next)
        autoSaveProject()
    }

    fun replaceActiveLayerFromUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { BitmapUtils.loadBitmapFromUri(getApplication(), uri) }
                ?: return@launch
            val active = _ui.value.project.activeLayer ?: return@launch
            pushUndoSnapshot()
            val buf = LayerRuntimeBuffers(
                layerId = active.id,
                sourceBitmap = bmp,
                maskBytes = BitmapUtils.createSolidMask(bmp.width, bmp.height),
                shadeBitmap = BitmapUtils.createNeutralShadeBitmap(bmp.width, bmp.height)
            )
            buffers[active.id] = buf
            renderer.setLayerBuffer(buf)
            requestRender?.invoke()
            autoSaveProject()
        }
    }

    fun replaceBackgroundFromUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { BitmapUtils.loadBitmapFromUri(getApplication(), uri) }
                ?: return@launch
            val bg = _ui.value.project.backgroundLayer ?: return@launch
            pushUndoSnapshot()
            val buf = LayerRuntimeBuffers(bg.id, bmp, null, null)
            buffers[bg.id] = buf
            renderer.setLayerBuffer(buf)
            val next = _ui.value.project.copy(canvasWidth = bmp.width, canvasHeight = bmp.height)
            _ui.update { it.copy(project = next) }
            syncRendererWithProject(next)
            autoSaveProject()
        }
    }

    fun selectLayer(layerId: String) {
        val next = _ui.value.project.copy(activeLayerId = layerId)
        _ui.update { it.copy(project = next) }
        syncRendererWithProject(next)
    }

    fun toggleLayerVisibility(layerId: String) {
        val proj = _ui.value.project
        val next = proj.copy(
            layers = proj.layers.map { if (it.id == layerId) it.copy(visible = !it.visible) else it }
        )
        _ui.update { it.copy(project = next) }
        syncRendererWithProject(next)
    }

    fun toggleLayerLock(layerId: String) {
        val proj = _ui.value.project
        val next = proj.copy(
            layers = proj.layers.map { if (it.id == layerId) it.copy(locked = !it.locked) else it }
        )
        _ui.update { it.copy(project = next) }
    }

    fun deleteLayer(layerId: String) {
        val proj = _ui.value.project
        val target = proj.layers.firstOrNull { it.id == layerId } ?: return
        if (target.isBackground || proj.layers.size <= 2) return
        pushUndoSnapshot()
        buffers.remove(layerId)
        val remaining = proj.layers.filterNot { it.id == layerId }
        val nextActive = remaining.lastOrNull { !it.isBackground }?.id
        val next = proj.copy(layers = remaining, activeLayerId = nextActive)
        _ui.update { it.copy(project = next) }
        syncRendererWithProject(next)
        autoSaveProject()
    }

    fun moveLayerOrder(layerId: String, moveUp: Boolean) {
        val proj = _ui.value.project
        val idx = proj.layers.indexOfFirst { it.id == layerId }
        if (idx <= 0) return
        val swapIdx = if (moveUp) idx + 1 else idx - 1
        if (swapIdx <= 0 || swapIdx >= proj.layers.size) return
        val mutable = proj.layers.toMutableList()
        val item = mutable.removeAt(idx)
        mutable.add(swapIdx, item)
        val next = proj.copy(layers = mutable)
        _ui.update { it.copy(project = next) }
        syncRendererWithProject(next)
    }

    fun invertActiveMask() {
        val active = _ui.value.project.activeLayer ?: return
        val buf = buffers[active.id] ?: return
        val mask = buf.maskBytes ?: return
        pushUndoSnapshot()
        for (i in mask.indices) {
            mask[i] = (255 - (mask[i].toInt() and 0xFF)).toByte()
        }
        buf.maskDirty = true
        requestRender?.invoke()
    }

    fun stampActiveLayer(name: String, angle: FacingAngle = FacingAngle.FRONT) {
        val active = _ui.value.project.activeLayer ?: return
        val buf = buffers[active.id] ?: return
        viewModelScope.launch {
            val cutout = withContext(Dispatchers.Default) {
                OffscreenExporter.exportLayerAsTransparentPng(active, buf)
            }
            stampRepo.saveStamp(name, cutout, angle)
            cutout.recycle()
            refreshHomeLists()
            postToast("Saved to Stamp Library")
        }
    }

    fun insertStamp(item: StampItem, mirrored: Boolean = false) {
        viewModelScope.launch {
            val bmp = stampRepo.loadStampBitmap(item) ?: return@launch
            addTopLayerBitmap(bmp, item.name)
            if (mirrored) flipActiveLayerHorizontal()
        }
    }

    fun deleteStamp(stampId: String) {
        viewModelScope.launch {
            stampRepo.deleteStamp(stampId)
            refreshHomeLists()
        }
    }

    private fun pushUndoSnapshot() {
        val proj = _ui.value.project
        val activeId = proj.activeLayer?.id
        val maskCopy = activeId?.let { buffers[it]?.maskBytes?.copyOf() }
        undoManager.pushState(proj, activeId, maskCopy)
        _ui.update { it.copy(canUndo = undoManager.canUndo, canRedo = undoManager.canRedo) }
    }

    fun undo() {
        val proj = _ui.value.project
        val activeId = proj.activeLayer?.id
        val curMask = activeId?.let { buffers[it]?.maskBytes?.copyOf() }
        val restored = undoManager.undo(proj, activeId, curMask) ?: return
        applyRestoredSnapshot(restored.first, restored.second)
    }

    fun redo() {
        val proj = _ui.value.project
        val activeId = proj.activeLayer?.id
        val curMask = activeId?.let { buffers[it]?.maskBytes?.copyOf() }
        val restored = undoManager.redo(proj, activeId, curMask) ?: return
        applyRestoredSnapshot(restored.first, restored.second)
    }

    private fun applyRestoredSnapshot(restoredProj: ProjectState, restoredMask: ByteArray?) {
        val targetId = restoredProj.activeLayer?.id
        if (targetId != null && restoredMask != null) {
            buffers[targetId]?.let { buf ->
                buf.maskBytes = restoredMask
                buf.maskDirty = true
            }
        }
        _ui.update {
            it.copy(
                project = restoredProj,
                canUndo = undoManager.canUndo,
                canRedo = undoManager.canRedo
            )
        }
        syncRendererWithProject(restoredProj)
    }

    fun exportCompositeToGallery(asPng: Boolean = false) {
        val state = _ui.value.project
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true) }
            val uri = withContext(Dispatchers.Default) {
                val rendered = OffscreenExporter.renderComposite(state, buffers)
                val out = BitmapUtils.saveToGallery(
                    getApplication(),
                    rendered,
                    "BlendForge_${System.currentTimeMillis()}",
                    asPng = asPng
                )
                rendered.recycle()
                out
            }
            _ui.update { it.copy(isBusy = false) }
            postToast(if (uri != null) "Saved to Pictures/BlendForge" else "Export failed")
        }
    }

    fun exportActiveLayerSticker() {
        val active = _ui.value.project.activeLayer ?: return
        val buf = buffers[active.id] ?: return
        viewModelScope.launch {
            _ui.update { it.copy(isBusy = true) }
            val uri = withContext(Dispatchers.Default) {
                val png = OffscreenExporter.exportLayerAsTransparentPng(active, buf)
                val out = BitmapUtils.saveToGallery(
                    getApplication(),
                    png,
                    "BlendForge_Sticker_${System.currentTimeMillis()}",
                    asPng = true
                )
                png.recycle()
                out
            }
            _ui.update { it.copy(isBusy = false) }
            postToast(if (uri != null) "Transparent PNG saved" else "Export failed")
        }
    }

    fun buildShareIntent(onReady: (Intent) -> Unit) {
        val state = _ui.value.project
        viewModelScope.launch {
            val intent = withContext(Dispatchers.Default) {
                val rendered = OffscreenExporter.renderComposite(state, buffers)
                val i = BitmapUtils.createShareIntent(getApplication(), rendered, asPng = false)
                rendered.recycle()
                i
            }
            onReady(intent)
        }
    }

    fun getActiveLayerBitmapForLoupe(): Bitmap? {
        val active = _ui.value.project.activeLayer ?: return null
        return buffers[active.id]?.sourceBitmap
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            settingsRepo.update(transform)
        }
    }

    private fun syncRendererWithProject(project: ProjectState) {
        renderer.canvasWidth = project.canvasWidth
        renderer.canvasHeight = project.canvasHeight
        renderer.layers = project.layers
        renderer.activeLayerId = project.activeLayer?.id
        requestRender?.invoke()
    }
}
