package com.telephonedirectory.app.domain

import com.telephonedirectory.app.data.Contact
import java.io.Writer
import java.util.Base64

/**
 * Writes [contacts] as vCard 3.0, which phones' Contacts apps and this app's import all read.
 * [photo] gives a contact's picture as JPEG bytes, or null.
 */
fun writeVCards(contacts: List<Contact>, out: Writer, photo: (Contact) -> ByteArray? = { null }) {
    for (contact in contacts) {
        with(contact) {
            out.line("BEGIN:VCARD")
            out.line("VERSION:3.0")
            out.line("N:" + listOf(surname, name, "", "", "").joinToString(";") { escape(it.trim()) })
            out.line("FN:" + escape(fullName.trim()))
            if (nickname.isNotBlank()) out.line("NICKNAME:" + escape(nickname.trim()))
            // The main number first: import, and most Contacts apps, take the first mobile as the main one.
            for (number in mobiles) out.line("TEL;TYPE=CELL:" + escape(number.trim()))
            if (email.isNotBlank()) out.line("EMAIL;TYPE=INTERNET:" + escape(email.trim()))
            if (address.isNotBlank() || city.isNotBlank()) {
                // PO box; extended; street; city; region; postal code; country
                out.line("ADR;TYPE=HOME:;;" + escape(address.trim()) + ";" + escape(city.trim()) + ";;;")
            }
            if (role.isNotBlank()) out.line("TITLE:" + escape(role.trim()))
            photo(contact)?.let { out.line("PHOTO;ENCODING=b;TYPE=JPEG:" + Base64.getEncoder().encodeToString(it)) }
            out.line("END:VCARD")
        }
    }
    out.flush()
}

/**
 * The headings of an exported sheet; import reads a sheet with these headings back as it was.
 * When someone has more than one number, columns "Mobile 2", "Mobile 3" … follow "Mobile".
 */
val CSV_HEADINGS = listOf("Name", "Surname", "Nickname", "Role", "Mobile", "E-mail", "Address", "City")

/** Writes [contacts] as a CSV sheet for Excel or Google Sheets, one number to a cell. Photos cannot go in a sheet. */
fun writeCsv(contacts: List<Contact>, out: Writer) {
    val most = contacts.maxOfOrNull { it.mobiles.size }?.coerceAtLeast(1) ?: 1
    // The byte-order mark tells Excel the file is UTF-8, so names in Gujarati or Hindi show as written.
    out.write("﻿")
    out.csvRow(
        CSV_HEADINGS.flatMap { heading ->
            if (heading == "Mobile") List(most) { if (it == 0) heading else "$heading ${it + 1}" } else listOf(heading)
        },
    )
    for (c in contacts) {
        val numbers = List(most) { c.mobiles.getOrElse(it) { "" } }
        out.csvRow(listOf(c.name, c.surname, c.nickname, c.role) + numbers + listOf(c.email, c.address, c.city))
    }
    out.flush()
}

private fun escape(text: String): String = text
    .replace("\\", "\\\\")
    .replace(";", "\\;")
    .replace(",", "\\,")
    .replace(Regex("\r\n|\r|\n"), "\\\\n")

/** Writes one line, folded as vCard asks: at most 75 characters, continued on lines that start with a space. */
private fun Writer.line(text: String) {
    var start = 0
    var width = 75
    while (text.length - start > width) {
        var end = start + width
        // Never split a character that takes two UTF-16 units (an emoji, say).
        if (Character.isLowSurrogate(text[end])) end--
        write(text, start, end - start)
        write("\r\n ")
        start = end
        width = 74
    }
    write(text, start, text.length - start)
    write("\r\n")
}

private fun Writer.csvRow(cells: List<String>) {
    write(cells.joinToString(",") { csvCell(it.trim()) })
    write("\r\n")
}

private fun csvCell(value: String): String {
    // A cell starting with = + - or @ is run as a formula by spreadsheets: an apostrophe keeps it as text.
    val safe = if (value.isNotEmpty() && value[0] in "=+-@") "'$value" else value
    val needsQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    return if (needsQuotes) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}
