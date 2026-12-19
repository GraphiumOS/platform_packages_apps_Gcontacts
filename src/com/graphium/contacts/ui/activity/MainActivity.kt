package com.graphium.contacts.ui.activity

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.graphium.contacts.data.ContactsPrefs
import com.graphium.contacts.model.ContactItem
import com.graphium.contacts.ui.components.ContactsGradientBackground
import com.graphium.contacts.ui.components.ContactsTabDestination
import com.graphium.contacts.ui.components.FloatingContactsNavBar
import com.graphium.contacts.ui.screens.ContactsTab
import com.graphium.contacts.ui.screens.OrganizeTab
import com.graphium.contacts.ui.theme.GraphiumContactsTheme
import com.graphium.contacts.util.VCardImporter
import com.graphium.contacts.util.makeCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var contactsState by mutableStateOf<List<ContactItem>>(emptyList())
    private var isLoadingState by mutableStateOf(true)
    private var searchQueryState by mutableStateOf("")
    private var currentTabState by mutableStateOf(ContactsTabDestination.CONTACTS)

    private var themePrefState by mutableIntStateOf(ContactsPrefs.THEME_SYSTEM)
    private var dynamicColorState by mutableStateOf(true)
    private var sortByState by mutableIntStateOf(ContactsPrefs.SORT_FIRST_NAME)
    private var nameDisplayState by mutableIntStateOf(ContactsPrefs.DISPLAY_FIRST_LAST)
    private var displayFiltersState by mutableStateOf(setOf(ContactsPrefs.DISPLAY_ALL))
    private var defaultAccountState by mutableStateOf(ContactsPrefs.ACCOUNT_DEVICE)

    private val requiredPermissions = arrayOf(
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.GET_ACCOUNTS,
    )

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (!permissions.values.all { it }) {
            Toast.makeText(this, "Permissions are required for full app functionality", Toast.LENGTH_LONG).show()
        }
        loadContacts()
    }

    private val importVcfLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) importVCard(uri)
    }

    private val exportVcfLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-vcard"),
    ) { uri ->
        if (uri != null) exportVCard(uri)
    }

    private val contactObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            loadContacts()
        }
    }

    private val isPickerMode: Boolean
        get() = intent.action == Intent.ACTION_PICK || intent.action == Intent.ACTION_GET_CONTENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        syncPreferences()
        applyNightMode(themePrefState)
        handleIncomingIntent(intent)
        enableEdgeToEdge()

        contentResolver.registerContentObserver(
            ContactsContract.Contacts.CONTENT_URI,
            true,
            contactObserver,
        )

        val missing = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            requestPermissionsLauncher.launch(missing.toTypedArray())
        } else {
            loadContacts()
        }

        setContent {
            GraphiumContactsTheme(
                themePref = themePrefState,
                dynamicColor = dynamicColorState,
            ) {
                ContactsGradientBackground {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val activeFilterSummary = if (ContactsPrefs.DISPLAY_ALL in displayFiltersState) {
                            null
                        } else {
                            displayFiltersState.joinToString(", ") {
                                when (it) {
                                    ContactsPrefs.DISPLAY_DEVICE -> "Device"
                                    ContactsPrefs.DISPLAY_SIM -> "SIM"
                                    else -> it
                                }
                            }
                        }

                        if (isPickerMode || currentTabState == ContactsTabDestination.CONTACTS) {
                            ContactsTab(
                                contacts = contactsState,
                                isLoading = isLoadingState,
                                searchQuery = searchQueryState,
                                onSearchQueryChange = { searchQueryState = it },
                                sortBy = sortByState,
                                nameDisplay = nameDisplayState,
                                activeFilterSummary = activeFilterSummary,
                                isPickerMode = isPickerMode,
                                onContactClick = { contact -> onContactSelected(contact) },
                                onQuickCall = { contact -> makeCall(contact.number) },
                                onAddContact = {
                                    startActivity(Intent(this@MainActivity, ContactSaveActivity::class.java))
                                },
                            )
                        } else {
                            OrganizeTab(
                                themePref = themePrefState,
                                dynamicColor = dynamicColorState,
                                sortBy = sortByState,
                                nameDisplay = nameDisplayState,
                                displayFilters = displayFiltersState,
                                defaultAccount = defaultAccountState,
                                onThemeChanged = { newTheme ->
                                    themePrefState = newTheme
                                    ContactsPrefs.setTheme(this@MainActivity, newTheme)
                                    applyNightMode(newTheme)
                                },
                                onDynamicColorChanged = { enabled ->
                                    dynamicColorState = enabled
                                    ContactsPrefs.setDynamicColor(this@MainActivity, enabled)
                                },
                                onSortByChanged = { newSort ->
                                    sortByState = newSort
                                    ContactsPrefs.setSortBy(this@MainActivity, newSort)
                                    loadContacts()
                                },
                                onNameDisplayChanged = { newDisplay ->
                                    nameDisplayState = newDisplay
                                    ContactsPrefs.setNameDisplay(this@MainActivity, newDisplay)
                                },
                                onDisplayFiltersChanged = { newFilters ->
                                    displayFiltersState = newFilters
                                    ContactsPrefs.setContactsToDisplay(this@MainActivity, newFilters)
                                    loadContacts()
                                },
                                onDefaultAccountChanged = { newAccount ->
                                    defaultAccountState = newAccount
                                    ContactsPrefs.setDefaultAccount(this@MainActivity, newAccount)
                                },
                                onImportVcf = {
                                    importVcfLauncher.launch(arrayOf("text/x-vcard", "text/vcard", "*/*"))
                                },
                                onExportVcf = {
                                    exportVcfLauncher.launch("contacts_export.vcf")
                                },
                                onContactsChanged = { loadContacts() },
                            )
                        }

                        if (!isPickerMode) {
                            FloatingContactsNavBar(
                                current = currentTabState,
                                onSelect = { currentTabState = it },
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        syncPreferences()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            == PackageManager.PERMISSION_GRANTED
        ) {
            loadContacts()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { contentResolver.unregisterContentObserver(contactObserver) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun syncPreferences() {
        themePrefState = ContactsPrefs.getTheme(this)
        dynamicColorState = ContactsPrefs.isDynamicColor(this)
        sortByState = ContactsPrefs.getSortBy(this)
        nameDisplayState = ContactsPrefs.getNameDisplay(this)
        displayFiltersState = ContactsPrefs.getContactsToDisplay(this)
        defaultAccountState = ContactsPrefs.getDefaultAccount(this)
    }

    private fun applyNightMode(theme: Int) {
        val mode = when (theme) {
            ContactsPrefs.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ContactsPrefs.THEME_DARK, ContactsPrefs.THEME_AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode)
        }
    }

    private fun handleIncomingIntent(intent: Intent) {
        val data = intent.data ?: return
        if (intent.action == Intent.ACTION_VIEW) {
            val mimeType = intent.type ?: contentResolver.getType(data)
            if (mimeType == "text/x-vcard" || mimeType == "text/vcard") {
                importVCard(data)
            }
        }
    }

    private fun onContactSelected(contact: ContactItem) {
        if (isPickerMode) {
            val isPhonePicker = intent.type?.contains("phone") == true ||
                intent.data?.toString()?.contains("phone") == true
            val uri = if (isPhonePicker && contact.dataId.isNotEmpty()) {
                Uri.withAppendedPath(ContactsContract.Data.CONTENT_URI, contact.dataId)
            } else {
                Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contact.id)
            }
            val resultIntent = Intent().apply {
                data = uri
                putExtra("phone", contact.number)
                putExtra("name", contact.fullName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        } else {
            startActivity(
                ContactDetailsActivity.getStartIntent(
                    context = this,
                    name = contact.fullName,
                    number = contact.number,
                    accountName = contact.accountName,
                    contactId = contact.id,
                ),
            )
        }
    }

    private fun loadContacts() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            isLoadingState = false
            return
        }
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { queryContacts() }
            contactsState = loaded
            isLoadingState = false
        }
    }

    private fun queryContacts(): List<ContactItem> {
        val list = mutableListOf<ContactItem>()
        val seen = mutableSetOf<String>()

        val starredIds = mutableSetOf<String>()
        runCatching {
            contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID),
                "${ContactsContract.Contacts.STARRED} = 1",
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    c.getString(0)?.let { starredIds.add(it) }
                }
            }
        }

        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            null,
            null,
            null,
            null,
        )
        cursor?.use {
            val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val dataIdIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
            val photoIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
            val accountIdx = it.getColumnIndex("account_name")

            while (it.moveToNext()) {
                val originalName = it.getString(nameIdx) ?: "Unknown"
                val number = it.getString(numberIdx) ?: ""
                val normalized = number.replace(Regex("[^0-9+]"), "")
                val key = "$originalName|$normalized"
                if (seen.add(key)) {
                    val parts = originalName.trim().split(" ")
                    val first = if (parts.size > 1) parts.dropLast(1).joinToString(" ") else originalName
                    val last = if (parts.size > 1) parts.last() else ""
                    val id = it.getString(idIdx) ?: ""
                    val dataId = it.getString(dataIdIdx) ?: ""
                    val photoUri = it.getString(photoIdx)
                    val account = if (accountIdx != -1) it.getString(accountIdx) else null
                    list.add(
                        ContactItem(
                            id = id,
                            dataId = dataId,
                            firstName = first,
                            lastName = last,
                            number = number,
                            photoUri = photoUri,
                            accountName = account,
                            starred = id in starredIds,
                        ),
                    )
                }
            }
        }

        val filters = ContactsPrefs.getContactsToDisplay(this)
        val filtered = if (ContactsPrefs.DISPLAY_ALL in filters) {
            list
        } else {
            list.filter { c ->
                (ContactsPrefs.DISPLAY_DEVICE in filters && c.accountName.isNullOrEmpty()) ||
                    (ContactsPrefs.DISPLAY_SIM in filters && c.accountName?.contains("sim", ignoreCase = true) == true) ||
                    (c.accountName != null && c.accountName in filters)
            }
        }
        return filtered
    }

    private fun importVCard(uri: Uri) {
        Toast.makeText(this, "Importing contacts…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch(Dispatchers.IO) {
            val count = VCardImporter.importVCard(this@MainActivity, uri)
            withContext(Dispatchers.Main) {
                if (count >= 0) {
                    Toast.makeText(this@MainActivity, "Imported $count contacts", Toast.LENGTH_LONG).show()
                    loadContacts()
                } else {
                    Toast.makeText(this@MainActivity, "Failed to import contacts", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun exportVCard(uri: Uri) {
        Toast.makeText(this, "Exporting contacts…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch(Dispatchers.IO) {
            val resultCount = runCatching {
                val sb = StringBuilder()
                var exported = 0
                val byContactId = LinkedHashMap<String, MutableList<ContactItem>>()
                for (item in contactsState) {
                    byContactId.getOrPut(item.id) { mutableListOf() }.add(item)
                }
                for ((_, entries) in byContactId) {
                    val primary = entries.first()
                    sb.append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
                    sb.append("FN:").append(primary.fullName).append("\r\n")
                    sb.append("N:").append(primary.lastName).append(";").append(primary.firstName).append(";;;\r\n")
                    for (e in entries) {
                        if (e.number.isNotBlank()) {
                            sb.append("TEL;TYPE=CELL:").append(e.number).append("\r\n")
                        }
                    }
                    sb.append("END:VCARD\r\n")
                    exported++
                }
                contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(sb.toString().toByteArray(Charsets.UTF_8))
                }
                exported
            }
            withContext(Dispatchers.Main) {
                resultCount.onSuccess { n ->
                    Toast.makeText(this@MainActivity, "Exported $n contacts", Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(this@MainActivity, "Export failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
