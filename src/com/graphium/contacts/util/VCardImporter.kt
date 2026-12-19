package com.graphium.contacts.util

import android.content.ContentProviderOperation
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader

object VCardImporter {
    fun importVCard(context: Context, uri: Uri): Int {
        val ops = ArrayList<ContentProviderOperation>()
        var contactCount = 0
        
        try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val reader = BufferedReader(InputStreamReader(inputStream))
                var line: String?
                var currentFirstName = ""
                var currentLastName = ""
                val currentPhones = mutableListOf<String>()
                val currentEmails = mutableListOf<String>()
                
                var inVCard = false

                while (reader.readLine().also { line = it } != null) {
                    val trimmedLine = line?.trim() ?: ""
                    if (trimmedLine.startsWith("BEGIN:VCARD", ignoreCase = true)) {
                        inVCard = true
                        currentFirstName = ""
                        currentLastName = ""
                        currentPhones.clear()
                        currentEmails.clear()
                    } else if (trimmedLine.startsWith("END:VCARD", ignoreCase = true)) {
                        if (inVCard) {
                            addContactToOps(ops, currentFirstName, currentLastName, currentPhones, currentEmails)
                            contactCount++
                            inVCard = false
                            
                            // Apply in batches to avoid TransactionTooLargeException
                            if (ops.size > 400) {
                                context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                                ops.clear()
                            }
                        }
                    } else if (inVCard) {
                        when {
                            trimmedLine.startsWith("FN:", ignoreCase = true) -> {
                                if (currentFirstName.isEmpty()) {
                                    currentFirstName = trimmedLine.substring(3).trim()
                                }
                            }
                            trimmedLine.startsWith("N:", ignoreCase = true) -> {
                                val parts = trimmedLine.substring(2).split(";")
                                if (parts.isNotEmpty()) currentLastName = parts[0].trim()
                                if (parts.size > 1) currentFirstName = parts[1].trim()
                            }
                            trimmedLine.startsWith("TEL", ignoreCase = true) -> {
                                val phone = trimmedLine.substringAfter(":").trim()
                                if (phone.isNotEmpty()) currentPhones.add(phone)
                            }
                            trimmedLine.startsWith("EMAIL", ignoreCase = true) -> {
                                val email = trimmedLine.substringAfter(":").trim()
                                if (email.isNotEmpty()) currentEmails.add(email)
                            }
                        }
                    }
                }
            }
            
            if (ops.isNotEmpty()) {
                context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            }
        } catch (e: Exception) {
            Log.e("VCardImporter", "Error importing vCard", e)
            return -1
        }
        
        return contactCount
    }

    private fun addContactToOps(
        ops: ArrayList<ContentProviderOperation>,
        firstName: String,
        lastName: String,
        phones: List<String>,
        emails: List<String>
    ) {
        val rawContactIndex = ops.size

        ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
            .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
            .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
            .build())

        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
            .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, firstName)
            .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, lastName)
            .build())

        for (phone in phones) {
            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                .build())
        }

        for (email in emails) {
            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                .withValue(ContactsContract.CommonDataKinds.Email.TYPE, ContactsContract.CommonDataKinds.Email.TYPE_HOME)
                .build())
        }
    }
}
