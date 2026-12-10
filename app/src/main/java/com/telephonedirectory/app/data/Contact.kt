package com.telephonedirectory.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "contacts")
data class Contact(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val surname: String = "",
    val mobile: String,
    val email: String = "",
    val address: String = "",
    val city: String = "",
    @ColumnInfo(defaultValue = "") val nickname: String = "",
    /** What they do: milkman, carpenter, doctor … */
    @ColumnInfo(defaultValue = "") val role: String = "",
    /** File name of the contact's picture in [PhotoStore], or null when there is none. */
    val photo: String? = null,
    /** Numbers after the first: [mobile] is the one the list shows and Call or Message use straight away. */
    @ColumnInfo(defaultValue = "") val otherMobiles: List<String> = emptyList(),
) {
    /** Every number, the main one first. */
    val mobiles: List<String> get() = (listOf(mobile) + otherMobiles).filter { it.isNotBlank() }

    val fullName: String get() = listOf(name, surname).filter { it.isNotBlank() }.joinToString(" ")

    /** What the directory list shows and files them under: name and surname. The nickname stays on the contact page. */
    val listName: String get() = listOf(name, surname).map(String::trim).filter { it.isNotEmpty() }.joinToString(" ")
}
