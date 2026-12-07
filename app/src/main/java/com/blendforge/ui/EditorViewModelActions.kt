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

fun EditorViewModel.updateLayerAdjustments(forBackground: Boolean, block: (LayerAdjustments) -> LayerAdjustments) {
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

fun EditorViewModel.resetAdjustments(forBackground: Boolean) {
    pushUndoSnapshot()
    updateLayerAdjustments(forBackground) { LayerAdjustments() }
    postToast("Adjustments reset")
}

fun EditorViewModel.applyEdgeDefringe(strength: Float) {
    val active = _ui.value.project.activeLayer ?: return
    val buf = buffers[active.id] ?: return
    val mask = buf.maskBytes ?: return
    pushUndoSnapshot()
    NativeBridge.applyEdgeDefringe(buf.sourceBitmap, mask, strength.coerceIn(0f, 1f), 8)
    buf.sourceDirty = true
    updateLayerAdjustments(forBackground = false) { it.copy(edgeDefringe = strength) }
    postToast("Edge defringe applied")
}

fun EditorViewModel.runInteractivePatchColorMatch(
    bgNormX: Float,
    bgNormY: Float,
    fgNormX: Float,
    fgNormY: Float,
    intensity: Float
) {
    val bg = _ui.value.project.backgroundLayer?.let { buffers[it.id] } ?: return
    val active = _ui.value.project.activeLayer?.let { buffers[it.id] } ?: return
    pushUndoSnapshot()

    val deltas = NativeBridge.computePatchColorMatch(
        bgBitmap = bg.sourceBitmap,
        bgCx = bgNormX * bg.sourceBitmap.width,
        bgCy = bgNormY * bg.sourceBitmap.height,
        bgRadius = minOf(bg.sourceBitmap.width, bg.sourceBitmap.height) * 0.14f,
        fgBitmap = active.sourceBitmap,
        fgMaskArray = active.maskBytes,
        fgCx = fgNormX * active.sourceBitmap.width,
        fgCy = fgNormY * active.sourceBitmap.height,
        fgRadius = minOf(active.sourceBitmap.width, active.sourceBitmap.height) * 0.14f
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
    postToast("Matched skin/fur tone & warmth")
}

fun EditorViewModel.runAutoGrainMatch() {
    val bg = _ui.value.project.backgroundLayer?.let { buffers[it.id] } ?: return
    val grain = NativeBridge.estimateGrainLevel(bg.sourceBitmap)
    updateLayerAdjustments(forBackground = false) { it.copy(grain = grain) }
    postToast("Matched camera grain (${(grain * 100).roundToInt()}%)")
}

// --- Mask Utilities & AI Depth Tuck-Behind ---

fun EditorViewModel.applyMaskMorphology(expandRadius: Int, featherRadius: Int) {
    val active = _ui.value.project.activeLayer ?: return
    val buf = buffers[active.id] ?: return
    val mask = buf.maskBytes ?: return
    pushUndoSnapshot()
    NativeBridge.applyMaskMorphology(mask, buf.sourceBitmap.width, buf.sourceBitmap.height, expandRadius, featherRadius)
    buf.maskDirty = true
    requestRender?.invoke()
    postToast("Mask edge updated")
}

fun EditorViewModel.invertActiveMask() {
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

fun EditorViewModel.resetActiveMaskSolid() {
    val active = _ui.value.project.activeLayer ?: return
    val buf = buffers[active.id] ?: return
    pushUndoSnapshot()
    buf.maskBytes = BitmapUtils.createSolidMask(buf.sourceBitmap.width, buf.sourceBitmap.height)
    buf.maskDirty = true
    requestRender?.invoke()
    postToast("Mask restored")
}

fun EditorViewModel.tuckActiveBehindBackgroundSubject() {
    val bg = _ui.value.project.backgroundLayer?.let { buffers[it.id] } ?: return
    val active = _ui.value.project.activeLayer ?: return
    val activeBuf = buffers[active.id] ?: return
    val activeMask = activeBuf.maskBytes ?: return

    viewModelScope.launch {
        _ui.update { it.copy(isBusy = true) }
        val bgSubjectMask = MagicCutoutProcessor.extractForegroundMask(bg.sourceBitmap, null)
        pushUndoSnapshot()
        val aw = activeBuf.sourceBitmap.width
        val ah = activeBuf.sourceBitmap.height
        val bw = bg.sourceBitmap.width
        val bh = bg.sourceBitmap.height

        for (y in 0 until ah) {
            val by = ((y.toFloat() / ah) * bh).toInt().coerceIn(0, bh - 1)
            for (x in 0 until aw) {
                val bx = ((x.toFloat() / aw) * bw).toInt().coerceIn(0, bw - 1)
                val bgSub = bgSubjectMask[by * bw + bx].toInt() and 0xFF
                if (bgSub > 96) {
                    val cur = activeMask[y * aw + x].toInt() and 0xFF
                    val next = (cur * (255 - bgSub)) / 255
                    activeMask[y * aw + x] = next.toByte()
                }
            }
        }
        activeBuf.maskDirty = true
        _ui.update { it.copy(isBusy = false) }
        requestRender?.invoke()
        postToast("Tucked active layer behind background subject")
    }
}

// --- Multi-Layer Stack Management ---

fun EditorViewModel.addTopLayerFromUri(uri: Uri) {
    viewModelScope.launch {
        val bmp = withContext(Dispatchers.IO) { BitmapUtils.loadBitmapFromUri(getApplication(), uri) }
            ?: return@launch
        addTopLayerBitmap(bmp, "Layer ${_ui.value.project.layers.size}")
    }
}

fun EditorViewModel.addTopLayerBitmap(bmp: Bitmap, name: String) {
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

fun EditorViewModel.duplicateActiveLayer() {
    val active = _ui.value.project.activeLayer ?: return
    if (active.isBackground) return
    val buf = buffers[active.id] ?: return
    pushUndoSnapshot()

    val newId = UUID.randomUUID().toString()
    val copyLayer = active.copy(
        id = newId,
        name = "${active.name} Copy",
        imageFileName = "layer_$newId.png",
        maskFileName = "mask_$newId.bin",
        shadeFileName = "shade_$newId.png"
    )
    val copyBuf = LayerRuntimeBuffers(
        layerId = newId,
        sourceBitmap = buf.sourceBitmap.copy(Bitmap.Config.ARGB_8888, true),
        maskBytes = buf.maskBytes?.copyOf(),
        shadeBitmap = buf.shadeBitmap?.copy(Bitmap.Config.ARGB_8888, true)
    )
    buffers[newId] = copyBuf
    renderer.setLayerBuffer(copyBuf)

    val proj = _ui.value.project
    val next = proj.copy(layers = proj.layers + copyLayer, activeLayerId = newId)
    _ui.update { it.copy(project = next) }
    syncRendererWithProject(next)
    postToast("Layer duplicated")
}

fun EditorViewModel.replaceActiveLayerFromUri(uri: Uri) {
    viewModelScope.launch {
        val bmp = withContext(Dispatchers.IO) { BitmapUtils.loadBitmapFromUri(getApplication(), uri) }
            ?: return@launch
        replaceActiveLayerBitmap(bmp)
    }
}

fun EditorViewModel.replaceActiveLayerBitmap(bmp: Bitmap) {
    val active = _ui.value.project.activeLayer ?: return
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

fun EditorViewModel.replaceBackgroundFromUri(uri: Uri) {
    viewModelScope.launch {
        val bmp = withContext(Dispatchers.IO) { BitmapUtils.loadBitmapFromUri(getApplication(), uri) }
            ?: return@launch
        replaceBackgroundBitmap(bmp)
    }
}

fun EditorViewModel.replaceBackgroundBitmap(bmp: Bitmap) {
    val bg = _ui.value.project.backgroundLayer ?: return
    pushUndoSnapshot()
    val buf = LayerRuntimeBuffers(bg.id, bmp, null, null)
    buffers[bg.id] = buf
    renderer.setLayerBuffer(buf)
    val next = _ui.value.project.copy(canvasWidth = bmp.width, canvasHeight = bmp.height)
    _ui.update { it.copy(project = next) }
    syncRendererWithProject(next)
    autoSaveProject()
}

fun EditorViewModel.selectLayer(layerId: String) {
    val next = _ui.value.project.copy(activeLayerId = layerId)
    _ui.update { it.copy(project = next) }
    syncRendererWithProject(next)
}

fun EditorViewModel.toggleLayerVisibility(layerId: String) {
    val proj = _ui.value.project
    val next = proj.copy(
        layers = proj.layers.map { if (it.id == layerId) it.copy(visible = !it.visible) else it }
    )
    _ui.update { it.copy(project = next) }
    syncRendererWithProject(next)
}

fun EditorViewModel.toggleLayerLock(layerId: String) {
    val proj = _ui.value.project
    val next = proj.copy(
        layers = proj.layers.map { if (it.id == layerId) it.copy(locked = !it.locked) else it }
    )
    _ui.update { it.copy(project = next) }
}

fun EditorViewModel.deleteLayer(layerId: String) {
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

fun EditorViewModel.moveLayerOrder(layerId: String, moveUp: Boolean) {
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

// --- Stamps ---

fun EditorViewModel.stampActiveLayer(name: String, angle: FacingAngle = FacingAngle.FRONT) {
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

fun EditorViewModel.insertStamp(item: StampItem, mirrored: Boolean = false) {
    viewModelScope.launch {
        val bmp = stampRepo.loadStampBitmap(item) ?: return@launch
        addTopLayerBitmap(bmp, item.name)
        if (mirrored) flipActiveLayerHorizontal()
    }
}

fun EditorViewModel.deleteStamp(stampId: String) {
    viewModelScope.launch {
        stampRepo.deleteStamp(stampId)
        refreshHomeLists()
    }
}

// --- Undo / Redo ---

internal fun EditorViewModel.pushUndoSnapshot() {
    val proj = _ui.value.project
    val activeId = proj.activeLayer?.id
    val maskCopy = activeId?.let { buffers[it]?.maskBytes?.copyOf() }
    undoManager.pushState(proj, activeId, maskCopy)
    _ui.update { it.copy(canUndo = undoManager.canUndo, canRedo = undoManager.canRedo) }
}

fun EditorViewModel.undo() {
    val proj = _ui.value.project
    val activeId = proj.activeLayer?.id
    val curMask = activeId?.let { buffers[it]?.maskBytes?.copyOf() }
    val restored = undoManager.undo(proj, activeId, curMask) ?: return
    applyRestoredSnapshot(restored.first, restored.second)
}

fun EditorViewModel.redo() {
    val proj = _ui.value.project
    val activeId = proj.activeLayer?.id
    val curMask = activeId?.let { buffers[it]?.maskBytes?.copyOf() }
    val restored = undoManager.redo(proj, activeId, curMask) ?: return
    applyRestoredSnapshot(restored.first, restored.second)
}

private fun EditorViewModel.applyRestoredSnapshot(restoredProj: ProjectState, restoredMask: ByteArray?) {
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

// --- Export & Share ---

fun EditorViewModel.exportCompositeToGallery(asPng: Boolean = false) {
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

fun EditorViewModel.exportActiveLayerSticker() {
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

fun EditorViewModel.buildShareIntent(onReady: (Intent) -> Unit) {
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

fun EditorViewModel.getActiveLayerBitmapForLoupe(): Bitmap? {
    val active = _ui.value.project.activeLayer ?: return null
    return buffers[active.id]?.sourceBitmap
}

fun EditorViewModel.updateSettings(transform: (UserSettings) -> UserSettings) {
    viewModelScope.launch {
        settingsRepo.update(transform)
    }
}

internal fun EditorViewModel.syncRendererWithProject(project: ProjectState) {
    renderer.canvasWidth = project.canvasWidth
    renderer.canvasHeight = project.canvasHeight
    renderer.layers = if (_ui.value.isComparingOriginal) {
        project.layers.filter { it.isBackground }
    } else {
        project.layers
    }
    renderer.activeLayerId = project.activeLayer?.id
    requestRender?.invoke()
}
