package com.voiceconnect.simple

import android.provider.Settings

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp

/** Built-in illustrated avatars (DiceBear "Avataaars" by Pablo Stanley, free for commercial use). Never photos. */
object AvatarArt {
    private val map = mapOf(
        "f1" to R.drawable.avatar_f1, "f2" to R.drawable.avatar_f2, "f3" to R.drawable.avatar_f3, "f4" to R.drawable.avatar_f4,
        "f5" to R.drawable.avatar_f5, "f6" to R.drawable.avatar_f6, "f7" to R.drawable.avatar_f7, "f8" to R.drawable.avatar_f8,
        "m1" to R.drawable.avatar_m1, "m2" to R.drawable.avatar_m2, "m3" to R.drawable.avatar_m3, "m4" to R.drawable.avatar_m4,
        "m5" to R.drawable.avatar_m5, "m6" to R.drawable.avatar_m6, "m7" to R.drawable.avatar_m7, "m8" to R.drawable.avatar_m8,
    )

    fun res(id: String?): Int? = id?.let { map[it] }
}

/** Avatar picture in a circle. With [animated], it gently floats and breathes. */
@Composable
fun AvatarPicture(id: String, size: Dp, modifier: Modifier = Modifier, animated: Boolean = false) {
    val res = AvatarArt.res(id) ?: return
    val lift = with(LocalDensity.current) { (size.toPx() * 0.04f) }
    var scale = 1f
    var dy = 0f
    // Respect "Remove animations" (animator scale 0); test emulators also run with it.
    val ctx = LocalContext.current
    val motionOn = androidx.compose.runtime.remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    if (animated && motionOn) {
        val t = rememberInfiniteTransition(label = "avatar")
        val f by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float")
        scale = 1f + 0.035f * f
        dy = -lift * f
    }
    Image(
        painterResource(res), contentDescription = "Avatar",
        contentScale = ContentScale.Crop,
        modifier = modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale; translationY = dy }.clip(CircleShape),
    )
}
