package com.graphium.contacts.ui.screens

import android.accounts.AccountManager
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.graphium.contacts.data.ContactsPrefs
import com.graphium.contacts.ui.activity.DuplicatesActivity
import com.graphium.contacts.ui.components.ContactsSectionHeader
import com.graphium.contacts.ui.components.ContactsSwitch
import com.graphium.contacts.ui.components.segmentedCardShape
import com.graphium.contacts.util.ContactHelper
import com.graphium.contacts.util.DuplicateMerger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OrganizeTab(
    themePref: Int,
    dynamicColor: Boolean,
    sortBy: Int,
    nameDisplay: Int,
    displayFilters: Set<String>,
    defaultAccount: String,
    onThemeChanged: (Int) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onSortByChanged: (Int) -> Unit,
    onNameDisplayChanged: (Int) -> Unit,
    onDisplayFiltersChanged: (Set<String>) -> Unit,
    onDefaultAccountChanged: (String) -> Unit,
    onImportVcf: () -> Unit,
    onExportVcf: () -> Unit,
    onContactsChanged: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val realAccountNames = remember {
        val am = AccountManager.get(context)
        try {
            (am.getAccountsByType("com.google").toList() +
                am.getAccountsByType("com.whatsapp").toList() +
                am.getAccountsByType("com.facebook.auth.login").toList())
                .map { it.name }
                .distinct()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    var showDefaultAccountDialog by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }
    var blockedNumbers by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingMergeGroups by remember { mutableStateOf<List<DuplicateMerger.Group>?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = "Graphium",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Organize",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 144.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            // Manage contacts
            item { ContactsSectionHeader("Manage contacts") }
            item {
                OrganizeActionRow(
                    icon = Icons.Rounded.People,
                    title = "Find duplicates",
                    subtitle = "Review contacts sharing a phone number or name",
                    shape = segmentedCardShape(0, 5),
                    onClick = {
                        context.startActivity(Intent(context, DuplicatesActivity::class.java))
                    },
                )
            }
            item {
                OrganizeActionRow(
                    icon = Icons.Rounded.MergeType,
                    title = "Quick merge duplicates",
                    subtitle = "Link contacts with matching phone numbers",
                    shape = segmentedCardShape(1, 5),
                    onClick = {
                        scope.launch {
                            val groups = withContext(Dispatchers.IO) {
                                DuplicateMerger.findGroups(context.applicationContext)
                            }
                            if (groups.isEmpty()) {
                                Toast.makeText(context, "No duplicate contacts found", Toast.LENGTH_SHORT).show()
                            } else {
                                pendingMergeGroups = groups
                            }
                        }
                    },
                )
            }
            item {
                OrganizeActionRow(
                    icon = Icons.Rounded.FileDownload,
                    title = "Import from .vcf",
                    subtitle = "Add contacts from a vCard file",
                    shape = segmentedCardShape(2, 5),
                    onClick = onImportVcf,
                )
            }
            item {
                OrganizeActionRow(
                    icon = Icons.Rounded.FileUpload,
                    title = "Export to .vcf",
                    subtitle = "Save all contacts as a vCard backup",
                    shape = segmentedCardShape(3, 5),
                    onClick = onExportVcf,
                )
            }
            item {
                OrganizeActionRow(
                    icon = Icons.Rounded.Block,
                    title = "Blocked numbers",
                    subtitle = "View or unblock numbers on your blocklist",
                    shape = segmentedCardShape(4, 5),
                    onClick = {
                        // Only the default dialer may read the blocklist, so this opens
                        // Gdialer's blocked numbers screen. Without it, the list is tried here.
                        val opened = runCatching {
                            context.startActivity(
                                Intent().setClassName(
                                    "com.graphium.dialer",
                                    "com.graphium.dialer.ui.activity.BlockedNumbersActivity",
                                ),
                            )
                        }.isSuccess
                        if (!opened) {
                            scope.launch {
                                blockedNumbers = withContext(Dispatchers.IO) {
                                    ContactHelper.blockedNumbers(context)
                                }
                                showBlockedSheet = true
                            }
                        }
                    },
                )
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }

            // Accounts & display filter
            item { ContactsSectionHeader("Accounts & filters") }
            item {
                OrganizeActionRow(
                    icon = Icons.Rounded.AccountCircle,
                    title = "Default account for new contacts",
                    subtitle = if (defaultAccount == ContactsPrefs.ACCOUNT_DEVICE) "Device" else defaultAccount,
                    shape = segmentedCardShape(0, 2),
                    onClick = { showDefaultAccountDialog = true },
                )
            }
            item {
                Surface(
                    shape = segmentedCardShape(1, 2),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = "Contacts to display",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val filterItems = buildList {
                            add(ContactsPrefs.DISPLAY_ALL to "All")
                            add(ContactsPrefs.DISPLAY_DEVICE to "Device")
                            add(ContactsPrefs.DISPLAY_SIM to "SIM")
                            realAccountNames.forEach { add(it to it) }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            filterItems.forEach { (key, label) ->
                                val selected = key in displayFilters
                                ExpressiveFilterPill(
                                    label = label,
                                    selected = selected,
                                    onClick = {
                                        val next = displayFilters.toMutableSet()
                                        if (key == ContactsPrefs.DISPLAY_ALL) {
                                            next.clear()
                                            next.add(ContactsPrefs.DISPLAY_ALL)
                                        } else {
                                            if (selected) {
                                                next.remove(key)
                                                if (next.isEmpty()) next.add(ContactsPrefs.DISPLAY_ALL)
                                            } else {
                                                next.remove(ContactsPrefs.DISPLAY_ALL)
                                                next.add(key)
                                            }
                                        }
                                        onDisplayFiltersChanged(next)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }

            // Sort & Name format
            item { ContactsSectionHeader("Display preferences") }
            item {
                Surface(
                    shape = segmentedCardShape(0, 2),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.SortByAlpha,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Sort by",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveFilterPill(
                                label = "First name",
                                selected = sortBy == ContactsPrefs.SORT_FIRST_NAME,
                                onClick = { onSortByChanged(ContactsPrefs.SORT_FIRST_NAME) },
                            )
                            ExpressiveFilterPill(
                                label = "Last name",
                                selected = sortBy == ContactsPrefs.SORT_LAST_NAME,
                                onClick = { onSortByChanged(ContactsPrefs.SORT_LAST_NAME) },
                            )
                        }
                    }
                }
            }
            item {
                Surface(
                    shape = segmentedCardShape(1, 2),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = "Name format",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveFilterPill(
                                label = "First name first",
                                selected = nameDisplay == ContactsPrefs.DISPLAY_FIRST_LAST,
                                onClick = { onNameDisplayChanged(ContactsPrefs.DISPLAY_FIRST_LAST) },
                            )
                            ExpressiveFilterPill(
                                label = "Last name first",
                                selected = nameDisplay == ContactsPrefs.DISPLAY_LAST_FIRST,
                                onClick = { onNameDisplayChanged(ContactsPrefs.DISPLAY_LAST_FIRST) },
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }

            // Appearance
            item { ContactsSectionHeader("Appearance") }
            item {
                val count = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 2 else 1
                Surface(
                    shape = segmentedCardShape(0, count),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Contrast,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Theme",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                ContactsPrefs.THEME_SYSTEM to "System",
                                ContactsPrefs.THEME_LIGHT to "Light",
                                ContactsPrefs.THEME_DARK to "Dark",
                                ContactsPrefs.THEME_AMOLED to "AMOLED",
                            ).forEach { (id, label) ->
                                ExpressiveFilterPill(
                                    label = label,
                                    selected = themePref == id,
                                    onClick = { onThemeChanged(id) },
                                )
                            }
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item {
                    Surface(
                        onClick = { onDynamicColorChanged(!dynamicColor) },
                        shape = segmentedCardShape(1, 2),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dynamic wallpaper color",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Adapt palette from system Monet theme",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            ContactsSwitch(
                                checked = dynamicColor,
                                onCheckedChange = onDynamicColorChanged,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDefaultAccountDialog) {
        val options = listOf(ContactsPrefs.ACCOUNT_DEVICE to "Device") + realAccountNames.map { it to it }
        AlertDialog(
            onDismissRequest = { showDefaultAccountDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Default account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { (key, label) ->
                        val selected = defaultAccount == key
                        Surface(
                            onClick = {
                                onDefaultAccountChanged(key)
                                Toast.makeText(context, "Default set to: $label", Toast.LENGTH_SHORT).show()
                                showDefaultAccountDialog = false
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
                                    text = label,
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
                TextButton(onClick = { showDefaultAccountDialog = false }) { Text("Cancel") }
            },
        )
    }

    pendingMergeGroups?.let { groups ->
        val summary = groups.joinToString("\n") { "• " + it.names.distinct().joinToString(" = ") }
        AlertDialog(
            onDismissRequest = { pendingMergeGroups = null },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Merge ${groups.size} duplicate group${if (groups.size == 1) "" else "s"}?") },
            text = { Text("$summary\n\nContacts are linked into one; nothing is deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingMergeGroups = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                DuplicateMerger.merge(context.applicationContext, groups)
                            }
                            Toast.makeText(
                                context,
                                if (ok) "Contacts merged" else "Could not merge the contacts",
                                Toast.LENGTH_SHORT,
                            ).show()
                            if (ok) onContactsChanged()
                        }
                    },
                    shape = RoundedCornerShape(50),
                ) { Text("Merge") }
            },
            dismissButton = {
                TextButton(onClick = { pendingMergeGroups = null }) { Text("Cancel") }
            },
        )
    }

    if (showBlockedSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showBlockedSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "Blocked numbers",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (blockedNumbers.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No blocked numbers found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((blockedNumbers.size.coerceAtMost(6) * 58).dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        itemsIndexed(blockedNumbers) { idx, number ->
                            Surface(
                                shape = segmentedCardShape(idx, blockedNumbers.size, outer = 20.dp, inner = 6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = number,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val ok = withContext(Dispatchers.IO) {
                                                    ContactHelper.unblockNumber(context, number)
                                                }
                                                if (ok) {
                                                    blockedNumbers = blockedNumbers - number
                                                    Toast.makeText(context, "Unblocked $number", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Unblock $number",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                FilledTonalButton(
                    onClick = {
                        showBlockedSheet = false
                        runCatching {
                            context.startActivity(Intent("android.telecom.action.SHOW_BLOCKED_NUMBER_SETTING"))
                        }.onFailure {
                            Toast.makeText(context, "Could not open blocked numbers settings", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Manage in system settings")
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun OrganizeActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    shape: Shape,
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
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(21.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ExpressiveFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
