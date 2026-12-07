package com.blendforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.model.EditorToolMode
import com.blendforge.model.LayerAdjustments
import com.blendforge.model.UserSettings
import com.blendforge.model.ViewOverlayMode
import com.blendforge.model.WorkspaceMode
import com.blendforge.ui.*
import com.blendforge.ui.components.AdjustmentsOverlay
import com.blendforge.ui.components.BrushPopover
import com.blendforge.ui.components.LayerDrawer
import com.blendforge.ui.theme.BlendForgeColors

@Composable
internal fun BoxScope.EditorScreenChrome(
    ui: EditorUiState,
    settings: UserSettings,
    workspaceMode: WorkspaceMode,
    activePopover: ActivePopover,
    showPatchMatchRings: Boolean,
    placingAnchorPin: Boolean,
    onSetActivePopover: (ActivePopover) -> Unit,
    onOpenPatchMatchRings: () -> Unit,
    onOpenMaskUtilities: () -> Unit,
    onAddNewLayer: () -> Unit,
    onShowMenuSheet: () -> Unit,
    onShowWalkthrough: () -> Unit,
    onTogglePlacingAnchorPin: () -> Unit,
    viewModel: EditorViewModel
) {
    if (!ui.isFullScreenChromeHidden && !showPatchMatchRings) {
        when (activePopover) {
            ActivePopover.VIEW_MODE -> {
                Surface(
                    color = Color(0xF01C2226),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 60.dp)
                        .width(220.dp)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        ViewOverlayMode.entries.forEach { mode ->
                            val selected = ui.viewOverlayMode == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) BlendForgeColors.AccentCyanDim else Color.Transparent)
                                    .clickable { viewModel.setViewOverlayMode(mode) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    mode.label.uppercase(),
                                    color = if (selected) BlendForgeColors.AccentCyan else BlendForgeColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                        if (ui.viewOverlayMode == ViewOverlayMode.TRANSPARENT) {
                            Slider(
                                value = ui.transparentViewOpacity,
                                onValueChange = { viewModel.setTransparentViewOpacity(it) },
                                valueRange = 0.2f..0.9f,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                }
            }
            ActivePopover.ADJUSTMENTS -> {
                val topAdj = ui.project.activeLayer?.adjustments ?: LayerAdjustments()
                val bgAdj = ui.project.backgroundLayer?.adjustments ?: topAdj
                AdjustmentsOverlay(
                    workspaceMode = workspaceMode,
                    topAdjustments = topAdj,
                    bgAdjustments = bgAdj,
                    onUpdateTop = { viewModel.updateLayerAdjustments(false, it) },
                    onUpdateBg = { viewModel.updateLayerAdjustments(true, it) },
                    onReset = { forBg -> viewModel.resetAdjustments(forBg) },
                    onApplyDefringe = { viewModel.applyEdgeDefringe(it) },
                    onOpenPatchMatchRings = {
                        onSetActivePopover(ActivePopover.NONE)
                        onOpenPatchMatchRings()
                    },
                    onAutoGrainMatch = { viewModel.runAutoGrainMatch() }
                )
            }
            ActivePopover.BRUSH -> {
                BrushPopover(
                    workspaceMode = workspaceMode,
                    toolMode = ui.toolMode,
                    brush = ui.brush,
                    onUpdateBrush = { viewModel.updateBrush(it) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 60.dp)
                )
            }
            ActivePopover.LAYERS -> {
                LayerDrawer(
                    layers = ui.project.layers,
                    activeLayerId = ui.project.activeLayer?.id,
                    onSelectLayer = { viewModel.selectLayer(it) },
                    onToggleVisibility = { viewModel.toggleLayerVisibility(it) },
                    onToggleLock = { viewModel.toggleLayerLock(it) },
                    onMoveOrder = { id, up -> viewModel.moveLayerOrder(id, up) },
                    onDeleteLayer = { viewModel.deleteLayer(it) },
                    onDuplicateActive = { viewModel.duplicateActiveLayer() },
                    onAddNewLayer = { onAddNewLayer() },
                    onOpenMaskUtilities = {
                        onSetActivePopover(ActivePopover.NONE)
                        onOpenMaskUtilities()
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 60.dp)
                )
            }
            ActivePopover.NONE -> Unit
        }

        Surface(
            color = Color(0xEB151A1D),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { onSetActivePopover(ActivePopover.NONE); onShowMenuSheet() }) {
                    Icon(Icons.Default.Menu, contentDescription = "Menu", tint = BlendForgeColors.TextPrimary)
                }
                IconButton(onClick = { onShowWalkthrough() }) {
                    Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Guide", tint = BlendForgeColors.TextSecondary)
                }
                IconButton(onClick = {
                    onSetActivePopover(if (activePopover == ActivePopover.VIEW_MODE) ActivePopover.NONE else ActivePopover.VIEW_MODE)
                }) {
                    Icon(
                        Icons.Default.Layers,
                        contentDescription = "View Mode",
                        tint = if (activePopover == ActivePopover.VIEW_MODE || ui.viewOverlayMode != ViewOverlayMode.NORMAL)
                            BlendForgeColors.AccentCyan else BlendForgeColors.TextPrimary
                    )
                }

                Surface(
                    color = BlendForgeColors.AccentCyanDim,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.clickable {
                        val all = WorkspaceMode.entries
                        val next = all[(workspaceMode.ordinal + 1) % all.size]
                        viewModel.setWorkspaceMode(next)
                    }
                ) {
                    Text(
                        workspaceMode.label,
                        color = BlendForgeColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }

                IconButton(onClick = { viewModel.setCompareOriginal(!ui.isComparingOriginal) }) {
                    Icon(
                        Icons.Default.Compare,
                        contentDescription = "Compare Before/After",
                        tint = if (ui.isComparingOriginal) BlendForgeColors.AccentCyan else BlendForgeColors.TextSecondary
                    )
                }

                IconButton(onClick = {
                    onSetActivePopover(if (activePopover == ActivePopover.ADJUSTMENTS) ActivePopover.NONE else ActivePopover.ADJUSTMENTS)
                }) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = "Adjustments",
                        tint = if (activePopover == ActivePopover.ADJUSTMENTS) BlendForgeColors.AccentCyan else BlendForgeColors.TextPrimary
                    )
                }
                IconButton(onClick = {
                    onSetActivePopover(if (activePopover == ActivePopover.BRUSH) ActivePopover.NONE else ActivePopover.BRUSH)
                }) {
                    Icon(
                        Icons.Default.Brush,
                        contentDescription = "Brush",
                        tint = if (activePopover == ActivePopover.BRUSH) BlendForgeColors.AccentCyan else BlendForgeColors.TextPrimary
                    )
                }
                if (workspaceMode == WorkspaceMode.FULL) {
                    IconButton(onClick = {
                        onSetActivePopover(if (activePopover == ActivePopover.LAYERS) ActivePopover.NONE else ActivePopover.LAYERS)
                    }) {
                        Icon(
                            Icons.Default.GridOn,
                            contentDescription = "Layers",
                            tint = if (activePopover == ActivePopover.LAYERS) BlendForgeColors.AccentCyan else BlendForgeColors.TextPrimary
                        )
                    }
                }
                IconButton(enabled = ui.canUndo, onClick = { viewModel.undo() }) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo",
                        tint = if (ui.canUndo) BlendForgeColors.TextPrimary else BlendForgeColors.TextSecondary.copy(alpha = 0.35f)
                    )
                }
                if (ui.canRedo) {
                    IconButton(onClick = { viewModel.redo() }) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = BlendForgeColors.TextPrimary)
                    }
                }
            }
        }

        if (activePopover == ActivePopover.NONE) {
            if (ui.toolMode == EditorToolMode.MOVE_TOP && workspaceMode.ordinal >= WorkspaceMode.MEDIUM.ordinal) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 72.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val pinActive = ui.project.activeLayer?.transform?.anchorPinActive == true
                    Surface(
                        color = if (placingAnchorPin || pinActive) BlendForgeColors.AccentCyanDim else Color(0xCC181E21),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.clickable {
                            if (pinActive) viewModel.clearAnchorPin() else onTogglePlacingAnchorPin()
                        }
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PushPin, contentDescription = null, tint = BlendForgeColors.AccentCyan, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                when {
                                    placingAnchorPin -> "Tap eye to lock"
                                    pinActive -> "Clear Eye Pin"
                                    else -> "Eye Pin"
                                },
                                color = BlendForgeColors.TextPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Surface(
                        color = if (ui.showFaceAxisGuide) BlendForgeColors.AccentCyanDim else Color(0xCC181E21),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.clickable { viewModel.toggleFaceAxisGuide() }
                    ) {
                        Text(
                            "Face Guide",
                            color = BlendForgeColors.TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            } else if (ui.toolMode == EditorToolMode.FUR_EXTEND) {
                Surface(
                    color = Color(0xCC181E21),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 72.dp)
                        .clickable { viewModel.clearFurExtendSource() }
                ) {
                    Text(
                        if (ui.furSourceX == null) "Tap intact fur to set source" else "Tap here to re-sample fur source",
                        color = BlendForgeColors.AccentCyan,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Surface(
            color = Color(0xF014191C),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            val visibleTools = remember(workspaceMode, settings.pinnedMediumTools) {
                EditorToolMode.entries.filter { tool ->
                    tool.minTier.ordinal <= workspaceMode.ordinal ||
                        (workspaceMode == WorkspaceMode.MEDIUM && settings.pinnedMediumTools.contains(tool))
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleTools.forEach { tool ->
                    BottomToolButton(
                        tool = tool,
                        selected = ui.toolMode == tool,
                        onClick = {
                            viewModel.setToolMode(tool)
                            if (activePopover == ActivePopover.ADJUSTMENTS) onSetActivePopover(ActivePopover.NONE)
                        }
                    )
                }
            }
        }
    }
}
