package com.graphium.contacts.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.graphium.contacts.data.ContactsPrefs
import com.graphium.contacts.model.ContactItem
import com.graphium.contacts.ui.components.ContactAvatar
import com.graphium.contacts.ui.components.ContactsSectionHeader
import com.graphium.contacts.ui.components.DockedSearchPill
import com.graphium.contacts.ui.components.segmentedCardShape

private sealed class ContactFeedRow {
    data class LetterHeader(val letter: String, val count: Int) : ContactFeedRow()
    data class Entry(val contact: ContactItem, val indexInGroup: Int, val groupSize: Int) : ContactFeedRow()
}

@Composable
fun ContactsTab(
    contacts: List<ContactItem>,
    isLoading: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    sortBy: Int,
    nameDisplay: Int,
    activeFilterSummary: String?,
    isPickerMode: Boolean,
    onContactClick: (ContactItem) -> Unit,
    onQuickCall: (ContactItem) -> Unit,
    onAddContact: () -> Unit,
) {
    val lastFirst = nameDisplay == ContactsPrefs.DISPLAY_LAST_FIRST
    val trimmedQuery = searchQuery.trim()

    val favorites = remember(contacts, trimmedQuery) {
        if (trimmedQuery.isNotEmpty()) emptyList()
        else contacts.filter { it.starred }.distinctBy { it.id }
    }

    val filteredContacts = remember(contacts, trimmedQuery, sortBy) {
        val base = if (trimmedQuery.isEmpty()) {
            contacts
        } else {
            contacts.filter {
                it.firstName.contains(trimmedQuery, ignoreCase = true) ||
                    it.lastName.contains(trimmedQuery, ignoreCase = true) ||
                    it.fullName.contains(trimmedQuery, ignoreCase = true) ||
                    it.number.contains(trimmedQuery, ignoreCase = true)
            }
        }
        if (sortBy == ContactsPrefs.SORT_LAST_NAME) {
            base.sortedBy { it.lastName.lowercase().ifEmpty { it.firstName.lowercase() } }
        } else {
            base.sortedBy { it.firstName.lowercase() }
        }
    }

    val feedRows = remember(filteredContacts, sortBy) {
        val grouped = filteredContacts.groupBy { contact ->
            val ch = if (sortBy == ContactsPrefs.SORT_LAST_NAME) {
                contact.lastName.firstOrNull() ?: contact.firstName.firstOrNull()
            } else {
                contact.firstName.firstOrNull()
            }
            val upper = ch?.uppercaseChar()
            if (upper != null && upper.isLetter()) upper.toString() else "#"
        }.toSortedMap(compareBy<String> { it == "#" }.thenBy { it })

        val out = mutableListOf<ContactFeedRow>()
        for ((letter, members) in grouped) {
            out += ContactFeedRow.LetterHeader(letter, members.size)
            members.forEachIndexed { idx, c ->
                out += ContactFeedRow.Entry(c, idx, members.size)
            }
        }
        out
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Graphium header + docked pill search bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = if (isPickerMode) "Pick Contact" else "Graphium",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    if (!activeFilterSummary.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = activeFilterSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isPickerMode) "Select contact" else "Contacts",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(12.dp))
                DockedSearchPill(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    placeholder = "Search ${contacts.size} contacts",
                )
            }

            if (isLoading && contacts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (filteredContacts.isEmpty()) {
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
                                .padding(horizontal = 28.dp, vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (trimmedQuery.isNotEmpty()) "No matching contacts" else "No contacts yet",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (trimmedQuery.isNotEmpty()) {
                                    "Try a different name or phone number."
                                } else {
                                    "Add people or import a .vcf file from the Organize tab."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            if (trimmedQuery.isEmpty() && !isPickerMode) {
                                Spacer(modifier = Modifier.height(18.dp))
                                Button(
                                    onClick = onAddContact,
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Create contact")
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = if (isPickerMode) 32.dp else 172.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    // Favorites horizontal carousel
                    if (favorites.isNotEmpty()) {
                        item(key = "favorites_strip") {
                            Column(modifier = Modifier.padding(bottom = 12.dp)) {
                                ContactsSectionHeader(title = "Favorites")
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp),
                                ) {
                                    items(favorites, key = { "fav_${it.id}_${it.dataId}" }) { fav ->
                                        FavoriteContactChip(
                                            contact = fav,
                                            lastFirst = lastFirst,
                                            onClick = { onContactClick(fav) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(
                        items = feedRows,
                        key = { _, row ->
                            when (row) {
                                is ContactFeedRow.LetterHeader -> "hdr_${row.letter}"
                                is ContactFeedRow.Entry -> "c_${row.contact.id}_${row.contact.dataId}"
                            }
                        },
                    ) { idx, row ->
                        when (row) {
                            is ContactFeedRow.LetterHeader -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            top = if (idx == 0) 4.dp else 14.dp,
                                            bottom = 4.dp,
                                            start = 6.dp,
                                            end = 6.dp,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = row.letter,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${row.count}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            is ContactFeedRow.Entry -> {
                                ContactRowCard(
                                    contact = row.contact,
                                    lastFirst = lastFirst,
                                    highlightQuery = trimmedQuery,
                                    shape = segmentedCardShape(row.indexInGroup, row.groupSize),
                                    showQuickCall = !isPickerMode && row.contact.number.isNotBlank(),
                                    onClick = { onContactClick(row.contact) },
                                    onCallClick = { onQuickCall(row.contact) },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isPickerMode) {
            FloatingActionButton(
                onClick = onAddContact,
                shape = RoundedCornerShape(22.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 104.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add contact",
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

@Composable
private fun FavoriteContactChip(
    contact: ContactItem,
    lastFirst: Boolean,
    onClick: () -> Unit,
) {
    val label = contact.displayName(lastFirst)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.width(92.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                ContactAvatar(
                    name = label,
                    photoUri = contact.photoUri,
                    size = 50.dp,
                    fontSize = 19.sp,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = contact.firstName.ifBlank { label },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ContactRowCard(
    contact: ContactItem,
    lastFirst: Boolean,
    highlightQuery: String,
    shape: androidx.compose.ui.graphics.Shape,
    showQuickCall: Boolean,
    onClick: () -> Unit,
    onCallClick: () -> Unit,
) {
    val display = contact.displayName(lastFirst)
    val highlightColor = MaterialTheme.colorScheme.primary

    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ContactAvatar(
                name = display,
                photoUri = contact.photoUri,
                size = 44.dp,
                fontSize = 17.sp,
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = highlightMatches(display, highlightQuery, highlightColor),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (contact.number.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = highlightMatches(contact.number, highlightQuery, highlightColor),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (showQuickCall) {
                IconButton(onClick = onCallClick) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Call $display",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

private fun highlightMatches(
    text: String,
    query: String,
    highlightColor: androidx.compose.ui.graphics.Color,
): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    val lowerText = text.lowercase()
    val lowerQuery = query.lowercase()
    return buildAnnotatedString {
        var start = 0
        while (start < text.length) {
            val match = lowerText.indexOf(lowerQuery, start)
            if (match == -1) {
                append(text.substring(start))
                break
            }
            if (match > start) append(text.substring(start, match))
            withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {
                append(text.substring(match, match + query.length))
            }
            start = match + query.length
        }
    }
}
