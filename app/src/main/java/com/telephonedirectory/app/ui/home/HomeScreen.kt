package com.telephonedirectory.app.ui.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.zIndex
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.domain.Section
import com.telephonedirectory.app.domain.indexLetters
import com.telephonedirectory.app.ui.components.ChipButton
import com.telephonedirectory.app.ui.components.IconBadge
import com.telephonedirectory.app.ui.components.LinedEntry
import com.telephonedirectory.app.ui.components.PageTitle
import com.telephonedirectory.app.ui.components.PaperPage
import com.telephonedirectory.app.ui.components.RoundIconButton
import com.telephonedirectory.app.ui.components.Portrait
import com.telephonedirectory.app.ui.components.Rule
import com.telephonedirectory.app.ui.components.Sheet
import com.telephonedirectory.app.ui.theme.Paper
import com.telephonedirectory.app.ui.theme.Tint
import kotlinx.coroutines.launch

@Composable
fun HomeContent(
    state: HomeState,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    onImport: () -> Unit = {},
    onSettings: () -> Unit = {},
) {
    PaperPage(modifier) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.padding(start = 26.dp, end = 16.dp, top = 22.dp)) {
                PageTitle(
                    title = "Telephone",
                    subtitle = "& Address Directory",
                    modifier = Modifier.weight(1f),
                )
                RoundIconButton(
                    Icons.Rounded.Settings,
                    "Settings",
                    onSettings,
                    modifier = Modifier.padding(top = 4.dp, start = 8.dp),
                )
            }
            if (state.total > 0) {
                SearchField(query, onQueryChange, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
            }
            Directory(
                state,
                query,
                onOpen,
                onAdd,
                onImport,
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 14.dp, top = 14.dp, bottom = 14.dp),
            )
        }
        AddButton(
            onAdd,
            Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 48.dp, bottom = 30.dp),
        )
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    Row(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(CircleShape)
            .background(Paper.Sheet)
            .border(1.dp, Paper.SheetBorder, CircleShape)
            .padding(start = 8.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(Icons.Rounded.Search, Tint.Blue, size = 34.dp)
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge,
            cursorBrush = SolidColor(Tint.Blue.deep),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Search contacts" },
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            "Search",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Paper.Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
            },
        )
        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Clear search") { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, "Clear search", tint = Paper.Muted)
            }
        }
    }
}

// Index tabs, as cut into the edge of a telephone diary. Part of each tab hides under the sheet and
// the rest sticks out; the tab of the letter that is open sticks out further.
private val TabTuck = 10.dp
private val TabOut = 18.dp
private val TabOutOpen = 28.dp
private val TabMargin = 4.dp
private val TabShape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)

/** Each letter's tab colour: the three paints in turn down the alphabet. */
private fun tabTint(letter: String, letters: List<String>): Tint = Tint.at(letters.indexOf(letter).coerceAtLeast(0))

/** The sheet of entries with A–Z index tabs down its right edge. */
@Composable
private fun Directory(
    state: HomeState,
    query: String,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sections = state.sections
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val letters = remember(sections) { indexLetters(sections) }
    // Where each letter's header sits in the list.
    val headerIndex = remember(sections) {
        var i = 0
        sections.associate { s -> (s.letter to i).also { i += 1 + s.contacts.size } }
    }
    // The tab under the finger, and the letter a tab last opened. That letter stays open until the
    // list is dragged, because near the end of the list its header cannot scroll up to the top.
    var pressed by remember { mutableStateOf<String?>(null) }
    var pinned by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) pinned = null }
    }
    val scrolled by remember(sections) {
        derivedStateOf {
            val first = listState.firstVisibleItemIndex
            sections.lastOrNull { headerIndex.getValue(it.letter) <= first }?.letter
        }
    }
    val open = pressed ?: pinned?.takeIf { it in headerIndex } ?: scrolled

    BoxWithConstraints(modifier) {
        val showTabs = state.total > 0 && maxHeight >= 40.dp + (letters.size * 16).dp
        if (showTabs) {
            // Drawn before the sheet so that the tabs come out from underneath it.
            IndexTabs(
                letters = letters,
                present = headerIndex.keys,
                open = open,
                onPress = { letter ->
                    pressed = letter
                    if (letter != null) {
                        nearestSection(letter, letters, headerIndex)?.let { target ->
                            pinned = target
                            scope.launch { listState.scrollToItem(headerIndex.getValue(target)) }
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxHeight()
                    .width(TabTuck + TabOutOpen + TabMargin)
                    .padding(vertical = 20.dp),
            )
        }
        Sheet(Modifier.fillMaxSize().padding(end = if (showTabs) TabOutOpen + TabMargin else 14.dp)) {
            when {
                !state.loaded -> Unit
                state.total == 0 -> EmptyDirectory(onAdd, onImport)
                sections.isEmpty() -> NoResults(query)
                else -> ContactList(sections, letters, listState, onOpen)
            }
        }
        pressed?.let { LetterBubble(it, tabTint(it, letters), Modifier.align(Alignment.Center)) }
    }
}

/** The letter itself when someone is filed under it, otherwise the nearest letter after it (or before). */
private fun nearestSection(letter: String, letters: List<String>, headerIndex: Map<String, Int>): String? {
    val from = letters.indexOf(letter).coerceAtLeast(0)
    return letters.drop(from).firstOrNull { it in headerIndex }
        ?: letters.take(from).lastOrNull { it in headerIndex }
}

@Composable
private fun ContactList(sections: List<Section>, letters: List<String>, listState: LazyListState, onOpen: (Long) -> Unit) {
    // The colour index each section starts at.
    val rowStart = remember(sections) { sections.runningFold(0) { acc, s -> acc + s.contacts.size } }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
        modifier = Modifier.fillMaxSize().padding(end = 4.dp),
    ) {
        sections.forEachIndexed { s, section ->
            stickyHeader(key = "letter-${section.letter}", contentType = "header") {
                LetterHeader(section.letter, tabTint(section.letter, letters))
            }
            itemsIndexed(section.contacts, key = { _, c -> c.id }, contentType = { _, _ -> "contact" }) { i, c ->
                ContactRow(c, Tint.at(rowStart[s] + i), onOpen)
            }
        }
    }
}

/** The letter heading a section, in the colour of its index tab. */
@Composable
private fun LetterHeader(letter: String, tint: Tint) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Paper.Sheet)
            .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 4.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(letter, style = MaterialTheme.typography.headlineSmall, color = tint.deep)
        Spacer(Modifier.width(10.dp))
        Rule(Modifier.weight(1f), color = tint.deep.copy(alpha = 0.4f))
    }
}

@Composable
private fun ContactRow(contact: Contact, tint: Tint, onOpen: (Long) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Open ${contact.listName}") { onOpen(contact.id) }
            .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LinedEntry(
            leading = { Portrait(contact.photo, 28.dp) { IconBadge(Icons.Rounded.Person, tint, size = 28.dp) } },
            modifier = Modifier.weight(1f),
            gap = 8.dp,
        ) {
            // Name and surname only; the nickname is on the contact page.
            Text(
                contact.listName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        LinedEntry(Icons.Rounded.Call, tint, Modifier.weight(1f), badgeSize = 28.dp, gap = 8.dp) {
            // A phone number is never cut short: it shrinks a little to fit instead.
            BasicText(
                contact.mobile,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp, stepSize = 0.5.sp),
            )
        }
    }
}

/** A–Z index tabs down the right edge. Tap a tab, or drag along them, to jump through the directory. */
@Composable
private fun IndexTabs(
    letters: List<String>,
    present: Set<String>,
    open: String?,
    onPress: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var height by remember { mutableIntStateOf(1) }
    val report by rememberUpdatedState(onPress)
    fun letterAt(y: Float) = letters[(y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)]

    Column(
        modifier
            .onSizeChanged { height = it.height.coerceAtLeast(1) }
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var current = letterAt(down.position.y)
                    report(current)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        val next = letterAt(change.position.y)
                        if (next != current) {
                            current = next
                            report(current)
                        }
                    }
                    report(null)
                }
            }
            .selectableGroup(),
    ) {
        letters.forEach { letter ->
            IndexTab(
                letter = letter,
                tint = tabTint(letter, letters),
                isOpen = letter == open,
                hasEntries = letter in present,
                onSelect = {
                    report(letter)
                    report(null)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * One tab. Its left part hides under the sheet. A letter with entries is a pastel tab with dark ink,
 * an empty letter is paler, and the open letter slides further out in full colour.
 */
@Composable
private fun IndexTab(
    letter: String,
    tint: Tint,
    isOpen: Boolean,
    hasEntries: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val out by animateDpAsState(if (isOpen) TabOutOpen else TabOut, label = "tab-$letter")
    val fill = when {
        isOpen -> tint.brush
        hasEntries -> SolidColor(tint.light)
        else -> SolidColor(lerp(tint.light, Paper.Page, 0.6f))
    }
    val ink = when {
        isOpen -> Color.White
        hasEntries -> lerp(tint.deep, Paper.Ink, 0.7f)
        else -> Paper.Hint
    }
    Box(
        modifier
            .fillMaxWidth()
            .zIndex(if (isOpen) 1f else 0f)
            .padding(vertical = 1.dp)
            .semantics {
                role = Role.Tab
                selected = isOpen
                contentDescription = if (hasEntries) "Letter $letter" else "Letter $letter, nobody filed here"
                onClick { onSelect(); true }
            },
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .width(TabTuck + out)
                .shadow(if (isOpen) 4.dp else 0.dp, TabShape, ambientColor = tint.deep, spotColor = tint.deep)
                .clip(TabShape)
                .background(fill)
                .padding(start = TabTuck),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                letter,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (isOpen) 13.sp else 11.sp,
                    fontWeight = if (isOpen) FontWeight.Black else FontWeight.ExtraBold,
                    letterSpacing = 0.sp,
                    shadow = if (isOpen) Shadow(tint.deep, blurRadius = 4f) else null,
                ),
                color = ink,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun LetterBubble(letter: String, tint: Tint, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(72.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(tint.brush),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, style = MaterialTheme.typography.displaySmall, color = Color.White)
    }
}

@Composable
private fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(62.dp)
            .shadow(8.dp, CircleShape, ambientColor = Tint.Pink.deep, spotColor = Tint.Pink.deep)
            .clip(CircleShape)
            .background(Tint.Pink.brush)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Add contact" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun EmptyDirectory(onAdd: () -> Unit, onImport: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Person, Tint.Pink, size = 46.dp)
            IconBadge(Icons.Rounded.Call, Tint.Yellow, size = 46.dp)
            IconBadge(Icons.Rounded.Home, Tint.Blue, size = 46.dp)
        }
        Spacer(Modifier.height(20.dp))
        Text("Your directory is empty", style = MaterialTheme.typography.headlineSmall, color = Paper.Title)
        Spacer(Modifier.height(6.dp))
        Text(
            "Tap + to add your first contact.",
            style = MaterialTheme.typography.bodyMedium,
            color = Paper.Muted,
            modifier = Modifier.clickable(role = Role.Button, onClick = onAdd),
        )
        Spacer(Modifier.height(18.dp))
        Text("or bring them in from your phone's contacts", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        ChipButton("Import contacts", onClick = onImport, icon = Icons.Rounded.Download, tint = Tint.Blue)
    }
}

@Composable
private fun NoResults(query: String) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(Icons.Rounded.SearchOff, Tint.Blue, size = 46.dp)
        Spacer(Modifier.height(16.dp))
        Text("No match found", style = MaterialTheme.typography.headlineSmall, color = Paper.Title)
        Spacer(Modifier.height(6.dp))
        Text(
            "Nobody in your directory matches “${query.trim()}”.",
            style = MaterialTheme.typography.bodyMedium,
            color = Paper.Muted,
        )
    }
}
