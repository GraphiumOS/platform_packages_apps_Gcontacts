package com.graphium.contacts.ui.activity

import android.Manifest
import android.content.ContentProviderOperation
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.graphium.contacts.data.ContactsPrefs
import com.graphium.contacts.ui.components.ContactsCircleIconButton
import com.graphium.contacts.ui.components.ContactsGradientBackground
import com.graphium.contacts.ui.components.segmentedCardShape
import com.graphium.contacts.util.PhoneNumbers
import com.graphium.contacts.ui.theme.GraphiumContactsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DuplicatesActivity : ComponentActivity() {

    private data class Group(
        val reason: String,
        val contactIds: List<Long>,
        val names: List<String>,
    )

    private var groups by mutableStateOf<List<Group>>(emptyList())
    private var loading by mutableStateOf(true)
    private var pendingJoin by mutableStateOf<Group?>(null)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.all { it }) {
            load()
        } else {
            Toast.makeText(this, "Contacts permission is needed", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val needed = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        if (needed.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
            permLauncher.launch(needed)
        } else {
            load()
        }

        setContent {
            GraphiumContactsTheme(
                themePref = ContactsPrefs.getTheme(this),
                dynamicColor = ContactsPrefs.isDynamicColor(this),
            ) {
                ContactsGradientBackground {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ContactsCircleIconButton(
                                icon = Icons.Rounded.ArrowBack,
                                contentDescription = "Back",
                                onClick = { finish() },
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Duplicate contacts",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "Join matching contacts without deleting anything",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (loading) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        } else if (groups.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 16.dp),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 28.dp, vertical = 38.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(62.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.tertiaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(30.dp),
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = "No duplicates found",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Your address book is clean and organized.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .navigationBarsPadding(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                itemsIndexed(groups) { idx, group ->
                                    Surface(
                                        onClick = { pendingJoin = group },
                                        shape = segmentedCardShape(idx, groups.size),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 18.dp, vertical = 15.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = group.names.joinToString(" + "),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                ) {
                                                    Text(
                                                        text = group.reason,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            FilledTonalButton(
                                                onClick = { pendingJoin = group },
                                                shape = RoundedCornerShape(50),
                                            ) {
                                                Icon(Icons.Rounded.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Join")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    pendingJoin?.let { group ->
                        AlertDialog(
                            onDismissRequest = { pendingJoin = null },
                            shape = RoundedCornerShape(28.dp),
                            title = { Text("Join contacts?") },
                            text = {
                                Text("Show ${group.names.joinToString(", ")} as one contact? Nothing is deleted.")
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        pendingJoin = null
                                        join(group)
                                    },
                                    shape = RoundedCornerShape(50),
                                ) { Text("Join") }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingJoin = null }) { Text("Cancel") }
                            },
                        )
                    }
                }
            }
        }
    }

    private fun load() {
        loading = true
        lifecycleScope.launch {
            groups = withContext(Dispatchers.IO) { findGroups() }
            loading = false
        }
    }

    private fun findGroups(): List<Group> {
        val names = HashMap<Long, String>()
        contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use {
            while (it.moveToNext()) names[it.getLong(0)] = it.getString(1).orEmpty()
        }

        val byNumber = HashMap<String, MutableSet<Long>>()
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            null,
            null,
            null,
        )?.use {
            while (it.moveToNext()) {
                // The same number written with spaces, +91 or 00 is one number.
                PhoneNumbers.key(it.getString(1))?.let { key ->
                    byNumber.getOrPut(key) { mutableSetOf() }.add(it.getLong(0))
                }
            }
        }

        val result = mutableListOf<Group>()
        val used = HashSet<Set<Long>>()
        for ((number, ids) in byNumber) {
            if (ids.size > 1 && used.add(ids)) {
                result.add(Group("Same number: $number", ids.toList(), ids.map { names[it] ?: "?" }))
            }
        }
        val byName = names.entries
            .filter { it.value.isNotBlank() }
            .groupBy({ it.value.trim().lowercase() }, { it.key })
        for ((_, ids) in byName) {
            val set = ids.toSet()
            if (set.size > 1 && used.add(set)) {
                result.add(Group("Same name", set.toList(), set.map { names[it] ?: "?" }))
            }
        }
        return result
    }

    private fun join(group: Group) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val raw = ArrayList<Long>()
                    for (id in group.contactIds) {
                        contentResolver.query(
                            ContactsContract.RawContacts.CONTENT_URI,
                            arrayOf(ContactsContract.RawContacts._ID),
                            "${ContactsContract.RawContacts.CONTACT_ID}=?",
                            arrayOf(id.toString()),
                            null,
                        )?.use { while (it.moveToNext()) raw.add(it.getLong(0)) }
                    }
                    val ops = ArrayList<ContentProviderOperation>()
                    for (i in 1 until raw.size) {
                        ops.add(
                            ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                                .withValue(
                                    ContactsContract.AggregationExceptions.TYPE,
                                    ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER,
                                )
                                .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, raw[0])
                                .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, raw[i])
                                .build(),
                        )
                    }
                    if (ops.isNotEmpty()) contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                    ops.isNotEmpty()
                } catch (_: Exception) {
                    false
                }
            }
            Toast.makeText(
                this@DuplicatesActivity,
                if (ok) "Contacts joined" else "Couldn't join the contacts",
                Toast.LENGTH_SHORT,
            ).show()
            if (ok) load()
        }
    }
}
