package com.telephonedirectory.app

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.ContactDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Contacts saved by every earlier version of the app must still be there after an upgrade. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-test.db"

    /** Builds the database exactly as [version] of the app left it, from its exported schema. */
    private fun databaseAt(version: Int, vararg inserts: String) {
        context.deleteDatabase(name)
        val schema = JSONObject(File("schemas/com.telephonedirectory.app.data.ContactDatabase/$version.json").readText())
            .getJSONObject("database")
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val table = schema.getJSONArray("entities").getJSONObject(0)
            db.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            inserts.forEach(db::execSQL)
            db.version = version
        }
    }

    private fun upgradedContacts(): List<Contact> = runBlocking {
        val db = ContactDatabase.create(context, name)
        try {
            val dao = db.contacts()
            listOfNotNull(dao.get(1), dao.get(2)).also {
                // The new column can be written.
                dao.update(it.first().copy(role = "Milkman"))
                assertEquals("Milkman", dao.get(1)!!.role)
            }
        } finally {
            db.close()
        }
    }

    @Test fun version1ContactsSurviveTheUpgrade() {
        databaseAt(
            1,
            "INSERT INTO contacts (name, surname, mobile, email, address, city) " +
                "VALUES ('Samantha', 'Smith', '+91 98765 43210', 'samantha@email.com', '', 'Ahmedabad')",
        )
        val expected = Contact(1, "Samantha", "Smith", "+91 98765 43210", "samantha@email.com", "", "Ahmedabad")
        assertEquals(listOf(expected), upgradedContacts())
    }

    @Test fun version2ContactsKeepNicknameAndPhotoAndLoseTheirTitle() {
        databaseAt(
            2,
            "INSERT INTO contacts (name, surname, mobile, email, address, city, title, nickname, photo) " +
                "VALUES ('Samantha', 'Smith', '+91 98765 43210', '', '', 'Ahmedabad', 'Dr.', 'Sam', 'a.jpg')",
            "INSERT INTO contacts (name, surname, mobile, email, address, city, title, nickname, photo) " +
                "VALUES ('Ravi', '', '98240 22233', '', '', '', '', '', NULL)",
        )
        val expected = listOf(
            Contact(1, "Samantha", "Smith", "+91 98765 43210", city = "Ahmedabad", nickname = "Sam", photo = "a.jpg"),
            Contact(2, "Ravi", mobile = "98240 22233"),
        )
        assertEquals(expected, upgradedContacts())
    }

    @Test fun version3ContactsKeepEverythingAndCanTakeMoreNumbers() {
        databaseAt(
            3,
            "INSERT INTO contacts (name, surname, mobile, email, address, city, nickname, role, photo) " +
                "VALUES ('Samantha', 'Smith', '+91 98765 43210', '', '', 'Ahmedabad', 'Sam', 'Doctor', 'a.jpg')",
            "INSERT INTO contacts (name, surname, mobile, email, address, city, nickname, role, photo) " +
                "VALUES ('Ravi', '', '98240 22233', '', '', '', '', '', NULL)",
        )
        val expected = listOf(
            Contact(1, "Samantha", "Smith", "+91 98765 43210", city = "Ahmedabad", nickname = "Sam", role = "Doctor", photo = "a.jpg"),
            Contact(2, "Ravi", mobile = "98240 22233"),
        )
        assertEquals(expected, upgradedContacts())

        runBlocking {
            val db = ContactDatabase.create(context, name)
            try {
                val dao = db.contacts()
                dao.update(dao.get(2)!!.copy(otherMobiles = listOf("99887 76655", "0281 234 5678")))
                assertEquals(listOf("98240 22233", "99887 76655", "0281 234 5678"), dao.get(2)!!.mobiles)
            } finally {
                db.close()
            }
        }
    }
}
