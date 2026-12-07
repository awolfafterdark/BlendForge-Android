package com.blendforge.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.blendforge.ui.theme.BlendForgeColors
import kotlin.math.hypot

/**
 * Interactive Two-Ring Patch-to-Patch Color & Lighting Matcher:
 * Drag the Gold ring onto target Background skin/hair and the Cyan ring onto Top Layer fur.
 */
@Composable
fun PatchMatchOverlay(
    onApplyMatch: (bgNormX: Float, bgNormY: Float, fgNormX: Float, fgNormY: Float, strength: Float) -> Unit,
    onDismiss: () -> Unit
) {
    var viewW by remember { mutableFloatStateOf(1f) }
    var viewH by remember { mutableFloatStateOf(1f) }

    var bgX by remember { mutableFloatStateOf(0.32f) }
    var bgY by remember { mutableFloatStateOf(0.42f) }
    var fgX by remember { mutableFloatStateOf(0.64f) }
    var fgY by remember { mutableFloatStateOf(0.50f) }
    var strength by remember { mutableFloatStateOf(0.85f) }
    var draggingBg by remember { mutableStateOf<Boolean?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged {
                viewW = it.width.coerceAtLeast(1).toFloat()
                viewH = it.height.coerceAtLeast(1).toFloat()
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start ->
                        val dBg = hypot(start.x - bgX * viewW, start.y - bgY * viewH)
                        val dFg = hypot(start.x - fgX * viewW, start.y - fgY * viewH)
                        draggingBg = if (dBg <= dFg) true else false
                    },
                    onDragEnd = { draggingBg = null },
                    onDragCancel = { draggingBg = null }
                ) { change, dragAmount ->
                    change.consume()
                    val dx = dragAmount.x / viewW
                    val dy = dragAmount.y / viewH
                    if (draggingBg == true) {
                        bgX = (bgX + dx).coerceIn(0.05f, 0.95f)
                        bgY = (bgY + dy).coerceIn(0.10f, 0.85f)
                    } else if (draggingBg == false) {
                        fgX = (fgX + dx).coerceIn(0.05f, 0.95f)
                        fgY = (fgY + dy).coerceIn(0.10f, 0.85f)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = 34.dp.toPx()
            val bgCenter = Offset(bgX * size.width, bgY * size.height)
            val fgCenter = Offset(fgX * size.width, fgY * size.height)

            // Connecting guide line
            drawLine(Color(0x88FFFFFF), bgCenter, fgCenter, strokeWidth = 2f)

            // Gold BG target ring
            drawCircle(Color(0x33F59E0B), radius = r, center = bgCenter)
            drawCircle(Color(0xFFF59E0B), radius = r, center = bgCenter, style = Stroke(3.dp.toPx()))

            // Cyan FG source ring
            drawCircle(Color(0x3338BDF8), radius = r, center = fgCenter)
            drawCircle(BlendForgeColors.AccentCyan, radius = r, center = fgCenter, style = Stroke(3.dp.toPx()))
        }

        Surface(
            color = Color(0xEC161C1F),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 82.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Patch-to-Patch Lighting Match",
                    color = BlendForgeColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Text(
                    "Drag Gold ring onto target skin/hair • Cyan ring onto fur",
                    color = BlendForgeColors.TextSecondary,
                    fontSize = 12.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Strength", color = BlendForgeColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
                    Slider(
                        value = strength,
                        onValueChange = { strength = it },
                        valueRange = 0.1f..1.0f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(onClick = {
                        onApplyMatch(bgX, bgY, fgX, fgY, strength)
                        onDismiss()
                    }) {
                        Text("Match Lighting")
                    }
                }
            }
        }
    }
}
