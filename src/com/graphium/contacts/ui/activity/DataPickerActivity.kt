package com.graphium.contacts.ui.activity

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.graphium.contacts.R
import com.graphium.contacts.data.ContactsPrefs
import com.graphium.contacts.ui.components.ContactAvatar
import com.graphium.contacts.ui.components.ContactsCircleIconButton
import com.graphium.contacts.ui.components.ContactsGradientBackground
import com.graphium.contacts.ui.components.DockedSearchPill
import com.graphium.contacts.ui.components.segmentedCardShape
import com.graphium.contacts.ui.theme.GraphiumContactsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DataPickerActivity : ComponentActivity() {

    private data class PickerItem(val uri: Uri, val name: String, val value: String)

    private var isPostal = false
    private var items by mutableStateOf<List<PickerItem>>(emptyList())
    private var loading by mutableStateOf(true)
    private var query by mutableStateOf("")

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) load() else finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        val type = intent.type ?: intent.data?.let { contentResolver.getType(it) } ?: ""
        isPostal = type.contains("postal-address")

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            == PackageManager.PERMISSION_GRANTED
        ) {
            load()
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }

        setContent {
            GraphiumContactsTheme(
                themePref = ContactsPrefs.getTheme(this),
                dynamicColor = ContactsPrefs.isDynamicColor(this),
            ) {
                val filtered = remember(items, query) {
                    val q = query.trim()
                    if (q.isEmpty()) items
                    else items.filter {
                        it.name.contains(q, ignoreCase = true) || it.value.contains(q, ignoreCase = true)
                    }
                }
                val titleText = getString(if (isPostal) R.string.pick_address else R.string.pick_email)

                ContactsGradientBackground {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ContactsCircleIconButton(
                                    icon = Icons.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    onClick = { finish() },
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = titleText,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            DockedSearchPill(
                                query = query,
                                onQueryChange = { query = it },
                                placeholder = if (isPostal) "Search addresses…" else "Search emails…",
                            )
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
                        } else if (filtered.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = getString(R.string.picker_empty),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .navigationBarsPadding(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                itemsIndexed(filtered) { idx, item ->
                                    Surface(
                                        onClick = {
                                            setResult(
                                                RESULT_OK,
                                                Intent().apply {
                                                    data = item.uri
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                },
                                            )
                                            finish()
                                        },
                                        shape = segmentedCardShape(idx, filtered.size),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ContactAvatar(
                                                name = item.name,
                                                photoUri = null,
                                                size = 42.dp,
                                                fontSize = 16.sp,
                                            )
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = item.value,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun load() {
        loading = true
        lifecycleScope.launch {
            items = withContext(Dispatchers.IO) { queryItems() }
            loading = false
        }
    }

    private fun queryItems(): List<PickerItem> {
        val contentUri = if (isPostal) StructuredPostal.CONTENT_URI else Email.CONTENT_URI
        val valueColumn = if (isPostal) StructuredPostal.FORMATTED_ADDRESS else Email.ADDRESS
        val out = mutableListOf<PickerItem>()
        contentResolver.query(
            contentUri,
            arrayOf(ContactsContract.Data._ID, ContactsContract.Data.DISPLAY_NAME, valueColumn),
            null,
            null,
            "${ContactsContract.Data.DISPLAY_NAME} COLLATE LOCALIZED ASC",
        )?.use {
            while (it.moveToNext()) {
                val value = it.getString(2) ?: continue
                out.add(
                    PickerItem(
                        uri = ContentUris.withAppendedId(contentUri, it.getLong(0)),
                        name = it.getString(1) ?: value,
                        value = value,
                    ),
                )
            }
        }
        return out
    }
}
