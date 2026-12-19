package com.graphium.contacts.util

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract

object ContactUris {
    /**
     * The contact id behind a URI other apps hand us: a contact URI, a lookup URI (with or
     * without an id), or a data URI such as a phone number (content://.../data/phones/7), whose
     * last segment is a data id and not a contact id.
     */
    fun resolveContactId(context: Context, uri: Uri): Long? {
        val resolver = context.contentResolver
        return try {
            when {
                uri.pathSegments.contains("lookup") ->
                    ContactsContract.Contacts.lookupContact(resolver, uri)?.let { ContentUris.parseId(it) }
                resolver.getType(uri) == ContactsContract.Contacts.CONTENT_ITEM_TYPE ->
                    ContentUris.parseId(uri)
                else -> resolver.query(uri, arrayOf(ContactsContract.Data.CONTACT_ID), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getLong(0) else null }
            }
        } catch (e: Exception) {
            null
        }
    }

    /** The contact with this phone number or email address, if any. */
    fun findContactId(context: Context, phone: String?, email: String?): Long? {
        val uri = when {
            !phone.isNullOrBlank() -> Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phone))
            !email.isNullOrBlank() -> Uri.withAppendedPath(
                ContactsContract.CommonDataKinds.Email.CONTENT_LOOKUP_URI, Uri.encode(email))
            else -> return null
        }
        val column = if (!phone.isNullOrBlank()) ContactsContract.PhoneLookup.CONTACT_ID
        else ContactsContract.Data.CONTACT_ID
        return try {
            context.contentResolver.query(uri, arrayOf(column), null, null, null)
                ?.use { if (it.moveToFirst()) it.getLong(0) else null }
        } catch (e: Exception) {
            null
        }
    }
}
