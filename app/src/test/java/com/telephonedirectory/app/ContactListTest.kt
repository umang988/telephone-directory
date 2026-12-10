package com.telephonedirectory.app

import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.domain.ContactForm
import com.telephonedirectory.app.domain.Field
import com.telephonedirectory.app.domain.buildSections
import com.telephonedirectory.app.domain.indexLetters
import com.telephonedirectory.app.domain.matches
import com.telephonedirectory.app.domain.sectionLetter
import com.telephonedirectory.app.domain.validate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ContactListTest {
    private var nextId = 0L
    private fun c(name: String, surname: String = "", mobile: String = "9876543210", city: String = "") =
        Contact(id = ++nextId, name = name, surname = surname, mobile = mobile, city = city)

    @Test fun groupsByFirstLetterInAlphabeticalOrder() {
        val sections = buildSections(
            listOf(c("ravi"), c("Amit", "Shah"), c("Bhavna"), c("amit", "Patel"), c(" Émile"), c("123 Taxi")),
            Locale.ENGLISH,
        )
        assertEquals(listOf("A", "B", "E", "R", "#"), sections.map { it.letter })
        // Same first name: ordered by surname, case ignored.
        assertEquals(listOf("amit Patel", "Amit Shah"), sections[0].contacts.map { it.fullName })
        assertEquals("123 Taxi", sections.last().contacts.single().name)
    }

    @Test fun otherScriptsGetTheirOwnSectionAfterLatin() {
        val sections = buildSections(listOf(c("રમેશ"), c("Zara"), c("અમિત")), Locale.ENGLISH)
        assertEquals("Z", sections.first().letter)
        assertEquals(setOf("અ", "ર"), sections.drop(1).map { it.letter }.toSet())
        val letters = indexLetters(sections)
        assertEquals("A", letters.first())
        assertTrue(letters.containsAll(listOf("અ", "ર")))
        assertFalse("#" in letters)
    }

    @Test fun listShowsAndFilesByNameAndSurnameNotNickname() {
        val rajesh = c("Rajesh", "Patel").copy(nickname = " Bunty ")
        val sections = buildSections(listOf(c("Amit"), rajesh, c("Chirag")), Locale.ENGLISH)
        assertEquals("Rajesh Patel", rajesh.listName)
        assertEquals(listOf("A", "C", "R"), sections.map { it.letter })
        assertEquals(listOf(rajesh), sections[2].contacts)
        assertEquals("Amit Shah", c("Amit", "Shah").listName)
        assertEquals("Amit", c(" Amit ").listName)
    }

    @Test fun sectionLetterSkipsLeadingSpaces() {
        assertEquals("K", sectionLetter(c("  kiran")))
    }

    @Test fun searchMatchesAnyFieldAndEveryWord() {
        val samantha = c("Samantha", "Smith", mobile = "+91 98765 43210", city = "Ahmedabad")
        assertTrue(matches(samantha, "sam"))
        assertTrue(matches(samantha, "smith ahmed"))
        assertTrue(matches(samantha, "AHMEDABAD"))
        assertFalse(matches(samantha, "smith surat"))
        assertTrue(matches(samantha, ""))
    }

    @Test fun searchFindsNicknameAndRole() {
        val ramesh = c("Ramesh", "Bharwad").copy(nickname = "Ramu", role = "Milkman")
        assertTrue(matches(ramesh, "ramu"))
        assertTrue(matches(ramesh, "milk"))
        assertTrue(matches(ramesh, "MILKMAN ramesh"))
        assertFalse(matches(c("Ravi"), "milkman"))
    }

    @Test fun searchFindsNumbersHoweverTheyAreSpaced() {
        val samantha = c("Samantha", mobile = "+91 98765 43210")
        assertTrue(matches(samantha, "9876543210"))
        assertTrue(matches(samantha, "98765 432"))
        assertTrue(matches(samantha, "+91-98765"))
        assertFalse(matches(samantha, "12345"))
    }

    @Test fun validationNeedsNameAndAProperMobile() {
        val ok = ContactForm(name = "Samantha", mobile = "+91 98765 43210")
        assertTrue(validate(ok).isEmpty())
        assertEquals(setOf(Field.NAME, Field.MOBILE), validate(ContactForm()).keys)
        assertTrue(Field.MOBILE in validate(ok.copy(mobile = "98765abc")))
        assertTrue(Field.MOBILE in validate(ok.copy(mobile = "12345")))
        assertTrue(Field.EMAIL in validate(ok.copy(email = "samantha@")))
        assertTrue(validate(ok.copy(email = "samantha@email.com")).isEmpty())
    }
}
