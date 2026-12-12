package app.timbang.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.timbang.R

/** The launcher icon, drawn in the app: its foreground on a teal tile, cropped to the icon's safe zone. */
@Composable
fun AppIcon(modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.25f)).background(Teal),
        contentAlignment = Alignment.Center,
    ) {
        // The foreground is 108 units wide with the artwork in the middle 72.
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = "Timbang", Modifier.requiredSize(size * 1.5f))
    }
}
