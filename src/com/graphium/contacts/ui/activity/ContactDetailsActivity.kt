package com.graphium.contacts.ui.activity

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.graphium.contacts.R
import com.graphium.contacts.data.ContactsPrefs
import com.graphium.contacts.model.ContactDetail
import com.graphium.contacts.model.DetailType
import com.graphium.contacts.model.FullContact
import com.graphium.contacts.ui.components.ContactAvatar
import com.graphium.contacts.ui.components.ContactsCircleIconButton
import com.graphium.contacts.ui.components.ContactsGradientBackground
import com.graphium.contacts.ui.components.ContactsSectionHeader
import com.graphium.contacts.ui.components.segmentedCardShape
import com.graphium.contacts.ui.theme.GraphiumContactsTheme
import com.graphium.contacts.util.ContactHelper
import com.graphium.contacts.util.ContactSharing
import com.graphium.contacts.util.ContactUris
import com.graphium.contacts.util.makeCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ContactDetailsActivity : ComponentActivity() {

    private var contactId by mutableStateOf<String?>(null)
    private var contactName by mutableStateOf<String?>(null)
    private var contactNumber by mutableStateOf<String?>(null)
    private var contactAccountName by mutableStateOf<String?>(null)
    private var photoUri by mutableStateOf<String?>(null)
    private var contactNotes by mutableStateOf<String?>(null)
    private var fullContact by mutableStateOf<FullContact?>(null)
    private var isStarred by mutableStateOf(false)
    private var isBlocked by mutableStateOf(false)

    private var showDeleteConfirm by mutableStateOf(false)
    private var showShareSheet by mutableStateOf(false)

    private val requestDeletePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showDeleteConfirm = true
        } else {
            Toast.makeText(this, "Permission to delete contacts denied.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        parseIntent()

        setContent {
            val themePref = ContactsPrefs.getTheme(this)
            val dynamicColor = ContactsPrefs.isDynamicColor(this)

            GraphiumContactsTheme(
                themePref = themePref,
                dynamicColor = dynamicColor,
            ) {
                ContactsGradientBackground {
                    ContactDetailsScreen()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDetails()
    }

    private fun parseIntent() {
        val action = intent.action
        val data = intent.data
        if ((Intent.ACTION_VIEW == action ||
                ContactsContract.QuickContact.ACTION_QUICK_CONTACT == action) && data != null
        ) {
            lifecycleScope.launch {
                val id = withContext(Dispatchers.IO) {
                    ContactUris.resolveContactId(this@ContactDetailsActivity, data)?.toString()
                }
                if (id != null) {
                    contactId = id
                    loadById(id)
                }
            }
        } else {
            contactId = intent.getStringExtra(EXTRA_CONTACT_ID)
            contactName = intent.getStringExtra(EXTRA_NAME)
            contactNumber = intent.getStringExtra(EXTRA_NUMBER)
            contactAccountName = intent.getStringExtra(EXTRA_ACCOUNT_NAME)
            refreshDetails()
        }
    }

    private fun refreshDetails() {
        val id = contactId
        if (!id.isNullOrBlank()) {
            loadById(id)
        } else {
            val num = contactNumber
            if (!num.isNullOrBlank()) {
                lifecycleScope.launch {
                    val found = withContext(Dispatchers.IO) {
                        ContactHelper.tryFindContactIdByNumber(this@ContactDetailsActivity, num)
                    }
                    if (found != null) {
                        contactId = found
                        loadById(found)
                    } else {
                        loadBlockedStatus()
                    }
                }
            }
        }
    }

    private fun loadById(id: String) {
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val fc = ContactHelper.getFullContactDetails(this@ContactDetailsActivity, id)
                val starred = queryStarred(id)
                val note = queryNote(id)
                Triple(fc, starred, note)
            }
            val fc = loaded.first
            if (fc != null) {
                fullContact = fc
                contactName = fc.name
                photoUri = fc.photoUri
                contactAccountName = fc.accountName
                val firstPhone = fc.details.firstOrNull { it.type == DetailType.PHONE }
                if (firstPhone != null) contactNumber = firstPhone.value
            }
            isStarred = loaded.second
            contactNotes = loaded.third
            loadBlockedStatus()
        }
    }

    private fun queryStarred(id: String): Boolean = runCatching {
        contentResolver.query(
            Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, id),
            arrayOf(ContactsContract.Contacts.STARRED),
            null,
            null,
            null,
        )?.use { if (it.moveToFirst()) it.getInt(0) == 1 else false } ?: false
    }.getOrDefault(false)

    private fun queryNote(id: String): String? = runCatching {
        contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Note.NOTE),
            "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(id, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE),
            null,
        )?.use { if (it.moveToFirst()) it.getString(0)?.takeIf { n -> n.isNotBlank() } else null }
    }.getOrNull()

    private fun toggleStarred() {
        val id = contactId ?: return
        val next = !isStarred
        isStarred = next
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(ContactsContract.Contacts.STARRED, if (next) 1 else 0)
                }
                contentResolver.update(
                    Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, id),
                    values,
                    null,
                    null,
                )
            }
        }
    }

    private fun loadBlockedStatus() {
        val num = contactNumber ?: return
        lifecycleScope.launch {
            isBlocked = withContext(Dispatchers.IO) {
                ContactHelper.isContactBlocked(this@ContactDetailsActivity, num)
            }
        }
    }

    private fun toggleBlockNumber() {
        val number = contactNumber ?: return
        lifecycleScope.launch {
            val wasBlocked = isBlocked
            val ok = withContext(Dispatchers.IO) {
                if (wasBlocked) {
                    ContactHelper.unblockNumber(this@ContactDetailsActivity, number)
                } else {
                    ContactHelper.blockNumber(this@ContactDetailsActivity, number)
                }
            }
            Toast.makeText(
                this@ContactDetailsActivity,
                when {
                    !ok -> "Could not change the blocked state"
                    wasBlocked -> "Number unblocked"
                    else -> "Number blocked"
                },
                Toast.LENGTH_SHORT,
            ).show()
            loadBlockedStatus()
        }
    }

    private fun openEdit() {
        val id = contactId
        val intent = if (!id.isNullOrBlank()) {
            Intent(this, ContactSaveActivity::class.java).apply {
                action = Intent.ACTION_EDIT
                data = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, id)
            }
        } else {
            Intent(this, ContactSaveActivity::class.java).apply {
                action = Intent.ACTION_INSERT
                type = ContactsContract.Contacts.CONTENT_TYPE
                contactNumber?.let { putExtra(ContactsContract.Intents.Insert.PHONE, it) }
                contactName?.let { putExtra(ContactsContract.Intents.Insert.NAME, it) }
            }
        }
        startActivity(intent)
    }

    private fun requestDelete() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestDeletePermLauncher.launch(Manifest.permission.WRITE_CONTACTS)
        } else {
            showDeleteConfirm = true
        }
    }

    private fun performDelete() {
        val id = contactId ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val deleted = runCatching {
                contentResolver.delete(
                    ContactsContract.RawContacts.CONTENT_URI,
                    "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                    arrayOf(id),
                )
            }.getOrDefault(0)
            withContext(Dispatchers.Main) {
                if (deleted > 0) {
                    Toast.makeText(this@ContactDetailsActivity, "Contact deleted", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    Toast.makeText(this@ContactDetailsActivity, "Failed to delete contact", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun copyText(label: String, text: String) {
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(this, getString(R.string.share_copied), Toast.LENGTH_SHORT).show()
    }

    private fun shareVia(mode: Int) {
        val phones = ArrayList<ContactSharing.Entry>()
        val emails = ArrayList<ContactSharing.Entry>()
        val addresses = ArrayList<ContactSharing.Entry>()
        val all: List<ContactDetail> = fullContact?.details ?: emptyList()
        for (d in all) {
            val entry = ContactSharing.Entry(d.label, d.value)
            when (d.type) {
                DetailType.PHONE -> phones.add(entry)
                DetailType.EMAIL -> emails.add(entry)
                DetailType.ADDRESS -> addresses.add(entry)
            }
        }
        val num = contactNumber
        if (phones.isEmpty() && !num.isNullOrBlank()) {
            phones.add(ContactSharing.Entry("Mobile", num))
        }
        val name = fullContact?.name ?: contactName
        val plain = ContactSharing.text(name, phones, emails, addresses)
        if (plain.isBlank()) {
            Toast.makeText(this, R.string.share_nothing, Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            try {
                when (mode) {
                    0 -> {
                        val id = contactId
                        val vcardUri = if (!id.isNullOrBlank()) {
                            withContext(Dispatchers.IO) { ContactSharing.vcardUri(applicationContext, id) }
                        } else null
                        val shareIntent = if (vcardUri != null) {
                            Intent(Intent.ACTION_SEND).apply {
                                type = ContactsContract.Contacts.CONTENT_VCARD_TYPE
                                putExtra(Intent.EXTRA_STREAM, vcardUri)
                                putExtra(Intent.EXTRA_SUBJECT, name ?: "")
                                clipData = ClipData.newRawUri("", vcardUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        } else {
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/x-vcard"
                                putExtra(Intent.EXTRA_SUBJECT, name ?: "")
                                putExtra(Intent.EXTRA_TEXT, ContactSharing.vcardText(name, phones, emails, addresses))
                            }
                        }
                        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_contact_title)))
                    }
                    1 -> {
                        val textIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, name ?: "")
                            putExtra(Intent.EXTRA_TEXT, plain)
                        }
                        startActivity(Intent.createChooser(textIntent, getString(R.string.share_contact_title)))
                    }
                    else -> copyText(name ?: "contact", plain)
                }
            } catch (_: Exception) {
                Toast.makeText(this@ContactDetailsActivity, R.string.share_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    @Composable
    private fun ContactDetailsScreen() {
        val displayName = contactName?.takeIf { it.isNotBlank() } ?: contactNumber ?: "Unknown"
        val details = fullContact?.details.orEmpty()
        val phones = details.filter { it.type == DetailType.PHONE }.ifEmpty {
            contactNumber?.takeIf { it.isNotBlank() }?.let {
                listOf(ContactDetail(it, "Mobile", 0, DetailType.PHONE))
            } ?: emptyList()
        }
        val emails = details.filter { it.type == DetailType.EMAIL }
        val addresses = details.filter { it.type == DetailType.ADDRESS }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContactsCircleIconButton(
                    icon = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = { finish() },
                )
                Spacer(modifier = Modifier.weight(1f))
                if (contactId != null) {
                    ContactsCircleIconButton(
                        icon = if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isStarred) "Remove favorite" else "Add favorite",
                        onClick = { toggleStarred() },
                        containerColor = if (isStarred) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (isStarred) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                ContactsCircleIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = "Edit contact",
                    onClick = { openEdit() },
                )
                Spacer(modifier = Modifier.width(8.dp))
                ContactsCircleIconButton(
                    icon = Icons.Rounded.Share,
                    contentDescription = "Share contact",
                    onClick = { showShareSheet = true },
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Hero profile card
                item(key = "profile_hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ContactAvatar(
                            name = displayName,
                            photoUri = photoUri,
                            size = 108.dp,
                            fontSize = 42.sp,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                        )
                        if (!contactNumber.isNullOrBlank() && contactNumber != displayName) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = contactNumber!!,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!contactAccountName.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = contactAccountName!!,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // 4 Pixel expressive quick-action pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QuickActionTile(
                                icon = Icons.Rounded.Call,
                                label = "Call",
                                enabled = !contactNumber.isNullOrBlank(),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                onClick = { contactNumber?.let { makeCall(it) } },
                                modifier = Modifier.weight(1f),
                            )
                            QuickActionTile(
                                icon = Icons.Rounded.Message,
                                label = "Message",
                                enabled = !contactNumber.isNullOrBlank(),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                onClick = {
                                    contactNumber?.let { num ->
                                        runCatching {
                                            startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$num")))
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            QuickActionTile(
                                icon = Icons.Rounded.Edit,
                                label = "Edit",
                                enabled = true,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                onClick = { openEdit() },
                                modifier = Modifier.weight(1f),
                            )
                            QuickActionTile(
                                icon = Icons.Rounded.Share,
                                label = "Share",
                                enabled = true,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                onClick = { showShareSheet = true },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Phones
                if (phones.isNotEmpty()) {
                    item { ContactsSectionHeader("Phone") }
                    items(phones.size) { idx ->
                        val phone = phones[idx]
                        DetailEntryCard(
                            icon = Icons.Rounded.Call,
                            value = phone.value,
                            label = phone.label,
                            shape = segmentedCardShape(idx, phones.size),
                            onClick = { makeCall(phone.value) },
                            trailingActions = {
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${phone.value}")))
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Message,
                                        contentDescription = "Message",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                IconButton(onClick = { copyText(phone.label, phone.value) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(10.dp)) }
                }

                // Emails
                if (emails.isNotEmpty()) {
                    item { ContactsSectionHeader("Email") }
                    items(emails.size) { idx ->
                        val email = emails[idx]
                        DetailEntryCard(
                            icon = Icons.Rounded.Email,
                            value = email.value,
                            label = email.label,
                            shape = segmentedCardShape(idx, emails.size),
                            onClick = {
                                runCatching {
                                    startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${email.value}")))
                                }
                            },
                            trailingActions = {
                                IconButton(onClick = { copyText(email.label, email.value) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(10.dp)) }
                }

                // Addresses
                if (addresses.isNotEmpty()) {
                    item { ContactsSectionHeader("Address") }
                    items(addresses.size) { idx ->
                        val addr = addresses[idx]
                        DetailEntryCard(
                            icon = Icons.Rounded.LocationOn,
                            value = addr.value,
                            label = addr.label,
                            shape = segmentedCardShape(idx, addresses.size),
                            onClick = {
                                runCatching {
                                    startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("geo:0,0?q=${Uri.encode(addr.value)}"),
                                        ),
                                    )
                                }
                            },
                            trailingActions = {
                                IconButton(onClick = { copyText(addr.label, addr.value) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(10.dp)) }
                }

                // Notes
                if (!contactNotes.isNullOrBlank()) {
                    item { ContactsSectionHeader("Notes") }
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Notes,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = contactNotes!!,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(10.dp)) }
                }

                // Contact actions (Block / Delete)
                val hasBlock = !contactNumber.isNullOrBlank()
                val hasDelete = !contactId.isNullOrBlank()
                if (hasBlock || hasDelete) {
                    val actionCount = (if (hasBlock) 1 else 0) + (if (hasDelete) 1 else 0)
                    var actionIdx = 0
                    item { ContactsSectionHeader("Actions") }
                    if (hasBlock) {
                        val idx = actionIdx++
                        item {
                            Surface(
                                onClick = { toggleBlockNumber() },
                                shape = segmentedCardShape(idx, actionCount),
                                color = if (isBlocked) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 15.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = null,
                                        tint = if (isBlocked) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = if (isBlocked) "Unblock number" else "Block number",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isBlocked) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (hasDelete) {
                        val idx = actionIdx
                        item {
                            Surface(
                                onClick = { requestDelete() },
                                shape = segmentedCardShape(idx, actionCount),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 15.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = "Delete contact",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showShareSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showShareSheet = false },
                sheetState = sheetState,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = getString(R.string.share_contact_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    ShareOptionRow(
                        icon = Icons.Rounded.Contacts,
                        title = getString(R.string.share_as_vcard),
                        subtitle = "Send a .vcf contact card",
                        shape = segmentedCardShape(0, 3, outer = 22.dp, inner = 6.dp),
                        onClick = {
                            showShareSheet = false
                            shareVia(0)
                        },
                    )
                    ShareOptionRow(
                        icon = Icons.Rounded.Description,
                        title = getString(R.string.share_as_text),
                        subtitle = "Share formatted details as text",
                        shape = segmentedCardShape(1, 3, outer = 22.dp, inner = 6.dp),
                        onClick = {
                            showShareSheet = false
                            shareVia(1)
                        },
                    )
                    ShareOptionRow(
                        icon = Icons.Rounded.ContentCopy,
                        title = getString(R.string.share_copy),
                        subtitle = "Copy contact details to clipboard",
                        shape = segmentedCardShape(2, 3, outer = 22.dp, inner = 6.dp),
                        onClick = {
                            showShareSheet = false
                            shareVia(2)
                        },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                shape = RoundedCornerShape(28.dp),
                title = { Text("Delete contact?") },
                text = { Text("Are you sure you want to delete $displayName?") },
                confirmButton = {
                    Button(
                        onClick = {
                            showDeleteConfirm = false
                            performDelete()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        shape = RoundedCornerShape(50),
                    ) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
                },
            )
        }
    }

    companion object {
        private const val EXTRA_NAME = "extra_name"
        private const val EXTRA_NUMBER = "extra_number"
        private const val EXTRA_ACCOUNT_NAME = "extra_account_name"
        private const val EXTRA_CONTACT_ID = "extra_contact_id"

        fun getStartIntent(
            context: Context,
            name: String?,
            number: String,
            accountName: String? = null,
            contactId: String? = null,
        ): Intent = Intent(context, ContactDetailsActivity::class.java).apply {
            putExtra(EXTRA_NAME, name)
            putExtra(EXTRA_NUMBER, number)
            putExtra(EXTRA_ACCOUNT_NAME, accountName)
            putExtra(EXTRA_CONTACT_ID, contactId)
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(22.dp),
        color = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (enabled) contentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DetailEntryCard(
    icon: ImageVector,
    value: String,
    label: String,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    trailingActions: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            trailingActions()
        }
    }
}

@Composable
private fun ShareOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = shape,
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
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
