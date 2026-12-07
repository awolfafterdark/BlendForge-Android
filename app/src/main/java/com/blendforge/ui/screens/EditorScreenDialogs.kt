package com.blendforge.ui.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.model.EditorToolMode
import com.blendforge.ui.*
import com.blendforge.ui.components.EditorMenuSheet
import com.blendforge.ui.components.MaskUtilitiesSheet
import com.blendforge.ui.components.SaveStampDialog
import com.blendforge.ui.components.StampManagerDialog
import com.blendforge.ui.components.WalkthroughOverlay
import com.blendforge.ui.theme.BlendForgeColors

@Composable
internal fun EditorScreenDialogs(
    context: Context,
    ui: EditorUiState,
    viewModel: EditorViewModel,
    showMaskUtilities: Boolean,
    showMenuSheet: Boolean,
    showSaveStampDialog: Boolean,
    showStampManager: Boolean,
    showWalkthrough: Boolean,
    onDismissMaskUtilities: () -> Unit,
    onDismissMenuSheet: () -> Unit,
    onShowSaveStampDialog: () -> Unit,
    onDismissSaveStampDialog: () -> Unit,
    onShowStampManager: () -> Unit,
    onDismissStampManager: () -> Unit,
    onDismissWalkthrough: () -> Unit,
    onLaunchPicker: (PickerAction) -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateNewSession: () -> Unit,
    onNavigateCutout: () -> Unit,
    onNavigateSettings: () -> Unit
) {
    if (showMaskUtilities) {
        MaskUtilitiesSheet(
            onDismiss = { onDismissMaskUtilities() },
            onApplyMorphology = { exp, feath -> viewModel.applyMaskMorphology(exp, feath) },
            onInvertMask = { viewModel.invertActiveMask() },
            onResetMaskSolid = { viewModel.resetActiveMaskSolid() },
            onTuckBehindBgSubject = { viewModel.tuckActiveBehindBackgroundSubject() }
        )
    }

    if (showMenuSheet) {
        EditorMenuSheet(
            onDismiss = { onDismissMenuSheet() },
            onStartNewSession = {
                viewModel.saveCurrentSession(showToast = false)
                onNavigateNewSession()
            },
            onLoadSavedSession = {
                viewModel.saveCurrentSession(showToast = false)
                onNavigateHome()
            },
            onAddTopImage = { onLaunchPicker(PickerAction.ADD_TOP) },
            onReplaceTopImage = { onLaunchPicker(PickerAction.REPLACE_TOP) },
            onReplaceBackground = { onLaunchPicker(PickerAction.REPLACE_BG) },
            onOpenStampManager = { onShowStampManager() },
            onSaveImage = { viewModel.exportCompositeToGallery(asPng = false) },
            onExportTransparentPng = { viewModel.exportActiveLayerSticker() },
            onShareImage = {
                viewModel.buildShareIntent { intent ->
                    context.startActivity(android.content.Intent.createChooser(intent, "Share composite"))
                }
            },
            onSaveSession = { viewModel.saveCurrentSession(showToast = true) },
            onRunMagicCutout = {
                if (viewModel.prepareMagicCutoutForActiveLayer()) {
                    onNavigateCutout()
                    viewModel.runMagicCutout(null)
                }
            },
            onStampActiveLayer = { onShowSaveStampDialog() },
            onFlipHorizontal = { viewModel.flipActiveLayerHorizontal() },
            onOpenSettings = onNavigateSettings
        )
    }

    if (showSaveStampDialog) {
        SaveStampDialog(
            onDismiss = { onDismissSaveStampDialog() },
            onConfirm = { name, angle ->
                onDismissSaveStampDialog()
                viewModel.stampActiveLayer(name, angle)
            }
        )
    }

    if (showStampManager) {
        StampManagerDialog(
            stamps = ui.stamps,
            onInsert = { item, mirror -> viewModel.insertStamp(item, mirror) },
            onDelete = { viewModel.deleteStamp(it) },
            onDismiss = { onDismissStampManager() }
        )
    }

    if (showWalkthrough) {
        WalkthroughOverlay(onDismiss = { onDismissWalkthrough() })
    }
}

@Composable
internal fun BottomToolButton(
    tool: EditorToolMode,
    selected: Boolean,
    onClick: () -> Unit
) {
    val icon: ImageVector = when (tool) {
        EditorToolMode.CHANGE_VIEW -> Icons.Default.ZoomIn
        EditorToolMode.MOVE_TOP -> Icons.Default.OpenWith
        EditorToolMode.ERASE -> Icons.Default.CleaningServices
        EditorToolMode.UNERASE -> Icons.Default.Brush
        EditorToolMode.SHADE -> Icons.Default.Contrast
        EditorToolMode.MASK_SMUDGE -> Icons.Default.AutoFixHigh
        EditorToolMode.MESH_WARP -> Icons.Default.GridOn
        EditorToolMode.LIQUIFY -> Icons.Default.Gesture
        EditorToolMode.FUR_EXTEND -> Icons.Default.Texture
        EditorToolMode.FLOW_SYNTH -> Icons.Default.AutoFixHigh
        EditorToolMode.SEAM_MELT -> Icons.Default.AutoFixHigh
        EditorToolMode.BG_HEAL -> Icons.Default.Healing
    }

    val tint = if (selected) BlendForgeColors.AccentCyan else BlendForgeColors.TextSecondary
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0x2838BDF8) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = tool.label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            tool.label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

internal fun buildLoupeCrop(source: Bitmap?, layerX: Float, layerY: Float): Bitmap? {
    if (source == null || source.isRecycled) return null
    val cropSize = (minOf(source.width, source.height) * 0.16f).toInt().coerceIn(48, 220)
    val left = (layerX.toInt() - cropSize / 2).coerceIn(0, (source.width - cropSize).coerceAtLeast(0))
    val top = (layerY.toInt() - cropSize / 2).coerceIn(0, (source.height - cropSize).coerceAtLeast(0))
    val w = cropSize.coerceAtMost(source.width - left)
    val h = cropSize.coerceAtMost(source.height - top)
    if (w <= 0 || h <= 0) return null
    return runCatching { Bitmap.createBitmap(source, left, top, w, h) }.getOrNull()
}
