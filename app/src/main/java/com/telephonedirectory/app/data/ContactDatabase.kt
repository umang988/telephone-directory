package com.telephonedirectory.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec

@Database(
    entities = [Contact::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        // 2 adds title, nickname and photo.
        AutoMigration(from = 1, to = 2),
        // 3 drops title and adds role.
        AutoMigration(from = 2, to = 3, spec = ContactDatabase.DropTitle::class),
        // 4 adds otherMobiles.
        AutoMigration(from = 3, to = 4),
    ],
)
@TypeConverters(NumberList::class)
abstract class ContactDatabase : RoomDatabase() {
    abstract fun contacts(): ContactDao

    @DeleteColumn(tableName = "contacts", columnName = "title")
    class DropTitle : AutoMigrationSpec

    companion object {
        fun create(context: Context, name: String = "directory.db"): ContactDatabase =
            Room.databaseBuilder(context, ContactDatabase::class.java, name).build()
    }
}

/** Phone numbers kept in one column, one to a line: a number never holds a line break. */
class NumberList {
    @TypeConverter
    fun toText(numbers: List<String>): String = numbers.joinToString("\n")

    @TypeConverter
    fun toNumbers(text: String): List<String> = text.split('\n').map(String::trim).filter { it.isNotEmpty() }
}
