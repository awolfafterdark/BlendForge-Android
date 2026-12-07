package com.blendforge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.model.LayerData
import com.blendforge.ui.theme.BlendForgeColors

@Composable
fun LayerDrawer(
    layers: List<LayerData>,
    activeLayerId: String?,
    onSelectLayer: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onMoveOrder: (String, Boolean) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onDuplicateActive: () -> Unit,
    onAddNewLayer: () -> Unit,
    onOpenMaskUtilities: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        color = Color(0xF21B2124),
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Layers (${layers.size})",
                    color = BlendForgeColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = onOpenMaskUtilities) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(" Mask", fontSize = 11.sp)
                    }
                    FilledTonalButton(onClick = onDuplicateActive) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(" Dup", fontSize = 11.sp)
                    }
                    FilledTonalButton(onClick = onAddNewLayer) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(" Add", fontSize = 11.sp)
                    }
                }
            }

            layers.asReversed().forEach { layer ->
                val isSelected = layer.id == activeLayerId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSelected) BlendForgeColors.AccentCyanDim.copy(alpha = 0.45f)
                            else BlendForgeColors.BgCard,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(enabled = !layer.isBackground) { onSelectLayer(layer.id) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onToggleVisibility(layer.id) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Visibility",
                            tint = if (layer.visible) BlendForgeColors.AccentCyan else BlendForgeColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            layer.name,
                            color = BlendForgeColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                        Text(
                            if (layer.isBackground) "Background" else "${(layer.adjustments.opacity * 100).toInt()}% • ${layer.adjustments.blendMode.label}",
                            color = BlendForgeColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    if (!layer.isBackground) {
                        IconButton(onClick = { onMoveOrder(layer.id, true) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = BlendForgeColors.TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onMoveOrder(layer.id, false) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = BlendForgeColors.TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onToggleLock(layer.id) }, modifier = Modifier.size(28.dp)) {
                            Icon(
                                if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = "Lock",
                                tint = if (layer.locked) BlendForgeColors.AccentCyan else BlendForgeColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (layers.size > 2) {
                            IconButton(onClick = { onDeleteLayer(layer.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = BlendForgeColors.DangerRed, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
