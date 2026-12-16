package com.kysmonitor.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kysmonitor.app.data.model.ChangeItem
import com.kysmonitor.app.data.prefs.ThemeMode
import com.kysmonitor.app.ui.theme.KysColors
import com.kysmonitor.app.ui.viewmodel.KysUiState
import com.kysmonitor.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangesScreen(
    state: KysUiState,
    onRefresh: () -> Unit,
    onToggleShowAll: (Boolean) -> Unit,
    onMarkOneRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearHistory: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }

    val darkTheme = when (state.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val unreadList = remember(state.changes) { state.changes.filter { !it.read } }
    val displayList = remember(state.changes, state.showAllChanges) {
        (if (state.showAllChanges) state.changes else state.changes.filter { !it.read }).reversed()
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Geçmişi Temizle") },
            text = { Text("Tüm değişiklik geçmişi cihazdan silinsin mi?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearHistory()
                }) {
                    Text("Temizle", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Vazgeç") }
            },
        )
    }

    PullToRefreshBox(
        isRefreshing = state.isSyncing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !state.showAllChanges,
                            onClick = { onToggleShowAll(false) },
                            label = { Text("Okunmamış (${unreadList.size})") },
                        )
                        FilterChip(
                            selected = state.showAllChanges,
                            onClick = { onToggleShowAll(true) },
                            label = { Text("Tümü (${state.changes.size})") },
                        )
                    }
                }
            }

            if (state.changes.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onMarkAllRead,
                            enabled = unreadList.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Tümünü Okundu")
                        }
                        OutlinedButton(
                            onClick = { confirmClear = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("Geçmişi Sil", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            if (displayList.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (state.showAllChanges) "Henüz kayıtlı değişiklik geçmişi yok." else "Okunmamış değişikliğiniz yok.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(displayList, key = { it.id.ifBlank { "${it.recordId}_${it.timestamp}" } }) { ch ->
                    ChangeCard(
                        change = ch,
                        darkTheme = darkTheme,
                        onMarkRead = { onMarkOneRead(ch.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChangeCard(
    change: ChangeItem,
    darkTheme: Boolean,
    onMarkRead: () -> Unit,
) {
    val oldBg = if (darkTheme) KysColors.FailBgDark else KysColors.FailBgLight
    val oldFg = if (darkTheme) KysColors.FailFgDark else KysColors.FailFgLight
    val newBg = if (darkTheme) KysColors.SuccessBgDark else KysColors.SuccessBgLight
    val newFg = if (darkTheme) KysColors.SuccessFgDark else KysColors.SuccessFgLight

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = change.program.ifBlank { "Başvuru #${change.recordId}" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (change.read) MaterialTheme.colorScheme.surfaceVariant else oldBg,
                    ) {
                        Text(
                            text = if (change.read) "OKUNDU" else "YENİ",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (change.read) MaterialTheme.colorScheme.onSurfaceVariant else oldFg,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = Formatters.formatTimestamp(change.timestamp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(10.dp))
            change.changes.forEach { diff ->
                Text(
                    text = diff.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = oldBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Eski: ${diff.oldValue.ifBlank { "(boş)" }}",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = oldFg,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = newBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Yeni: ${diff.newValue.ifBlank { "(boş)" }}",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = newFg,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            if (!change.read) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(onClick = onMarkRead) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Okundu")
                    }
                }
            }
        }
    }
}
