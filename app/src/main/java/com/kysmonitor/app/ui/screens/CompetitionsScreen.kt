package com.kysmonitor.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kysmonitor.app.data.model.ApplicationItem
import com.kysmonitor.app.data.model.CompetitionDetail
import com.kysmonitor.app.data.model.DetailStage
import com.kysmonitor.app.data.prefs.ThemeMode
import com.kysmonitor.app.ui.theme.statusPillColors
import com.kysmonitor.app.ui.viewmodel.KysUiState
import com.kysmonitor.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompetitionsScreen(
    state: KysUiState,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleStatusFilter: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onCloseDetail: () -> Unit,
    onSelectStage: (String) -> Unit,
    onRefreshDetail: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
) {
    if (state.selectedDetailId != null) {
        CompetitionDetailView(
            state = state,
            onBack = onCloseDetail,
            onSelectStage = onSelectStage,
            onRefreshDetail = onRefreshDetail,
            onOpenExternalUrl = onOpenExternalUrl,
        )
        return
    }

    val darkTheme = when (state.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val filteredApps = remember(state.applications, state.searchQuery, state.activeStatusFilter) {
        val normQuery = Formatters.normalizeTurkishSearch(state.searchQuery.trim())
        state.applications
            .filter { app ->
                (state.activeStatusFilter == null || app.statusKey == state.activeStatusFilter) &&
                    (normQuery.isEmpty() || Formatters.normalizeTurkishSearch(
                        "${app.program} ${app.applicantOrTeam} ${app.status} ${app.statusLabel} ${app.id}"
                    ).contains(normQuery))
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
                SummaryHeroCard(
                    state = state,
                    onRefresh = onRefresh,
                )
            }

            if (!state.lastError.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Son kontrol hatası: ${state.lastError}",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            item {
                StatusFilterRow(
                    state = state,
                    onToggleFilter = onToggleStatusFilter,
                )
            }

            item {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Yarışma, takım veya durum ara…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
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

            item {
                val filterSuffix = state.activeStatusFilter?.let { " • ${Formatters.statusTitle(it)}" } ?: ""
                Text(
                    text = "${filteredApps.size} kayıt$filterSuffix",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (filteredApps.isEmpty()) {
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
                                text = "Eşleşen başvuru bulunamadı.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(filteredApps, key = { it.id.ifBlank { "${it.program}_${it.createdAt}" } }) { app ->
                    ApplicationCard(
                        app = app,
                        darkTheme = darkTheme,
                        onClick = { onOpenDetail(app.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryHeroCard(
    state: KysUiState,
    onRefresh: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "BAŞVURU ÖZETİ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f),
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                ) {
                    Text(
                        text = if (state.isSyncing) "KONTROL EDİLİYOR" else if (state.notificationsEnabled) "HER ${state.syncIntervalMinutes} DK" else "MANUEL",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${state.applications.size} Başvuru · ${state.totalPrograms} Yarışma",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Son kontrol: ${if (state.lastSyncUnix > 0L) Formatters.formatTimestamp(state.lastSyncUnix) else "Henüz yapılmadı"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = state.email,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onRefresh,
                    enabled = !state.isSyncing,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (state.isSyncing) "Yenileniyor" else "Şimdi Kontrol Et",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusFilterRow(
    state: KysUiState,
    onToggleFilter: (String) -> Unit,
) {
    val stats = state.stats
    val chips = listOf(
        Triple("success", "Başarılı", stats.success),
        Triple("fail", "Başarısız", stats.fail),
        Triple("appeal", "İtiraz", stats.appeal),
        Triple("evaluation", "Değerlendirme", stats.evaluation),
        Triple("winner", "Kazanan", stats.winner),
        Triple("applied", "Başvuru Alındı", stats.applied),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { (key, label, count) ->
            FilterChip(
                selected = state.activeStatusFilter == key,
                onClick = { onToggleFilter(key) },
                label = { Text("$label ($count)", fontWeight = FontWeight.SemiBold) },
            )
        }
    }
}

@Composable
private fun ApplicationCard(
    app: ApplicationItem,
    darkTheme: Boolean,
    onClick: () -> Unit,
) {
    val (pillBg, pillFg) = statusPillColors(app.statusKey, darkTheme)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                Text(
                    text = app.program.ifBlank { "Yarışma" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (app.competitionYear != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = app.competitionYear.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = pillBg,
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Text(
                        text = "${app.statusIcon} ${app.statusLabel.ifBlank { Formatters.statusTitle(app.statusKey) }}",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = pillFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Detay ›",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = app.applicantOrTeam.ifBlank { "ID: ${app.id}" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = Formatters.formatDateString(app.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CompetitionDetailView(
    state: KysUiState,
    onBack: () -> Unit,
    onSelectStage: (String) -> Unit,
    onRefreshDetail: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Yarışmalar")
            }
            OutlinedButton(
                onClick = onRefreshDetail,
                enabled = !state.detailRefreshing && !state.detailLoading,
            ) {
                if (state.detailRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Yenileniyor…")
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Detayı Yenile")
                }
            }
        }

        when {
            state.detailLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text("Yarışma detayı yükleniyor…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            !state.detailError.isNullOrBlank() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Detay alınamadı: ${state.detailError}",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            state.detail != null -> {
                CompetitionDetailContent(
                    detail = state.detail,
                    selectedStageKey = state.selectedStageKey,
                    onSelectStage = onSelectStage,
                    onOpenExternalUrl = onOpenExternalUrl,
                )
            }
        }
    }
}

@Composable
private fun CompetitionDetailContent(
    detail: CompetitionDetail,
    selectedStageKey: String?,
    onSelectStage: (String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
) {
    val activeStage: DetailStage? = if (detail.stages.isNotEmpty()) {
        detail.stages.firstOrNull { it.key == selectedStageKey } ?: detail.stages.first()
    } else {
        null
    }

    val score = activeStage?.score ?: detail.score ?: "—"
    val scoreDate = activeStage?.scoreDate?.ifBlank { detail.scoreDate } ?: detail.scoreDate
    val evaluations = activeStage?.evaluations ?: detail.evaluations
    val notes = activeStage?.notes ?: detail.notes

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = detail.title.ifBlank { detail.program },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Son güncelleme: ${Formatters.formatTimestamp(detail.fetchedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "${activeStage?.label ?: "Hakem"} Puanı",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                if (scoreDate.isNotBlank()) {
                                    Text(
                                        text = scoreDate,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                            }
                            Text(
                                text = score,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    if (detail.stages.size > 1) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            detail.stages.forEach { st ->
                                val label = if (!st.score.isNullOrBlank()) "${st.label} · ${st.score}" else st.label
                                FilterChip(
                                    selected = st.key == activeStage?.key,
                                    onClick = { onSelectStage(st.key) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    if (detail.sourceUrl.startsWith("https://")) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onOpenExternalUrl(detail.sourceUrl) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Web Sayfasında Aç")
                        }
                    }
                }
            }
        }

        item {
            DetailSectionCard(title = "Yarışma Hareketleri (${detail.events.size})") {
                if (detail.events.isEmpty()) {
                    Text(
                        text = "Kayıtlı hareket bulunamadı.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    detail.events.forEachIndexed { idx, ev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 5.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (idx == 0) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline
                                    )
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ev.title.ifBlank { "Hareket" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (ev.date.isNotBlank()) {
                                    Text(
                                        text = ev.date,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!ev.score.isNullOrBlank()) {
                                    val matchingStage = detail.stages.firstOrNull { st ->
                                        ev.title.contains(st.key, ignoreCase = true) ||
                                            ev.title.contains(st.label, ignoreCase = true)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Surface(
                                        onClick = { matchingStage?.let { onSelectStage(it.key) } },
                                        enabled = matchingStage != null,
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = "Puan: ${ev.score}" + if (matchingStage != null) " ›" else "",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            DetailSectionCard(title = "Hakem Geri Bildirimleri (${notes.size})") {
                if (notes.isEmpty()) {
                    Text(
                        text = "Bu aşama için hakem geri bildirimi bulunmuyor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    notes.forEachIndexed { idx, note ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (notes.size > 1) {
                                    Text(
                                        text = "Geri Bildirim ${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                }
                                Text(text = note, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        item {
            DetailSectionCard(title = "Değerlendirme Kriterleri (${evaluations.size})") {
                if (evaluations.isEmpty()) {
                    Text(
                        text = "Bu aşama için kriter detayı bulunmuyor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    evaluations.forEach { ev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ev.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = ev.score,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
