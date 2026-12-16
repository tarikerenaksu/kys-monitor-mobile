package com.kysmonitor.app.data.parser

import com.kysmonitor.app.data.model.ApplicationItem
import com.kysmonitor.app.data.model.FieldDiff
import com.kysmonitor.app.data.model.MonitorStats
import com.kysmonitor.app.util.Formatters
import org.json.JSONObject
import java.util.Calendar

data class ClassificationResult(
    val statusKey: String,
    val year: Int?,
    val icon: String,
    val label: String,
)

data class TrackedState(
    val id: String,
    val program: String,
    val status: String,
    val isEliminated: Boolean?,
    val certificateUrl: String,
    val formLink: String,
    val movements: String,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("program", program)
        .put("status", status)
        .put("is_eliminated", isEliminated ?: JSONObject.NULL)
        .put("certificate_url", certificateUrl)
        .put("form_link", formLink)
        .put("movements", movements)

    companion object {
        fun fromJson(obj: JSONObject): TrackedState = TrackedState(
            id = obj.optString("id", ""),
            program = obj.optString("program", ""),
            status = obj.optString("status", ""),
            isEliminated = if (obj.isNull("is_eliminated")) null else obj.optBoolean("is_eliminated"),
            certificateUrl = obj.optString("certificate_url", ""),
            formLink = obj.optString("form_link", ""),
            movements = obj.optString("movements", ""),
        )
    }
}

object T3Classifier {
    private val statusPriority = mapOf(
        "appeal" to 6,
        "winner" to 5,
        "success" to 4,
        "fail" to 3,
        "applied" to 2,
        "evaluation" to 1,
    )

    private val appealMarkers = listOf("itiraz", "appeal")
    private val winnerMarkers = listOf("kazanan", "winner", "derece", "sampiyon")
    private val failMarkers = listOf("elen", "elendi", "basarisiz", "failed", "reject", "reddedildi", "olumsuz")
    private val successMarkers = listOf("basarili", "finalist", "success")
    private val appliedMarkers = listOf(
        "basvuru alindi",
        "basvurunuz alindi",
        "basvurunuz alinmistir",
        "basvuru alinmistir",
        "basvuru onaylandi",
        "application received",
        "received application",
    )

    private val yearRegex = Regex("(?<!\\d)(20\\d{2})(?!\\d)")

    fun extractYear(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        return yearRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun hasAny(text: String, markers: List<String>): Boolean = markers.any { it in text }

    fun classify(
        program: String?,
        status: String?,
        movements: String? = "",
        isEliminated: Boolean? = null,
        currentYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    ): ClassificationResult {
        val year = extractYear(program) ?: extractYear(movements)
        val cleanStatus = T3HtmlParser.cleanHtml(status)
        val normStatus = Formatters.normalizeTurkishSearch(cleanStatus)
        val normMovements = Formatters.normalizeTurkishSearch(T3HtmlParser.cleanHtml(movements))

        if (hasAny(normStatus, appealMarkers)) return ClassificationResult("appeal", year, "⚖", cleanStatus.ifEmpty { "İtiraz" })
        if (hasAny(normStatus, winnerMarkers)) return ClassificationResult("winner", year, "🏆", cleanStatus.ifEmpty { "Kazanan" })
        if (hasAny(normStatus, failMarkers)) return ClassificationResult("fail", year, "✕", cleanStatus.ifEmpty { "Başarısız" })
        if (hasAny(normStatus, successMarkers)) return ClassificationResult("success", year, "✓", cleanStatus.ifEmpty { "Başarılı" })
        if (hasAny(normStatus, appliedMarkers)) return ClassificationResult("applied", year, "🎫", cleanStatus.ifEmpty { "BAŞVURU ALINDI" })

        if (isEliminated == true) return ClassificationResult("fail", year, "✕", cleanStatus.ifEmpty { "Elendi" })

        if (hasAny(normMovements, appealMarkers)) return ClassificationResult("appeal", year, "⚖", cleanStatus.ifEmpty { "İtiraz" })
        if (hasAny(normMovements, winnerMarkers)) return ClassificationResult("winner", year, "🏆", cleanStatus.ifEmpty { "Kazanan" })
        if (hasAny(normMovements, failMarkers)) return ClassificationResult("fail", year, "✕", cleanStatus.ifEmpty { "Başarısız" })
        if (hasAny(normMovements, successMarkers)) return ClassificationResult("success", year, "✓", cleanStatus.ifEmpty { "Başarılı" })
        if (hasAny(normMovements, appliedMarkers)) return ClassificationResult("applied", year, "🎫", cleanStatus.ifEmpty { "BAŞVURU ALINDI" })

        if (year != null && currentYear >= 2024 && year < currentYear) {
            return ClassificationResult("fail", year, "✕", cleanStatus.ifEmpty { "Başarısız" })
        }
        return ClassificationResult("evaluation", year, "⌛", cleanStatus.ifEmpty { "Değerlendirme" })
    }

    fun makeState(rawRecord: JSONObject): TrackedState = TrackedState(
        id = rawRecord.opt("id")?.toString()?.trim().orEmpty(),
        program = T3HtmlParser.cleanHtml(rawRecord.opt("program")),
        status = T3HtmlParser.cleanHtml(rawRecord.opt("status")),
        isEliminated = if (rawRecord.isNull("is_eliminated")) null else rawRecord.optBoolean("is_eliminated"),
        certificateUrl = T3HtmlParser.extractUrl(rawRecord.opt("certificate_url")),
        formLink = T3HtmlParser.cleanHtml(rawRecord.opt("form_link")),
        movements = T3HtmlParser.cleanHtml(rawRecord.opt("movements")),
    )

    fun makeApplicationView(
        rawRecord: JSONObject,
        state: TrackedState = makeState(rawRecord),
        currentYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    ): ApplicationItem {
        val cls = classify(
            program = state.program,
            status = state.status,
            movements = state.movements,
            isEliminated = state.isEliminated,
            currentYear = currentYear,
        )
        return ApplicationItem(
            id = state.id,
            program = state.program,
            createdAt = T3HtmlParser.cleanHtml(rawRecord.opt("created_at")),
            status = state.status,
            statusKey = cls.statusKey,
            statusIcon = cls.icon,
            statusLabel = cls.label,
            competitionYear = cls.year,
            isEliminated = state.isEliminated,
            applicantOrTeam = T3HtmlParser.cleanHtml(rawRecord.opt("applicant_or_team")),
            movements = state.movements,
            certificateUrl = state.certificateUrl,
        )
    }

    fun compareStates(old: TrackedState, current: TrackedState): List<FieldDiff> {
        val diffs = mutableListOf<FieldDiff>()
        if (old.status != current.status) {
            diffs.add(FieldDiff("status", "Durum", old.status, current.status))
        }
        if (old.isEliminated != current.isEliminated) {
            diffs.add(
                FieldDiff(
                    "is_eliminated",
                    "Eliminasyon durumu",
                    old.isEliminated?.toString().orEmpty(),
                    current.isEliminated?.toString().orEmpty(),
                )
            )
        }
        if (old.certificateUrl != current.certificateUrl) {
            diffs.add(FieldDiff("certificate_url", "Sertifika", old.certificateUrl, current.certificateUrl))
        }
        if (old.formLink != current.formLink) {
            diffs.add(FieldDiff("form_link", "Form", old.formLink, current.formLink))
        }
        if (old.movements != current.movements) {
            diffs.add(FieldDiff("movements", "Başvuru hareketleri", old.movements, current.movements))
        }
        return diffs
    }

    fun computeProgramStats(applications: List<ApplicationItem>): Pair<Int, MonitorStats> {
        val byProgram = linkedMapOf<String, String>()
        for (app in applications) {
            if (app.program.isBlank()) continue
            val prev = byProgram[app.program]
            if (prev == null || (statusPriority[app.statusKey] ?: 1) >= (statusPriority[prev] ?: 1)) {
                byProgram[app.program] = app.statusKey
            }
        }
        var success = 0
        var fail = 0
        var appeal = 0
        var evaluation = 0
        var winner = 0
        var applied = 0
        for (key in byProgram.values) {
            when (key) {
                "success" -> success++
                "fail" -> fail++
                "appeal" -> appeal++
                "evaluation" -> evaluation++
                "winner" -> winner++
                "applied" -> applied++
            }
        }
        return byProgram.size to MonitorStats(
            success = success,
            fail = fail,
            appeal = appeal,
            evaluation = evaluation,
            winner = winner,
            applied = applied,
        )
    }
}
