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

fun EditorViewModel.beginStroke(screenX: Float, screenY: Float, viewW: Int, viewH: Int) {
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
    strokeStartX = lx
    strokeStartY = ly
    lastStrokeX = lx
    lastStrokeY = ly
    strokeSeed += 37

    if (mode == EditorToolMode.BG_HEAL) {
        bgHealTempMask = ByteArray(buf.sourceBitmap.width * buf.sourceBitmap.height)
    }
    if (mode == EditorToolMode.FLOW_SYNTH) {
        flowSynthGapMask = ByteArray(buf.sourceBitmap.width * buf.sourceBitmap.height)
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

fun EditorViewModel.continueStroke(screenX: Float, screenY: Float, viewW: Int, viewH: Int) {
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

fun EditorViewModel.endStroke() {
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
    } else if (mode == EditorToolMode.FLOW_SYNTH) {
        val active = _ui.value.project.activeLayer
        val buf = active?.let { buffers[it.id] }
        val gMask = flowSynthGapMask
        val curMask = buf?.maskBytes
        if (buf != null && gMask != null && curMask != null) {
            val flowDx = lastStrokeX - strokeStartX
            val flowDy = lastStrokeY - strokeStartY
            NativeBridge.applyFlowFurSynthesis(
                rgbaBitmap = buf.sourceBitmap,
                maskArray = curMask,
                gapMaskArray = gMask,
                flowDx = flowDx,
                flowDy = flowDy,
                seed = strokeSeed
            )
            buf.sourceDirty = true
            buf.maskDirty = true
            requestRender?.invoke()
            postToast("Synthesized directional fur into gap")
        }
        flowSynthGapMask = null
    }
    _ui.update { it.copy(isBrushing = false) }
    autoSaveProject()
}

fun EditorViewModel.clearFurExtendSource() {
    _ui.update { it.copy(furSourceX = null, furSourceY = null) }
    postToast("Tap fur to pick a new source spot")
}

private fun EditorViewModel.applyStrokeSegment(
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
        EditorToolMode.LIQUIFY -> {
            NativeBridge.applyLiquifyPush(
                rgbaBitmap = buf.sourceBitmap,
                maskArray = buf.maskBytes,
                x0 = x0, y0 = y0, x1 = x1, y1 = y1,
                radius = radiusPx,
                strength = brush.opacity
            )
            buf.sourceDirty = true
            buf.maskDirty = true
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
        EditorToolMode.FLOW_SYNTH -> {
            val gMask = flowSynthGapMask ?: return
            NativeBridge.applyBrushStroke(
                maskArray = gMask,
                sourceBitmap = null,
                width = w,
                height = h,
                x0 = x0, y0 = y0, x1 = x1, y1 = y1,
                radius = radiusPx,
                softness = 0.25f,
                opacity = 1.0f,
                tipType = 1,
                eraseMode = false,
                edgeSnap = false,
                seed = strokeSeed
            )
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
