package com.kysmonitor.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kysmonitor.app.data.model.CertificateItem
import com.kysmonitor.app.ui.viewmodel.KysUiState
import com.kysmonitor.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CertificatesScreen(
    state: KysUiState,
    onRefresh: () -> Unit,
    onToggleShowHidden: (Boolean) -> Unit,
    onSearchChange: (String) -> Unit,
    onDownload: (String) -> Unit,
    onHide: (String) -> Unit,
    onRestore: (String) -> Unit,
) {
    val activeList = if (state.showHiddenCertificates) state.certificates.hidden else state.certificates.visible
    val filtered = remember(activeList, state.certificateSearch) {
        val q = Formatters.normalizeTurkishSearch(state.certificateSearch.trim())
        activeList
            .filter { item ->
                q.isEmpty() || Formatters.normalizeTurkishSearch(
                    "${item.program} ${item.applicantOrTeam} ${item.statusLabel} ${item.competitionYear ?: ""} ${item.id}"
                ).contains(q)
            }
            .sortedByDescending { Formatters.parseDateMillis(it.createdAt) }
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !state.showHiddenCertificates,
                        onClick = { onToggleShowHidden(false) },
                        label = { Text("Görünür (${state.certificates.visible.size})") },
                    )
                    FilterChip(
                        selected = state.showHiddenCertificates,
                        onClick = { onToggleShowHidden(true) },
                        label = { Text("Gizlenenler (${state.certificates.hidden.size})") },
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = state.certificateSearch,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Sertifika veya yarışma ara…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.certificateSearch.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Temizle")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (filtered.isEmpty()) {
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
                                text = if (state.showHiddenCertificates) "Gizlenmiş sertifika yok." else "Görüntülenecek sertifika yok.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.hiddenId.ifBlank { it.id } }) { item ->
                    CertificateRowCard(
                        item = item,
                        isHiddenView = state.showHiddenCertificates,
                        isDownloading = state.downloadingCertificateId == item.certificateId,
                        onDownload = { onDownload(item.certificateId) },
                        onHide = { onHide(item.hiddenId) },
                        onRestore = { onRestore(item.hiddenId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CertificateRowCard(
    item: CertificateItem,
    isHiddenView: Boolean,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onHide: () -> Unit,
    onRestore: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "${item.competitionYear ?: "T3 KYS"} • ${Formatters.formatDateString(item.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.program.ifBlank { "Sertifika" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${item.applicantOrTeam.ifBlank { "Başvuru" }} • ${item.statusLabel.ifBlank { item.status }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onDownload,
                    enabled = !isDownloading,
                    modifier = Modifier.weight(1f),
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("İndiriliyor…")
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("İndir ve Aç")
                    }
                }
                OutlinedButton(
                    onClick = if (isHiddenView) onRestore else onHide,
                ) {
                    Icon(
                        if (isHiddenView) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(if (isHiddenView) "Geri Getir" else "Gizle")
                }
            }
        }
    }
}
