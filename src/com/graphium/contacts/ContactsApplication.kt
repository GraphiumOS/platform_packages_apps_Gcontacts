package com.graphium.contacts

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors
import com.graphium.contacts.data.ContactsPrefs

class ContactsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)

        val mode = when (ContactsPrefs.getTheme(this)) {
            ContactsPrefs.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ContactsPrefs.THEME_DARK, ContactsPrefs.THEME_AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }
}
