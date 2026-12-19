package com.graphium.contacts.model

import android.net.Uri

data class ContactSaveModel(
    var firstName: String = "",
    var lastName: String = "",
    var middleName: String = "",
    var photoUri: Uri? = null,
    var accountType: String = "Phone storage",
    val phones: MutableList<ContactField> = mutableListOf(ContactField("", "Mobile")),
    val emails: MutableList<ContactField> = mutableListOf(),
    val addresses: MutableList<ContactField> = mutableListOf(),
    val websites: MutableList<ContactField> = mutableListOf(),
    val dates: MutableList<ContactField> = mutableListOf(),
    val relations: MutableList<ContactField> = mutableListOf(),
    var notes: String = ""
)

data class ContactField(
    var value: String = "",
    var label: String = "",
    val type: FieldType = FieldType.PHONE
)

enum class FieldType {
    PHONE, EMAIL, ADDRESS, WEBSITE, DATE, RELATION
}
