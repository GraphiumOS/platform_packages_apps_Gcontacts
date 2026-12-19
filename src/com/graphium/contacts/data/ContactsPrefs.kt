package com.graphium.contacts.data

import android.content.Context
import android.content.SharedPreferences

object ContactsPrefs {
    const val PREFS_NAME = "contact_prefs"
    const val KEY_SORT_BY = "sort_by"
    const val KEY_NAME_DISPLAY = "name_display"
    const val KEY_DEFAULT_ACCOUNT = "default_account"
    const val KEY_CONTACTS_TO_DISPLAY = "contacts_to_display"
    const val KEY_THEME = "theme"
    const val KEY_DYNAMIC_COLOR = "dynamic_color"

    const val SORT_FIRST_NAME = 0
    const val SORT_LAST_NAME = 1

    const val DISPLAY_FIRST_LAST = 0
    const val DISPLAY_LAST_FIRST = 1

    const val THEME_LIGHT = 0
    const val THEME_DARK = 1
    const val THEME_SYSTEM = 2
    const val THEME_AMOLED = 3

    const val ACCOUNT_DEVICE = "device"

    const val DISPLAY_ALL = "all"
    const val DISPLAY_DEVICE = "device"
    const val DISPLAY_SIM = "sim"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSortBy(context: Context): Int =
        prefs(context).getInt(KEY_SORT_BY, SORT_FIRST_NAME)

    fun setSortBy(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_SORT_BY, value).apply()
    }

    fun getNameDisplay(context: Context): Int =
        prefs(context).getInt(KEY_NAME_DISPLAY, DISPLAY_FIRST_LAST)

    fun setNameDisplay(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_NAME_DISPLAY, value).apply()
    }

    fun getTheme(context: Context): Int =
        prefs(context).getInt(KEY_THEME, THEME_SYSTEM)

    fun setTheme(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_THEME, value).apply()
    }

    fun isDynamicColor(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DYNAMIC_COLOR, true)

    fun setDynamicColor(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun getDefaultAccount(context: Context): String =
        prefs(context).getString(KEY_DEFAULT_ACCOUNT, ACCOUNT_DEVICE) ?: ACCOUNT_DEVICE

    fun setDefaultAccount(context: Context, account: String) {
        prefs(context).edit().putString(KEY_DEFAULT_ACCOUNT, account).apply()
    }

    fun getContactsToDisplay(context: Context): Set<String> {
        val p = prefs(context)
        return try {
            p.getStringSet(KEY_CONTACTS_TO_DISPLAY, setOf(DISPLAY_ALL))?.toSet() ?: setOf(DISPLAY_ALL)
        } catch (_: ClassCastException) {
            val legacy = runCatching { p.getString(KEY_CONTACTS_TO_DISPLAY, DISPLAY_ALL) }.getOrNull()
            val fixed = setOf(legacy ?: DISPLAY_ALL)
            p.edit().putStringSet(KEY_CONTACTS_TO_DISPLAY, fixed).apply()
            fixed
        }
    }

    fun setContactsToDisplay(context: Context, filters: Set<String>) {
        val normalized = filters.ifEmpty { setOf(DISPLAY_ALL) }
        prefs(context).edit().putStringSet(KEY_CONTACTS_TO_DISPLAY, normalized).apply()
    }
}
