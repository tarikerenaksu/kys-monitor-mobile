package com.kysmonitor.app.data.model

import org.json.JSONArray
import org.json.JSONObject

data class MonitorStats(
    val success: Int = 0,
    val fail: Int = 0,
    val appeal: Int = 0,
    val evaluation: Int = 0,
    val winner: Int = 0,
    val applied: Int = 0,
)

data class ApplicationItem(
    val id: String,
    val program: String,
    val createdAt: String,
    val status: String,
    val statusKey: String,
    val statusIcon: String,
    val statusLabel: String,
    val competitionYear: Int?,
    val isEliminated: Boolean?,
    val applicantOrTeam: String,
    val movements: String,
    val certificateUrl: String,
) {
    companion object {
        fun fromJson(obj: JSONObject): ApplicationItem = ApplicationItem(
            id = obj.optString("id", ""),
            program = obj.optString("program", ""),
            createdAt = obj.optString("created_at", ""),
            status = obj.optString("status", ""),
            statusKey = obj.optString("status_key", "evaluation"),
            statusIcon = obj.optString("status_icon", "⌛"),
            statusLabel = obj.optString("status_label", obj.optString("status", "")),
            competitionYear = obj.optIntOrNull("competition_year"),
            isEliminated = if (obj.isNull("is_eliminated")) null else obj.optBoolean("is_eliminated"),
            applicantOrTeam = obj.optString("applicant_or_team", ""),
            movements = obj.optString("movements", ""),
            certificateUrl = obj.optString("certificate_url", ""),
        )

        fun listFromJson(arr: JSONArray): List<ApplicationItem> = buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(fromJson(it)) }
            }
        }
    }
}

data class FieldDiff(
    val field: String,
    val label: String,
    val oldValue: String,
    val newValue: String,
) {
    companion object {
        fun fromJson(obj: JSONObject): FieldDiff = FieldDiff(
            field = obj.optString("field", ""),
            label = obj.optString("label", ""),
            oldValue = if (obj.isNull("old")) "" else obj.optString("old", ""),
            newValue = if (obj.isNull("new")) "" else obj.optString("new", ""),
        )
    }
}

data class ChangeItem(
    val id: String,
    val timestamp: Long?,
    val read: Boolean,
    val recordId: String,
    val program: String,
    val changes: List<FieldDiff>,
) {
    companion object {
        fun fromJson(obj: JSONObject): ChangeItem {
            val diffsArr = obj.optJSONArray("changes") ?: JSONArray()
            val diffs = buildList {
                for (i in 0 until diffsArr.length()) {
                    diffsArr.optJSONObject(i)?.let { add(FieldDiff.fromJson(it)) }
                }
            }
            return ChangeItem(
                id = obj.optString("id", ""),
                timestamp = obj.optLongOrNull("timestamp"),
                read = obj.optBoolean("read", false),
                recordId = obj.optString("record_id", ""),
                program = obj.optString("program", ""),
                changes = diffs,
            )
        }

        fun listFromJson(arr: JSONArray): List<ChangeItem> = buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(fromJson(it)) }
            }
        }
    }
}

data class CertificateItem(
    val id: String,
    val certificateId: String,
    val hiddenId: String,
    val program: String,
    val status: String,
    val statusKey: String,
    val statusLabel: String,
    val competitionYear: Int?,
    val createdAt: String,
    val applicantOrTeam: String,
)

data class CertificatesPayload(
    val visible: List<CertificateItem> = emptyList(),
    val hidden: List<CertificateItem> = emptyList(),
)

data class DetailEvent(
    val title: String,
    val date: String,
    val score: String?,
)

data class DetailEvaluation(
    val name: String,
    val score: String,
)

data class DetailStage(
    val key: String,
    val label: String,
    val title: String,
    val score: String?,
    val scoreDate: String,
    val evaluations: List<DetailEvaluation>,
    val notes: List<String>,
)

data class CompetitionDetail(
    val recordId: String,
    val program: String,
    val title: String,
    val sourceUrl: String,
    val fetchedAt: Long?,
    val currentStage: String,
    val score: String?,
    val scoreDate: String,
    val scoreEvaluation: String,
    val events: List<DetailEvent>,
    val stages: List<DetailStage>,
    val evaluations: List<DetailEvaluation>,
    val notes: List<String>,
) {
    companion object {
        private fun parseEvents(arr: JSONArray?): List<DetailEvent> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { e ->
                        add(
                            DetailEvent(
                                title = e.optString("title", ""),
                                date = e.optString("date", ""),
                                score = e.optStringOrNull("score"),
                            )
                        )
                    }
                }
            }
        }

        private fun parseEvaluations(arr: JSONArray?): List<DetailEvaluation> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { ev ->
                        add(
                            DetailEvaluation(
                                name = ev.optString("name", "Kriter"),
                                score = ev.optString("score", "—"),
                            )
                        )
                    }
                }
            }
        }

        private fun parseStrings(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "").trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }

        fun fromJson(obj: JSONObject): CompetitionDetail {
            val stagesArr = obj.optJSONArray("stages")
            val stages = buildList {
                if (stagesArr != null) {
                    for (i in 0 until stagesArr.length()) {
                        stagesArr.optJSONObject(i)?.let { st ->
                            add(
                                DetailStage(
                                    key = st.optString("key", ""),
                                    label = st.optString("label", st.optString("key", "Aşama")),
                                    title = st.optString("title", ""),
                                    score = st.optStringOrNull("score"),
                                    scoreDate = st.optString("score_date", ""),
                                    evaluations = parseEvaluations(st.optJSONArray("evaluations")),
                                    notes = parseStrings(st.optJSONArray("notes")),
                                )
                            )
                        }
                    }
                }
            }
            return CompetitionDetail(
                recordId = obj.optString("record_id", ""),
                program = obj.optString("program", ""),
                title = obj.optString("title", ""),
                sourceUrl = obj.optString("source_url", ""),
                fetchedAt = obj.optLongOrNull("fetched_at"),
                currentStage = obj.optString("current_stage", ""),
                score = obj.optStringOrNull("score"),
                scoreDate = obj.optString("score_date", ""),
                scoreEvaluation = obj.optString("score_evaluation", ""),
                events = parseEvents(obj.optJSONArray("events")),
                stages = stages,
                evaluations = parseEvaluations(obj.optJSONArray("evaluations")),
                notes = parseStrings(obj.optJSONArray("notes")),
            )
        }
    }
}

data class DownloadedCertificate(
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String,
)

private fun JSONObject.optLongOrNull(key: String): Long? {
    if (isNull(key) || !has(key)) return null
    val v = optLong(key, Long.MIN_VALUE)
    return if (v == Long.MIN_VALUE) null else v
}

private fun JSONObject.optIntOrNull(key: String): Int? {
    if (isNull(key) || !has(key)) return null
    val v = optInt(key, Int.MIN_VALUE)
    return if (v == Int.MIN_VALUE) null else v
}

private fun JSONObject.optStringOrNull(key: String): String? {
    if (isNull(key) || !has(key)) return null
    val s = optString(key, "").trim()
    return s.ifEmpty { null }
}
