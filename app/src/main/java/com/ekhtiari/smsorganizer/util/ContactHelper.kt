package com.ekhtiari.smsorganizer.util

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract

data class ContactSuggestion(
    val name: String,
    val number: String,
)

object ContactHelper {
    private val cache = object : LinkedHashMap<String, String?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String?>?): Boolean =
            size > 256
    }

    @Synchronized
    fun resolveDisplayName(context: Context, address: String): String? {
        if (address.isBlank()) return null
        if (cache.containsKey(address)) return cache[address]

        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(address),
        )
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val name = if (cursor.moveToFirst()) {
                    cursor.getString(0)
                } else null
                cache[address] = name
                name
            }
        } catch (_: SecurityException) {
            null
        }
    }

    /**
     * Searches contacts by name or number for the compose screen suggestions.
     */
    fun searchContacts(context: Context, query: String, limit: Int = 8): List<ContactSuggestion> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val like = "%$q%"
        val results = mutableListOf<ContactSuggestion>()
        val seenNumbers = hashSetOf<String>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR " +
                    "${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?",
                arrayOf(like, like),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && results.size < limit) {
                    val name = cursor.getString(nameIdx).orEmpty().trim()
                    val number = cursor.getString(numberIdx).orEmpty().trim()
                    if (number.isEmpty()) continue
                    val key = number.filter { it.isDigit() || it == '+' }
                    if (key.isEmpty() || !seenNumbers.add(key)) continue
                    results += ContactSuggestion(name = name, number = number)
                }
            }
        } catch (_: SecurityException) {
        }
        return results
    }

    fun resolvePickedContact(context: Context, uri: Uri): ContactSuggestion? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.Contacts.DISPLAY_NAME,
                    ContactsContract.Contacts._ID,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                val contactId = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                if (contactId <= 0L) null else firstPhoneForContact(context, contactId, name)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun firstPhoneForContact(
        context: Context,
        contactId: Long,
        name: String,
    ): ContactSuggestion? {
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?",
                arrayOf(contactId.toString()),
                "${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC",
            )?.use { cursor ->
                val numberIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val number = cursor.getString(numberIdx).orEmpty().trim()
                    if (number.isNotEmpty()) return ContactSuggestion(name, number)
                }
            }
        } catch (_: Exception) {
        }
        return null
    }

    @Synchronized
    fun clearCache() = cache.clear()
}
