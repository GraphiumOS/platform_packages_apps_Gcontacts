package com.graphium.contacts.ui.activity

import android.Manifest
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.graphium.contacts.data.ContactsPrefs
import com.graphium.contacts.model.ContactField
import com.graphium.contacts.model.FieldType
import com.graphium.contacts.ui.components.ContactAvatar
import com.graphium.contacts.ui.components.ContactsCircleIconButton
import com.graphium.contacts.ui.components.ContactsGradientBackground
import com.graphium.contacts.ui.components.ContactsSectionHeader
import com.graphium.contacts.ui.theme.GraphiumContactsTheme
import com.graphium.contacts.util.ContactUris

class ContactSaveActivity : ComponentActivity() {

    private var contactUri: Uri? = null
    private var isEditMode by mutableStateOf(false)

    private var firstName by mutableStateOf("")
    private var lastName by mutableStateOf("")
    private var middleName by mutableStateOf("")
    private var showMiddleName by mutableStateOf(false)
    private var photoUri by mutableStateOf<Uri?>(null)
    private var selectedAccount by mutableStateOf("Phone storage")
    private var notes by mutableStateOf("")
    private var showExtraFields by mutableStateOf(false)

    private val phones = mutableStateListOf(ContactField("", "Mobile", FieldType.PHONE))
    private val emails = mutableStateListOf<ContactField>()
    private val addresses = mutableStateListOf<ContactField>()
    private val websites = mutableStateListOf<ContactField>()

    private var accountOptions by mutableStateOf(listOf("Phone storage", "SIM card"))

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            photoUri = uri
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        if (!isGranted) {
            Toast.makeText(this, "Permission to save contacts is required", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setupAccountOptions()
        if (!handleIntent()) return
        requestPermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)

        setContent {
            val themePref = ContactsPrefs.getTheme(this)
            val dynamicColor = ContactsPrefs.isDynamicColor(this)

            GraphiumContactsTheme(
                themePref = themePref,
                dynamicColor = dynamicColor,
            ) {
                ContactsGradientBackground {
                    ContactEditorScreen()
                }
            }
        }
    }

    private fun setupAccountOptions() {
        val defaultAccountName = ContactsPrefs.getDefaultAccount(this)
        val accountManager = AccountManager.get(this)
        val accounts = try {
            accountManager.accounts.filter {
                it.type == "com.google" || it.type == "com.whatsapp"
            }
        } catch (_: SecurityException) {
            emptyList()
        }

        val options = mutableListOf("Phone storage", "SIM card")
        accounts.forEach { options.add(it.name) }
        accountOptions = options

        selectedAccount = when (defaultAccountName) {
            ContactsPrefs.ACCOUNT_DEVICE -> "Phone storage"
            else -> accounts.find { it.name == defaultAccountName }?.name ?: "Phone storage"
        }
    }

    private fun handleIntent(): Boolean {
        val action = intent.action
        val data = intent.data

        if (Intent.ACTION_EDIT == action && data != null) {
            val id = ContactUris.resolveContactId(this, data)
            if (id == null) {
                finish()
                return false
            }
            isEditMode = true
            val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
            contactUri = uri
            loadContactData(uri)
        } else if (ContactsContract.Intents.SHOW_OR_CREATE_CONTACT == action && data != null) {
            val phone = if (data.scheme == "tel") data.schemeSpecificPart else null
            val email = if (data.scheme == "mailto") data.schemeSpecificPart else null
            val existing = ContactUris.findContactId(this, phone, email)
            if (existing != null) {
                startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, existing),
                        this,
                        ContactDetailsActivity::class.java,
                    ),
                )
                finish()
                return false
            }
            isEditMode = false
            phone?.let { phones[0] = ContactField(it, "Mobile", FieldType.PHONE) }
            email?.let { emails.add(ContactField(it, "Home", FieldType.EMAIL)) }
            intent.getStringExtra(ContactsContract.Intents.Insert.NAME)?.let { firstName = it }
        } else if (Intent.ACTION_INSERT == action || Intent.ACTION_INSERT_OR_EDIT == action) {
            isEditMode = false
            intent.getStringExtra(ContactsContract.Intents.Insert.NAME)?.let { firstName = it }
            intent.getStringExtra(ContactsContract.Intents.Insert.PHONE)?.let {
                phones[0] = ContactField(it, "Mobile", FieldType.PHONE)
            }
            intent.getStringExtra(ContactsContract.Intents.Insert.EMAIL)?.let {
                emails.add(ContactField(it, "Home", FieldType.EMAIL))
            }
            intent.getStringExtra(ContactsContract.Intents.Insert.NOTES)?.let { notes = it }
        }
        return true
    }

    private fun loadContactData(uri: Uri) {
        val contactId = ContentUris.parseId(uri).toString()

        contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME,
                ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,
            ),
            "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(contactId, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                firstName = cursor.getString(0) ?: ""
                lastName = cursor.getString(1) ?: ""
                middleName = cursor.getString(2) ?: ""
                if (middleName.isNotEmpty()) showMiddleName = true
            }
        }

        contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts.PHOTO_URI),
            "${ContactsContract.Contacts._ID} = ?",
            arrayOf(contactId),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)?.let { photoUri = Uri.parse(it) }
            }
        }

        loadFields(contactId, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, phones, FieldType.PHONE)
        loadFields(contactId, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE, emails, FieldType.EMAIL)
        loadFields(contactId, ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE, addresses, FieldType.ADDRESS)
        loadFields(contactId, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE, websites, FieldType.WEBSITE)

        contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Note.NOTE),
            "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(contactId, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                notes = cursor.getString(0) ?: ""
            }
        }

        if (addresses.isNotEmpty() || websites.isNotEmpty() || notes.isNotEmpty()) {
            showExtraFields = true
        }
    }

    private fun loadFields(
        contactId: String,
        mimeType: String,
        target: MutableList<ContactField>,
        type: FieldType,
    ) {
        contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            null,
            "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(contactId, mimeType),
            null,
        )?.use { cursor ->
            if (cursor.count > 0) target.clear()
            val dataIdx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
            val typeIdx = cursor.getColumnIndex(ContactsContract.Data.DATA2)
            val labelIdx = cursor.getColumnIndex(ContactsContract.Data.DATA3)
            while (cursor.moveToNext()) {
                val value = cursor.getString(dataIdx) ?: continue
                val typeVal = cursor.getInt(typeIdx)
                val label = cursor.getString(labelIdx) ?: ""
                val labelStr = when (mimeType) {
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE ->
                        ContactsContract.CommonDataKinds.Phone.getTypeLabel(resources, typeVal, label).toString()
                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE ->
                        ContactsContract.CommonDataKinds.Email.getTypeLabel(resources, typeVal, label).toString()
                    ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE ->
                        ContactsContract.CommonDataKinds.StructuredPostal.getTypeLabel(resources, typeVal, label).toString()
                    else -> "Other"
                }
                target.add(ContactField(value, labelStr, type))
            }
        }
    }

    private fun saveContact() {
        val fName = firstName.trim()
        val lName = lastName.trim()
        val mName = middleName.trim()
        val noteText = notes.trim()

        val hasName = fName.isNotEmpty() || lName.isNotEmpty()
        val hasPhone = phones.any { it.value.trim().isNotEmpty() }
        if (!hasName && !hasPhone) {
            Toast.makeText(this, "Please enter a name or phone number", Toast.LENGTH_SHORT).show()
            return
        }

        val emailPattern = Regex("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}")
        for (email in emails) {
            val v = email.value.trim()
            if (v.isNotEmpty() && !emailPattern.matches(v)) {
                Toast.makeText(this, "Invalid email address: $v", Toast.LENGTH_SHORT).show()
                return
            }
        }

        val ops = ArrayList<ContentProviderOperation>()
        try {
            if (isEditMode && contactUri != null) {
                val contactId = ContentUris.parseId(contactUri!!).toString()
                val rawId = getRawContactId(contactId)
                if (rawId == -1L) {
                    Toast.makeText(this, "Error: Raw contact not found", Toast.LENGTH_SHORT).show()
                    return
                }

                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection("${ContactsContract.Data.RAW_CONTACT_ID} = ?", arrayOf(rawId.toString()))
                        .build(),
                )
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, fName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, lName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME, mName)
                        .build(),
                )
                addFieldsToOps(ops, rawId.toString(), isNew = false)
                if (noteText.isNotEmpty()) {
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                            .withValue(ContactsContract.CommonDataKinds.Note.NOTE, noteText)
                            .build(),
                    )
                }
                photoUri?.let { uri ->
                    runCatching {
                        contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { bytes ->
                        ops.add(
                            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                                .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, bytes)
                                .build(),
                        )
                    }
                }
            } else {
                val rawContactIndex = ops.size
                val (accountName, accountType) = when (selectedAccount) {
                    "Phone storage" -> null to null
                    "SIM card" -> "SIM" to "com.android.sim"
                    else -> {
                        val account = try {
                            AccountManager.get(this).accounts.find { it.name == selectedAccount }
                        } catch (_: SecurityException) {
                            null
                        }
                        account?.name to account?.type
                    }
                }
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, accountType)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, accountName)
                        .build(),
                )
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, fName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, lName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME, mName)
                        .build(),
                )
                addFieldsToOps(ops, rawContactIndex.toString(), isNew = true)
                if (noteText.isNotEmpty()) {
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                            .withValue(ContactsContract.CommonDataKinds.Note.NOTE, noteText)
                            .build(),
                    )
                }
                photoUri?.let { uri ->
                    runCatching {
                        contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { bytes ->
                        ops.add(
                            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                                .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, bytes)
                                .build(),
                        )
                    }
                }
            }

            contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            Toast.makeText(this, "Contact saved", Toast.LENGTH_SHORT).show()
            finish()
        } catch (e: Exception) {
            val msg = if (e.message?.contains("permission", ignoreCase = true) == true) {
                "Permission denied. Please allow contacts access."
            } else {
                "Error saving contact: ${e.message}"
            }
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun addFieldsToOps(ops: ArrayList<ContentProviderOperation>, rawId: String, isNew: Boolean) {
        fun builder() = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).apply {
            if (isNew) withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawId.toInt())
            else withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId.toLong())
        }

        phones.filter { it.value.trim().isNotEmpty() }.forEach { field ->
            ops.add(
                builder()
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, field.value.trim())
                    .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, getPhoneType(field.label))
                    .build(),
            )
        }
        emails.filter { it.value.trim().isNotEmpty() }.forEach { field ->
            ops.add(
                builder()
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, field.value.trim())
                    .withValue(ContactsContract.CommonDataKinds.Email.TYPE, getEmailType(field.label))
                    .build(),
            )
        }
        addresses.filter { it.value.trim().isNotEmpty() }.forEach { field ->
            ops.add(
                builder()
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, field.value.trim())
                    .withValue(ContactsContract.CommonDataKinds.StructuredPostal.TYPE, getAddressType(field.label))
                    .build(),
            )
        }
        websites.filter { it.value.trim().isNotEmpty() }.forEach { field ->
            ops.add(
                builder()
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Website.URL, field.value.trim())
                    .withValue(ContactsContract.CommonDataKinds.Website.TYPE, getWebsiteType(field.label))
                    .build(),
            )
        }
    }

    private fun getRawContactId(contactId: String): Long {
        contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.CONTACT_ID} = ?",
            arrayOf(contactId),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getLong(0)
        }
        return -1L
    }

    private fun getPhoneType(label: String): Int = when (label) {
        "Mobile" -> ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
        "Work" -> ContactsContract.CommonDataKinds.Phone.TYPE_WORK
        "Home" -> ContactsContract.CommonDataKinds.Phone.TYPE_HOME
        else -> ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
    }

    private fun getEmailType(label: String): Int = when (label) {
        "Home" -> ContactsContract.CommonDataKinds.Email.TYPE_HOME
        "Work" -> ContactsContract.CommonDataKinds.Email.TYPE_WORK
        else -> ContactsContract.CommonDataKinds.Email.TYPE_OTHER
    }

    private fun getAddressType(label: String): Int = when (label) {
        "Home" -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME
        "Work" -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK
        else -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_OTHER
    }

    private fun getWebsiteType(label: String): Int = when (label) {
        "Homepage" -> ContactsContract.CommonDataKinds.Website.TYPE_HOMEPAGE
        "Blog" -> ContactsContract.CommonDataKinds.Website.TYPE_BLOG
        "Profile" -> ContactsContract.CommonDataKinds.Website.TYPE_PROFILE
        "Work" -> ContactsContract.CommonDataKinds.Website.TYPE_WORK
        else -> ContactsContract.CommonDataKinds.Website.TYPE_OTHER
    }

    @Composable
    private fun ContactEditorScreen() {
        var showAccountDialog by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContactsCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Cancel",
                    onClick = { finish() },
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = if (isEditMode) "Edit contact" else "Create contact",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { saveContact() },
                    shape = RoundedCornerShape(50),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Avatar picker header
                item(key = "avatar_picker") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(CircleShape)
                                .clickable { pickImageLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (photoUri != null) {
                                ContactAvatar(
                                    name = "$firstName $lastName".trim().ifEmpty { "?" },
                                    photoUri = photoUri?.toString(),
                                    size = 104.dp,
                                    fontSize = 38.sp,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddAPhoto,
                                        contentDescription = "Add picture",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(34.dp),
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { pickImageLauncher.launch("image/*") },
                                shape = RoundedCornerShape(50),
                            ) {
                                Text(if (photoUri != null) "Change photo" else "Add photo")
                            }
                            if (photoUri != null) {
                                FilledTonalButton(
                                    onClick = { photoUri = null },
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Text("Remove")
                                }
                            }
                        }
                    }
                }

                // Account selector (new contact mode)
                if (!isEditMode) {
                    item(key = "account_picker") {
                        Surface(
                            onClick = { showAccountDialog = true },
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Save to",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = selectedAccount,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Name card
                item(key = "name_fields") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ContactsSectionHeader(
                                title = "Name",
                                trailing = {
                                    if (!showMiddleName) {
                                        TextButton(onClick = { showMiddleName = true }) {
                                            Text("Middle name")
                                        }
                                    }
                                },
                            )
                            ExpressiveInputField(
                                value = firstName,
                                onValueChange = { firstName = it },
                                label = "First name",
                                leadingIcon = Icons.Rounded.Person,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            )
                            AnimatedVisibility(visible = showMiddleName) {
                                ExpressiveInputField(
                                    value = middleName,
                                    onValueChange = { middleName = it },
                                    label = "Middle name",
                                    leadingIcon = Icons.Rounded.Person,
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                )
                            }
                            ExpressiveInputField(
                                value = lastName,
                                onValueChange = { lastName = it },
                                label = "Last name",
                                leadingIcon = Icons.Rounded.Person,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            )
                        }
                    }
                }

                // Phones
                item(key = "phones_card") {
                    MultiFieldSectionCard(
                        title = "Phone",
                        icon = Icons.Rounded.Call,
                        fields = phones,
                        labelOptions = listOf("Mobile", "Work", "Home", "Other"),
                        placeholder = "Phone number",
                        addButtonLabel = "Add phone",
                        defaultLabel = "Mobile",
                        fieldType = FieldType.PHONE,
                        keyboardType = KeyboardType.Phone,
                    )
                }

                // Emails
                item(key = "emails_card") {
                    MultiFieldSectionCard(
                        title = "Email",
                        icon = Icons.Rounded.Email,
                        fields = emails,
                        labelOptions = listOf("Home", "Work", "Other"),
                        placeholder = "Email address",
                        addButtonLabel = "Add email",
                        defaultLabel = "Home",
                        fieldType = FieldType.EMAIL,
                        keyboardType = KeyboardType.Email,
                    )
                }

                if (!showExtraFields) {
                    item(key = "more_fields_btn") {
                        FilledTonalButton(
                            onClick = { showExtraFields = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("More fields (Address, Website, Notes)")
                        }
                    }
                } else {
                    item(key = "addresses_card") {
                        MultiFieldSectionCard(
                            title = "Address",
                            icon = Icons.Rounded.LocationOn,
                            fields = addresses,
                            labelOptions = listOf("Home", "Work", "Other"),
                            placeholder = "Street, City",
                            addButtonLabel = "Add address",
                            defaultLabel = "Home",
                            fieldType = FieldType.ADDRESS,
                            keyboardType = KeyboardType.Text,
                        )
                    }
                    item(key = "websites_card") {
                        MultiFieldSectionCard(
                            title = "Website",
                            icon = Icons.Rounded.Language,
                            fields = websites,
                            labelOptions = listOf("Homepage", "Work", "Blog", "Profile", "Other"),
                            placeholder = "https://…",
                            addButtonLabel = "Add website",
                            defaultLabel = "Homepage",
                            fieldType = FieldType.WEBSITE,
                            keyboardType = KeyboardType.Uri,
                        )
                    }
                    item(key = "notes_card") {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ContactsSectionHeader("Notes")
                                OutlinedTextField(
                                    value = notes,
                                    onValueChange = { notes = it },
                                    placeholder = { Text("Add notes") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Notes,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    },
                                    minLines = 3,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showAccountDialog) {
            AlertDialog(
                onDismissRequest = { showAccountDialog = false },
                shape = RoundedCornerShape(28.dp),
                title = { Text("Save contact to") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        accountOptions.forEach { option ->
                            val selected = option == selectedAccount
                            Surface(
                                onClick = {
                                    selectedAccount = option
                                    showAccountDialog = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = option,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showAccountDialog = false }) { Text("Cancel") }
                },
            )
        }
    }
}

@Composable
private fun ExpressiveInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    leadingIcon: ImageVector,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        },
        singleLine = true,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun MultiFieldSectionCard(
    title: String,
    icon: ImageVector,
    fields: MutableList<ContactField>,
    labelOptions: List<String>,
    placeholder: String,
    addButtonLabel: String,
    defaultLabel: String,
    fieldType: FieldType,
    keyboardType: KeyboardType,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ContactsSectionHeader(title)

            fields.forEachIndexed { index, field ->
                var menuExpanded by remember { mutableStateOf(false) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = field.value,
                            onValueChange = { newVal ->
                                fields[index] = field.copy(value = newVal)
                            },
                            placeholder = { Text(placeholder) },
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { fields.removeAt(index) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Box {
                        Surface(
                            onClick = { menuExpanded = true },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = field.label.ifBlank { defaultLabel },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            labelOptions.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt) },
                                    onClick = {
                                        fields[index] = field.copy(label = opt)
                                        menuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = { fields.add(ContactField("", defaultLabel, fieldType)) },
                shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(addButtonLabel)
            }
        }
    }
}
