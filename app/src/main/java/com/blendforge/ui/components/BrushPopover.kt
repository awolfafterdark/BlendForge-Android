package com.blendforge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.model.BrushSettings
import com.blendforge.model.BrushTip
import com.blendforge.model.EditorToolMode
import com.blendforge.model.WorkspaceMode
import com.blendforge.ui.theme.BlendForgeColors

@Composable
fun BrushPopover(
    workspaceMode: WorkspaceMode,
    toolMode: EditorToolMode,
    brush: BrushSettings,
    onUpdateBrush: ((BrushSettings) -> BrushSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        color = Color(0xF01C2226),
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Size", color = BlendForgeColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(0.24f))
                Slider(
                    value = brush.sizePx,
                    onValueChange = { v -> onUpdateBrush { it.copy(sizePx = v) } },
                    valueRange = 6f..160f,
                    colors = SliderDefaults.colors(
                        thumbColor = BlendForgeColors.AccentCyan,
                        activeTrackColor = BlendForgeColors.AccentCyan
                    ),
                    modifier = Modifier.weight(0.76f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ClassicBrushDot(
                    soft = false,
                    translucent = false,
                    selected = brush.tip == BrushTip.HARD_CIRCLE && brush.opacity > 0.7f
                ) {
                    onUpdateBrush { it.copy(tip = BrushTip.HARD_CIRCLE, softness = 0.08f, opacity = 1.0f) }
                }
                ClassicBrushDot(
                    soft = true,
                    translucent = false,
                    selected = brush.tip == BrushTip.SOFT_CIRCLE && brush.opacity > 0.7f
                ) {
                    onUpdateBrush { it.copy(tip = BrushTip.SOFT_CIRCLE, softness = 0.65f, opacity = 1.0f) }
                }
                ClassicBrushDot(
                    soft = false,
                    translucent = true,
                    selected = brush.tip == BrushTip.HARD_CIRCLE && brush.opacity <= 0.7f
                ) {
                    onUpdateBrush { it.copy(tip = BrushTip.HARD_CIRCLE, softness = 0.1f, opacity = 0.45f) }
                }
                ClassicBrushDot(
                    soft = true,
                    translucent = true,
                    selected = brush.tip == BrushTip.SOFT_CIRCLE && brush.opacity <= 0.7f
                ) {
                    onUpdateBrush { it.copy(tip = BrushTip.SOFT_CIRCLE, softness = 0.75f, opacity = 0.42f) }
                }
            }

            if (workspaceMode.ordinal >= WorkspaceMode.MEDIUM.ordinal) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Softness", color = BlendForgeColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(0.24f))
                    Slider(
                        value = brush.softness,
                        onValueChange = { v -> onUpdateBrush { it.copy(softness = v) } },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(0.76f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Opacity", color = BlendForgeColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(0.24f))
                    Slider(
                        value = brush.opacity,
                        onValueChange = { v -> onUpdateBrush { it.copy(opacity = v) } },
                        valueRange = 0.08f..1f,
                        modifier = Modifier.weight(0.76f)
                    )
                }

                Text(
                    "Directional Fur & Organic Tips",
                    color = BlendForgeColors.AccentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val furTips = listOf(
                        BrushTip.SHORT_FUR,
                        BrushTip.WISPY_FUR,
                        BrushTip.CLUMPED_TUFT,
                        BrushTip.FINE_SCATTER
                    )
                    furTips.forEach { tip ->
                        FilterChip(
                            selected = brush.tip == tip,
                            onClick = { onUpdateBrush { it.copy(tip = tip) } },
                            label = { Text(tip.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BlendForgeColors.AccentCyanDim,
                                selectedLabelColor = BlendForgeColors.TextPrimary
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Edge Snap", color = BlendForgeColors.TextPrimary, fontSize = 13.sp)
                        Text("Automatically hugs subject edges", color = BlendForgeColors.TextSecondary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = brush.edgeSnap,
                        onCheckedChange = { v -> onUpdateBrush { it.copy(edgeSnap = v) } }
                    )
                }

                if (toolMode == EditorToolMode.SHADE) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !brush.shadeHighlight,
                            onClick = { onUpdateBrush { it.copy(shadeHighlight = false) } },
                            label = { Text("Contact Shadow (Burn)", fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = brush.shadeHighlight,
                            onClick = { onUpdateBrush { it.copy(shadeHighlight = true) } },
                            label = { Text("Rim Light (Dodge)", fontSize = 12.sp) }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Warmth", color = BlendForgeColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(0.24f))
                        Slider(
                            value = brush.shadeWarmth,
                            onValueChange = { v -> onUpdateBrush { it.copy(shadeWarmth = v) } },
                            valueRange = -1f..1f,
                            modifier = Modifier.weight(0.76f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicBrushDot(
    soft: Boolean,
    translucent: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val alpha = if (translucent) 0.45f else 0.95f
    val borderColor = if (selected) BlendForgeColors.AccentCyan else Color.Transparent
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(2.dp, borderColor, RoundedCornerShape(8.dp))
            .background(if (selected) Color(0x3338BDF8) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val color = Color.White.copy(alpha = alpha)
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(
                    if (soft) {
                        Brush.radialGradient(listOf(color, color.copy(alpha = 0f)))
                    } else {
                        Brush.radialGradient(listOf(color, color))
                    }
                )
        )
    }
}
