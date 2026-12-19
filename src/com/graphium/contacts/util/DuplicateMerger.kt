package com.graphium.contacts.util

import android.content.ContentProviderOperation
import android.content.Context
import android.provider.ContactsContract

/**
 * Finds contacts that share a phone number and links them into one contact (the contacts
 * provider "keep together" rule), without deleting anything.
 */
object DuplicateMerger {
    /** Contacts that share a number: their names, and one raw contact of each. */
    class Group(val names: List<String>, val rawContactIds: List<Long>)

    /** Call off the main thread. */
    fun findGroups(context: Context): List<Group> {
        // number key -> contact id -> (name, a raw contact id)
        val byNumber = LinkedHashMap<String, LinkedHashMap<Long, Pair<String, Long>>>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.RAW_CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ),
            null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(0)
                val rawId = cursor.getLong(1)
                val key = PhoneNumbers.key(cursor.getString(2)) ?: continue
                val name = cursor.getString(3) ?: key
                byNumber.getOrPut(key) { LinkedHashMap() }.putIfAbsent(contactId, name to rawId)
            }
        }
        // Contacts that share several numbers belong to one group.
        val groups = ArrayList<MutableMap<Long, Pair<String, Long>>>()
        for (contacts in byNumber.values) {
            if (contacts.size < 2) continue
            val existing = groups.filter { g -> g.keys.any { it in contacts.keys } }
            val merged = LinkedHashMap<Long, Pair<String, Long>>()
            for (g in existing) merged.putAll(g)
            merged.putAll(contacts)
            groups.removeAll(existing.toSet())
            groups.add(merged)
        }
        return groups.map { g ->
            Group(g.values.map { it.first }, g.values.map { it.second })
        }
    }

    /** Links the contacts of each group. Call off the main thread; false if it failed. */
    fun merge(context: Context, groups: List<Group>): Boolean {
        val ops = ArrayList<ContentProviderOperation>()
        for (group in groups) {
            val first = group.rawContactIds.first()
            for (other in group.rawContactIds.drop(1)) {
                ops.add(
                    ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                        .withValue(
                            ContactsContract.AggregationExceptions.TYPE,
                            ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER
                        )
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, first)
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, other)
                        .build()
                )
            }
        }
        if (ops.isEmpty()) return true
        return try {
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        } catch (e: Exception) {
            android.util.Log.e("DuplicateMerger", "Could not merge the contacts", e)
            false
        }
    }
}
