package com.blendforge.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.model.EditorToolMode
import com.blendforge.model.SaveCameraBehavior
import com.blendforge.model.UserSettings
import com.blendforge.model.WorkspaceMode
import com.blendforge.ui.theme.BlendForgeColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit,
    onDone: () -> Unit
) {
    Scaffold(
        containerColor = BlendForgeColors.BgDeep,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Settings", color = BlendForgeColors.TextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = BlendForgeColors.AccentCyan
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onDone) {
                        Text("Done", color = BlendForgeColors.AccentCyan, fontSize = 16.sp)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = BlendForgeColors.BgSurface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            item {
                CycleSettingRow(
                    title = "Default Workspace Mode",
                    value = settings.defaultWorkspaceMode.label,
                    subtitle = settings.defaultWorkspaceMode.subtitle,
                    onClick = {
                        val all = WorkspaceMode.entries
                        val next = all[(settings.defaultWorkspaceMode.ordinal + 1) % all.size]
                        onUpdate { it.copy(defaultWorkspaceMode = next) }
                    }
                )
            }
            item {
                ToggleSettingRow(
                    title = "Remember workspace mode per project",
                    subtitle = "Automatically restore the mode you last used on each saved session.",
                    checked = settings.rememberModePerProject,
                    onCheckedChange = { v -> onUpdate { it.copy(rememberModePerProject = v) } }
                )
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text("Pin Full Tools to Medium Bar", color = BlendForgeColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text("Keep your favorite Studio tools one tap away inside Medium mode.", color = BlendForgeColors.TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorToolMode.entries.filter { it.minTier == WorkspaceMode.FULL }.forEach { tool ->
                            val pinned = settings.pinnedMediumTools.contains(tool)
                            FilterChip(
                                selected = pinned,
                                onClick = {
                                    onUpdate { s ->
                                        val next = s.pinnedMediumTools.toMutableList()
                                        if (next.contains(tool)) next.remove(tool) else next.add(tool)
                                        s.copy(pinnedMediumTools = next)
                                    }
                                },
                                label = { Text(tool.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
                HorizontalDivider(color = BlendForgeColors.BorderSubtle)
            }
            item {
                ToggleSettingRow(
                    title = "Brush monitor",
                    subtitle = "Shows a picture-in-picture magnified view of the area around the brush.",
                    checked = settings.brushMonitor,
                    onCheckedChange = { v -> onUpdate { it.copy(brushMonitor = v) } }
                )
            }
            item {
                ToggleSettingRow(
                    title = "Brush tip visible",
                    subtitle = "Shows the brush footprint on screen as a white circle while drawing.",
                    checked = settings.brushTipVisible,
                    onCheckedChange = { v -> onUpdate { it.copy(brushTipVisible = v) } }
                )
            }
            item {
                CycleSettingRow(
                    title = "Save camera photos",
                    value = settings.saveCameraPhotos.label,
                    subtitle = "Save original photos taken with the camera to your photo library.",
                    onClick = {
                        val all = SaveCameraBehavior.entries
                        val next = all[(settings.saveCameraPhotos.ordinal + 1) % all.size]
                        onUpdate { it.copy(saveCameraPhotos = next) }
                    }
                )
            }
            item {
                ToggleSettingRow(
                    title = "Show Magic Cutout on load",
                    subtitle = "Automatically present the Magic Cutout screen when starting a new session.",
                    checked = settings.showMagicCutoutOnLoad,
                    onCheckedChange = { v -> onUpdate { it.copy(showMagicCutoutOnLoad = v) } }
                )
            }
            item {
                ToggleSettingRow(
                    title = "Full-screen enabled",
                    subtitle = "Tap with one finger on the canvas to toggle toolbars on or off.",
                    checked = settings.fullScreenEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(fullScreenEnabled = v) } }
                )
            }
            item {
                ToggleSettingRow(
                    title = "Double-tap mode switching",
                    subtitle = "Double-tap anywhere on the canvas to flip Erase/Unerase or Change View/Move Top.",
                    checked = settings.doubleTapModeSwitch,
                    onCheckedChange = { v -> onUpdate { it.copy(doubleTapModeSwitch = v) } }
                )
            }
            item {
                ToggleSettingRow(
                    title = "Out-of-bounds dimming",
                    subtitle = "Dims parts of top layers extending outside the background frame.",
                    checked = settings.outOfBoundsDimming,
                    onCheckedChange = { v -> onUpdate { it.copy(outOfBoundsDimming = v) } }
                )
            }
            item {
                ToggleSettingRow(
                    title = "Left-handed mode",
                    subtitle = "Moves the Brush Monitor loupe to the top-right corner.",
                    checked = settings.leftHandedMode,
                    onCheckedChange = { v -> onUpdate { it.copy(leftHandedMode = v) } }
                )
            }
            item {
                ToggleSettingRow(
                    title = "Auto-rotate image",
                    subtitle = "Automatically adapt canvas layout when rotating your device.",
                    checked = settings.autoRotateImage,
                    onCheckedChange = { v -> onUpdate { it.copy(autoRotateImage = v) } }
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, color = BlendForgeColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BlendForgeColors.TextPrimary,
                    checkedTrackColor = BlendForgeColors.SuccessGreen
                )
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = BlendForgeColors.TextSecondary, fontSize = 13.sp)
    }
    HorizontalDivider(color = BlendForgeColors.BorderSubtle)
}

@Composable
private fun CycleSettingRow(
    title: String,
    value: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, color = BlendForgeColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(value, color = BlendForgeColors.AccentCyan, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = BlendForgeColors.TextSecondary, fontSize = 13.sp)
    }
    HorizontalDivider(color = BlendForgeColors.BorderSubtle)
}
