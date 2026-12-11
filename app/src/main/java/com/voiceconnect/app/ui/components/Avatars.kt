package com.voiceconnect.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.voiceconnect.app.ui.theme.VcColors
import kotlin.math.abs

/**
 * Profile picture. Loads [url] with Coil (memory and disk cached, sized to the slot);
 * falls back to a soft gradient with initials so the list never shows empty boxes.
 */
@Composable
fun Avatar(
    url: String?,
    name: String,
    seed: String,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
) {
    val colors = remember(seed) { VcColors.avatarGradients[abs(seed.hashCode()) % VcColors.avatarGradients.size] }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        val initials = remember(name) {
            name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
        }
        Text(initials, color = VcColors.PrimaryDark, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.34f).sp)
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Avatar in a rounded square with the green online dot, as on the reference cards. */
@Composable
fun ProfileAvatar(url: String?, name: String, seed: String, online: Boolean, size: Dp = 76.dp) {
    Box {
        Avatar(url, name, seed, size, shape = RoundedCornerShape(22.dp))
        if (online) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 3.dp, y = 3.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(VcColors.Online),
            )
        }
    }
}

/** The VoiceConnect mark: a heart outline with a handset inside. */
@Composable
fun LogoMark(size: Dp, tint: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val path = Path().apply {
                moveTo(w * 0.5f, h * 0.86f)
                cubicTo(w * 0.18f, h * 0.64f, w * 0.06f, h * 0.46f, w * 0.1f, h * 0.3f)
                cubicTo(w * 0.15f, h * 0.12f, w * 0.4f, h * 0.08f, w * 0.5f, h * 0.27f)
                cubicTo(w * 0.6f, h * 0.08f, w * 0.85f, h * 0.12f, w * 0.9f, h * 0.3f)
                cubicTo(w * 0.94f, h * 0.46f, w * 0.82f, h * 0.64f, w * 0.5f, h * 0.86f)
                close()
            }
            drawPath(path, color = tint, style = Stroke(width = w * 0.08f))
        }
        Icon(Icons.Filled.Call, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.36f))
    }
}
