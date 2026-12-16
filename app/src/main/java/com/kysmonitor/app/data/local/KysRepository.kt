package com.kysmonitor.app.data.local

import android.content.Context
import com.kysmonitor.app.data.model.ApplicationItem
import com.kysmonitor.app.data.model.CertificateItem
import com.kysmonitor.app.data.model.CertificatesPayload
import com.kysmonitor.app.data.model.ChangeItem
import com.kysmonitor.app.data.model.CompetitionDetail
import com.kysmonitor.app.data.model.DownloadedCertificate
import com.kysmonitor.app.data.network.AuthExpiredException
import com.kysmonitor.app.data.network.T3DirectClient
import com.kysmonitor.app.data.parser.T3Classifier
import com.kysmonitor.app.data.parser.T3HtmlParser
import com.kysmonitor.app.data.parser.TrackedState
import com.kysmonitor.app.data.prefs.AppPreferences
import com.kysmonitor.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SyncResult(
    val applications: List<ApplicationItem>,
    val newChanges: List<ChangeItem>,
    val allChanges: List<ChangeItem>,
    val certificates: CertificatesPayload,
    val checkedAtUnix: Long,
)

class KysRepository(context: Context) {
    private val appContext = context.applicationContext
    private val storeDir = File(appContext.filesDir, "kys_data").apply { mkdirs() }
    val prefs = AppPreferences(appContext)
    private val client = T3DirectClient()
    private val syncMutex = Mutex()

    private fun readFileText(name: String): String? {
        val f = File(storeDir, name)
        return if (f.isFile) runCatching { f.readText(Charsets.UTF_8) }.getOrNull() else null
    }

    private fun writeFileAtomic(name: String, content: String) {
        val tmp = File(storeDir, "$name.tmp")
        val target = File(storeDir, name)
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun loadApplications(): List<ApplicationItem> {
        val text = readFileText(FILE_APPLICATIONS) ?: return emptyList()
        return runCatching { ApplicationItem.listFromJson(JSONArray(text)) }.getOrDefault(emptyList())
    }

    private fun saveApplications(items: List<ApplicationItem>) {
        val arr = JSONArray()
        for (a in items) {
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("program", a.program)
                    .put("created_at", a.createdAt)
                    .put("status", a.status)
                    .put("status_key", a.statusKey)
                    .put("status_icon", a.statusIcon)
                    .put("status_label", a.statusLabel)
                    .put("competition_year", a.competitionYear ?: JSONObject.NULL)
                    .put("is_eliminated", a.isEliminated ?: JSONObject.NULL)
                    .put("applicant_or_team", a.applicantOrTeam)
                    .put("movements", a.movements)
                    .put("certificate_url", a.certificateUrl)
            )
        }
        writeFileAtomic(FILE_APPLICATIONS, arr.toString())
    }

    private fun loadTrackedStates(): Map<String, TrackedState> {
        val text = readFileText(FILE_STATE) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(text)
            val map = linkedMapOf<String, TrackedState>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                obj.optJSONObject(k)?.let { map[k] = TrackedState.fromJson(it) }
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun saveTrackedStates(map: Map<String, TrackedState>) {
        val obj = JSONObject()
        for ((k, v) in map) obj.put(k, v.toJson())
        writeFileAtomic(FILE_STATE, obj.toString())
    }

    fun loadChanges(): List<ChangeItem> {
        val text = readFileText(FILE_CHANGES) ?: return emptyList()
        return runCatching { ChangeItem.listFromJson(JSONArray(text)) }.getOrDefault(emptyList())
    }

    private fun saveChanges(items: List<ChangeItem>) {
        val bounded = if (items.size > MAX_CHANGES) items.takeLast(MAX_CHANGES) else items
        val arr = JSONArray()
        for (ch in bounded) {
            val diffs = JSONArray()
            for (d in ch.changes) {
                diffs.put(
                    JSONObject()
                        .put("field", d.field)
                        .put("label", d.label)
                        .put("old", d.oldValue)
                        .put("new", d.newValue)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", ch.id)
                    .put("timestamp", ch.timestamp ?: JSONObject.NULL)
                    .put("read", ch.read)
                    .put("record_id", ch.recordId)
                    .put("program", ch.program)
                    .put("changes", diffs)
            )
        }
        writeFileAtomic(FILE_CHANGES, arr.toString())
    }

    private fun loadHiddenCertificateIds(): Set<String> {
        val text = readFileText(FILE_HIDDEN_CERTS) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(text)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun saveHiddenCertificateIds(ids: Set<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        writeFileAtomic(FILE_HIDDEN_CERTS, arr.toString())
    }

    fun buildCertificates(apps: List<ApplicationItem> = loadApplications()): CertificatesPayload {
        val hidden = loadHiddenCertificateIds()
        val visible = mutableListOf<CertificateItem>()
        val hiddenList = mutableListOf<CertificateItem>()

        for (app in apps) {
            if (T3HtmlParser.extractUrl(app.certificateUrl).isEmpty()) continue
            val key = app.id.ifBlank { "${app.program}|${app.createdAt}" }
            val item = CertificateItem(
                id = app.id,
                certificateId = app.id,
                hiddenId = key,
                program = app.program,
                status = app.status,
                statusKey = app.statusKey,
                statusLabel = app.statusLabel,
                competitionYear = app.competitionYear,
                createdAt = app.createdAt,
                applicantOrTeam = app.applicantOrTeam,
            )
            if (key in hidden) hiddenList.add(item) else visible.add(item)
        }

        visible.sortByDescending { Formatters.parseDateMillis(it.createdAt) }
        hiddenList.sortByDescending { Formatters.parseDateMillis(it.createdAt) }
        return CertificatesPayload(visible = visible, hidden = hiddenList)
    }

    fun hideCertificate(hiddenId: String): CertificatesPayload {
        val updated = loadHiddenCertificateIds() + hiddenId
        saveHiddenCertificateIds(updated)
        return buildCertificates()
    }

    fun restoreCertificate(hiddenId: String): CertificatesPayload {
        val updated = loadHiddenCertificateIds() - hiddenId
        saveHiddenCertificateIds(updated)
        return buildCertificates()
    }

    fun markChangeRead(changeId: String): List<ChangeItem> {
        val updated = loadChanges().map { if (it.id == changeId) it.copy(read = true) else it }
        saveChanges(updated)
        return updated
    }

    fun markAllChangesRead(): List<ChangeItem> {
        val updated = loadChanges().map { if (!it.read) it.copy(read = true) else it }
        saveChanges(updated)
        return updated
    }

    fun clearChanges(): List<ChangeItem> {
        File(storeDir, FILE_CHANGES).delete()
        return emptyList()
    }

    private fun detailFile(recordId: String): File {
        val safe = recordId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(storeDir, "detail_$safe.json")
    }

    private fun loadCachedDetail(recordId: String): CompetitionDetail? {
        val f = detailFile(recordId)
        if (!f.isFile) return null
        return runCatching { CompetitionDetail.fromJson(JSONObject(f.readText(Charsets.UTF_8))) }.getOrNull()
    }

    private fun saveCachedDetail(detail: CompetitionDetail) {
        val eventsArr = JSONArray()
        detail.events.forEach { e ->
            eventsArr.put(JSONObject().put("title", e.title).put("date", e.date).put("score", e.score ?: JSONObject.NULL))
        }
        val stagesArr = JSONArray()
        detail.stages.forEach { st ->
            val evs = JSONArray()
            st.evaluations.forEach { ev -> evs.put(JSONObject().put("name", ev.name).put("score", ev.score)) }
            val nts = JSONArray()
            st.notes.forEach { n -> nts.put(n) }
            stagesArr.put(
                JSONObject()
                    .put("key", st.key)
                    .put("label", st.label)
                    .put("title", st.title)
                    .put("score", st.score ?: JSONObject.NULL)
                    .put("score_date", st.scoreDate)
                    .put("evaluations", evs)
                    .put("notes", nts)
            )
        }
        val rootEvals = JSONArray()
        detail.evaluations.forEach { ev -> rootEvals.put(JSONObject().put("name", ev.name).put("score", ev.score)) }
        val rootNotes = JSONArray()
        detail.notes.forEach { n -> rootNotes.put(n) }

        val obj = JSONObject()
            .put("record_id", detail.recordId)
            .put("program", detail.program)
            .put("title", detail.title)
            .put("source_url", detail.sourceUrl)
            .put("fetched_at", detail.fetchedAt ?: JSONObject.NULL)
            .put("current_stage", detail.currentStage)
            .put("score", detail.score ?: JSONObject.NULL)
            .put("score_date", detail.scoreDate)
            .put("score_evaluation", detail.scoreEvaluation)
            .put("events", eventsArr)
            .put("stages", stagesArr)
            .put("evaluations", rootEvals)
            .put("notes", rootNotes)

        writeFileAtomic(detailFile(detail.recordId).name, obj.toString())
    }

    suspend fun loginAndSync(email: String, password: String): SyncResult = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            client.login(email, password)
            prefs.email = email
            prefs.password = password
            prefs.lastError = null
            performFetchAndDiffLocked()
        }
    }

    suspend fun syncNow(): SyncResult = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val email = prefs.email
            val password = prefs.password
            if (email.isBlank() || password.isBlank()) {
                throw IllegalStateException("Giriş bilgileri kayıtlı değil.")
            }
            try {
                if (!client.isLoggedIn) {
                    client.login(email, password)
                }
                performFetchAndDiffLocked()
            } catch (_: AuthExpiredException) {
                client.login(email, password)
                performFetchAndDiffLocked()
            }
        }
    }

    private suspend fun performFetchAndDiffLocked(): SyncResult {
        val rawRecords = client.fetchRawApplications()
        val previousStates = loadTrackedStates()
        val firstScan = previousStates.isEmpty()

        val currentStates = linkedMapOf<String, TrackedState>()
        val applications = mutableListOf<ApplicationItem>()
        val newChanges = mutableListOf<ChangeItem>()
        val nowUnix = System.currentTimeMillis() / 1000L

        for (raw in rawRecords) {
            val state = T3Classifier.makeState(raw)
            if (state.id.isEmpty()) continue
            currentStates[state.id] = state
            applications.add(T3Classifier.makeApplicationView(raw, state))

            val old = previousStates[state.id]
            if (!firstScan && old != null) {
                val diffs = T3Classifier.compareStates(old, state)
                if (diffs.isNotEmpty()) {
                    newChanges.add(
                        ChangeItem(
                            id = "${state.id}_${System.currentTimeMillis()}_${newChanges.size}",
                            timestamp = nowUnix,
                            read = false,
                            recordId = state.id,
                            program = state.program,
                            changes = diffs,
                        )
                    )
                }
            }
        }

        applications.sortByDescending { Formatters.parseDateMillis(it.createdAt) }
        saveTrackedStates(currentStates)
        saveApplications(applications)

        val allChanges = loadChanges().toMutableList()
        if (newChanges.isNotEmpty()) {
            allChanges.addAll(newChanges)
            saveChanges(allChanges)
        }

        prefs.lastCheckUnix = nowUnix
        prefs.lastError = null

        return SyncResult(
            applications = applications,
            newChanges = newChanges,
            allChanges = allChanges,
            certificates = buildCertificates(applications),
            checkedAtUnix = nowUnix,
        )
    }

    suspend fun getCompetitionDetail(recordId: String, forceRefresh: Boolean = false): CompetitionDetail =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                loadCachedDetail(recordId)?.let { return@withContext it }
            }
            val app = loadApplications().firstOrNull { it.id == recordId }
            val fallbackProgram = app?.program.orEmpty()
            val email = prefs.email
            val password = prefs.password
            val detail = try {
                if (!client.isLoggedIn) client.login(email, password)
                client.fetchCompetitionDetail(recordId, fallbackProgram)
            } catch (_: AuthExpiredException) {
                client.login(email, password)
                client.fetchCompetitionDetail(recordId, fallbackProgram)
            }
            saveCachedDetail(detail)
            detail
        }

    suspend fun downloadCertificate(certificateId: String): DownloadedCertificate = withContext(Dispatchers.IO) {
        val app = loadApplications().firstOrNull { it.id == certificateId }
            ?: throw IllegalStateException("Sertifika kaydı bulunamadı.")
        val suggestedName = listOf(app.applicantOrTeam, app.program, app.competitionYear?.toString().orEmpty(), app.id)
            .filter { it.isNotBlank() }
            .joinToString("_")
            .let { Formatters.normalizeTurkishSearch(it) }
        client.downloadCertificate(
            certificateUrl = app.certificateUrl,
            suggestedBaseName = suggestedName,
            email = prefs.email,
            password = prefs.password,
        )
    }

    fun logout() {
        client.clearSession()
        prefs.clearCredentials()
        prefs.lastCheckUnix = 0L
        prefs.lastError = null
        storeDir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        private const val FILE_APPLICATIONS = "applications.json"
        private const val FILE_STATE = "tracked_state.json"
        private const val FILE_CHANGES = "changes.json"
        private const val FILE_HIDDEN_CERTS = "hidden_certs.json"
        private const val MAX_CHANGES = 200
    }
}
