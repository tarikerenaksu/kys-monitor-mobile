package com.kysmonitor.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kysmonitor.app.data.local.KysRepository
import com.kysmonitor.app.data.model.ApplicationItem
import com.kysmonitor.app.data.model.CertificatesPayload
import com.kysmonitor.app.data.model.ChangeItem
import com.kysmonitor.app.data.model.CompetitionDetail
import com.kysmonitor.app.data.model.DownloadedCertificate
import com.kysmonitor.app.data.model.MonitorStats
import com.kysmonitor.app.data.parser.T3Classifier
import com.kysmonitor.app.data.prefs.ThemeMode
import com.kysmonitor.app.worker.ChangeCheckWorker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class KysTab(val label: String) {
    COMPETITIONS("Yarışmalar"),
    CERTIFICATES("Sertifikalar"),
    CHANGES("Değişiklik"),
    SETTINGS("Ayarlar"),
}

data class KysUiState(
    val isLoggedIn: Boolean = false,
    val email: String = "",
    val isLoggingIn: Boolean = false,
    val loginError: String? = null,

    val isSyncing: Boolean = false,
    val lastSyncUnix: Long = 0L,
    val lastError: String? = null,

    val selectedTab: KysTab = KysTab.COMPETITIONS,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val notificationsEnabled: Boolean = true,
    val syncIntervalMinutes: Int = 30,

    val applications: List<ApplicationItem> = emptyList(),
    val totalPrograms: Int = 0,
    val stats: MonitorStats = MonitorStats(),
    val searchQuery: String = "",
    val activeStatusFilter: String? = null,

    val selectedDetailId: String? = null,
    val detailLoading: Boolean = false,
    val detailRefreshing: Boolean = false,
    val detailError: String? = null,
    val detail: CompetitionDetail? = null,
    val selectedStageKey: String? = null,

    val certificates: CertificatesPayload = CertificatesPayload(),
    val showHiddenCertificates: Boolean = false,
    val certificateSearch: String = "",
    val downloadingCertificateId: String? = null,

    val changes: List<ChangeItem> = emptyList(),
    val showAllChanges: Boolean = false,
) {
    val unreadChangesCount: Int
        get() = changes.count { !it.read }
}

sealed interface UiEvent {
    data class Toast(val message: String, val isError: Boolean = false) : UiEvent
    data class CertificateReady(val cert: DownloadedCertificate) : UiEvent
}

class KysViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = KysRepository(application)

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<KysUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    init {
        val st = _uiState.value
        if (st.isLoggedIn) {
            ChangeCheckWorker.schedule(application, st.notificationsEnabled, st.syncIntervalMinutes)
            syncNow(silent = true)
        }
    }

    private fun loadInitialState(): KysUiState {
        val loggedIn = repo.prefs.hasCredentials()
        val apps = if (loggedIn) repo.loadApplications() else emptyList()
        val (programCount, stats) = T3Classifier.computeProgramStats(apps)
        val certs = if (loggedIn) repo.buildCertificates(apps) else CertificatesPayload()
        val changes = if (loggedIn) repo.loadChanges() else emptyList()

        return KysUiState(
            isLoggedIn = loggedIn,
            email = repo.prefs.email,
            lastSyncUnix = repo.prefs.lastCheckUnix,
            lastError = repo.prefs.lastError,
            themeMode = repo.prefs.themeMode,
            notificationsEnabled = repo.prefs.notificationsEnabled,
            syncIntervalMinutes = repo.prefs.syncIntervalMinutes,
            applications = apps,
            totalPrograms = programCount,
            stats = stats,
            certificates = certs,
            changes = changes,
        )
    }

    fun selectTab(tab: KysTab) {
        _uiState.update {
            it.copy(
                selectedTab = tab,
                selectedDetailId = if (tab != KysTab.COMPETITIONS) null else it.selectedDetailId,
            )
        }
    }

    fun login(email: String, password: String) {
        if (_uiState.value.isLoggingIn) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoggingIn = true, loginError = null) }
            try {
                val res = repo.loginAndSync(email.trim(), password)
                val (programCount, stats) = T3Classifier.computeProgramStats(res.applications)
                _uiState.update {
                    it.copy(
                        isLoggedIn = true,
                        email = email.trim(),
                        isLoggingIn = false,
                        loginError = null,
                        lastSyncUnix = res.checkedAtUnix,
                        lastError = null,
                        applications = res.applications,
                        totalPrograms = programCount,
                        stats = stats,
                        certificates = res.certificates,
                        changes = res.allChanges,
                        selectedTab = KysTab.COMPETITIONS,
                    )
                }
                ChangeCheckWorker.schedule(
                    getApplication(),
                    _uiState.value.notificationsEnabled,
                    _uiState.value.syncIntervalMinutes,
                )
                emitToast("Giriş başarılı: ${res.applications.size} başvuru yüklendi.")
            } catch (exc: Exception) {
                _uiState.update {
                    it.copy(
                        isLoggingIn = false,
                        loginError = exc.message ?: "Giriş yapılamadı.",
                    )
                }
            }
        }
    }

    fun syncNow(silent: Boolean = false) {
        if (!_uiState.value.isLoggedIn || _uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            try {
                val res = repo.syncNow()
                val (programCount, stats) = T3Classifier.computeProgramStats(res.applications)
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        lastSyncUnix = res.checkedAtUnix,
                        lastError = null,
                        applications = res.applications,
                        totalPrograms = programCount,
                        stats = stats,
                        certificates = res.certificates,
                        changes = res.allChanges,
                    )
                }
                if (!silent) {
                    val suffix = if (res.newChanges.isNotEmpty()) " • ${res.newChanges.size} yeni değişiklik!" else ""
                    emitToast("Güncellendi (${res.applications.size} başvuru)$suffix")
                }
            } catch (exc: Exception) {
                val msg = exc.message ?: "Senkronizasyon başarısız."
                repo.prefs.lastError = msg
                _uiState.update { it.copy(isSyncing = false, lastError = msg) }
                if (!silent) emitToast(msg, isError = true)
            }
        }
    }

    fun logout() {
        ChangeCheckWorker.schedule(getApplication(), enabled = false, intervalMinutes = 30)
        repo.logout()
        _uiState.update {
            KysUiState(
                themeMode = it.themeMode,
                notificationsEnabled = it.notificationsEnabled,
                syncIntervalMinutes = it.syncIntervalMinutes,
            )
        }
        emitToast("Oturum kapatıldı.")
    }

    // ---- Competitions & Detail ----

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleStatusFilter(statusKey: String) {
        _uiState.update {
            it.copy(activeStatusFilter = if (it.activeStatusFilter == statusKey) null else statusKey)
        }
    }

    fun openCompetitionDetail(recordId: String) {
        if (recordId.isBlank()) return
        _uiState.update {
            it.copy(
                selectedDetailId = recordId,
                detailLoading = true,
                detailError = null,
                detail = null,
                selectedStageKey = null,
            )
        }
        viewModelScope.launch {
            try {
                val detail = repo.getCompetitionDetail(recordId, forceRefresh = false)
                _uiState.update {
                    it.copy(
                        detailLoading = false,
                        detail = detail,
                        selectedStageKey = detail.currentStage.ifBlank { detail.stages.firstOrNull()?.key },
                    )
                }
            } catch (exc: Exception) {
                _uiState.update {
                    it.copy(detailLoading = false, detailError = exc.message ?: "Detay alınamadı.")
                }
            }
        }
    }

    fun closeCompetitionDetail() {
        _uiState.update { it.copy(selectedDetailId = null, detailError = null) }
    }

    fun selectDetailStage(stageKey: String) {
        _uiState.update { it.copy(selectedStageKey = stageKey) }
    }

    fun refreshCurrentCompetitionDetail() {
        val id = _uiState.value.selectedDetailId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(detailRefreshing = true) }
            try {
                val detail = repo.getCompetitionDetail(id, forceRefresh = true)
                _uiState.update {
                    it.copy(
                        detailRefreshing = false,
                        detail = detail,
                        selectedStageKey = it.selectedStageKey ?: detail.currentStage.ifBlank { detail.stages.firstOrNull()?.key },
                    )
                }
                emitToast("Yarışma detayı güncellendi.")
            } catch (exc: Exception) {
                _uiState.update { it.copy(detailRefreshing = false) }
                emitToast("Detay yenilenemedi: ${exc.message}", isError = true)
            }
        }
    }

    // ---- Certificates ----

    fun setShowHiddenCertificates(showHidden: Boolean) {
        _uiState.update { it.copy(showHiddenCertificates = showHidden) }
    }

    fun updateCertificateSearch(query: String) {
        _uiState.update { it.copy(certificateSearch = query) }
    }

    fun hideCertificate(hiddenId: String) {
        val certs = repo.hideCertificate(hiddenId)
        _uiState.update { it.copy(certificates = certs) }
        emitToast("Sertifika gizlendi.")
    }

    fun restoreCertificate(hiddenId: String) {
        val certs = repo.restoreCertificate(hiddenId)
        _uiState.update { it.copy(certificates = certs, showHiddenCertificates = false) }
        emitToast("Sertifika geri getirildi.")
    }

    fun downloadCertificate(certificateId: String) {
        if (_uiState.value.downloadingCertificateId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(downloadingCertificateId = certificateId) }
            try {
                val cert = repo.downloadCertificate(certificateId)
                _events.tryEmit(UiEvent.CertificateReady(cert))
            } catch (exc: Exception) {
                emitToast("Sertifika indirilemedi: ${exc.message}", isError = true)
            } finally {
                _uiState.update { it.copy(downloadingCertificateId = null) }
            }
        }
    }

    // ---- Changes ----

    fun setShowAllChanges(showAll: Boolean) {
        _uiState.update { it.copy(showAllChanges = showAll) }
    }

    fun markChangeRead(changeId: String) {
        val updated = repo.markChangeRead(changeId)
        _uiState.update { it.copy(changes = updated) }
        emitToast("Okundu olarak işaretlendi.")
    }

    fun markAllChangesRead() {
        val updated = repo.markAllChangesRead()
        _uiState.update { it.copy(changes = updated) }
        emitToast("Tüm değişiklikler okundu işaretlendi.")
    }

    fun clearChanges() {
        val updated = repo.clearChanges()
        _uiState.update { it.copy(changes = updated) }
        emitToast("Değişiklik geçmişi temizlendi.")
    }

    // ---- Preferences ----

    fun setThemeMode(mode: ThemeMode) {
        repo.prefs.themeMode = mode
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        repo.prefs.notificationsEnabled = enabled
        ChangeCheckWorker.schedule(getApplication(), enabled, _uiState.value.syncIntervalMinutes)
        _uiState.update { it.copy(notificationsEnabled = enabled) }
        emitToast(if (enabled) "Arka plan bildirimleri açıldı." else "Arka plan bildirimleri kapatıldı.")
    }

    fun setSyncIntervalMinutes(minutes: Int) {
        val safe = minutes.coerceIn(15, 360)
        repo.prefs.syncIntervalMinutes = safe
        if (_uiState.value.notificationsEnabled) {
            ChangeCheckWorker.schedule(getApplication(), true, safe)
        }
        _uiState.update { it.copy(syncIntervalMinutes = safe) }
        emitToast("Kontrol sıklığı $safe dakika olarak ayarlandı.")
    }

    fun sendTestNotification() {
        ChangeCheckWorker.showNotification(
            getApplication(),
            "KYS Monitor Bildirim Testi",
            "Arka plan değişiklik bildirimleri düzgün çalışıyor.",
        )
        emitToast("Test bildirimi gönderildi.")
    }

    private fun emitToast(message: String, isError: Boolean = false) {
        _events.tryEmit(UiEvent.Toast(message, isError))
    }
}
