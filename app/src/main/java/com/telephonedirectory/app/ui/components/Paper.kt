package com.telephonedirectory.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.telephonedirectory.app.ui.theme.Paper
import com.telephonedirectory.app.ui.theme.Tint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The cream page with soft paint blobs bleeding in from the edges, as on the printed sheet. */
@Composable
fun PaperPage(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(Paper.Page)
            .drawBehind { drawBlobs() },
        content = content,
    )
}

private fun DrawScope.drawBlobs() {
    val w = size.width
    val h = size.height
    val u = minOf(w, h)
    // Positions follow the sheet: blue on the upper left, yellow top right, pink on the right,
    // a yellow-pink-blue pile on the lower left and blue at the bottom right.
    blob(Offset(-0.11f * w, 0.13f * h), 0.16f * u, Tint.Blue, seed = 1)
    blob(Offset(1.02f * w, -0.01f * h), 0.30f * u, Tint.Yellow, seed = 2)
    blob(Offset(1.06f * w, 0.52f * h), 0.16f * u, Tint.Pink, seed = 3)
    blob(Offset(-0.06f * w, 0.86f * h), 0.24f * u, Tint.Yellow, seed = 4)
    blob(Offset(0.10f * w, 1.02f * h), 0.22f * u, Tint.Pink, seed = 5)
    blob(Offset(-0.10f * w, 1.04f * h), 0.16f * u, Tint.Blue, seed = 6)
    blob(Offset(1.02f * w, 1.03f * h), 0.20f * u, Tint.Blue, seed = 7)
}

/** A soft organic shape: a circle whose radius wobbles, smoothed with quadratic curves. */
private fun DrawScope.blob(center: Offset, radius: Float, tint: Tint, seed: Int) {
    val points = 8
    val corners = List(points) { i ->
        val angle = 2 * PI * i / points + seed
        val wobble = 0.82f + 0.30f * (((seed * 7 + i * 13) % 10) / 10f)
        Offset(center.x + (cos(angle) * radius * wobble).toFloat(), center.y + (sin(angle) * radius * wobble).toFloat())
    }
    val path = Path()
    val mid = { a: Offset, b: Offset -> Offset((a.x + b.x) / 2, (a.y + b.y) / 2) }
    val start = mid(corners.last(), corners.first())
    path.moveTo(start.x, start.y)
    for (i in corners.indices) {
        val c = corners[i]
        val next = mid(c, corners[(i + 1) % points])
        path.quadraticTo(c.x, c.y, next.x, next.y)
    }
    path.close()
    drawPath(
        path,
        Brush.linearGradient(
            listOf(tint.light, tint.deep),
            start = Offset(center.x - radius, center.y - radius),
            end = Offset(center.x + radius, center.y + radius),
        ),
    )
}

/** Big two-line heading: "Telephone" over "& ADDRESS DIRECTORY". */
@Composable
fun PageTitle(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.displaySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle.uppercase(),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val SheetShape = RoundedCornerShape(20.dp)

/** The lighter ruled sheet that sits on the page and holds the entries. */
@Composable
fun Sheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(SheetShape)
            .background(Paper.Sheet)
            .border(1.dp, Paper.SheetBorder, SheetShape),
        content = content,
    )
}
