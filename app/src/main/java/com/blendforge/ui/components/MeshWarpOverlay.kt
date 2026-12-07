package com.blendforge.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.model.LayerTransform
import com.blendforge.ui.theme.BlendForgeColors
import kotlin.math.hypot

/**
 * Interactive 4x4 Pin-Locked Mesh Warp & 2.5D Perspective Tilt overlay.
 * - Drag any unlocked cyan handle to deform the active layer's OpenGL vertex mesh in real time.
 * - Tap any handle to toggle Lock (Amber = locked anchor, e.g., lock an eye while raising a forehead).
 */
@Composable
fun MeshWarpOverlay(
    transform: LayerTransform,
    onUpdatePoint: (index: Int, newX: Float, newY: Float) -> Unit,
    onToggleLock: (index: Int) -> Unit,
    onUpdateTilt: (yaw: Float, pitch: Float) -> Unit,
    onReset: () -> Unit
) {
    var viewW by remember { mutableFloatStateOf(1f) }
    var viewH by remember { mutableFloatStateOf(1f) }
    var activeIndex by remember { mutableIntStateOf(-1) }

    val grid = if (transform.warpGrid.size == 16) transform.warpGrid else LayerTransform.defaultWarpGrid()

    // Map normalized [0..1] warp grid onto central 72% canvas rect for comfortable thumb dragging
    val padX = 0.14f
    val padY = 0.16f
    val spanX = 0.72f
    val spanY = 0.54f

    fun toScreen(nx: Float, ny: Float): Offset =
        Offset((padX + nx * spanX) * viewW, (padY + ny * spanY) * viewH)

    fun nearestIndex(pos: Offset): Int {
        var best = -1
        var bestDist = 48f
        grid.forEachIndexed { idx, pt ->
            val sp = toScreen(pt.x, pt.y)
            val d = hypot(pos.x - sp.x, pos.y - sp.y)
            if (d < bestDist) {
                bestDist = d
                best = idx
            }
        }
        return best
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged {
                viewW = it.width.coerceAtLeast(1).toFloat()
                viewH = it.height.coerceAtLeast(1).toFloat()
            }
            .pointerInput(grid) {
                detectTapGestures { pos ->
                    val idx = nearestIndex(pos)
                    if (idx >= 0) onToggleLock(idx)
                }
            }
            .pointerInput(grid) {
                detectDragGestures(
                    onDragStart = { start -> activeIndex = nearestIndex(start) },
                    onDragEnd = { activeIndex = -1 },
                    onDragCancel = { activeIndex = -1 }
                ) { change, drag ->
                    if (activeIndex in grid.indices) {
                        change.consume()
                        val pt = grid[activeIndex]
                        if (!pt.locked) {
                            val newX = pt.x + drag.x / (viewW * spanX)
                            val newY = pt.y + drag.y / (viewH * spanY)
                            onUpdatePoint(activeIndex, newX, newY)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Draw 4x4 grid edges
            for (r in 0..3) {
                for (c in 0..3) {
                    val p = toScreen(grid[r * 4 + c].x, grid[r * 4 + c].y)
                    if (c < 3) {
                        val right = toScreen(grid[r * 4 + (c + 1)].x, grid[r * 4 + (c + 1)].y)
                        drawLine(Color(0x8838BDF8), p, right, strokeWidth = 2f)
                    }
                    if (r < 3) {
                        val down = toScreen(grid[(r + 1) * 4 + c].x, grid[(r + 1) * 4 + c].y)
                        drawLine(Color(0x8838BDF8), p, down, strokeWidth = 2f)
                    }
                }
            }

            // Draw 16 draggable / lockable control vertices
            grid.forEachIndexed { idx, pt ->
                val sp = toScreen(pt.x, pt.y)
                val isLocked = pt.locked
                val fill = when {
                    isLocked -> Color(0xFFF59E0B)
                    idx == activeIndex -> Color.White
                    else -> BlendForgeColors.AccentCyan
                }
                drawCircle(Color(0xAA000000), radius = 11.dp.toPx(), center = sp)
                drawCircle(fill, radius = 7.dp.toPx(), center = sp)
                if (isLocked) {
                    drawCircle(Color(0xFFF59E0B), radius = 12.dp.toPx(), center = sp, style = Stroke(2.dp.toPx()))
                }
            }
        }

        Surface(
            color = Color(0xE8161C1F),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 78.dp, start = 14.dp, end = 14.dp)
                .fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Pin-Locked Mesh Warp & 2.5D Tilt (Tap dot to lock)",
                        color = BlendForgeColors.AccentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onReset) { Text("Reset", fontSize = 12.sp) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Yaw", color = BlendForgeColors.TextSecondary, fontSize = 11.sp, modifier = Modifier.width(40.dp))
                    Slider(
                        value = transform.tiltYaw,
                        onValueChange = { onUpdateTilt(it, transform.tiltPitch) },
                        valueRange = -0.45f..0.45f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pitch", color = BlendForgeColors.TextSecondary, fontSize = 11.sp, modifier = Modifier.width(40.dp))
                    Slider(
                        value = transform.tiltPitch,
                        onValueChange = { onUpdateTilt(transform.tiltYaw, it) },
                        valueRange = -0.45f..0.45f,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
