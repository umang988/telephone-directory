package com.telephonedirectory.app.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.telephonedirectory.app.domain.ContactForm
import com.telephonedirectory.app.domain.Field
import com.telephonedirectory.app.ui.components.ChipButton
import com.telephonedirectory.app.ui.components.IconBadge
import com.telephonedirectory.app.ui.components.NICKNAME_PREFIX
import com.telephonedirectory.app.ui.components.PageTitle
import com.telephonedirectory.app.ui.components.PaperPage
import com.telephonedirectory.app.ui.components.PillButton
import com.telephonedirectory.app.ui.components.Portrait
import com.telephonedirectory.app.ui.components.RoundIconButton
import com.telephonedirectory.app.ui.components.Rule
import com.telephonedirectory.app.ui.components.Sheet
import com.telephonedirectory.app.ui.theme.Paper
import com.telephonedirectory.app.ui.theme.Tint

private data class FieldSpec(
    val field: Field,
    val label: String,
    val hint: String,
    val icon: ImageVector,
    val tint: Tint,
    val required: Boolean = false,
    val keyboard: KeyboardType = KeyboardType.Text,
    val caps: KeyboardCapitalization = KeyboardCapitalization.Words,
    val singleLine: Boolean = true,
    /** Drawn in front of what is typed, and not part of the value. */
    val prefix: String? = null,
)

private val FIELDS = listOf(
    FieldSpec(Field.NAME, "Name", "Samantha", Icons.Rounded.Person, Tint.Pink, required = true),
    FieldSpec(Field.SURNAME, "Surname", "Smith", Icons.Rounded.Badge, Tint.Pink),
    FieldSpec(Field.NICKNAME, "Nickname", "Sam", Icons.Rounded.Mood, Tint.Pink, prefix = NICKNAME_PREFIX),
    FieldSpec(
        Field.MOBILE, "Mobile", "+91 98765 43210", Icons.Rounded.Call, Tint.Yellow,
        required = true, keyboard = KeyboardType.Phone, caps = KeyboardCapitalization.None,
    ),
    FieldSpec(Field.ROLE, "Role", "Carpenter", Icons.Rounded.Handyman, Tint.Yellow),
    FieldSpec(
        Field.EMAIL, "E-mail", "samantha@email.com", Icons.Rounded.Mail, Tint.Yellow,
        keyboard = KeyboardType.Email, caps = KeyboardCapitalization.None,
    ),
    FieldSpec(
        Field.ADDRESS, "Address", "Street 45678, Area", Icons.Rounded.Home, Tint.Blue,
        caps = KeyboardCapitalization.Sentences, singleLine = false,
    ),
    FieldSpec(Field.CITY, "City", "City", Icons.Rounded.LocationCity, Tint.Blue),
)

private fun ContactForm.valueOf(field: Field) = when (field) {
    Field.NAME -> name
    Field.SURNAME -> surname
    Field.NICKNAME -> nickname
    Field.ROLE -> role
    Field.MOBILE -> mobile
    Field.EMAIL -> email
    Field.ADDRESS -> address
    Field.CITY -> city
}

@Composable
fun EditContent(
    isNew: Boolean,
    form: ContactForm,
    errors: Map<Field, String>,
    onChange: (Field, String) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    photoBusy: Boolean = false,
    photoProblem: String? = null,
    onPickPhoto: () -> Unit = {},
    onRemovePhoto: () -> Unit = {},
    otherMobileErrors: Map<Int, String> = emptyMap(),
    onChangeOtherMobile: (Int, String) -> Unit = { _, _ -> },
    onAddMobile: () -> Unit = {},
    /** Row 0 is the main mobile. */
    onRemoveMobile: (Int) -> Unit = {},
) {
    // The row "Add another number" makes gets the cursor.
    val newRow = remember { FocusRequester() }
    var focusNewRow by remember { mutableStateOf(false) }
    LaunchedEffect(form.otherMobiles.size) {
        if (focusNewRow) {
            focusNewRow = false
            runCatching { newRow.requestFocus() }
        }
    }
    PaperPage(modifier) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row(Modifier.padding(start = 14.dp, top = 10.dp)) {
                    RoundIconButton(Icons.Rounded.Close, "Close without saving", onClose)
                }
                PageTitle(
                    title = if (isNew) "New contact" else "Edit contact",
                    subtitle = "Telephone & Address Directory",
                    modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 14.dp),
                )
                PhotoRow(
                    photo = form.photo,
                    busy = photoBusy,
                    problem = photoProblem,
                    onPick = onPickPhoto,
                    onRemove = onRemovePhoto,
                    modifier = Modifier.padding(start = 24.dp, end = 20.dp, top = 18.dp),
                )
                Sheet(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 12.dp)) {
                    Column(
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        FIELDS.forEachIndexed { i, spec ->
                            val last = i == FIELDS.lastIndex
                            val several = form.otherMobiles.isNotEmpty()
                            FormRow(
                                spec = spec,
                                value = form.valueOf(spec.field),
                                error = errors[spec.field],
                                onValueChange = { onChange(spec.field, it) },
                                imeAction = if (last) ImeAction.Done else ImeAction.Next,
                                onDone = onSave,
                                onRemove = if (spec.field == Field.MOBILE && several) ({ onRemoveMobile(0) }) else null,
                            )
                            if (spec.field == Field.MOBILE) {
                                form.otherMobiles.forEachIndexed { n, number ->
                                    FormRow(
                                        spec = spec.copy(label = "Mobile ${n + 2}", hint = "Another number", required = false),
                                        value = number,
                                        error = otherMobileErrors[n],
                                        onValueChange = { onChangeOtherMobile(n, it) },
                                        imeAction = ImeAction.Next,
                                        onDone = onSave,
                                        onRemove = { onRemoveMobile(n + 1) },
                                        fieldModifier = if (n == form.otherMobiles.lastIndex) Modifier.focusRequester(newRow) else Modifier,
                                    )
                                }
                                ChipButton(
                                    "Add another number",
                                    onClick = {
                                        focusNewRow = true
                                        onAddMobile()
                                    },
                                    icon = Icons.Rounded.Add,
                                    tint = spec.tint,
                                    // In line with the fields, past the badges.
                                    modifier = Modifier.padding(start = 48.dp),
                                )
                            }
                        }
                    }
                }
                Text(
                    "Fields marked * are required.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 28.dp, bottom = 12.dp),
                )
            }
            PillButton(
                text = if (isNew) "Save contact" else "Save changes",
                onClick = onSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
            )
        }
    }
}

/** The contact's picture with buttons to add, change or remove it. */
@Composable
private fun PhotoRow(
    photo: String?,
    busy: Boolean,
    problem: String?,
    onPick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasPhoto = photo != null
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(84.dp)
                .clip(CircleShape)
                .clickable(enabled = !busy, role = Role.Button, onClickLabel = if (hasPhoto) "Change photo" else "Add photo", onClick = onPick)
                .semantics { contentDescription = if (hasPhoto) "Contact photo" else "No photo yet" },
            contentAlignment = Alignment.Center,
        ) {
            Portrait(photo, 84.dp) { IconBadge(Icons.Rounded.AddAPhoto, Tint.Yellow, size = 84.dp) }
            if (busy) {
                Box(Modifier.matchParentSize().background(Paper.Sheet.copy(alpha = 0.7f)))
                CircularProgressIndicator(Modifier.size(30.dp), color = Paper.Title, strokeWidth = 3.dp)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("PHOTO", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipButton(
                    if (hasPhoto) "Change photo" else "Add photo",
                    onClick = onPick,
                    icon = Icons.Rounded.PhotoLibrary,
                    tint = Tint.Yellow,
                    enabled = !busy,
                )
                if (hasPhoto) {
                    ChipButton("Remove", onClick = onRemove, icon = Icons.Rounded.Close, enabled = !busy)
                }
            }
            if (problem != null) {
                Text(
                    problem,
                    style = MaterialTheme.typography.bodySmall,
                    color = Paper.Error,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun FormRow(
    spec: FieldSpec,
    value: String,
    error: String?,
    onValueChange: (String) -> Unit,
    imeAction: ImeAction,
    onDone: () -> Unit,
    /** Shows a button that takes the row away. */
    onRemove: (() -> Unit)? = null,
    fieldModifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = when {
        error != null -> Paper.Error
        focused -> spec.tint.deep
        else -> null
    }
    Row(verticalAlignment = Alignment.Top) {
        IconBadge(spec.icon, spec.tint, size = 36.dp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                spec.label.uppercase() + if (spec.required) " *" else "",
                style = MaterialTheme.typography.labelSmall,
                color = accent ?: Paper.Muted,
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = spec.singleLine,
                maxLines = if (spec.singleLine) 1 else 4,
                textStyle = MaterialTheme.typography.bodyLarge,
                cursorBrush = SolidColor(spec.tint.deep),
                keyboardOptions = KeyboardOptions(
                    capitalization = spec.caps,
                    keyboardType = spec.keyboard,
                    imeAction = imeAction,
                    autoCorrectEnabled = spec.field == Field.ADDRESS,
                ),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = fieldModifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics {
                        contentDescription = spec.label
                        if (error != null) error(error)
                    },
                decorationBox = { field ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (spec.prefix != null) {
                            Text(
                                spec.prefix,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = spec.tint.deep,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Box(Modifier.weight(1f)) {
                            if (value.isEmpty()) {
                                Text(spec.hint, style = MaterialTheme.typography.bodyLarge, color = Paper.Hint)
                            }
                            field()
                        }
                    }
                },
            )
            Spacer(Modifier.height(6.dp))
            Rule(color = accent ?: Paper.Line, thickness = if (accent != null) 2.dp else 1.dp)
            if (error != null) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = Paper.Error,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (onRemove != null) {
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Remove", onClick = onRemove)
                    .semantics { contentDescription = "Remove ${spec.label}" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, null, tint = Paper.Muted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun DiscardDialog(onDiscard: () -> Unit, onKeepEditing: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        containerColor = Paper.Sheet,
        title = { Text("Discard changes?", style = MaterialTheme.typography.headlineSmall, color = Paper.Title) },
        text = { Text("Your changes will not be saved.", style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onDiscard) { Text("Discard", style = MaterialTheme.typography.labelLarge, color = Paper.Error) }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) {
                Text("Keep editing", style = MaterialTheme.typography.labelLarge, color = Paper.Title)
            }
        },
    )
}
