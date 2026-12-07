package com.blendforge.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.ui.theme.BlendForgeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MagicCutoutScreen(
    sourceBitmap: Bitmap?,
    maskBytes: ByteArray?,
    cutoutVersion: Int,
    isBusy: Boolean,
    onRunCutout: () -> Unit,
    onRefineStroke: (normX0: Float, normY0: Float, normX1: Float, normY1: Float, keepMode: Boolean) -> Unit,
    onSkip: () -> Unit,
    onDone: (autoDefringe: Boolean, featherPx: Int) -> Unit
) {
    var backdropIdx by remember { mutableIntStateOf(0) }
    var keepBrushMode by remember { mutableStateOf(true) }
    var refineActive by remember { mutableStateOf(false) }
    var autoDefringe by remember { mutableStateOf(true) }
    var boxW by remember { mutableFloatStateOf(1f) }
    var boxH by remember { mutableFloatStateOf(1f) }

    val previewBitmap = remember(sourceBitmap, maskBytes, cutoutVersion) {
        if (sourceBitmap == null) return@remember null
        if (maskBytes == null || maskBytes.size != sourceBitmap.width * sourceBitmap.height) {
            return@remember sourceBitmap
        }
        val w = sourceBitmap.width
        val h = sourceBitmap.height
        val out = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val a = maskBytes[i].toInt() and 0xFF
            px[i] = (a shl 24) or (px[i] and 0x00FFFFFF)
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        out
    }

    Scaffold(
        containerColor = BlendForgeColors.BgDeep,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Magic Cutout", color = BlendForgeColors.TextPrimary) },
                actions = {
                    if (maskBytes == null) {
                        TextButton(onClick = onSkip) {
                            Text("Skip", color = BlendForgeColors.AccentCyan, fontSize = 16.sp)
                        }
                    } else {
                        TextButton(onClick = { onDone(autoDefringe, 1) }) {
                            Text(
                                "Done",
                                color = BlendForgeColors.AccentCyan,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = BlendForgeColors.BgSurface
                )
            )
        },
        bottomBar = {
            Surface(color = BlendForgeColors.BgSurface) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = refineActive && keepBrushMode,
                            onClick = { refineActive = !(refineActive && keepBrushMode); keepBrushMode = true },
                            label = { Text("Keep +", fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = refineActive && !keepBrushMode,
                            onClick = { refineActive = !(refineActive && !keepBrushMode); keepBrushMode = false },
                            label = { Text("Remove -", fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = autoDefringe,
                            onClick = { autoDefringe = !autoDefringe },
                            label = { Text("Auto Defringe", fontSize = 12.sp) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onSkip) {
                            Icon(Icons.Default.Close, contentDescription = "Skip", tint = BlendForgeColors.AccentCyan)
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BackdropSwatch(0, backdropIdx == 0) { backdropIdx = 0 }
                            BackdropSwatch(1, backdropIdx == 1) { backdropIdx = 1 }
                            BackdropSwatch(2, backdropIdx == 2) { backdropIdx = 2 }
                            BackdropSwatch(3, backdropIdx == 3) { backdropIdx = 3 }
                        }

                        IconButton(onClick = onRunCutout, enabled = !isBusy) {
                            Icon(
                                Icons.Default.AutoFixHigh,
                                contentDescription = "Re-run Magic Cutout",
                                tint = BlendForgeColors.AccentCyan
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(2.dp, BlendForgeColors.AccentCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .onSizeChanged {
                        boxW = it.width.coerceAtLeast(1).toFloat()
                        boxH = it.height.coerceAtLeast(1).toFloat()
                    }
                    .pointerInput(refineActive, keepBrushMode) {
                        if (!refineActive) return@pointerInput
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val p1 = change.position
                            val p0 = p1 - dragAmount
                            onRefineStroke(
                                (p0.x / boxW).coerceIn(0f, 1f),
                                (p0.y / boxH).coerceIn(0f, 1f),
                                (p1.x / boxW).coerceIn(0f, 1f),
                                (p1.y / boxH).coerceIn(0f, 1f),
                                keepBrushMode
                            )
                        }
                    }
            ) {
                when (backdropIdx) {
                    0 -> CheckerboardBackdrop(Modifier.matchParentSize())
                    1 -> Box(Modifier.matchParentSize().background(Color(0xFF8C2626)))
                    2 -> Box(Modifier.matchParentSize().background(Color.Black))
                    3 -> Box(Modifier.matchParentSize().background(Color.White))
                }

                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Cutout Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isBusy) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color(0x88000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = BlendForgeColors.AccentCyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckerboardBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val tile = 18.dp.toPx()
        val cols = (size.width / tile).toInt() + 1
        val rows = (size.height / tile).toInt() + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val light = (r + c) % 2 == 0
                drawRect(
                    color = if (light) Color(0xFFD1D5DB) else Color(0xFF9CA3AF),
                    topLeft = Offset(c * tile, r * tile),
                    size = Size(tile, tile)
                )
            }
        }
    }
}

@Composable
private fun BackdropSwatch(type: Int, selected: Boolean, onClick: () -> Unit) {
    val borderColor = if (selected) BlendForgeColors.AccentCyan else BlendForgeColors.BorderSubtle
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(2.dp, borderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        when (type) {
            0 -> CheckerboardBackdrop(Modifier.fillMaxSize())
            1 -> Box(Modifier.fillMaxSize().background(Color(0xFF9E2B2B)))
            2 -> Box(Modifier.fillMaxSize().background(Color.Black))
            3 -> Box(Modifier.fillMaxSize().background(Color.White))
        }
    }
}
