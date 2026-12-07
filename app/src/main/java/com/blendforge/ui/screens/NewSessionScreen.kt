package com.blendforge.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.data.BitmapUtils
import com.blendforge.model.StampItem
import com.blendforge.ui.components.StockSearchDialog
import com.blendforge.ui.theme.BlendForgeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewSessionScreen(
    stagedTopBitmap: Bitmap?,
    stagedBgBitmap: Bitmap?,
    stamps: List<StampItem>,
    onPickTopUri: (Uri) -> Unit,
    onPickBgUri: (Uri) -> Unit,
    onPickTopBitmap: (Bitmap) -> Unit,
    onPickBgBitmap: (Bitmap) -> Unit,
    onPasteClipboard: (forTop: Boolean) -> Unit,
    onPickStampAsTop: (StampItem) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var pickingForTop by remember { mutableStateOf<Boolean?>(null) }
    var stockSearchForTop by remember { mutableStateOf<Boolean?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showStampPicker by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (pickingForTop == true) onPickTopUri(uri) else onPickBgUri(uri)
        }
        pickingForTop = null
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            if (pickingForTop == true) onPickTopUri(uri) else onPickBgUri(uri)
        }
        pendingCameraUri = null
        pickingForTop = null
    }

    val canProceed = stagedTopBitmap != null && stagedBgBitmap != null

    Scaffold(
        containerColor = BlendForgeColors.BgDeep,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("New session", color = BlendForgeColors.TextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = BlendForgeColors.AccentCyan
                        )
                    }
                },
                actions = {
                    TextButton(enabled = canProceed, onClick = onDone) {
                        Text(
                            "Done",
                            color = if (canProceed) BlendForgeColors.AccentCyan else BlendForgeColors.TextSecondary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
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
                            Color(0xFF2B2F31)
                        )
                    )
                )
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(26.dp),
                modifier = Modifier.padding(horizontal = 28.dp)
            ) {
                PerspectiveLayerCard(
                    label = "TOP IMAGE",
                    bitmap = stagedTopBitmap,
                    onClick = { pickingForTop = true }
                )
                PerspectiveLayerCard(
                    label = "BACKGROUND",
                    bitmap = stagedBgBitmap,
                    onClick = { pickingForTop = false }
                )
                Text(
                    "Tap each layer to choose from Gallery, Camera, Stock Search, Clipboard, or Stamps.",
                    color = BlendForgeColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
        }
    }

    if (pickingForTop != null) {
        val isTop = pickingForTop == true
        ModalBottomSheet(
            onDismissRequest = { pickingForTop = null },
            containerColor = BlendForgeColors.BgSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (isTop) "Select Top Image" else "Select Background",
                    color = BlendForgeColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                SourceOptionRow(
                    icon = Icons.Default.PhotoLibrary,
                    title = "Load photo from Gallery / Google Photos"
                ) {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
                SourceOptionRow(
                    icon = Icons.Default.CameraAlt,
                    title = "Take a photo"
                ) {
                    val (_, uri) = BitmapUtils.createCameraTempUri(context)
                    pendingCameraUri = uri
                    cameraLauncher.launch(uri)
                }
                SourceOptionRow(
                    icon = Icons.Default.Search,
                    title = "Search stock photos (animals, scenes...)"
                ) {
                    pickingForTop = null
                    stockSearchForTop = isTop
                }
                SourceOptionRow(
                    icon = Icons.Default.ContentPaste,
                    title = "Paste image from Clipboard"
                ) {
                    pickingForTop = null
                    onPasteClipboard(isTop)
                }
                if (isTop && stamps.isNotEmpty()) {
                    SourceOptionRow(
                        icon = Icons.Default.Collections,
                        title = "Choose from Stamp Library (${stamps.size})"
                    ) {
                        pickingForTop = null
                        showStampPicker = true
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (stockSearchForTop != null) {
        val isTop = stockSearchForTop == true
        StockSearchDialog(
            title = if (isTop) "Stock Photo — Top Image" else "Stock Photo — Background",
            onDismiss = { stockSearchForTop = null },
            onBitmapSelected = { bmp ->
                if (isTop) onPickTopBitmap(bmp) else onPickBgBitmap(bmp)
            }
        )
    }

    if (showStampPicker) {
        ModalBottomSheet(
            onDismissRequest = { showStampPicker = false },
            containerColor = BlendForgeColors.BgSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Saved Stamps",
                    color = BlendForgeColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                stamps.forEach { stamp ->
                    Surface(
                        color = BlendForgeColors.BgCard,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPickStampAsTop(stamp)
                                showStampPicker = false
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stamp.name, color = BlendForgeColors.TextPrimary, fontSize = 15.sp)
                            Text(
                                stamp.facingAngle.label,
                                color = BlendForgeColors.AccentCyan,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PerspectiveLayerCard(
    label: String,
    bitmap: Bitmap?,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(185.dp)
            .graphicsLayer {
                rotationX = 24f
                cameraDistance = 14f * density
            }
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF6B7073))
            .clickable(onClick = onClick)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xBB9EA4A8))
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label,
                color = Color(0xFF1A1E20),
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                fontSize = 15.sp
            )
        }
    }
}

@Composable
private fun SourceOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Surface(
        color = BlendForgeColors.BgCard,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = BlendForgeColors.AccentCyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Text(title, color = BlendForgeColors.TextPrimary, fontSize = 15.sp)
        }
    }
}
