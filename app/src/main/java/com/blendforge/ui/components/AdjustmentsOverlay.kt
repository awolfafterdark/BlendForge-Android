package com.blendforge.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.model.BlendModeType
import com.blendforge.model.LayerAdjustments
import com.blendforge.model.WorkspaceMode
import com.blendforge.ui.theme.BlendForgeColors

@Composable
fun AdjustmentsOverlay(
    workspaceMode: WorkspaceMode,
    topAdjustments: LayerAdjustments,
    bgAdjustments: LayerAdjustments,
    onUpdateTop: ((LayerAdjustments) -> LayerAdjustments) -> Unit,
    onUpdateBg: ((LayerAdjustments) -> LayerAdjustments) -> Unit,
    onReset: (Boolean) -> Unit,
    onApplyDefringe: (Float) -> Unit,
    onOpenPatchMatchRings: () -> Unit,
    onAutoGrainMatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingBackground by remember { mutableStateOf(false) }
    var activeSliderKey by remember { mutableStateOf<String?>(null) }

    val adj = if (editingBackground) bgAdjustments else topAdjustments
    val update: ((LayerAdjustments) -> LayerAdjustments) -> Unit =
        if (editingBackground) onUpdateBg else onUpdateTop

    val chromeAlpha by animateFloatAsState(
        targetValue = if (activeSliderKey == null) 1f else 0.0f,
        label = "adjChromeAlpha"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 56.dp, bottom = 72.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.alpha(chromeAlpha)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xDD14181A)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TabHeaderButton(
                    label = "TOP IMAGE",
                    selected = !editingBackground,
                    modifier = Modifier.weight(1f),
                    onClick = { editingBackground = false }
                )
                TabHeaderButton(
                    label = "BACKGROUND",
                    selected = editingBackground,
                    modifier = Modifier.weight(1f),
                    onClick = { editingBackground = true }
                )
                TextButton(onClick = { onReset(editingBackground) }) {
                    Text("Reset", color = BlendForgeColors.TextSecondary, fontSize = 12.sp)
                }
            }

            if (!editingBackground) {
                FadeAwaySliderRow(
                    key = "opacity",
                    label = "OPACITY",
                    value = adj.opacity,
                    range = 0f..1f,
                    activeKey = activeSliderKey,
                    onActiveChange = { activeSliderKey = it },
                    onValueChange = { v -> update { it.copy(opacity = v) } }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xCC121618))
                        .clickable {
                            val all = BlendModeType.entries
                            val next = all[(adj.blendMode.ordinal + 1) % all.size]
                            update { it.copy(blendMode = next) }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("BLEND MODE", color = BlendForgeColors.TextSecondary, fontSize = 12.sp)
                    Text(
                        adj.blendMode.label.uppercase(),
                        color = BlendForgeColors.AccentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (workspaceMode.ordinal >= WorkspaceMode.MEDIUM.ordinal) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xCC121618))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenPatchMatchRings,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = BlendForgeColors.AccentCyanDim,
                                contentColor = BlendForgeColors.TextPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Patch Color Match", fontSize = 12.sp)
                        }
                        FilledTonalButton(
                            onClick = onAutoGrainMatch,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = BlendForgeColors.BgCard,
                                contentColor = BlendForgeColors.TextPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Auto Grain", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            FadeAwaySliderRow("brightness", "BRIGHTNESS", adj.brightness, -1f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                update { it.copy(brightness = v) }
            }
            FadeAwaySliderRow("contrast", "CONTRAST", adj.contrast, -1f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                update { it.copy(contrast = v) }
            }
            FadeAwaySliderRow("shadow", "SHADOW RECOVERY", adj.shadowRecovery, 0f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                update { it.copy(shadowRecovery = v) }
            }
            FadeAwaySliderRow("saturation", "SATURATION", adj.saturation, -1f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                update { it.copy(saturation = v) }
            }
            FadeAwaySliderRow("temp", "COLOR TEMP.", adj.colorTemp, -1f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                update { it.copy(colorTemp = v) }
            }
            FadeAwaySliderRow("tint", "TINT", adj.tint, -1f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                update { it.copy(tint = v) }
            }
            FadeAwaySliderRow("hue", "HUE SHIFT", adj.hueShift, -1f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                update { it.copy(hueShift = v) }
            }

            if (workspaceMode.ordinal >= WorkspaceMode.MEDIUM.ordinal) {
                if (!editingBackground) {
                    FadeAwaySliderRow("defringe", "EDGE DEFRINGE", adj.edgeDefringe, 0f..1f, activeSliderKey, { activeSliderKey = it }, onFinished = {
                        onApplyDefringe(adj.edgeDefringe)
                    }) { v ->
                        update { it.copy(edgeDefringe = v) }
                    }
                }
                FadeAwaySliderRow("grain", "CAMERA GRAIN", adj.grain, 0f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                    update { it.copy(grain = v) }
                }
                FadeAwaySliderRow("softness", "LENS SOFTNESS", adj.softness, 0f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                    update { it.copy(softness = v) }
                }
            }

            if (workspaceMode == WorkspaceMode.FULL) {
                FadeAwaySliderRow("sw", "SHADOW WARMTH", adj.shadowWarmth, -1f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                    update { it.copy(shadowWarmth = v) }
                }
                FadeAwaySliderRow("mw", "MIDTONE WARMTH", adj.midtoneWarmth, -1f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                    update { it.copy(midtoneWarmth = v) }
                }
                FadeAwaySliderRow("hw", "HIGHLIGHT WARMTH", adj.highlightWarmth, -1f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                    update { it.copy(highlightWarmth = v) }
                }
                if (!editingBackground) {
                    FadeAwaySliderRow("dso", "CAST SHADOW", adj.dropShadowOpacity, 0f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                        update { it.copy(dropShadowOpacity = v) }
                    }
                    FadeAwaySliderRow("dsb", "SHADOW BLUR", adj.dropShadowBlur, 0f..1f, activeSliderKey, { activeSliderKey = it }) { v ->
                        update { it.copy(dropShadowBlur = v) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabHeaderButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clickable(onClick = onClick)
            .background(if (selected) Color(0xFF1F272B) else Color.Transparent)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) BlendForgeColors.AccentCyan else BlendForgeColors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun FadeAwaySliderRow(
    key: String,
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    activeKey: String?,
    onActiveChange: (String?) -> Unit,
    onFinished: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit
) {
    val visible = activeKey == null || activeKey == key
    val rowAlpha by animateFloatAsState(if (visible) 1f else 0f, label = "rowAlpha_$key")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(rowAlpha)
            .background(Color(0x99121618))
            .padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = BlendForgeColors.TextPrimary,
            fontSize = 11.sp,
            letterSpacing = 0.7.sp,
            modifier = Modifier.weight(0.42f)
        )
        Slider(
            value = value,
            onValueChange = {
                if (activeKey != key) onActiveChange(key)
                onValueChange(it)
            },
            onValueChangeFinished = {
                onActiveChange(null)
                onFinished?.invoke()
            },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = BlendForgeColors.AccentCyan,
                activeTrackColor = BlendForgeColors.AccentCyan,
                inactiveTrackColor = Color(0x6694A3B8)
            ),
            modifier = Modifier.weight(0.58f)
        )
    }
}
