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

// --- Transform, Anchor Pin, 2.5D Tilt & Warp ---

fun EditorViewModel.transformActiveLayer(dxNorm: Float, dyNorm: Float, scaleFactor: Float, rotationDeltaDeg: Float) {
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

fun EditorViewModel.flipActiveLayerHorizontal() {
    pushUndoSnapshot()
    updateActiveLayerTransform { it.copy(flipHorizontal = !it.flipHorizontal) }
}

fun EditorViewModel.flipActiveLayerVertical() {
    pushUndoSnapshot()
    updateActiveLayerTransform { it.copy(flipVertical = !it.flipVertical) }
}

fun EditorViewModel.setAnchorPin(normX: Float, normY: Float) {
    updateActiveLayerTransform {
        it.copy(
            anchorPinX = normX.coerceIn(0f, 1f),
            anchorPinY = normY.coerceIn(0f, 1f),
            anchorPinActive = true
        )
    }
    postToast("Eye/Anchor pin locked")
}

fun EditorViewModel.clearAnchorPin() {
    updateActiveLayerTransform { it.copy(anchorPinActive = false) }
}

fun EditorViewModel.updateTilt(yaw: Float, pitch: Float) {
    updateActiveLayerTransform {
        it.copy(
            tiltYaw = yaw.coerceIn(-0.45f, 0.45f),
            tiltPitch = pitch.coerceIn(-0.45f, 0.45f)
        )
    }
}

fun EditorViewModel.updateWarpControlPoint(index: Int, newX: Float, newY: Float) {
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

fun EditorViewModel.toggleWarpPointLock(index: Int) {
    updateActiveLayerTransform { t ->
        val grid = t.warpGrid.toMutableList()
        if (index in grid.indices) {
            grid[index] = grid[index].copy(locked = !grid[index].locked)
        }
        t.copy(warpGrid = grid)
    }
}

fun EditorViewModel.resetWarpAndTilt() {
    pushUndoSnapshot()
    updateActiveLayerTransform {
        it.copy(tiltYaw = 0f, tiltPitch = 0f, warpGrid = LayerTransform.defaultWarpGrid())
    }
}

private fun EditorViewModel.updateActiveLayerTransform(block: (LayerTransform) -> LayerTransform) {
    val proj = _ui.value.project
    val active = proj.activeLayer ?: return
    val updatedLayers = proj.layers.map { l ->
        if (l.id == active.id) l.copy(transform = block(l.transform)) else l
    }
    val next = proj.copy(layers = updatedLayers)
    _ui.update { it.copy(project = next) }
    syncRendererWithProject(next)
}
