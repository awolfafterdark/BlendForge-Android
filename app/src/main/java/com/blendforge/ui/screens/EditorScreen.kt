package com.blendforge.ui.screens

import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.blendforge.model.EditorToolMode
import com.blendforge.model.LayerAdjustments
import com.blendforge.model.ViewOverlayMode
import com.blendforge.model.WorkspaceMode
import com.blendforge.ui.EditorViewModel
import com.blendforge.ui.components.AdjustmentsOverlay
import com.blendforge.ui.components.BrushPopover
import com.blendforge.ui.components.EditorMenuSheet
import com.blendforge.ui.components.LayerDrawer
import com.blendforge.ui.components.SaveStampDialog
import com.blendforge.ui.components.StampManagerDialog
import com.blendforge.ui.components.WalkthroughOverlay
import com.blendforge.ui.theme.BlendForgeColors
import kotlin.math.abs

private enum class ActivePopover { NONE, VIEW_MODE, ADJUSTMENTS, BRUSH, LAYERS }
private enum class PickerAction { NONE, ADD_TOP, REPLACE_TOP, REPLACE_BG }

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onNavigateHome: () -> Unit,
    onNavigateNewSession: () -> Unit,
    onNavigateCutout: () -> Unit,
    onNavigateSettings: () -> Unit
) {
    val ui by viewModel.ui.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val context = LocalContext.current

    var activePopover by remember { mutableStateOf(ActivePopover.NONE) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showStampManager by remember { mutableStateOf(false) }
    var showSaveStampDialog by remember { mutableStateOf(false) }
    var showWalkthrough by remember { mutableStateOf(false) }
    var pickerAction by remember { mutableStateOf(PickerAction.NONE) }
    var placingAnchorPin by remember { mutableStateOf(false) }

    var canvasViewW by remember { mutableIntStateOf(1) }
    var canvasViewH by remember { mutableIntStateOf(1) }
    var lastTapTime by remember { mutableLongStateOf(0L) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(ui.statusToast) {
        ui.statusToast?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            when (pickerAction) {
                PickerAction.ADD_TOP -> viewModel.addTopLayerFromUri(uri)
                PickerAction.REPLACE_TOP -> viewModel.replaceActiveLayerFromUri(uri)
                PickerAction.REPLACE_BG -> viewModel.replaceBackgroundFromUri(uri)
                PickerAction.NONE -> Unit
            }
        }
        pickerAction = PickerAction.NONE
    }

    val workspaceMode = ui.project.workspaceMode

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BlendForgeColors.BgDeep)
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    canvasViewW = size.width.coerceAtLeast(1)
                    canvasViewH = size.height.coerceAtLeast(1)
                },
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setRenderer(viewModel.renderer)
                    renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                    viewModel.requestRender = { requestRender() }
                }
            },
            update = { glView ->
                viewModel.requestRender = { glView.requestRender() }
                glView.requestRender()
            }
        )

        DisposableEffect(Unit) {
            onDispose { viewModel.requestRender = null }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(ui.toolMode, placingAnchorPin, settings.doubleTapModeSwitch, settings.fullScreenEnabled) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downTime = System.currentTimeMillis()
                        val startPos = firstDown.position

                        if (placingAnchorPin) {
                            val normX = (startPos.x / canvasViewW.toFloat()).coerceIn(0f, 1f)
                            val normY = (startPos.y / canvasViewH.toFloat()).coerceIn(0f, 1f)
                            viewModel.setAnchorPin(normX, normY)
                            placingAnchorPin = false
                            return@awaitEachGesture
                        }

                        var maxPointers = 1
                        var moved = false
                        var brushStarted = false
                        val isBrushMode = ui.toolMode in setOf(
                            EditorToolMode.ERASE,
                            EditorToolMode.UNERASE,
                            EditorToolMode.SHADE,
                            EditorToolMode.MASK_SMUDGE,
                            EditorToolMode.FUR_EXTEND,
                            EditorToolMode.SEAM_MELT,
                            EditorToolMode.BG_HEAL
                        )

                        while (true) {
                            val event = awaitPointerEvent()
                            val activeChanges = event.changes.filter { it.pressed }
                            maxPointers = maxOf(maxPointers, activeChanges.size)
                            if (activeChanges.isEmpty()) break

                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val rot = event.calculateRotation()

                            if (abs(pan.x) > 1.5f || abs(pan.y) > 1.5f || abs(zoom - 1f) > 0.005f || abs(rot) > 0.5f) {
                                moved = true
                            }

                            if (activeChanges.size >= 2) {
                                if (brushStarted) {
                                    viewModel.endStroke()
                                    brushStarted = false
                                }
                                val dxNorm = (pan.x / canvasViewW.toFloat()) * 2f
                                val dyNorm = (pan.y / canvasViewH.toFloat()) * 2f
                                if (ui.toolMode == EditorToolMode.MOVE_TOP) {
                                    viewModel.transformActiveLayer(dxNorm, dyNorm, zoom, rot)
                                } else {
                                    viewModel.panAndZoomViewport(dxNorm, dyNorm, zoom)
                                }
                            } else if (activeChanges.size == 1 && maxPointers == 1) {
                                val pos = activeChanges.first().position
                                when {
                                    isBrushMode -> {
                                        if (!brushStarted) {
                                            if (activePopover != ActivePopover.NONE) activePopover = ActivePopover.NONE
                                            viewModel.beginStroke(pos.x, pos.y, canvasViewW, canvasViewH)
                                            brushStarted = true
                                        } else {
                                            viewModel.continueStroke(pos.x, pos.y, canvasViewW, canvasViewH)
                                        }
                                    }
                                    ui.toolMode == EditorToolMode.MOVE_TOP -> {
                                        val dxNorm = (pan.x / canvasViewW.toFloat()) * 2f
                                        val dyNorm = (pan.y / canvasViewH.toFloat()) * 2f
                                        viewModel.transformActiveLayer(dxNorm, dyNorm, 1f, 0f)
                                    }
                                    ui.toolMode == EditorToolMode.CHANGE_VIEW -> {
                                        val dxNorm = (pan.x / canvasViewW.toFloat()) * 2f
                                        val dyNorm = (pan.y / canvasViewH.toFloat()) * 2f
                                        viewModel.panAndZoomViewport(dxNorm, dyNorm, 1f)
                                    }
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }

                        if (brushStarted) {
                            viewModel.endStroke()
                        }

                        val elapsed = System.currentTimeMillis() - downTime
                        if (!moved && elapsed < 260L) {
                            when (maxPointers) {
                                2 -> viewModel.undo()
                                3 -> viewModel.redo()
                                1 -> {
                                    val now = System.currentTimeMillis()
                                    if (now - lastTapTime < 280L) {
                                        viewModel.toggleDoubleTapMode()
                                        lastTapTime = 0L
                                    } else {
                                        lastTapTime = now
                                        if (settings.fullScreenEnabled && activePopover == ActivePopover.NONE) {
                                            viewModel.toggleFullScreenChrome()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
        )

        if (ui.showFaceAxisGuide) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.46f
                drawLine(Color(0x8838BDF8), Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 2f)
                drawLine(Color(0x8838BDF8), Offset(0f, cy), Offset(size.width, cy), strokeWidth = 2f)
                drawCircle(Color(0x8838BDF8), radius = 14.dp.toPx(), center = Offset(cx - 56.dp.toPx(), cy), style = Stroke(2f))
                drawCircle(Color(0x8838BDF8), radius = 14.dp.toPx(), center = Offset(cx + 56.dp.toPx(), cy), style = Stroke(2f))
            }
        }

        if (settings.brushTipVisible && ui.isBrushing) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = (ui.brush.sizePx * 0.65f).coerceIn(8f, 180f),
                    center = Offset(ui.pointerScreenX, ui.pointerScreenY),
                    style = Stroke(width = 2.5f)
                )
            }
        }

        if (settings.brushMonitor && ui.isBrushing) {
            val loupeBmp = remember(ui.isBrushing, ui.pointerLayerX, ui.pointerLayerY) {
                buildLoupeCrop(viewModel.getActiveLayerBitmapForLoupe(), ui.pointerLayerX, ui.pointerLayerY)
            }
            if (loupeBmp != null) {
                Box(
                    modifier = Modifier
                        .align(if (settings.leftHandedMode) Alignment.TopEnd else Alignment.TopStart)
                        .padding(top = 64.dp, start = 14.dp, end = 14.dp)
                        .size(112.dp)
                        .clip(CircleShape)
                        .border(2.5.dp, BlendForgeColors.AccentCyan, CircleShape)
                        .background(Color.Black)
                ) {
                    Image(
                        bitmap = loupeBmp.asImageBitmap(),
                        contentDescription = "Brush Monitor",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = BlendForgeColors.AccentCyan,
                            radius = 12.dp.toPx(),
                            style = Stroke(width = 2f)
                        )
                    }
                }
            }
        }

        if (ui.toolMode == EditorToolMode.MESH_WARP && workspaceMode == WorkspaceMode.FULL) {
            val activeTransform = ui.project.activeLayer?.transform
            if (activeTransform != null) {
                Surface(
                    color = Color(0xE6181E21),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 82.dp, start = 14.dp, end = 14.dp)
                        .fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("2.5D Tilt & Warp", color = BlendForgeColors.AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { viewModel.resetWarpAndTilt() }) { Text("Reset", fontSize = 12.sp) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Yaw", color = BlendForgeColors.TextSecondary, fontSize = 11.sp, modifier = Modifier.width(42.dp))
                            Slider(
                                value = activeTransform.tiltYaw,
                                onValueChange = { viewModel.updateTilt(it, activeTransform.tiltPitch) },
                                valueRange = -0.45f..0.45f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Pitch", color = BlendForgeColors.TextSecondary, fontSize = 11.sp, modifier = Modifier.width(42.dp))
                            Slider(
                                value = activeTransform.tiltPitch,
                                onValueChange = { viewModel.updateTilt(activeTransform.tiltYaw, it) },
                                valueRange = -0.45f..0.45f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (!ui.isFullScreenChromeHidden) {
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
                        onApplyDefringe = { viewModel.applyEdgeDefringe(it) },
                        onPatchColorMatch = { viewModel.runAutoPatchColorMatch() },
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
                        onAddNewLayer = {
                            pickerAction = PickerAction.ADD_TOP
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onInvertMask = { viewModel.invertActiveMask() },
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
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { activePopover = ActivePopover.NONE; showMenuSheet = true }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu", tint = BlendForgeColors.TextPrimary)
                    }
                    IconButton(onClick = { showWalkthrough = true }) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Guide", tint = BlendForgeColors.TextSecondary)
                    }
                    IconButton(onClick = {
                        activePopover = if (activePopover == ActivePopover.VIEW_MODE) ActivePopover.NONE else ActivePopover.VIEW_MODE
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    IconButton(onClick = {
                        activePopover = if (activePopover == ActivePopover.ADJUSTMENTS) ActivePopover.NONE else ActivePopover.ADJUSTMENTS
                    }) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = "Adjustments",
                            tint = if (activePopover == ActivePopover.ADJUSTMENTS) BlendForgeColors.AccentCyan else BlendForgeColors.TextPrimary
                        )
                    }
                    IconButton(onClick = {
                        activePopover = if (activePopover == ActivePopover.BRUSH) ActivePopover.NONE else ActivePopover.BRUSH
                    }) {
                        Icon(
                            Icons.Default.Brush,
                            contentDescription = "Brush",
                            tint = if (activePopover == ActivePopover.BRUSH) BlendForgeColors.AccentCyan else BlendForgeColors.TextPrimary
                        )
                    }
                    if (workspaceMode == WorkspaceMode.FULL) {
                        IconButton(onClick = {
                            activePopover = if (activePopover == ActivePopover.LAYERS) ActivePopover.NONE else ActivePopover.LAYERS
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

            if (ui.toolMode == EditorToolMode.MOVE_TOP && workspaceMode.ordinal >= WorkspaceMode.MEDIUM.ordinal && activePopover == ActivePopover.NONE) {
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
                            if (pinActive) viewModel.clearAnchorPin() else placingAnchorPin = !placingAnchorPin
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
                                if (activePopover == ActivePopover.ADJUSTMENTS) activePopover = ActivePopover.NONE
                            }
                        )
                    }
                }
            }
        }

        if (ui.isBusy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = BlendForgeColors.AccentCyan)
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 76.dp)
        )
    }

    if (showMenuSheet) {
        EditorMenuSheet(
            onDismiss = { showMenuSheet = false },
            onStartNewSession = {
                viewModel.saveCurrentSession(showToast = false)
                onNavigateNewSession()
            },
            onLoadSavedSession = {
                viewModel.saveCurrentSession(showToast = false)
                onNavigateHome()
            },
            onAddTopImage = {
                pickerAction = PickerAction.ADD_TOP
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onReplaceTopImage = {
                pickerAction = PickerAction.REPLACE_TOP
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onReplaceBackground = {
                pickerAction = PickerAction.REPLACE_BG
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onOpenStampManager = { showStampManager = true },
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
            onStampActiveLayer = { showSaveStampDialog = true },
            onFlipHorizontal = { viewModel.flipActiveLayerHorizontal() },
            onOpenSettings = onNavigateSettings
        )
    }

    if (showSaveStampDialog) {
        SaveStampDialog(
            onDismiss = { showSaveStampDialog = false },
            onConfirm = { name, angle ->
                showSaveStampDialog = false
                viewModel.stampActiveLayer(name, angle)
            }
        )
    }

    if (showStampManager) {
        StampManagerDialog(
            stamps = ui.stamps,
            onInsert = { item, mirror -> viewModel.insertStamp(item, mirror) },
            onDelete = { viewModel.deleteStamp(it) },
            onDismiss = { showStampManager = false }
        )
    }

    if (showWalkthrough) {
        WalkthroughOverlay(onDismiss = { showWalkthrough = false })
    }
}

@Composable
private fun BottomToolButton(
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
        EditorToolMode.FUR_EXTEND -> Icons.Default.Brush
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

private fun buildLoupeCrop(source: Bitmap?, layerX: Float, layerY: Float): Bitmap? {
    if (source == null || source.isRecycled) return null
    val cropSize = (minOf(source.width, source.height) * 0.16f).toInt().coerceIn(48, 220)
    val left = (layerX.toInt() - cropSize / 2).coerceIn(0, (source.width - cropSize).coerceAtLeast(0))
    val top = (layerY.toInt() - cropSize / 2).coerceIn(0, (source.height - cropSize).coerceAtLeast(0))
    val w = cropSize.coerceAtMost(source.width - left)
    val h = cropSize.coerceAtMost(source.height - top)
    if (w <= 0 || h <= 0) return null
    return runCatching { Bitmap.createBitmap(source, left, top, w, h) }.getOrNull()
}
