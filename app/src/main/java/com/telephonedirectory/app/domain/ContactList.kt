package com.telephonedirectory.app.domain

import com.telephonedirectory.app.data.Contact
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** One letter of the directory: "A", "B", … then letters of other scripts, then "#" for the rest. */
data class Section(val letter: String, val contacts: List<Contact>)

const val OTHER_SECTION = "#"
val LATIN_LETTERS: List<String> = ('A'..'Z').map { it.toString() }

/** The letter a contact is filed under: the first character of their [Contact.listName] (accents dropped). */
fun sectionLetter(contact: Contact): String {
    val first = contact.listName.codePoints().findFirst().orElse(-1)
    if (first == -1) return OTHER_SECTION
    val plain = Normalizer.normalize(String(Character.toChars(first)), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .uppercase(Locale.ROOT)
    return when {
        plain.length == 1 && plain[0] in 'A'..'Z' -> plain
        Character.isLetter(first) -> plain.ifEmpty { OTHER_SECTION }
        else -> OTHER_SECTION
    }
}

private fun sectionRank(letter: String): Int = when {
    letter == OTHER_SECTION -> 2
    letter.length == 1 && letter[0] in 'A'..'Z' -> 0
    else -> 1
}

/** Sorts contacts by the name the list shows (name and surname), ignoring case and accents, and groups them by letter. */
fun buildSections(contacts: List<Contact>, locale: Locale = Locale.getDefault()): List<Section> {
    val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
    val byName = compareBy<Contact, String>(collator) { it.listName }
        .thenBy(collator) { it.name.trim() }
        .thenBy(collator) { it.surname.trim() }
        .thenBy { it.id }
    return contacts.groupBy(::sectionLetter)
        .map { (letter, list) -> Section(letter, list.sortedWith(byName)) }
        .sortedWith(compareBy<Section> { sectionRank(it.letter) }.thenBy(collator) { it.letter })
}

/** The letters shown on the side index: always A–Z, plus any other section that exists. */
fun indexLetters(sections: List<Section>): List<String> {
    val present = sections.map { it.letter }
    val extra = present.filter { sectionRank(it) == 1 }
    val other = if (OTHER_SECTION in present) listOf(OTHER_SECTION) else emptyList()
    return LATIN_LETTERS + extra + other
}

private fun digitsOf(text: String) = text.filter { it.isDigit() }

/**
 * True when every word of the query is found in the contact's name, surname, nickname, role, any of their
 * numbers, e-mail, address or city. A number matches however it was spaced ("98765 43210" finds "+91 9876543210").
 */
fun matches(contact: Contact, query: String): Boolean {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return true
    val haystack = with(contact) { listOf(name, surname, nickname, role) + mobiles + listOf(email, address, city) }
        .joinToString(" ").lowercase()
    val queryDigits = digitsOf(query)
    val looksLikeNumber = queryDigits.isNotEmpty() && query.all { it.isDigit() || it in " +-()" }
    if (looksLikeNumber && contact.mobiles.any { digitsOf(it).contains(queryDigits) }) return true
    return words.all { haystack.contains(it) }
}

fun search(contacts: List<Contact>, query: String): List<Contact> = contacts.filter { matches(it, query) }
