package com.rawr.camera.ui.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.rawr.camera.model.GlowStyle
import com.rawr.camera.ui.CaptureColors
import com.rawr.camera.ui.LocalGlowStyle

/**
 * Lights up an active cluster button's own label or icon: a blurred accent-coloured copy of [content] glows behind the
 * crisp one. [content] is called with the tint for the glow copy and null for the crisp copy. Per [LocalGlowStyle]:
 * Off has no bloom (the caller still colours an active control); Neon stacks tighter, stronger blurs and gives the
 * crisp copy a pale, tube-like core.
 */
@Composable
internal fun GlowBox(active: Boolean, content: @Composable (tint: Color?) -> Unit) {
    val color = CaptureColors.Accent
    val style = LocalGlowStyle.current
    Box(contentAlignment = Alignment.Center) {
        if (active && style == GlowStyle.Soft) {
            Box(Modifier.blur(12.dp, BlurredEdgeTreatment.Unbounded)) { content(color) }
            Box(Modifier.blur(5.dp, BlurredEdgeTreatment.Unbounded)) { content(color) }
            Box(Modifier.blur(2.dp, BlurredEdgeTreatment.Unbounded).alpha(.9f)) { content(color) }
        }
        if (active && style == GlowStyle.Neon) {
            Box(Modifier.blur(18.dp, BlurredEdgeTreatment.Unbounded)) { content(color) }
            Box(Modifier.blur(10.dp, BlurredEdgeTreatment.Unbounded)) { content(color) }
            Box(Modifier.blur(5.dp, BlurredEdgeTreatment.Unbounded)) { content(color) }
            Box(Modifier.blur(2.dp, BlurredEdgeTreatment.Unbounded)) { content(color) }
            content(lerp(color, Color.White, .6f))
        } else {
            content(null)
        }
    }
}
