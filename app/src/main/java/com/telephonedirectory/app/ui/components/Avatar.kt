package com.telephonedirectory.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.ui.theme.Tint

/** Where contact photos are read from. Without one, every contact shows its fallback badge. */
val LocalPhotos = staticCompositionLocalOf<PhotoStore?> { null }

/** The stored photo [name] decoded for showing at [size], or null while it loads or when there is none. */
@Composable
fun rememberPhoto(name: String?, size: Dp): ImageBitmap? {
    val store = LocalPhotos.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val image by produceState(name?.let { store?.cached(it, px) }, store, name, px) {
        value = if (store != null && name != null) store.load(name, px) else null
    }
    return image
}

/** A round contact photo, or [fallback] when there is none or it cannot be read. */
@Composable
fun Portrait(photo: String?, size: Dp, modifier: Modifier = Modifier, fallback: @Composable () -> Unit) {
    val image = rememberPhoto(photo, size)
    Box(modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            fallback()
        }
    }
}

/** The first letter of the name on a pastel disc, for a contact without a photo. */
@Composable
fun Monogram(name: String, tint: Tint, size: Dp, modifier: Modifier = Modifier) {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) {
        IconBadge(Icons.Rounded.Person, tint, modifier, size)
        return
    }
    val letter = String(Character.toChars(trimmed.codePointAt(0))).uppercase()
    val fontSize = with(LocalDensity.current) { (size * 0.46f).toSp() }
    Box(modifier.size(size).clip(CircleShape).background(tint.brush), contentAlignment = Alignment.Center) {
        Text(
            letter,
            color = Color.White,
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = fontSize,
                lineHeight = fontSize,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
            ),
        )
    }
}
