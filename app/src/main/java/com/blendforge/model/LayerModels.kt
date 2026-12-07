package com.blendforge.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class LayerAdjustments(
    val opacity: Float = 1.0f,
    val blendMode: BlendModeType = BlendModeType.NORMAL,
    val brightness: Float = 0.0f,
    val contrast: Float = 0.0f,
    val shadowRecovery: Float = 0.0f,
    val saturation: Float = 0.0f,
    val colorTemp: Float = 0.0f,
    val tint: Float = 0.0f,
    val hueShift: Float = 0.0f,
    // Medium/Full enhancements
    val shadowWarmth: Float = 0.0f,
    val midtoneWarmth: Float = 0.0f,
    val highlightWarmth: Float = 0.0f,
    val grain: Float = 0.0f,
    val softness: Float = 0.0f,
    val edgeDefringe: Float = 0.0f,
    // Grounded cast / drop shadow
    val dropShadowOpacity: Float = 0.0f,   // 0..1
    val dropShadowOffsetX: Float = 0.02f,  // -0.2..0.2
    val dropShadowOffsetY: Float = 0.03f,  // -0.2..0.2
    val dropShadowBlur: Float = 0.35f      // 0..1
)

@Serializable
data class WarpControlPoint(
    val x: Float,
    val y: Float,
    val locked: Boolean = false
)

@Serializable
data class LayerTransform(
    val offsetX: Float = 0.0f,
    val offsetY: Float = 0.0f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0.0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val anchorPinX: Float = 0.5f,
    val anchorPinY: Float = 0.5f,
    val anchorPinActive: Boolean = false,
    val tiltYaw: Float = 0.0f,
    val tiltPitch: Float = 0.0f,
    val warpGrid: List<WarpControlPoint> = defaultWarpGrid()
) {
    companion object {
        fun defaultWarpGrid(): List<WarpControlPoint> {
            val pts = ArrayList<WarpControlPoint>(16)
            for (row in 0..3) {
                for (col in 0..3) {
                    pts.add(WarpControlPoint(col / 3f, row / 3f, locked = false))
                }
            }
            return pts
        }
    }
}

@Serializable
data class LayerData(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val imageFileName: String,
    val maskFileName: String? = null,
    val shadeFileName: String? = null,
    val isBackground: Boolean = false,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val transform: LayerTransform = LayerTransform(),
    val adjustments: LayerAdjustments = LayerAdjustments()
)

@Serializable
data class BrushSettings(
    val sizePx: Float = 44f,
    val softness: Float = 0.45f,
    val opacity: Float = 0.90f,
    val tip: BrushTip = BrushTip.SOFT_CIRCLE,
    val edgeSnap: Boolean = false,
    val shadeHighlight: Boolean = false,
    val shadeWarmth: Float = 0.25f
)

@Serializable
data class ProjectState(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Session",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val canvasWidth: Int = 1080,
    val canvasHeight: Int = 1080,
    val workspaceMode: WorkspaceMode = WorkspaceMode.CASUAL,
    val layers: List<LayerData> = emptyList(),
    val activeLayerId: String? = null
) {
    val backgroundLayer: LayerData?
        get() = layers.firstOrNull { it.isBackground }

    val activeLayer: LayerData?
        get() = layers.firstOrNull { it.id == activeLayerId }
            ?: layers.lastOrNull { !it.isBackground }
}

@Serializable
data class ProjectSummary(
    val id: String,
    val title: String,
    val updatedAtMillis: Long,
    val thumbnailPath: String?,
    val workspaceMode: WorkspaceMode
)

@Serializable
data class StampItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val imageFileName: String,
    val facingAngle: FacingAngle = FacingAngle.FRONT,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class UserSettings(
    val brushMonitor: Boolean = true,
    val brushTipVisible: Boolean = false,
    val saveCameraPhotos: SaveCameraBehavior = SaveCameraBehavior.ASK_ME,
    val showMagicCutoutOnLoad: Boolean = true,
    val fullScreenEnabled: Boolean = false,
    val doubleTapModeSwitch: Boolean = true,
    val outOfBoundsDimming: Boolean = false,
    val leftHandedMode: Boolean = false,
    val autoRotateImage: Boolean = false,
    val defaultWorkspaceMode: WorkspaceMode = WorkspaceMode.CASUAL,
    val rememberModePerProject: Boolean = true,
    val pinnedMediumTools: List<EditorToolMode> = emptyList(),
    val generativeBridgeEndpoint: String = "",
    val generativeBridgeApiKey: String = ""
)
