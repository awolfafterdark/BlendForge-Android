# BlendForge — Native Android Photo Compositing & Organic Hybrid-Blending Studio

BlendForge is a native **Kotlin + Jetpack Compose + OpenGL ES 3.0 + C++17 NDK** photo-compositing studio for Android. It combines ultra-fast, thumb-friendly 2-layer compositing with a 3-tier adaptive workspace (`Casual`, `Medium`, `Full`) and specialized organic blending tools for seamless human-animal hybrid and surreal art.

## Key Capabilities
- **3-Tier Adaptive Workspace (`Casual` / `Medium` / `Full`)**: Switch live mid-session on the same non-destructive layer graph without losing strokes or history.
- **Real-Time OpenGL ES 3.0 GPU Pipeline**: Live 60/120fps compositing with per-layer `R8` alpha masks, non-destructive `Shade` layers, 10 blend modes, Normal/Transparent/Red Mask view modes, out-of-bounds dimming, 2.5D yaw/pitch tilt, and 4x4 mesh warp grids.
- **Native C++17 NDK Image-Processing Engine (`blendforge_native.so`)**: Directional Fur/Hair Brushes with follow-path rotation and Edge Snap, Mask Smudge (Fur Pull), Edge Defringe, Patch-to-Patch Color & Lighting Match, Camera Grain Estimator, Frequency-Separated Fur Extend, Seam Melt, Contact Shadow/Rim-Light Shade Brush, and SOR Harmonic Background Heal.
- **On-Device ML Kit Magic Cutout**: Instant subject segmentation with Checkerboard, Red, Black, and White edge-inspection backdrops.
