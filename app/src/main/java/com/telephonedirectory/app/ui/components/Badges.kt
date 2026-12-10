package com.telephonedirectory.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telephonedirectory.app.ui.theme.Paper
import com.telephonedirectory.app.ui.theme.Tint

/** A round pastel badge with a white glyph, like the icons down the side of the sheet. */
@Composable
fun IconBadge(
    icon: ImageVector,
    tint: Tint,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    contentDescription: String? = null,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(tint.brush),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(size * 0.56f))
    }
}

/** A big tappable badge with a caption underneath, used for Call / Message / E-mail / Map. */
@Composable
fun ActionBadge(icon: ImageVector, label: String, tint: Tint, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(icon, tint, size = 50.dp, modifier = Modifier.shadow(3.dp, CircleShape, ambientColor = tint.deep, spotColor = tint.deep))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Paper.Title)
    }
}

/** A ruled line on the sheet. */
@Composable
fun Rule(modifier: Modifier = Modifier, color: Color = Paper.Line, thickness: Dp = 1.dp) {
    Box(modifier.fillMaxWidth().height(thickness).background(color))
}

/** Icon on the left, text sitting on a ruled line to the right. */
@Composable
fun LinedEntry(
    icon: ImageVector,
    tint: Tint,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 30.dp,
    gap: Dp = 10.dp,
    content: @Composable () -> Unit,
) = LinedEntry(leading = { IconBadge(icon, tint, size = badgeSize) }, modifier = modifier, gap = gap, content = content)

/** [leading] (a badge or a photo) on the left, text sitting on a ruled line to the right. */
@Composable
fun LinedEntry(
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    gap: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        leading()
        Spacer(Modifier.width(gap))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Bottom) {
            content()
            Spacer(Modifier.height(5.dp))
            Rule()
        }
    }
}

/** A small round button on the page, used for back / edit / delete. */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Paper.Title,
) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Paper.Sheet)
            .border(1.dp, Paper.SheetBorder, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/**
 * A small rounded button on the sheet, for photo actions and quick picks.
 * Pass [selected] only for a pick that can be on or off.
 */
@Composable
fun ChipButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Tint = Tint.Pink,
    selected: Boolean? = null,
    enabled: Boolean = true,
) {
    val on = selected == true
    Row(
        modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(if (on) tint.light else Paper.Sheet)
            .border(1.dp, if (on) tint.deep else Paper.SheetBorder, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (selected != null) this.selected = selected }
            .padding(start = if (icon != null) 10.dp else 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (enabled) tint.deep else Paper.Hint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            color = if (enabled) Paper.Title else Paper.Hint,
        )
    }
}

/** Full-width pastel pill, the main action of a screen. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier
            .height(54.dp)
            .shadow(4.dp, CircleShape, ambientColor = Tint.Pink.deep, spotColor = Tint.Pink.deep)
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(Tint.Pink.deep, Paper.Title)))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}
