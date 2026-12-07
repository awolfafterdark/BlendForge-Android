package com.blendforge.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendforge.ui.theme.BlendForgeColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaskUtilitiesSheet(
    onDismiss: () -> Unit,
    onApplyMorphology: (expandRadius: Int, featherRadius: Int) -> Unit,
    onInvertMask: () -> Unit,
    onResetMaskSolid: () -> Unit,
    onTuckBehindBgSubject: () -> Unit
) {
    var expand by remember { mutableFloatStateOf(0f) }
    var feather by remember { mutableFloatStateOf(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BlendForgeColors.BgSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Mask & Depth Utilities",
                color = BlendForgeColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Expand / Contract (${expand.roundToInt()}px)", color = BlendForgeColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                Slider(
                    value = expand,
                    onValueChange = { expand = it },
                    valueRange = -12f..12f,
                    modifier = Modifier.weight(0.55f)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Global Feather (${feather.roundToInt()}px)", color = BlendForgeColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                Slider(
                    value = feather,
                    onValueChange = { feather = it },
                    valueRange = 0f..16f,
                    modifier = Modifier.weight(0.55f)
                )
            }
            Button(
                onClick = {
                    onApplyMorphology(expand.roundToInt(), feather.roundToInt())
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Apply Edge Morphology")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { onInvertMask(); onDismiss() },
                    modifier = Modifier.weight(1f)
                ) { Text("Invert Mask", fontSize = 12.sp) }
                FilledTonalButton(
                    onClick = { onResetMaskSolid(); onDismiss() },
                    modifier = Modifier.weight(1f)
                ) { Text("Restore Full", fontSize = 12.sp) }
            }

            FilledTonalButton(
                onClick = { onTuckBehindBgSubject(); onDismiss() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Tuck Behind Background Subject (AI Depth)", fontSize = 13.sp)
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
