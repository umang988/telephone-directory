package com.telephonedirectory.app.domain

/** What the user typed in the add/edit form. */
data class ContactForm(
    val name: String = "",
    val surname: String = "",
    val mobile: String = "",
    val email: String = "",
    val address: String = "",
    val city: String = "",
    val nickname: String = "",
    val role: String = "",
    /** File name in the photo store, or null for no photo. */
    val photo: String? = null,
    /** "Mobile 2", "Mobile 3" …; a row left empty is dropped when the contact is saved. */
    val otherMobiles: List<String> = emptyList(),
) {
    /** Every row of numbers as the form shows them, the main one first. */
    val mobiles: List<String> get() = listOf(mobile) + otherMobiles
}

enum class Field { NAME, SURNAME, NICKNAME, ROLE, MOBILE, EMAIL, ADDRESS, CITY }

private val EMAIL = Regex("^[A-Za-z0-9._%+'-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
private val PHONE_CHARS = Regex("^\\+?[0-9 ()-]+$")

/** Why [mobile] cannot be saved as it is, or null when it can. */
fun mobileProblem(mobile: String): String? {
    val trimmed = mobile.trim()
    val digits = trimmed.count { it.isDigit() }
    return when {
        trimmed.isEmpty() -> "Enter a mobile number"
        !PHONE_CHARS.matches(trimmed) -> "Use digits only (spaces, + and - are fine)"
        digits < 7 || digits > 15 -> "A mobile number has 7 to 15 digits"
        else -> null
    }
}

fun isEmail(text: String): Boolean = EMAIL.matches(text.trim())

/** Returns a message for each field that cannot be saved as typed; an empty map means the form is valid. */
fun validate(form: ContactForm): Map<Field, String> = buildMap {
    if (form.name.isBlank()) put(Field.NAME, "Enter a name")
    mobileProblem(form.mobile)?.let { put(Field.MOBILE, it) }
    val email = form.email.trim()
    if (email.isNotEmpty() && !isEmail(email)) put(Field.EMAIL, "This doesn't look like an e-mail address")
}

/** A message for each of the other numbers that cannot be saved, by its place in [ContactForm.otherMobiles]. */
fun otherMobileProblems(form: ContactForm): Map<Int, String> = buildMap {
    form.otherMobiles.forEachIndexed { i, number ->
        if (number.isNotBlank()) mobileProblem(number)?.let { put(i, it) }
    }
}

/** The numbers to keep: no empty rows, and each phone once, however it was spaced. */
fun distinctNumbers(numbers: List<String>): List<String> =
    numbers.map(String::trim).filter { it.isNotEmpty() }.distinctBy(::phoneKey)
