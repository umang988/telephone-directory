package com.telephonedirectory.app.ui.importer

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.telephonedirectory.app.domain.ImportEntry
import com.telephonedirectory.app.domain.ImportStatus
import com.telephonedirectory.app.ui.components.ChipButton
import com.telephonedirectory.app.ui.components.Monogram
import com.telephonedirectory.app.ui.components.PageTitle
import com.telephonedirectory.app.ui.components.PaperPage
import com.telephonedirectory.app.ui.components.PillButton
import com.telephonedirectory.app.ui.components.RoundIconButton
import com.telephonedirectory.app.ui.components.Rule
import com.telephonedirectory.app.ui.components.Sheet
import com.telephonedirectory.app.ui.theme.Paper
import com.telephonedirectory.app.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ImportContent(
    stage: ImportStage,
    selected: Set<Int>,
    onChooseFile: () -> Unit,
    onToggle: (Int) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onImport: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    problem: String? = null,
) {
    PaperPage(modifier) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.padding(start = 14.dp, top = 10.dp)) {
                RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClose)
            }
            PageTitle(
                title = "Import",
                subtitle = "Contacts from a file",
                modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 14.dp),
            )
            val body = Modifier.weight(1f).fillMaxWidth()
            when (stage) {
                ImportStage.Start -> StartPage(problem, onChooseFile, body)
                ImportStage.Reading -> Working("Reading the file…", body)
                is ImportStage.Review -> ReviewPage(stage, selected, problem, onToggle, onSelectAll, onImport, onChooseFile, body)
                is ImportStage.Saving -> Working("Importing ${stage.done} of ${stage.total}…", body)
            }
        }
    }
}

/** How to get a contacts file out of the phone, and the button to choose one. */
@Composable
private fun StartPage(problem: String?, onChooseFile: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Sheet(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 12.dp)) {
                Column(
                    Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text("FROM YOUR PHONE'S CONTACTS", style = MaterialTheme.typography.labelSmall)
                    Step(1, Tint.Pink, "Open the Contacts app and find Export. In Google Contacts it is under Fix & manage › Export to file.")
                    Step(2, Tint.Yellow, "Save the .vcf file it makes.")
                    Step(3, Tint.Blue, "Come back here, tap Choose file and pick it.")
                    Rule()
                    Text("FROM A SPREADSHEET", style = MaterialTheme.typography.labelSmall)
                    Text(
                        "Save it as CSV, with headings such as Name, Surname, Mobile, E-mail, Address and City in the first row.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Every number a person has comes in, not just the first. " +
                            "You will see everyone in the file before anything is saved. " +
                            "Numbers already in your directory are not added twice, and someone already saved " +
                            "who has new numbers in the file gets them added.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (problem != null) Problem(problem, Modifier.padding(horizontal = 28.dp))
        }
        PillButton(
            "Choose file",
            onClick = onChooseFile,
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
        )
    }
}

@Composable
private fun Step(number: Int, tint: Tint, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(tint.brush), contentAlignment = Alignment.Center) {
            Text("$number", style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ReviewPage(
    review: ImportStage.Review,
    selected: Set<Int>,
    problem: String?,
    onToggle: (Int) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onImport: () -> Unit,
    onChooseFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            summary(review),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 28.dp, end = 26.dp, top = 10.dp),
        )
        Sheet(Modifier.weight(1f).fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${selected.size} OF ${review.entries.size} CHOSEN",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f),
                )
                if (review.selectable.isNotEmpty()) {
                    val all = selected.containsAll(review.selectable)
                    ChipButton(if (all) "Select none" else "Select all", onClick = { onSelectAll(!all) }, tint = Tint.Blue)
                }
            }
            Rule()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp)) {
                itemsIndexed(review.entries) { i, entry ->
                    EntryRow(entry, Tint.at(i), checked = i in selected, onToggle = { onToggle(i) })
                }
            }
        }
        if (problem != null) Problem(problem, Modifier.padding(horizontal = 28.dp))
        val count = selected.size
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ChipButton("Other file", onClick = onChooseFile, tint = Tint.Yellow)
            PillButton(
                text = when (count) {
                    0 -> "Nobody chosen"
                    1 -> "Import 1 contact"
                    else -> "Import $count contacts"
                },
                onClick = onImport,
                enabled = count > 0,
                modifier = Modifier.weight(1f).alpha(if (count > 0) 1f else 0.45f),
            )
        }
    }
}

private fun summary(review: ImportStage.Review): String {
    val found = review.entries.size
    val parts = buildList {
        add("${review.newCount} new")
        if (review.moreNumbersCount > 0) add("${review.moreNumbersCount} saved with new numbers")
        if (review.duplicateCount > 0) add("${review.duplicateCount} already saved")
        if (review.invalidCount > 0) add("${review.invalidCount} can't be added")
    }
    val people = if (found == 1) "1 person" else "$found people"
    val where = review.fileName?.let { " in $it" }.orEmpty()
    return "Found $people$where: ${parts.joinToString(", ")}."
}

@Composable
private fun EntryRow(entry: ImportEntry, tint: Tint, checked: Boolean, onToggle: () -> Unit) {
    val form = entry.form
    val usable = entry.status != ImportStatus.INVALID
    val name = listOf(form.name, form.surname).filter { it.isNotBlank() }.joinToString(" ")
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = usable, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 9.dp)
            .alpha(if (usable) 1f else 0.6f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tick(checked, usable, tint)
        Spacer(Modifier.width(12.dp))
        PhotoPreview(entry.contact.photo, 38.dp) { Monogram(name, tint, 38.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name.ifEmpty { "No name" },
                style = MaterialTheme.typography.bodyMedium,
                color = if (name.isEmpty()) Paper.Muted else Paper.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val more = form.otherMobiles.size
            val numbers = form.mobile + if (more > 0 && form.mobile.isNotBlank()) " and $more more" else ""
            val details = listOf(numbers, form.role).filter { it.isNotBlank() }.joinToString(" · ")
            if (details.isNotEmpty()) {
                Text(details, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (entry.note != null) {
                Text(
                    entry.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (usable) Paper.Accent else Paper.Error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A round tick box in the row's paint. */
@Composable
private fun Tick(checked: Boolean, enabled: Boolean, tint: Tint) {
    val shape = CircleShape
    Box(
        Modifier
            .size(24.dp)
            .clip(shape)
            .then(
                if (checked) {
                    Modifier.background(tint.brush)
                } else {
                    Modifier.border(2.dp, if (enabled) Paper.Hint else Paper.Line, shape)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** The picture that came in the file, or [fallback] when there is none or it cannot be read. */
@Composable
private fun PhotoPreview(bytes: ByteArray?, size: Dp, fallback: @Composable () -> Unit) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val image by produceState<ImageBitmap?>(null, bytes, px) {
        value = bytes?.let { withContext(Dispatchers.Default) { decodeSmall(it, px) } }
    }
    Box(Modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
        val shown = image
        if (shown != null) {
            Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            fallback()
        }
    }
}

private fun decodeSmall(bytes: ByteArray, px: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val shortSide = minOf(bounds.outWidth, bounds.outHeight)
    if (shortSide <= 0) return null
    var sample = 1
    while (shortSide / (sample * 2) >= px) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}

@Composable
private fun Working(text: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(Modifier.size(40.dp), color = Paper.Title, strokeWidth = 4.dp)
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Paper.Muted)
    }
}

@Composable
private fun Problem(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Paper.Error, modifier = modifier.padding(vertical = 6.dp))
}
