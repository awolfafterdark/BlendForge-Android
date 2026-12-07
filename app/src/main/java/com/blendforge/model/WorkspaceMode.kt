package com.blendforge.model

import kotlinx.serialization.Serializable

@Serializable
enum class WorkspaceMode(val label: String, val subtitle: String) {
    CASUAL("Casual", "Fast, clean 2-layer compositing"),
    MEDIUM("Medium", "Smart fur brushes, defringe, shade & patch match"),
    FULL("Full", "Multi-layer studio, warp, liquify, 2.5D tilt & fur synthesis")
}

@Serializable
enum class EditorToolMode(val label: String, val minTier: WorkspaceMode) {
    CHANGE_VIEW("Change View", WorkspaceMode.CASUAL),
    MOVE_TOP("Move Top", WorkspaceMode.CASUAL),
    ERASE("Erase", WorkspaceMode.CASUAL),
    UNERASE("Unerase", WorkspaceMode.CASUAL),
    SHADE("Shade", WorkspaceMode.MEDIUM),
    MASK_SMUDGE("Fur Pull", WorkspaceMode.MEDIUM),
    MESH_WARP("Warp", WorkspaceMode.FULL),
    LIQUIFY("Liquify", WorkspaceMode.FULL),
    FUR_EXTEND("Fur Extend", WorkspaceMode.FULL),
    FLOW_SYNTH("Fur Fill", WorkspaceMode.FULL),
    SEAM_MELT("Seam Melt", WorkspaceMode.FULL),
    BG_HEAL("BG Heal", WorkspaceMode.FULL)
}

@Serializable
enum class ViewOverlayMode(val label: String) {
    NORMAL("Normal"),
    TRANSPARENT("Transparent"),
    RED_MASK("Red Mask")
}

@Serializable
enum class BrushTip(val id: Int, val label: String, val minTier: WorkspaceMode) {
    HARD_CIRCLE(0, "Hard", WorkspaceMode.CASUAL),
    SOFT_CIRCLE(1, "Soft", WorkspaceMode.CASUAL),
    SHORT_FUR(2, "Short Fur", WorkspaceMode.MEDIUM),
    WISPY_FUR(3, "Wispy", WorkspaceMode.MEDIUM),
    CLUMPED_TUFT(4, "Tuft", WorkspaceMode.MEDIUM),
    FINE_SCATTER(5, "Scatter", WorkspaceMode.MEDIUM)
}

@Serializable
enum class BlendModeType(val id: Int, val label: String) {
    NORMAL(0, "Normal"),
    MULTIPLY(1, "Multiply"),
    SCREEN(2, "Screen"),
    OVERLAY(3, "Overlay"),
    SOFT_LIGHT(4, "Soft Light"),
    HARD_LIGHT(5, "Hard Light"),
    DARKEN(6, "Darken"),
    LIGHTEN(7, "Lighten"),
    COLOR(8, "Color"),
    LUMINOSITY(9, "Luminosity")
}

@Serializable
enum class FacingAngle(val label: String) {
    LEFT_PROFILE("Left Profile"),
    THREE_QUARTER_LEFT("3/4 Left"),
    FRONT("Front"),
    THREE_QUARTER_RIGHT("3/4 Right"),
    RIGHT_PROFILE("Right Profile")
}

@Serializable
enum class SaveCameraBehavior(val label: String) {
    ASK_ME("Ask me"),
    ALWAYS("Always"),
    NEVER("Never")
}
