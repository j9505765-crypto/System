package com.system.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun IconPickerScreen(
    currentIcon: String,
    onBack: () -> Unit,
    onPickVector: (String) -> Unit,
    onPickEmoji: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var emojiMode by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()

    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(50.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onBack() }.semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center
            ) { Text("\u2039", fontSize = 28.sp, color = MaterialTheme.colorScheme.onSurface) }
            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(false to "Icon", true to "Emoji").forEach { (isEmoji, label) ->
                    val selected = emojiMode == isEmoji
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(50.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { emojiMode = isEmoji }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape)
                    .background(if (showSearch) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { showSearch = !showSearch; if (!showSearch) query = "" }
                    .semantics { contentDescription = "Search icons" },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Search, contentDescription = "Search",
                    tint = if (showSearch) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp))
            }
        }
        if (showSearch) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(if (emojiMode) "Search emoji, e.g. soccer or water" else "Search icons, e.g. star or heart") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            if (!emojiMode) {
                val sections = ICON_SECTIONS.mapNotNull { section ->
                    val entries = section.keys.mapNotNull { ICON_LIBRARY[it] }
                        .filter { q.isEmpty() || it.label.lowercase().contains(q) || it.key.contains(q) }
                    if (entries.isEmpty()) null else section.title to entries
                }
                if (sections.isEmpty()) {
                    item { Text("No icons match \u201C$query\u201D.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
                }
                sections.forEach { (title, entries) ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            entries.chunked(4).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    row.forEach { entry ->
                                        val selected = currentIcon == "ic:${entry.key}"
                                        Box(
                                            modifier = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .then(if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp)) else Modifier)
                                                .clickable { onPickVector(entry.key) }
                                                .semantics { contentDescription = entry.label },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(entry.vector, contentDescription = entry.label,
                                                tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(32.dp))
                                        }
                                    }
                                    repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            } else {
                val sections = EMOJI_SECTIONS.mapNotNull { section ->
                    val entries = section.entries.filter {
                        q.isEmpty() || it.label.lowercase().contains(q) || it.keywords.contains(q)
                    }
                    if (entries.isEmpty()) null else section.title to entries
                }
                if (sections.isEmpty()) {
                    item { Text("No emoji match \u201C$query\u201D.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
                }
                sections.forEach { (title, entries) ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            entries.chunked(5).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    row.forEach { entry ->
                                        val selected = currentIcon == entry.emoji
                                        Box(
                                            modifier = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .then(if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp)) else Modifier)
                                                .clickable { onPickEmoji(entry.emoji) }
                                                .semantics { contentDescription = entry.label },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(entry.emoji, fontSize = 30.sp, textAlign = TextAlign.Center)
                                        }
                                    }
                                    repeat(5 - row.size) { Box(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
            item { Box(Modifier.size(8.dp)) }
        }
    }
}
