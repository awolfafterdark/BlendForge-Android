package com.blendforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.blendforge.model.ProjectSummary
import com.blendforge.ui.theme.BlendForgeColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    projects: List<ProjectSummary>,
    onStartNewSession: () -> Unit,
    onOpenProject: (String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    var editMode by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = BlendForgeColors.BgDeep,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "BlendForge",
                        color = BlendForgeColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 19.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = BlendForgeColors.TextSecondary
                        )
                    }
                },
                actions = {
                    if (projects.isNotEmpty()) {
                        TextButton(onClick = { editMode = !editMode }) {
                            Text(
                                if (editMode) "Done" else "Edit",
                                color = BlendForgeColors.AccentCyan,
                                fontSize = 16.sp
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = BlendForgeColors.BgSurface
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            BlendForgeColors.BgTealTop,
                            BlendForgeColors.BgTealMid,
                            BlendForgeColors.BgDeep
                        )
                    )
                )
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onStartNewSession),
                        color = Color(0x55121618)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Layers,
                                contentDescription = null,
                                tint = BlendForgeColors.TextPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(16.dp))
                            Text(
                                "Start new session",
                                color = BlendForgeColors.TextPrimary,
                                fontSize = 18.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = BlendForgeColors.TextSecondary
                            )
                        }
                    }
                }

                if (projects.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 56.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.Layers,
                                contentDescription = null,
                                tint = BlendForgeColors.AccentCyan.copy(alpha = 0.7f),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "No saved sessions yet",
                                color = BlendForgeColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Tap 'Start new session' above to layer, mask, and blend photos with Casual, Medium, or Full Studio tools.",
                                color = BlendForgeColors.TextSecondary,
                                fontSize = 14.sp,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                } else {
                    val first = projects.first()
                    item {
                        Text(
                            "YOUR LAST SESSION",
                            color = BlendForgeColors.TextSecondary,
                            fontSize = 12.sp,
                            letterSpacing = 1.1.sp,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        SessionCard(
                            summary = first,
                            editMode = editMode,
                            onClick = { onOpenProject(first.id) },
                            onDuplicate = { onDuplicateProject(first.id) },
                            onDelete = { onDeleteProject(first.id) }
                        )
                    }

                    if (projects.size > 1) {
                        item {
                            Text(
                                "PREVIOUS SESSIONS",
                                color = BlendForgeColors.TextSecondary,
                                fontSize = 12.sp,
                                letterSpacing = 1.1.sp,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                        items(projects.drop(1), key = { it.id }) { item ->
                            SessionCard(
                                summary = item,
                                editMode = editMode,
                                onClick = { onOpenProject(item.id) },
                                onDuplicate = { onDuplicateProject(item.id) },
                                onDelete = { onDeleteProject(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionCard(
    summary: ProjectSummary,
    editMode: Boolean,
    onClick: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = !editMode, onClick = onClick),
        color = BlendForgeColors.BgCard
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(Color.Black)
            ) {
                if (summary.thumbnailPath != null) {
                    AsyncImage(
                        model = File(summary.thumbnailPath),
                        contentDescription = summary.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(
                    color = Color(0xAA0B0E10),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        summary.workspaceMode.label,
                        color = BlendForgeColors.AccentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (editMode) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        IconButton(onClick = onDuplicate) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "Duplicate session",
                                tint = BlendForgeColors.AccentCyan
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete session",
                                tint = BlendForgeColors.DangerRed
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Saved ${dateFmt.format(Date(summary.updatedAtMillis))}",
                    color = BlendForgeColors.TextSecondary,
                    fontSize = 13.sp
                )
                Text(
                    timeFmt.format(Date(summary.updatedAtMillis)),
                    color = BlendForgeColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
        }
    }
}
