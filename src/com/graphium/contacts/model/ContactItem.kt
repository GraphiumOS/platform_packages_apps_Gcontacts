package com.graphium.contacts.model

data class ContactItem(
    val id: String,
    val dataId: String,
    val firstName: String,
    val lastName: String,
    val number: String,
    val photoUri: String? = null,
    val accountName: String? = null,
    val starred: Boolean = false,
) {
    val fullName: String
        get() = "$firstName $lastName".trim().ifEmpty { number.ifEmpty { "Unknown" } }

    fun displayName(lastFirst: Boolean): String = if (lastFirst && lastName.isNotBlank()) {
        "$lastName, $firstName".trim().trimEnd(',')
    } else {
        fullName
    }
}
