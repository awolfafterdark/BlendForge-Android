package com.blendforge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.model.FacingAngle
import com.blendforge.model.StampItem
import com.blendforge.ui.theme.BlendForgeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorMenuSheet(
    onDismiss: () -> Unit,
    onStartNewSession: () -> Unit,
    onLoadSavedSession: () -> Unit,
    onAddTopImage: () -> Unit,
    onReplaceTopImage: () -> Unit,
    onReplaceBackground: () -> Unit,
    onOpenStampManager: () -> Unit,
    onSaveImage: () -> Unit,
    onExportTransparentPng: () -> Unit,
    onShareImage: () -> Unit,
    onSaveSession: () -> Unit,
    onRunMagicCutout: () -> Unit,
    onStampActiveLayer: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onOpenSettings: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BlendForgeColors.BgSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            MenuRow(Icons.Default.Layers, "Start new session") { onDismiss(); onStartNewSession() }
            MenuRow(Icons.Default.FolderOpen, "Load saved session") { onDismiss(); onLoadSavedSession() }
            HorizontalDivider(color = BlendForgeColors.BorderSubtle)
            MenuRow(Icons.Default.AddPhotoAlternate, "Add new top layer") { onDismiss(); onAddTopImage() }
            MenuRow(Icons.Default.Collections, "Replace active top image") { onDismiss(); onReplaceTopImage() }
            MenuRow(Icons.Default.Collections, "Replace background") { onDismiss(); onReplaceBackground() }
            MenuRow(Icons.Default.BookmarkAdd, "Stamp Manager") { onDismiss(); onOpenStampManager() }
            HorizontalDivider(color = BlendForgeColors.BorderSubtle)
            MenuRow(Icons.Default.SaveAlt, "Save image to Gallery") { onDismiss(); onSaveImage() }
            MenuRow(Icons.Default.SaveAlt, "Export active layer as Transparent PNG") { onDismiss(); onExportTransparentPng() }
            MenuRow(Icons.Default.Share, "Share / Send image") { onDismiss(); onShareImage() }
            MenuRow(Icons.Default.Save, "Save current session") { onDismiss(); onSaveSession() }
            HorizontalDivider(color = BlendForgeColors.BorderSubtle)
            MenuRow(Icons.Default.AutoFixHigh, "Magic Cutout") { onDismiss(); onRunMagicCutout() }
            MenuRow(Icons.Default.BookmarkAdd, "Stamp active top image") { onDismiss(); onStampActiveLayer() }
            MenuRow(Icons.Default.Flip, "Flip top image horizontally") { onDismiss(); onFlipHorizontal() }
            HorizontalDivider(color = BlendForgeColors.BorderSubtle)
            MenuRow(Icons.Default.Settings, "Settings") { onDismiss(); onOpenSettings() }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = BlendForgeColors.AccentCyan, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, color = BlendForgeColors.TextPrimary, fontSize = 15.sp)
    }
}

@Composable
fun SaveStampDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, FacingAngle) -> Unit
) {
    var name by remember { mutableStateOf("Cutout Stamp") }
    var angle by remember { mutableStateOf(FacingAngle.FRONT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BlendForgeColors.BgSurface,
        title = { Text("Save to Stamp Library", color = BlendForgeColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Stamp name") },
                    singleLine = true
                )
                Text("Facing Angle Tag", color = BlendForgeColors.TextSecondary, fontSize = 12.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(angle.label, color = BlendForgeColors.AccentCyan, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = {
                        val all = FacingAngle.entries
                        angle = all[(angle.ordinal + 1) % all.size]
                    }) {
                        Text("Change Angle")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.ifBlank { "Stamp" }, angle) }) {
                Text("Save", color = BlendForgeColors.AccentCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun StampManagerDialog(
    stamps: List<StampItem>,
    onInsert: (StampItem, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BlendForgeColors.BgSurface,
        title = { Text("Stamp Manager", color = BlendForgeColors.TextPrimary) },
        text = {
            if (stamps.isEmpty()) {
                Text(
                    "No stamps saved yet. Mask a cutout in the editor and choose 'Stamp active top image' from the menu.",
                    color = BlendForgeColors.TextSecondary,
                    fontSize = 14.sp
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    stamps.forEach { stamp ->
                        Surface(
                            color = BlendForgeColors.BgCard,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stamp.name, color = BlendForgeColors.TextPrimary, fontSize = 14.sp)
                                    Text(stamp.facingAngle.label, color = BlendForgeColors.AccentCyan, fontSize = 11.sp)
                                }
                                TextButton(onClick = { onInsert(stamp, false); onDismiss() }) { Text("Add") }
                                TextButton(onClick = { onInsert(stamp, true); onDismiss() }) { Text("Mirror") }
                                IconButton(onClick = { onDelete(stamp.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = BlendForgeColors.DangerRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = BlendForgeColors.AccentCyan) }
        }
    )
}

@Composable
fun WalkthroughOverlay(onDismiss: () -> Unit) {
    val steps = remember {
        listOf(
            "1. Choose Top & Background" to "Start any session by picking a Background and Top Image from Gallery, Camera, or your Stamp Library.",
            "2. Instant Magic Cutout" to "On-device ML isolates your subject automatically. Inspect edges against Checkerboard, Red, Black, or White backdrops.",
            "3. Align & Lock Eyes" to "Use Move Top to drag, scale, and rotate. In Medium/Full modes, tap to drop an Eye Anchor-Pin so rotation pivots strictly around the eye.",
            "4. Precision Masking & Fur Brushes" to "Pinch-zoom with two fingers right inside Erase/Unerase. Double-tap to flip modes, and use Directional Fur brushes + Edge Snap for natural fur-to-skin thinning.",
            "5. Match Lighting & Tone" to "Drag any Adjustment slider to fade away the rest of the UI. Use Patch Color Match, Auto Grain, and Shade (Contact Shadow / Rim Light) to sell realism."
        )
    }
    var stepIdx by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE60B0F11))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = BlendForgeColors.BgSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("BlendForge Guide", color = BlendForgeColors.AccentCyan, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = onDismiss) { Text("Done", color = BlendForgeColors.AccentCyan) }
                }
                Text(
                    steps[stepIdx].first,
                    color = BlendForgeColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    steps[stepIdx].second,
                    color = BlendForgeColors.TextSecondary,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = stepIdx > 0,
                        onClick = { stepIdx-- }
                    ) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = BlendForgeColors.AccentCyan)
                    }
                    Text("${stepIdx + 1} / ${steps.size}", color = BlendForgeColors.TextSecondary, fontSize = 13.sp)
                    IconButton(
                        enabled = stepIdx < steps.lastIndex,
                        onClick = { stepIdx++ }
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = BlendForgeColors.AccentCyan)
                    }
                }
            }
        }
    }
}
