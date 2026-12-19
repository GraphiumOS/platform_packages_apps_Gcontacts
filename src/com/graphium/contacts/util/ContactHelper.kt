package com.graphium.contacts.util

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import com.graphium.contacts.model.CallContact

import com.graphium.contacts.model.ContactDetail
import com.graphium.contacts.model.DetailType
import com.graphium.contacts.model.FullContact

object ContactHelper {
    fun getContactName(context: Context, phoneNumber: String?): String? {
        if (phoneNumber == null) return null
        
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        
        val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
        
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            null
        }
    }
    fun getCallContact(context: Context, call: Call?): CallContact {
        val number = call?.details?.handle?.schemeSpecificPart ?: ""

        if (number.isEmpty()) {
            return CallContact("Unknown", "", "", "")
        }

        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number)
        )

        val projection = arrayOf(
            ContactsContract.PhoneLookup.DISPLAY_NAME,
            ContactsContract.PhoneLookup.PHOTO_URI,
            ContactsContract.PhoneLookup.TYPE,
            ContactsContract.PhoneLookup.LABEL
        )

        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {

                val name = cursor.getString(0) ?: "Unknown"
                val photoUri = cursor.getString(1) ?: ""

                val type = cursor.getInt(2)
                val customLabel = cursor.getString(3)

                val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                    context.resources,
                    type,
                    customLabel
                ).toString()

                return CallContact(
                    name = name,
                    photoUri = photoUri ?: "",
                    number = number,
                    numberLabel = label
                )
            }
        }

        // fallback (number not in contacts)
        return CallContact(
            name = number,
            photoUri = "",
            number = number,
            numberLabel = ""
        )
    }

    fun getFullContactDetails(context: Context, contactId: String): FullContact? {
        val details = mutableListOf<ContactDetail>()
        var name = "Unknown"
        var photoUri: String? = null
        var accountName: String? = null

        // 1. Get Name, Photo, and Account Name
        val contactUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId)
        context.contentResolver.query(
            contactUri,
            arrayOf(
                ContactsContract.Contacts.DISPLAY_NAME,
                ContactsContract.Contacts.PHOTO_URI
            ),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                name = cursor.getString(0) ?: "Unknown"
                photoUri = cursor.getString(1)
            }
        }

        // Get Account Name from RawContacts
        context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME),
            "${ContactsContract.RawContacts.CONTACT_ID} = ?",
            arrayOf(contactId),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                accountName = cursor.getString(0)
            }
        }

        // 2. Get Phone Numbers. The same number can be saved twice, once with spaces, once
        // without, or by two merged contacts: it is shown once.
        val seenPhones = HashSet<String>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            null,
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId),
            null
        )?.use { cursor ->
            val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
            val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)
            while (cursor.moveToNext()) {
                val number = cursor.getString(numberIdx)
                val type = cursor.getInt(typeIdx)
                val label = cursor.getString(labelIdx)
                val labelStr = ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, type, label).toString()
                if (number.isNullOrBlank()) continue
                if (!seenPhones.add(PhoneNumbers.key(number) ?: number.trim())) continue
                details.add(ContactDetail(number, labelStr, android.R.drawable.ic_menu_call, DetailType.PHONE))
            }
        }

        // 3. Get Emails
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Email.CONTENT_URI,
            null,
            "${ContactsContract.CommonDataKinds.Email.CONTACT_ID} = ?",
            arrayOf(contactId),
            null
        )?.use { cursor ->
            val addressIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
            val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.TYPE)
            val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.LABEL)
            while (cursor.moveToNext()) {
                val address = cursor.getString(addressIdx)
                val type = cursor.getInt(typeIdx)
                val label = cursor.getString(labelIdx)
                val labelStr = ContactsContract.CommonDataKinds.Email.getTypeLabel(context.resources, type, label).toString()
                details.add(ContactDetail(address, labelStr, android.R.drawable.ic_dialog_email, DetailType.EMAIL))
            }
        }

        // 4. Get Postal Addresses
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_URI,
            null,
            "${ContactsContract.CommonDataKinds.StructuredPostal.CONTACT_ID} = ?",
            arrayOf(contactId),
            null
        )?.use { cursor ->
            val formattedIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS)
            val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.TYPE)
            val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.LABEL)
            while (cursor.moveToNext()) {
                val address = cursor.getString(formattedIdx)
                val type = cursor.getInt(typeIdx)
                val label = cursor.getString(labelIdx)
                val labelStr = ContactsContract.CommonDataKinds.StructuredPostal.getTypeLabel(context.resources, type, label).toString()
                details.add(ContactDetail(address, labelStr, android.R.drawable.ic_dialog_map, DetailType.ADDRESS))
            }
        }

        return FullContact(contactId, name, photoUri, accountName, details)
    }

    fun tryFindContactIdByNumber(context: Context, number: String): String? {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val projection = arrayOf(ContactsContract.PhoneLookup._ID)
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * The vCard of a contact. The provider's vCard URI is keyed by the contact's lookup key,
     * not its numeric id, so the key is looked up first. Null if the contact can't be found.
     */
    fun getShareContactUri(context: Context, contactId: String): Uri? {
        val lookupKey = try {
            context.contentResolver.query(
                Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId),
                arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: Exception) {
            null
        } ?: return null
        return Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, lookupKey)
    }

    /** Blocks [number]. Call off the main thread. Returns false if the provider refused. */
    fun blockNumber(context: Context, number: String): Boolean {
        return try {
            val values = android.content.ContentValues().apply {
                put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number)
            }
            context.contentResolver.insert(
                android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI, values
            ) != null
        } catch (e: Exception) {
            android.util.Log.e("ContactHelper", "Could not block the number", e)
            false
        }
    }

    /** Unblocks [number]. Call off the main thread. Returns false if the provider refused. */
    fun unblockNumber(context: Context, number: String): Boolean {
        return try {
            context.contentResolver.delete(
                android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                "${android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER} = ?",
                arrayOf(number)
            )
            true
        } catch (e: Exception) {
            android.util.Log.e("ContactHelper", "Could not unblock the number", e)
            false
        }
    }

    /** The numbers on the blocklist (as they were entered). Call off the main thread. */
    fun blockedNumbers(context: Context): List<String> {
        return try {
            val numbers = ArrayList<String>()
            context.contentResolver.query(
                android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                arrayOf(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) cursor.getString(0)?.let { numbers.add(it) }
            }
            numbers
        } catch (e: Exception) {
            android.util.Log.e("ContactHelper", "Could not read the blocklist", e)
            emptyList()
        }
    }

    fun isContactBlocked(context: Context, number: String?): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                val cursor = context.contentResolver.query(
                    android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    arrayOf(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ID),
                    "${android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER} = ?",
                    arrayOf(number),
                    null
                )
                cursor?.use {
                    return it.count > 0
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return false
    }

}
