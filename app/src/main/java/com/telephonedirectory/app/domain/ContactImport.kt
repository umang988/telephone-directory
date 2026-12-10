package com.telephonedirectory.app.domain

import com.telephonedirectory.app.data.Contact
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Base64

/** One person read from a contacts file, before they go into the directory. */
class ImportedContact(
    val form: ContactForm,
    /** The picture that came with them (JPEG or PNG bytes), or null. */
    val photo: ByteArray? = null,
)

/** Thrown for a file that is not a contacts file at all, with a message to show. */
class NotAContactsFile(message: String) : Exception(message)

/**
 * Reads the people in a contacts file: a vCard (.vcf), as a phone's Contacts app exports it or a chat app
 * shares it, or a CSV spreadsheet. Fields the directory has no place for are left out.
 */
fun readContacts(bytes: ByteArray): List<ImportedContact> {
    if (isWorkbook(bytes)) {
        throw NotAContactsFile("That is an Excel workbook. Open it in Excel or Google Sheets, save it as CSV, then import the CSV.")
    }
    val (charset, bom) = charsetOf(bytes)
    fun reader() = BufferedReader(InputStreamReader(ByteArrayInputStream(bytes, bom, bytes.size - bom), charset))
    val head = reader().use { r ->
        val buffer = CharArray(4096)
        val n = r.read(buffer)
        if (n > 0) String(buffer, 0, n) else ""
    }
    return if (head.contains("BEGIN:VCARD", ignoreCase = true)) {
        reader().use(::readVCards)
    } else {
        readCsv(reader().use { it.readText() })
    }
}

/** Where an imported person stands against the directory. */
enum class ImportStatus {
    NEW,

    /** Already saved under the same name, and the file has numbers the directory does not: those get added. */
    MORE_NUMBERS,
    DUPLICATE,
    INVALID,
}

class ImportEntry(
    val contact: ImportedContact,
    val status: ImportStatus,
    val note: String? = null,
    /** For [ImportStatus.MORE_NUMBERS]: the saved contact who gets [newNumbers]. */
    val target: Contact? = null,
    val newNumbers: List<String> = emptyList(),
) {
    val form: ContactForm get() = contact.form
}

/**
 * Sorts what was read into people who are new, people already saved who bring more numbers, people
 * whose numbers are all in the directory already (or came earlier in the file), and people who cannot be
 * saved, in that order.
 */
fun reviewImport(read: List<ImportedContact>, existing: List<Contact>): List<ImportEntry> {
    val saved = HashMap<String, MutableList<Contact>>()
    for (c in existing) for (number in c.mobiles) saved.getOrPut(phoneKey(number)) { mutableListOf() } += c
    val seen = HashSet<String>()
    return read.map { contact ->
        val form = contact.form
        val errors = validate(form)
        val numbers = distinctNumbers(form.mobiles)
        val keys = numbers.map(::phoneKey)
        when {
            Field.NAME in errors -> ImportEntry(contact, ImportStatus.INVALID, "No name")
            Field.MOBILE in errors -> ImportEntry(
                contact,
                ImportStatus.INVALID,
                if (form.mobile.isBlank()) "No mobile number" else "${form.mobile} is not a mobile number",
            )
            keys.any { it in seen } -> ImportEntry(contact, ImportStatus.DUPLICATE, "Listed twice in this file")
            else -> {
                val matches = keys.flatMap { saved[it].orEmpty() }.distinctBy { it.id }
                // Someone else who shares a number (a family's one phone, say) is not changed: only the same person.
                val same = matches.firstOrNull { sameName(it, form) }
                val known = same?.mobiles.orEmpty().mapTo(HashSet(), ::phoneKey)
                val extra = if (same == null) emptyList() else numbers.filter { phoneKey(it) !in known }
                when {
                    matches.isEmpty() -> ImportEntry(contact, ImportStatus.NEW).also { seen += keys }
                    extra.isNotEmpty() -> ImportEntry(
                        contact,
                        ImportStatus.MORE_NUMBERS,
                        if (extra.size == 1) "Adds ${extra[0]} to the saved contact" else "Adds ${extra.size} numbers to the saved contact",
                        target = same,
                        newNumbers = extra,
                    ).also { seen += keys }
                    else -> ImportEntry(contact, ImportStatus.DUPLICATE, "Already in your directory")
                }
            }
        }
    }.sortedBy { it.status.ordinal }
}

private fun sameName(contact: Contact, form: ContactForm): Boolean {
    fun plain(text: String) = text.lowercase().replace(Regex("\\s+"), " ").trim()
    return plain(contact.fullName) == plain(form.name + " " + form.surname)
}

/** [contact] with [numbers] added after the ones they have; numbers already there are not repeated. */
fun withNumbers(contact: Contact, numbers: List<String>): Contact {
    val all = distinctNumbers(contact.mobiles + numbers)
    return contact.copy(otherMobiles = all.filter { phoneKey(it) != phoneKey(contact.mobile) })
}

/** The last ten digits of a number, so "+91 98765 43210" and "098765 43210" count as one phone. */
fun phoneKey(mobile: String): String = mobile.filter { it in '0'..'9' }.takeLast(10)

/**
 * The numbers in one field: "98765 43210 / 99887 76655", "98765 43210, 99887 76655" and Google's
 * "98765 43210 ::: 99887 76655" are two each. A slash after an area code ("022/2345 6789") is not split.
 */
fun splitNumbers(text: String): List<String> =
    text.split(Regex(":::|[,|&\\n\\r]|\\s+or\\s+", RegexOption.IGNORE_CASE))
        .map(String::trim)
        .filter { it.isNotEmpty() }
        .flatMap { part ->
            val halves = part.split('/').map(String::trim).filter { it.isNotEmpty() }
            if (halves.size > 1 && halves.all { half -> half.count(Char::isDigit) >= 7 }) halves else listOf(part)
        }

/** A phone number as the form accepts it: digits, spaces, ( ) - and a + in front. */
fun cleanPhone(raw: String): String {
    val value = raw.trim().let { if (it.startsWith("tel:", ignoreCase = true)) it.substring(4) else it }
        .substringBefore(';') // tel: URI parameters such as ;ext=
    val out = StringBuilder()
    for (c in value) {
        when {
            // Devanagari, Gujarati and other digits become 0–9.
            Character.isDigit(c) -> out.append('0' + Character.digit(c, 10))
            c == '+' -> if (out.isBlank()) out.append('+')
            c == '(' || c == ')' || c == '-' -> out.append(c)
            c == '.' || c == '/' || c.isWhitespace() -> out.append(' ')
        }
    }
    return out.toString().replace(Regex(" +"), " ").trim()
}

// ---------------------------------------------------------------------------------------------
// Putting a person together

private fun single(text: String) = text.replace(Regex("\\s+"), " ").trim()

private fun multiline(text: String) =
    text.lines().map(::single).filter { it.isNotEmpty() }.joinToString("\n")

private fun joinNonBlank(separator: String, vararg parts: String) =
    parts.map(::single).filter { it.isNotEmpty() }.joinToString(separator)

/**
 * Builds a person from what a file holds. [phones] and [emails] come best first: the first number that
 * can be saved becomes the mobile and every other one that can be saved is kept too; the first e-mail
 * that looks right is used.
 */
private fun assemble(
    given: String,
    family: String = "",
    formatted: String = "",
    nickname: String = "",
    title: String = "",
    org: String = "",
    phones: List<String> = emptyList(),
    emails: List<String> = emptyList(),
    address: String = "",
    city: String = "",
    photo: ByteArray? = null,
): ImportedContact {
    var name = single(given)
    var surname = single(family)
    if (name.isEmpty()) {
        val whole = single(formatted)
        if (whole.isNotEmpty()) {
            name = whole
            // "Samantha Smith" already holds the surname Smith; "Shahid" does not hold Shah.
            if (" ${whole.lowercase()} ".contains(" ${surname.lowercase()} ")) surname = ""
        } else {
            name = surname
            surname = ""
        }
    }
    val company = single(org)
    // A business saved under its company name only is filed under that name.
    if (name.isEmpty()) name = single(nickname).ifEmpty { company }
    val role = single(title).ifEmpty { if (name != company) company else "" }
    val numbers = phones.flatMap(::splitNumbers).map(::cleanPhone).filter { it.isNotEmpty() }
    val usable = distinctNumbers(numbers.filter { mobileProblem(it) == null })
    val mobile = usable.firstOrNull() ?: numbers.firstOrNull().orEmpty()
    val email = emails.map(String::trim).firstOrNull(::isEmail).orEmpty()
    val form = ContactForm(
        name = name,
        surname = surname,
        mobile = mobile,
        email = email,
        address = multiline(address),
        city = single(city),
        nickname = single(nickname),
        role = role,
        otherMobiles = usable.drop(1),
    )
    return ImportedContact(form, photo)
}

// ---------------------------------------------------------------------------------------------
// Text encoding

private val WINDOWS_1252: Charset = runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)

/** The file's character set and the length of its byte-order mark. */
private fun charsetOf(bytes: ByteArray): Pair<Charset, Int> {
    fun at(i: Int) = if (i < bytes.size) bytes[i].toInt() and 0xFF else -1
    return when {
        at(0) == 0xEF && at(1) == 0xBB && at(2) == 0xBF -> Charsets.UTF_8 to 3
        at(0) == 0xFF && at(1) == 0xFE -> Charsets.UTF_16LE to 2
        at(0) == 0xFE && at(1) == 0xFF -> Charsets.UTF_16BE to 2
        isUtf8(bytes) -> Charsets.UTF_8 to 0
        // Excel on Windows saves "CSV (Comma delimited)" in the old Windows code page.
        else -> WINDOWS_1252 to 0
    }
}

private fun isUtf8(bytes: ByteArray): Boolean {
    val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    val input = ByteBuffer.wrap(bytes)
    val out = CharBuffer.allocate(8192)
    while (true) {
        val result = decoder.decode(input, out, true)
        if (result.isError) return false
        if (result.isUnderflow) return true
        out.clear()
    }
}

/** An .xlsx (a zip) or an old .xls (an OLE2 compound file). */
private fun isWorkbook(bytes: ByteArray): Boolean {
    fun starts(vararg sig: Int) = bytes.size >= sig.size && sig.indices.all { (bytes[it].toInt() and 0xFF) == sig[it] }
    return starts(0x50, 0x4B, 0x03, 0x04) || starts(0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1)
}

// ---------------------------------------------------------------------------------------------
// vCard 2.1, 3.0 and 4.0

private class VProperty(val name: String, val params: Map<String, List<String>>, val raw: String) {
    /** TYPE values, upper-cased. vCard 2.1 writes them bare: TEL;CELL;PREF:… */
    val types: Set<String> = params["TYPE"].orEmpty().mapTo(HashSet()) { it.uppercase() }

    val encoding: String? = params["ENCODING"]?.firstOrNull()?.uppercase()
        ?: types.firstOrNull { it == "QUOTED-PRINTABLE" || it == "BASE64" || it == "B" }

    val isPreferred: Boolean get() = "PREF" in types || "PREF" in params

    /** The value with quoted-printable undone; vCard escapes are still in place. */
    val decoded: String by lazy {
        if (encoding == "QUOTED-PRINTABLE") {
            val charset = params["CHARSET"]?.firstOrNull()?.let { runCatching { Charset.forName(it) }.getOrNull() }
            decodeQuotedPrintable(raw, charset ?: Charsets.UTF_8)
        } else {
            raw
        }
    }

    fun text(): String = unescape(decoded).trim()

    /** The parts of a structured value such as N or ADR. */
    fun parts(): List<String> = splitEscaped(decoded, ';').map { unescape(it).trim() }
}

private fun readVCards(reader: BufferedReader): List<ImportedContact> {
    val people = mutableListOf<ImportedContact>()
    var card: MutableList<VProperty>? = null
    var depth = 0
    unfold(reader) { line ->
        val property = parseProperty(line) ?: return@unfold
        val isCard = property.raw.trim().equals("VCARD", ignoreCase = true)
        when {
            property.name == "BEGIN" && isCard -> if (depth++ == 0) card = mutableListOf()
            property.name == "END" && isCard -> if (depth > 0 && --depth == 0) {
                card?.let { people += cardToContact(it) }
                card = null
            }
            // Cards nested inside a card (AGENT) are skipped.
            depth == 1 -> card?.add(property)
        }
    }
    return people
}

/**
 * Joins folded lines (a continuation starts with a space or tab) and quoted-printable soft line breaks
 * (a line ending in "="), then hands each whole line to [onLine].
 */
private fun unfold(reader: BufferedReader, onLine: (String) -> Unit) {
    val current = StringBuilder()
    var started = false
    var quotedPrintable = false
    reader.forEachLine { line ->
        when {
            started && quotedPrintable && current.endsWith('=') -> {
                current.setLength(current.length - 1)
                current.append(line.trimStart())
            }
            started && (line.startsWith(' ') || line.startsWith('\t')) -> current.append(line, 1, line.length)
            else -> {
                if (started) onLine(current.toString())
                current.setLength(0)
                current.append(line)
                started = true
                quotedPrintable = line.substringBefore(':').contains("QUOTED-PRINTABLE", ignoreCase = true)
            }
        }
    }
    if (started) onLine(current.toString())
}

/** Splits "item1.TEL;TYPE=CELL,VOICE:+91 98765 43210" into its name, parameters and value. */
private fun parseProperty(line: String): VProperty? {
    val colon = indexOutsideQuotes(line, ':')
    if (colon <= 0) return null
    val head = splitOutsideQuotes(line.substring(0, colon), ';')
    val name = head.first().substringAfterLast('.').trim().uppercase()
    val params = mutableMapOf<String, MutableList<String>>()
    for (param in head.drop(1)) {
        val eq = param.indexOf('=')
        val key = if (eq < 0) "TYPE" else param.substring(0, eq).trim().uppercase()
        val values = if (eq < 0) listOf(param) else param.substring(eq + 1).split(',')
        params.getOrPut(key) { mutableListOf() } += values.map { it.trim().trim('"') }.filter { it.isNotEmpty() }
    }
    return VProperty(name, params, line.substring(colon + 1))
}

private fun indexOutsideQuotes(text: String, char: Char): Int {
    var quoted = false
    text.forEachIndexed { i, c ->
        if (c == '"') quoted = !quoted else if (c == char && !quoted) return i
    }
    return -1
}

private fun splitOutsideQuotes(text: String, separator: Char): List<String> {
    val parts = mutableListOf<String>()
    val part = StringBuilder()
    var quoted = false
    for (c in text) {
        when {
            c == '"' -> { quoted = !quoted; part.append(c) }
            c == separator && !quoted -> { parts += part.toString(); part.setLength(0) }
            else -> part.append(c)
        }
    }
    parts += part.toString()
    return parts
}

/** Splits on [separator] where it is not escaped with a backslash; escapes are kept for [unescape]. */
private fun splitEscaped(text: String, separator: Char): List<String> {
    val parts = mutableListOf<String>()
    val part = StringBuilder()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            c == '\\' && i + 1 < text.length -> { part.append(c).append(text[i + 1]); i++ }
            c == separator -> { parts += part.toString(); part.setLength(0) }
            else -> part.append(c)
        }
        i++
    }
    parts += part.toString()
    return parts
}

private fun unescape(text: String): String {
    if ('\\' !in text) return text
    val out = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (c == '\\' && i + 1 < text.length) {
            val next = text[i + 1]
            out.append(if (next == 'n' || next == 'N') '\n' else next)
            i += 2
        } else {
            out.append(c)
            i++
        }
    }
    return out.toString()
}

private fun decodeQuotedPrintable(text: String, charset: Charset): String {
    val bytes = ByteArrayOutputStream(text.length)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        val hex = if (c == '=' && i + 2 < text.length) text.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (hex != null) {
            bytes.write(hex)
            i += 3
        } else {
            bytes.write(c.toString().toByteArray(charset))
            i++
        }
    }
    return String(bytes.toByteArray(), charset)
}

private fun photoBytes(property: VProperty): ByteArray? {
    val raw = property.raw.trim()
    val data = when {
        raw.startsWith("data:", ignoreCase = true) -> raw.substringAfter("base64,", "")
        property.encoding == "B" || property.encoding == "BASE64" -> raw
        else -> return null // A link to a picture online: this app does not go online.
    }
    if (data.isEmpty()) return null
    // The MIME decoder skips the spaces and line breaks left over from folding.
    return runCatching { Base64.getMimeDecoder().decode(data) }.getOrNull()?.takeIf { it.isNotEmpty() }
}

private fun cardToContact(card: List<VProperty>): ImportedContact {
    fun first(name: String) = card.firstOrNull { it.name == name }
    fun all(name: String) = card.filter { it.name == name }

    val n = first("N")?.parts().orEmpty()
    val given = joinNonBlank(" ", n.getOrElse(1) { "" }, n.getOrElse(2) { "" })
    val nickname = first("NICKNAME")?.let { splitEscaped(it.decoded, ',').firstOrNull()?.let(::unescape) }.orEmpty()
    val title = first("TITLE")?.text().orEmpty().ifEmpty { first("ROLE")?.text().orEmpty() }
    val org = first("ORG")?.parts()?.firstOrNull { it.isNotBlank() }.orEmpty()

    // Mobile numbers first, then the preferred number, then the rest as they come. Nobody calls a fax or a pager.
    val phones = all("TEL").filterNot { it.types.any { t -> t == "FAX" || t == "PAGER" } }.sortedBy {
        when {
            it.types.any { t -> t == "CELL" || t == "MOBILE" || t == "IPHONE" } -> 0
            it.isPreferred -> 1
            else -> 2
        }
    }.map { it.text() }
    val emails = all("EMAIL").sortedByDescending { it.isPreferred }.map { it.text() }

    val addresses = all("ADR")
    val adr = addresses.firstOrNull { it.isPreferred } ?: addresses.firstOrNull { "HOME" in it.types } ?: addresses.firstOrNull()
    val address: String
    val city: String
    if (adr != null) {
        // PO box; extended address; street; locality (city); region; postal code; country
        val p = adr.parts()
        fun at(i: Int) = p.getOrElse(i) { "" }
        address = listOf(at(0), at(1), at(2), joinNonBlank(" ", at(4), at(5)), at(6))
            .map(String::trim).filter { it.isNotEmpty() }.joinToString(", ")
        city = at(3)
    } else {
        address = first("LABEL")?.text().orEmpty()
        city = ""
    }

    return assemble(
        given = given,
        family = n.getOrElse(0) { "" },
        formatted = first("FN")?.text().orEmpty(),
        nickname = nickname,
        title = title,
        org = org,
        phones = phones,
        emails = emails,
        address = address,
        city = city,
        photo = all("PHOTO").firstNotNullOfOrNull(::photoBytes),
    )
}

// ---------------------------------------------------------------------------------------------
// CSV

private fun readCsv(text: String): List<ImportedContact> {
    val rows = csvRows(text, delimiterOf(text)).filter { row -> row.any { it.isNotBlank() } }
    if (rows.isEmpty()) return emptyList()
    val columns = CsvColumns(rows.first())
    return if (columns.recognised) rows.drop(1).map(columns::read) else rows.mapNotNull(::guessRow)
}

/** Comma, semicolon (Excel in much of Europe) or tab: whichever the first line has most of. */
private fun delimiterOf(text: String): Char {
    val counts = linkedMapOf(',' to 0, ';' to 0, '\t' to 0)
    var quoted = false
    for (c in text) {
        if (c == '"') {
            quoted = !quoted
        } else if (!quoted) {
            if (c == '\n' || c == '\r') break
            counts.computeIfPresent(c) { _, n -> n + 1 }
        }
    }
    val best = counts.maxBy { it.value }
    return if (best.value > 0) best.key else ','
}

/** Rows of cells. Quoted cells may hold delimiters, line breaks and doubled quotes. */
fun csvRows(text: String, delimiter: Char = ','): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (quoted) {
            if (c == '"') {
                if (i + 1 < text.length && text[i + 1] == '"') {
                    cell.append('"')
                    i++
                } else {
                    quoted = false
                }
            } else {
                cell.append(c)
            }
        } else {
            when (c) {
                '"' -> if (cell.isEmpty()) quoted = true else cell.append(c)
                delimiter -> { row += cell.toString(); cell.setLength(0) }
                '\r', '\n' -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    row += cell.toString()
                    cell.setLength(0)
                    rows += row
                    row = mutableListOf()
                }
                else -> cell.append(c)
            }
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) {
        row += cell.toString()
        rows += row
    }
    return rows
}

/** "E-mail 1 - Value" → "email1value". */
private fun headerKey(header: String) = header.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

// Headings as this app, Google Contacts, Outlook and hand-made sheets write them, best first.
private object Headings {
    val given = listOf("firstname", "givenname", "first", "given", "fname", "forename")
    val middle = listOf("middlename", "additionalname", "middle")
    val whole = listOf("name", "fullname", "displayname", "contactname", "contact", "naam")
    val family = listOf("surname", "lastname", "familyname", "last", "lname")
    val nickname = listOf("nickname", "nick", "alias")
    val role = listOf(
        "role", "occupation", "profession", "designation", "job", "jobtitle", "work",
        "organizationtitle", "organization1title", "service", "category",
    )
    val org = listOf("company", "organization", "organisation", "organizationname", "organization1name", "business", "firm", "shop")
    // A heading may end in a number ("Mobile 2", "Home Phone 2"): every such column is read, in sheet order.
    val mobile = listOf(
        "mobile", "mobiles", "mobilephone", "mobilenumber", "mobilenumbers", "mobileno", "cell", "cellphone",
        "cellular", "cellnumber", "whatsapp", "whatsappnumber", "whatsappno",
        "othermobile", "othermobiles", "alternatemobile", "alternatemobilenumber", "alternatemobileno", "altmobile",
        "secondmobile", "alternatenumber", "alternateno", "alternate", "altnumber", "altno", "othernumber", "othernumbers",
    )
    val phone = listOf(
        "phone", "phones", "phonenumber", "phonenumbers", "phoneno", "telephone", "telephonenumber", "tel",
        "contactnumber", "contactno", "number", "primaryphone", "homephone", "businessphone", "workphone",
        "officephone", "otherphone", "carphone", "companymainphone", "landline", "landlinenumber", "landlineno",
    )
    val email = listOf("email", "emailaddress", "mail", "emailid", "mailid", "email1value", "email1address", "email2address")
    val street = listOf(
        "address", "streetaddress", "street", "homestreet", "homeaddress", "address1street", "addressline1",
        "address1", "area", "locality",
    )
    val formatted = listOf("address1formatted", "fulladdress", "formattedaddress")
    val city = listOf("city", "town", "village", "homecity", "address1city", "businesscity")
    val region = listOf("state", "region", "province", "homestate", "address1region")
    val postcode = listOf("pincode", "pin", "postalcode", "postcode", "zip", "zipcode", "homepostalcode", "address1postalcode")
    val country = listOf("country", "countryregion", "homecountryregion", "address1country")

    /** Google's numbered pairs: "Phone 1 - Type"/"Phone 1 - Label" with "Phone 1 - Value". */
    val numberedPhone = Regex("^phone(\\d+)value$")
    val numberedEmail = Regex("^email(\\d+)value$")
}

private class CsvColumns(header: List<String>) {
    private val keys = header.map(::headerKey)

    private fun find(names: List<String>): Int? = names.firstNotNullOfOrNull { n -> keys.indexOf(n).takeIf { it >= 0 } }

    /** Every column with one of [names], with or without a number after it, in sheet order. */
    private fun findAll(names: List<String>): List<Int> = keys.indices.filter { keys[it].trimEnd(Char::isDigit) in names }

    private val given = find(Headings.given)
    private val middle = find(Headings.middle)
    private val whole = find(Headings.whole)
    private val family = find(Headings.family)
    private val nickname = find(Headings.nickname)
    private val role = find(Headings.role)
    private val org = find(Headings.org)
    private val mobileColumns = findAll(Headings.mobile)
    private val phoneColumns = findAll(Headings.phone)
    private val email = find(Headings.email)
    private val street = find(Headings.street)
    private val formatted = find(Headings.formatted)
    private val city = find(Headings.city)
    private val region = find(Headings.region)
    private val postcode = find(Headings.postcode)
    private val country = find(Headings.country)

    /** (label column, value column) for each numbered phone. */
    private val numberedPhones = keys.mapIndexedNotNull { i, key ->
        Headings.numberedPhone.matchEntire(key)?.let { m ->
            val n = m.groupValues[1]
            val label = keys.indexOfFirst { it == "phone${n}type" || it == "phone${n}label" }.takeIf { it >= 0 }
            label to i
        }
    }
    private val numberedEmails = keys.indices.filter { Headings.numberedEmail.matches(keys[it]) }

    val recognised = listOf(given, whole, family, nickname, email).any { it != null } ||
        mobileColumns.isNotEmpty() || phoneColumns.isNotEmpty() || numberedPhones.isNotEmpty()

    fun read(row: List<String>): ImportedContact {
        fun cell(i: Int?) = if (i == null) "" else row.getOrElse(i) { "" }.trim()
        // Google Contacts puts several values in one cell: "98765 43210 ::: 99887 76655".
        fun values(i: Int?) = cell(i).split(":::").map(String::trim).filter { it.isNotEmpty() }

        val labelled = numberedPhones.map { (label, value) -> cell(label).lowercase() to values(value) }
            .filterNot { (label, _) -> "fax" in label || "pager" in label }
        val isMobile = { label: String -> "mobile" in label || "cell" in label }
        val phones = mobileColumns.flatMap(::values) +
            labelled.filter { isMobile(it.first) }.flatMap { it.second } +
            phoneColumns.flatMap(::values) +
            labelled.filterNot { isMobile(it.first) }.flatMap { it.second }
        val emails = values(email) + numberedEmails.flatMap(::values)
        val address = cell(street).ifEmpty { cell(formatted) }.let { street ->
            listOf(street, joinNonBlank(" ", cell(region), cell(postcode)), cell(country))
                .map(String::trim).filter { it.isNotEmpty() }.joinToString(", ")
        }
        return assemble(
            given = joinNonBlank(" ", cell(given), cell(middle)),
            family = cell(family),
            formatted = cell(whole),
            nickname = cell(nickname),
            title = cell(role),
            org = cell(org),
            phones = phones,
            emails = emails,
            address = address,
            city = cell(city),
        )
    }
}

/**
 * A sheet without recognisable headings: the numbers, the e-mail and the first other text as the name.
 * Only rows with a phone number count, so a heading row in another language or a page of notes is skipped.
 */
private fun guessRow(row: List<String>): ImportedContact? {
    val cells = row.map(String::trim).filter { it.isNotEmpty() }
    val phones = cells.filter { cell ->
        cell.none { it.isLetter() } && splitNumbers(cell).any { mobileProblem(cleanPhone(it)) == null }
    }
    if (phones.isEmpty()) return null
    val email = cells.firstOrNull(::isEmail)
    val name = cells.firstOrNull { it !in phones && it != email && it.any(Char::isLetter) }
    return assemble(given = name.orEmpty(), phones = phones, emails = listOfNotNull(email))
}
