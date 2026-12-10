package com.telephonedirectory.app.ui.detail

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.ui.components.ActionBadge
import com.telephonedirectory.app.ui.components.LinedEntry
import com.telephonedirectory.app.ui.components.Monogram
import com.telephonedirectory.app.ui.components.NICKNAME_PREFIX
import com.telephonedirectory.app.ui.components.PaperPage
import com.telephonedirectory.app.ui.components.Portrait
import com.telephonedirectory.app.ui.components.RoundIconButton
import com.telephonedirectory.app.ui.components.Sheet
import com.telephonedirectory.app.ui.theme.Paper
import com.telephonedirectory.app.ui.theme.Tint

/** What the contact page can hand off to other apps. */
interface ContactActions {
    fun call(number: String)
    fun message(number: String)
    fun email(contact: Contact)
    fun map(contact: Contact)
}

fun Contact.place(): String = listOf(address, city).filter { it.isNotBlank() }.joinToString(", ")

/** "Mobile" for the main number, then "Mobile 2", "Mobile 3" … */
fun mobileLabel(index: Int): String = if (index == 0) "Mobile" else "Mobile ${index + 1}"

/** What Call or Message do once a number is picked, for someone with more than one. */
private enum class NumberUse(val question: String) {
    CALL("Call which number?"),
    MESSAGE("Message which number?"),
}

@Composable
fun DetailContent(
    contact: Contact,
    actions: ContactActions,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var choosing by remember(contact.id) { mutableStateOf<NumberUse?>(null) }
    fun use(how: NumberUse, number: String) = if (how == NumberUse.CALL) actions.call(number) else actions.message(number)
    // Straight through for one number; with more, the user picks which.
    fun ask(how: NumberUse) {
        if (contact.mobiles.size > 1) choosing = how else use(how, contact.mobile)
    }

    PaperPage(modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Spacer(Modifier.weight(1f))
                RoundIconButton(Icons.Rounded.Edit, "Edit contact", onEdit)
                RoundIconButton(Icons.Rounded.DeleteOutline, "Delete contact", onDelete, tint = Paper.Error)
            }

            ContactHeader(contact, Modifier.padding(start = 26.dp, end = 26.dp, top = 8.dp))

            QuickActions(
                contact,
                onCall = { ask(NumberUse.CALL) },
                onMessage = { ask(NumberUse.MESSAGE) },
                onEmail = { actions.email(contact) },
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 18.dp),
            )

            Sheet(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 18.dp)) {
                Column(
                    Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 14.dp),
                ) {
                    // One field to a line. Related rows share a colour, like the pink / yellow / blue bands on the sheet.
                    // Name, surname and nickname are in the heading above, so the sheet starts with the mobile.
                    // Each number has its own line, and tapping one calls that number.
                    contact.mobiles.ifEmpty { listOf("") }.forEachIndexed { i, number ->
                        DetailRow(Icons.Rounded.Call, Tint.Yellow, mobileLabel(i), number) { actions.call(number) }
                    }
                    DetailRow(Icons.Rounded.Handyman, Tint.Yellow, "Role", contact.role)
                    DetailRow(Icons.Rounded.Mail, Tint.Yellow, "E-mail", contact.email) { actions.email(contact) }
                    DetailRow(Icons.Rounded.Home, Tint.Blue, "Address", contact.address) { actions.map(contact) }
                    DetailRow(Icons.Rounded.LocationCity, Tint.Blue, "City", contact.city) { actions.map(contact) }
                }
            }
        }
    }

    choosing?.let { how ->
        NumberChooser(
            question = how.question,
            numbers = contact.mobiles,
            onPick = { number ->
                choosing = null
                use(how, number)
            },
            onDismiss = { choosing = null },
        )
    }
}

/** Every number of a contact, to pick the one to call or message. */
@Composable
private fun NumberChooser(question: String, numbers: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper.Sheet,
        title = { Text(question, style = MaterialTheme.typography.headlineSmall, color = Paper.Title) },
        text = {
            Column {
                numbers.forEachIndexed { i, number ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClickLabel = mobileLabel(i)) { onPick(number) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LinedEntry(Icons.Rounded.Call, Tint.at(i), Modifier.weight(1f), badgeSize = 32.dp) {
                            Text(mobileLabel(i).uppercase(), style = MaterialTheme.typography.labelSmall)
                            Text(number, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Paper.Title) }
        },
    )
}

/**
 * Centred: photo, then name and surname on one line (a long name shrinks to fit rather than wrapping),
 * then the nickname.
 */
@Composable
private fun ContactHeader(contact: Contact, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Portrait(
            contact.photo,
            size = 96.dp,
            modifier = Modifier
                .shadow(4.dp, CircleShape, ambientColor = Tint.Pink.deep, spotColor = Tint.Pink.deep)
                .border(3.dp, Color.White, CircleShape),
        ) {
            Monogram(contact.name, Tint.Pink, 96.dp)
        }
        val title = MaterialTheme.typography.displaySmall
        BasicText(
            contact.fullName,
            style = title.copy(textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = title.fontSize, stepSize = 1.sp),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).semantics { heading() },
        )
        if (contact.nickname.isNotBlank()) {
            val nickname = contact.nickname.trim()
            // ":) Sam", in the gold the surname line under the name used to have.
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(NICKNAME_PREFIX) }
                    append(" ")
                    append(nickname)
                },
                style = MaterialTheme.typography.titleMedium,
                color = Paper.Accent,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp).semantics { contentDescription = "Nickname $nickname" },
            )
        }
    }
}

@Composable
private fun QuickActions(
    contact: Contact,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onEmail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = buildList {
        add(Triple(Icons.Rounded.Call, "Call", onCall))
        add(Triple(Icons.AutoMirrored.Rounded.Chat, "Message", onMessage))
        if (contact.email.isNotBlank()) add(Triple(Icons.Rounded.Mail, "E-mail", onEmail))
    }
    // Grouped in the middle, under the centred name.
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)) {
        items.forEachIndexed { i, (icon, label, onClick) ->
            ActionBadge(icon, label, Tint.at(i), onClick)
        }
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    tint: Tint,
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    val clickable = onClick != null && value.isNotBlank()
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (clickable) Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick!!) else Modifier,
            )
            .padding(top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LinedEntry(icon, tint, Modifier.weight(1f), badgeSize = 36.dp) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(2.dp))
            if (value.isNotBlank()) {
                Text(value, style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(
                    "Not added",
                    style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                    color = Paper.Line,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(20.dp)) {
            if (clickable) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = tint.deep, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun DeleteDialog(contact: Contact, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper.Sheet,
        title = { Text("Delete ${contact.fullName}?", style = MaterialTheme.typography.headlineSmall, color = Paper.Title) },
        text = { Text("This contact will be removed from your directory.", style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Delete", style = MaterialTheme.typography.labelLarge, color = Paper.Error) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Paper.Title) }
        },
    )
}
