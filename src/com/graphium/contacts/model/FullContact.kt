package com.graphium.contacts.model

data class ContactDetail(
    val value: String,
    val label: String,
    val icon: Int,
    val type: DetailType
)
data class CallContact(
    val name: String,
    val photoUri: String,
    val number: String,
    val numberLabel: String
)
enum class DetailType {
    PHONE, EMAIL, ADDRESS
}

data class FullContact(
    val id: String,
    val name: String,
    val photoUri: String?,
    val accountName: String?,
    val details: List<ContactDetail>
)
