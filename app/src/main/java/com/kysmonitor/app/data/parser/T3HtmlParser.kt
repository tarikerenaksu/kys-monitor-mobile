package com.kysmonitor.app.data.parser

import com.kysmonitor.app.data.model.CompetitionDetail
import com.kysmonitor.app.data.model.DetailEvaluation
import com.kysmonitor.app.data.model.DetailEvent
import com.kysmonitor.app.data.model.DetailStage

object T3HtmlParser {
    const val BASE_URL = "https://t3kys.com"

    private val namedEntities = listOf(
        "&nbsp;" to " ",
        "&amp;" to "&",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&#039;" to "'",
        "&#39;" to "'",
        "&#x27;" to "'",
        "&#X27;" to "'",
        "&apos;" to "'",
        "&rsquo;" to "'",
        "&lsquo;" to "'",
        "&rdquo;" to "\"",
        "&ldquo;" to "\"",
        "&ndash;" to "-",
        "&mdash;" to "-",
    )

    private val numericEntityRegex = Regex("&#(x[0-9a-fA-F]+|[0-9]+);")
    private val scriptStyleRegex = Regex("<(script|style)\\b[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
    private val tagRegex = Regex("<[^>]+>")
    private val wsRegex = Regex("\\s+")
    private val numericTokenRegex = Regex("\\d+(?:[.,]\\d+)?")

    fun cleanHtml(value: Any?, preserveNewlines: Boolean = false): String {
        if (value == null) return ""
        var text = tagRegex.replace(value.toString(), "")
        for ((entity, rep) in namedEntities) {
            if (text.contains(entity)) text = text.replace(entity, rep)
        }
        if (text.contains("&#")) {
            text = numericEntityRegex.replace(text) { m ->
                val raw = m.groupValues[1]
                val code = if (raw.startsWith("x", ignoreCase = true)) {
                    raw.substring(1).toIntOrNull(16)
                } else {
                    raw.toIntOrNull(10)
                }
                if (code != null && code in 1..0x10FFFF) {
                    String(Character.toChars(code))
                } else {
                    m.value
                }
            }
        }
        return if (!preserveNewlines) {
            wsRegex.replace(text, " ").trim()
        } else {
            text.split("\n")
                .map { wsRegex.replace(it, " ").trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
        }
    }

    fun stripHtmlText(value: Any?, preserveNewlines: Boolean = false): String {
        if (value == null) return ""
        val withoutBlocks = scriptStyleRegex.replace(value.toString(), "")
        return cleanHtml(withoutBlocks, preserveNewlines)
    }

    fun extractCsrf(html: String): String? {
        if (html.isEmpty()) return null
        val markers = listOf("name=\"csrfmiddlewaretoken\"", "name='csrfmiddlewaretoken'")
        for (marker in markers) {
            val pos = html.indexOf(marker)
            if (pos < 0) continue
            val tagStart = html.lastIndexOf('<', pos).takeIf { it >= 0 } ?: pos
            val tagEnd = html.indexOf('>', pos).takeIf { it >= 0 } ?: (pos + 256).coerceAtMost(html.length)
            val snippet = html.substring(tagStart, (tagEnd + 1).coerceAtMost(html.length))
            val m = Regex("""value\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(snippet)
            if (m != null) return m.groupValues[1]
        }
        return null
    }

    fun extractUrl(value: Any?, baseUrl: String = BASE_URL): String {
        if (value == null) return ""
        val text = value.toString().trim()
        if (text.isEmpty()) return ""
        if (text.startsWith("http://") || text.startsWith("https://")) return text

        val candidates = mutableListOf<String>()
        val attrRegex = Regex("""(?:href|src)\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        for (m in attrRegex.findAll(text)) {
            var url = m.groupValues[1].trim()
            if (url.startsWith("//")) url = "https:$url"
            else if (url.startsWith("/")) url = baseUrl + url
            if (url.startsWith("http://") || url.startsWith("https://")) {
                candidates.add(url)
            }
        }
        if (candidates.isEmpty()) return ""

        return candidates.maxBy { url ->
            val u = url.lowercase()
            var score = 0
            if (".pdf" in u) score += 100
            if ("certificate" in u || "sertifika" in u) score += 60
            if ("download" in u || "media" in u || "file" in u) score += 30
            if ("login" in u || "accounts/login" in u) score -= 100
            score
        }
    }

    // ---- Competition Detail HTML Parser ----

    private fun findAllPositions(text: String, marker: String): List<Int> {
        val out = mutableListOf<Int>()
        var pos = 0
        while (pos < text.length) {
            val found = text.indexOf(marker, pos)
            if (found < 0) break
            out.add(found)
            pos = found + marker.length
        }
        return out
    }

    private fun findClassAttrPos(fragment: String, classToken: String, startPos: Int = 0): Int {
        var pos = startPos
        while (true) {
            val p1 = fragment.indexOf("class=\"", pos)
            val p2 = fragment.indexOf("class='", pos)
            if (p1 < 0 && p2 < 0) return -1
            val (p, quote) = if (p1 < 0 || (p2 in 0 until p1)) p2 to '\'' else p1 to '"'
            val valStart = p + 7
            val valEnd = fragment.indexOf(quote, valStart)
            if (valEnd < 0) return -1
            if (fragment.substring(valStart, valEnd).contains(classToken)) return p
            pos = valEnd + 1
        }
    }

    private fun extractDivFromPos(html: String, divStart: Int): String {
        var pos = divStart
        var depth = 0
        while (pos < html.length) {
            val openPos = html.indexOf("<div", pos)
            val closePos = html.indexOf("</div", pos)
            if (closePos < 0) return ""
            if (openPos in 0 until closePos) {
                depth++
                val gt = html.indexOf('>', openPos)
                if (gt < 0) return ""
                pos = gt + 1
            } else {
                depth--
                val gt = html.indexOf('>', closePos)
                pos = if (gt >= 0) gt + 1 else closePos + 6
                if (depth == 0) return html.substring(divStart, pos)
            }
        }
        return ""
    }

    private fun extractDivById(html: String, elementId: String): String {
        if (elementId.isEmpty()) return ""
        val p1 = html.indexOf("id=\"$elementId\"")
        val p2 = html.indexOf("id='$elementId'")
        if (p1 < 0 && p2 < 0) return ""
        val idPos = if (p2 < 0 || (p1 in 0 until p2)) p1 else p2
        val divStart = html.lastIndexOf("<div", idPos)
        if (divStart < 0) return ""
        return extractDivFromPos(html, divStart)
    }

    private fun extractFirstDivClass(fragment: String, classToken: String): String {
        val p = findClassAttrPos(fragment, classToken)
        if (p < 0) return ""
        val divStart = fragment.lastIndexOf("<div", p)
        if (divStart < 0) return ""
        return extractDivFromPos(fragment, divStart)
    }

    private fun extractAllDivsByClass(fragment: String, classToken: String): List<String> {
        val out = mutableListOf<String>()
        var search = 0
        while (true) {
            val p = findClassAttrPos(fragment, classToken, search)
            if (p < 0) break
            val divStart = fragment.lastIndexOf("<div", p)
            if (divStart < 0) {
                search = p + 1
                continue
            }
            val block = extractDivFromPos(fragment, divStart)
            if (block.isEmpty()) break
            out.add(block)
            search = divStart + block.length
        }
        return out
    }

    private fun extractInnerTextAfter(fragment: String, marker: String): String {
        val p = fragment.indexOf(marker)
        if (p < 0) return ""
        val gt = fragment.indexOf('>', p)
        if (gt < 0) return ""
        val lt = fragment.indexOf('<', gt + 1)
        if (lt < 0) return ""
        return stripHtmlText(fragment.substring(gt + 1, lt))
    }

    private fun findTargetIds(block: String): List<String> {
        val regex = Regex("""data-bs-target\s*=\s*["']#?([^"']+)["']""", RegexOption.IGNORE_CASE)
        return regex.findAll(block).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.distinct().toList()
    }

    private fun findLastScore(text: String): String? {
        var search = 0
        var lastScore: String? = null
        while (true) {
            var p = text.indexOf("Puan :", search)
            if (p < 0) p = text.indexOf("Puan:", search)
            if (p < 0) break
            val tail = text.substring(p, (p + 600).coerceAtMost(text.length))
            val tok = numericTokenRegex.find(tail)?.value
            if (tok != null) lastScore = tok
            search = p + 5
        }
        return lastScore
    }

    private fun extractModalTitle(modalHtml: String): String {
        val p = findClassAttrPos(modalHtml, "modal-title")
        if (p < 0) return ""
        val gt = modalHtml.indexOf('>', p)
        if (gt < 0) return ""
        val lt = modalHtml.indexOf('<', gt + 1)
        if (lt < 0) return ""
        return stripHtmlText(modalHtml.substring(gt + 1, lt))
    }

    private fun extractModalScore(modalHtml: String): String? {
        val text = stripHtmlText(modalHtml)
        for (marker in listOf("Hakem Puanı", "Hakem Puani", "Puan :", "Puan:")) {
            val pos = text.indexOf(marker)
            if (pos >= 0) {
                val tail = text.substring(pos, (pos + 160).coerceAtMost(text.length))
                val tok = numericTokenRegex.find(tail)?.value
                if (tok != null) return tok
            }
        }
        return null
    }

    private fun findLabelText(fragment: String, labelPos: Int): String {
        val gt = fragment.indexOf('>', labelPos)
        if (gt < 0) return ""
        val tagStart = fragment.lastIndexOf('<', labelPos)
        if (tagStart < 0) return ""
        var tagEnd = fragment.indexOf(' ', tagStart + 1)
        if (tagEnd < 0 || tagEnd > gt) tagEnd = gt
        val tag = fragment.substring(tagStart + 1, tagEnd).trim()
        if (tag.isEmpty()) return ""
        val close = "</$tag>"
        val lt = fragment.indexOf(close, gt + 1)
        return if (lt < 0) stripHtmlText(fragment.substring(gt + 1)) else stripHtmlText(fragment.substring(gt + 1, lt))
    }

    private fun extractCardBody(section: String): String {
        val p = findClassAttrPos(section, "card-body")
        if (p < 0) return ""
        val gt = section.indexOf('>', p)
        if (gt < 0) return ""
        val tagStart = section.lastIndexOf('<', p)
        if (tagStart < 0) return ""
        var tagEnd = section.indexOf(' ', tagStart + 1)
        if (tagEnd < 0 || tagEnd > gt) tagEnd = gt
        val tag = section.substring(tagStart + 1, tagEnd).trim().ifEmpty { "div" }
        if (tag == "div") {
            val block = extractDivFromPos(section, tagStart)
            if (block.isNotEmpty()) return block
        }
        val close = "</$tag>"
        val e = section.indexOf(close, gt + 1)
        return if (e < 0) section.substring(gt + 1) else section.substring(gt + 1, e)
    }

    private fun parseModalEvaluations(modalHtml: String): List<DetailEvaluation> {
        val labels = mutableListOf<Int>()
        var pos = 0
        while (true) {
            val p = findClassAttrPos(modalHtml, "card-label", pos)
            if (p < 0) break
            labels.add(p)
            pos = p + 1
        }
        val out = mutableListOf<DetailEvaluation>()
        val seen = mutableSetOf<String>()
        for (i in labels.indices) {
            val p = labels[i]
            val label = findLabelText(modalHtml, p)
            if (label.isEmpty()) continue
            val low = label.lowercase()
            if ("geri bildirim" in low || "hakem not" in low) continue
            val secStart = modalHtml.indexOf('>', p) + 1
            val secEnd = if (i + 1 < labels.size) labels[i + 1] else modalHtml.length
            val section = modalHtml.substring(secStart, secEnd)
            val bodyHtml = extractCardBody(section)
            val bodyText = stripHtmlText(bodyHtml.ifEmpty { section })
            var score = numericTokenRegex.find(bodyText)?.value
            if (score == null && bodyHtml.isNotEmpty()) {
                val m = Regex("""value\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(bodyHtml)
                if (m != null) score = numericTokenRegex.find(m.groupValues[1])?.value
            }
            if (score == null) continue
            val key = "$label|$score"
            if (seen.add(key)) {
                out.add(DetailEvaluation(name = label, score = score))
            }
        }
        return out
    }

    private fun parseModalFeedback(modalHtml: String): List<String> {
        val out = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (card in extractAllDivsByClass(modalHtml, "card border-top-0")) {
            val p = findClassAttrPos(card, "card-label")
            val label = if (p >= 0) findLabelText(card, p) else ""
            if ("geri bildirim" !in label.lowercase()) continue
            val body = extractFirstDivClass(card, "card-body")
            if (body.isEmpty()) continue
            val note = stripHtmlText(
                body.replace("<br>", "\n", true)
                    .replace("<br/>", "\n", true)
                    .replace("<br />", "\n", true),
                preserveNewlines = true,
            ).replace(" ;", ";")
            if (note.isNotEmpty() && seen.add(note)) {
                out.add(note)
            }
        }
        return out
    }

    private fun stageKeyFromTitle(title: String): String {
        val upper = stripHtmlText(title).uppercase()
        if ("VIDEO" in upper || "VİDEO" in upper) return "VIDEO"
        if ("PROJE SUNUM" in upper && "HAKEM" in upper) return "PROJE_SUNUM"
        for (tok in listOf("DTR", "ÖTR", "OTR", "ÖDR", "ODR", "PDR", "KTR", "STR", "FTR", "PSR", "VTR", "MDR")) {
            if (tok in upper) {
                return when (tok) {
                    "OTR" -> "ÖTR"
                    "ODR" -> "ÖDR"
                    else -> tok
                }
            }
        }
        return "GENEL"
    }

    private val stageLabels = mapOf(
        "DTR" to "DTR",
        "ÖTR" to "ÖTR",
        "ÖDR" to "ÖDR",
        "PDR" to "PDR",
        "PROJE_SUNUM" to "Proje Sunum",
        "PSR" to "PSR",
        "FTR" to "FTR",
        "STR" to "STR",
        "VTR" to "VTR",
        "MDR" to "MDR",
        "KTR" to "KTR",
        "VIDEO" to "Video",
        "GENEL" to "Genel",
    )

    private fun genericStageKey(title: String): String {
        val key = stageKeyFromTitle(title)
        if (key != "GENEL") return key
        var compact = stripHtmlText(title).uppercase()
        for (tok in listOf(" HAKEM DEĞERLENDİRME DURUMU", " HAKEM DEGERLENDIRME DURUMU", " DURUMU")) {
            compact = compact.replace(tok, "")
        }
        compact = compact.replace("/", " ").trim()
        if (compact.isEmpty()) return "GENEL"
        val cleaned = compact.map { if (it.isLetterOrDigit() && it.code < 128) it else '_' }.joinToString("")
        return ("CUSTOM_$cleaned").replace(Regex("_+"), "_").take(80)
    }

    private fun stageLabelFromTitle(title: String): String {
        val key = stageKeyFromTitle(title)
        if (key != "GENEL") return stageLabels[key] ?: key
        var clean = stripHtmlText(title)
        for (suffix in listOf(" Hakem Değerlendirme Durumu", " Hakem Degerlendirme Durumu", " Durumu")) {
            if (clean.endsWith(suffix)) clean = clean.dropLast(suffix.length).trim()
        }
        if ("/" in clean) clean = clean.substringAfterLast("/").trim()
        return clean.ifEmpty { "Genel" }
    }

    fun parseCompetitionDetailHtml(
        html: String,
        recordId: String,
        fallbackProgram: String = "",
        sourceUrl: String = "",
        fetchedAtUnix: Long = System.currentTimeMillis() / 1000L,
    ): CompetitionDetail {
        val cleanProgram = cleanHtml(fallbackProgram)
        var title = cleanProgram
        val titlePos = findClassAttrPos(html, "text-dark-75 fw-bold")
        if (titlePos >= 0 && title.isEmpty()) {
            val gt = html.indexOf('>', titlePos)
            val lt = if (gt >= 0) html.indexOf('<', gt + 1) else -1
            if (gt >= 0 && lt >= 0) title = stripHtmlText(html.substring(gt + 1, lt))
        }

        var timelinePositions = findAllPositions(html, "class=\"timeline-item")
        if (timelinePositions.isEmpty()) timelinePositions = findAllPositions(html, "class='timeline-item")

        val events = mutableListOf<DetailEvent>()
        val seenEvents = mutableSetOf<Triple<String, String, String?>>()

        data class MutableStage(
            val key: String,
            val label: String,
            val title: String,
            var score: String?,
            var scoreDate: String,
            var evaluations: List<DetailEvaluation>,
            var notes: List<String>,
        )

        val scored = mutableListOf<MutableStage>()

        for (idx in timelinePositions.indices) {
            val pos = timelinePositions[idx]
            val end = if (idx + 1 < timelinePositions.size) timelinePositions[idx + 1] else (pos + 50000).coerceAtMost(html.length)
            val block = html.substring(pos, end)

            val evTitle = extractInnerTextAfter(block, "class=\"text-dark-75 fw-bold")
                .ifEmpty { extractInnerTextAfter(block, "class='text-dark-75 fw-bold") }
            val evDate = extractInnerTextAfter(block, "style=\"color:#9d9999\">")
                .ifEmpty { extractInnerTextAfter(block, "style='color:#9d9999'>") }
            val evScore = findLastScore(block)

            val sig = Triple(evTitle, evDate, evScore)
            if ((evTitle.isNotEmpty() || evDate.isNotEmpty() || evScore != null) && seenEvents.add(sig)) {
                events.add(DetailEvent(title = evTitle, date = evDate, score = evScore))
            }

            val targets = findTargetIds(block)
            val modalIds = (targets.filter { "kt_tab_pane_3_" in it } + targets.filter { "kt_tab_pane_2_" in it }).distinct()
            for (targetId in modalIds) {
                val modal = extractDivById(html, targetId)
                if (modal.isEmpty()) continue
                val modalTitle = extractModalTitle(modal)
                val modalScore = extractModalScore(modal) ?: evScore
                val evals = parseModalEvaluations(modal)
                val notes = parseModalFeedback(modal)
                if (modalScore == null && evals.isEmpty() && notes.isEmpty()) continue
                val srcTitle = modalTitle.ifEmpty { evTitle }
                scored.add(
                    MutableStage(
                        key = genericStageKey(srcTitle),
                        label = stageLabelFromTitle(srcTitle),
                        title = srcTitle,
                        score = modalScore,
                        scoreDate = evDate,
                        evaluations = evals,
                        notes = notes,
                    )
                )
            }
        }

        // Add scored timeline events without a matching modal
        for (ev in events) {
            if (ev.score == null) continue
            val key = genericStageKey(ev.title)
            if (scored.none { it.key == key }) {
                scored.add(
                    MutableStage(
                        key = key,
                        label = stageLabelFromTitle(ev.title),
                        title = ev.title,
                        score = ev.score,
                        scoreDate = ev.date,
                        evaluations = emptyList(),
                        notes = emptyList(),
                    )
                )
            }
        }

        // Deduplicate & merge stages by key, preserving richest data
        val merged = linkedMapOf<String, MutableStage>()
        for (st in scored) {
            val existing = merged[st.key]
            if (existing == null) {
                merged[st.key] = st
            } else {
                if (st.evaluations.size > existing.evaluations.size) existing.evaluations = st.evaluations
                if (st.notes.size > existing.notes.size) existing.notes = st.notes
                if (existing.score.isNullOrBlank() && !st.score.isNullOrBlank()) existing.score = st.score
                if (existing.scoreDate.isBlank() && st.scoreDate.isNotBlank()) existing.scoreDate = st.scoreDate
            }
        }

        val stages = merged.values.map {
            DetailStage(
                key = it.key,
                label = it.label,
                title = it.title,
                score = it.score,
                scoreDate = it.scoreDate,
                evaluations = it.evaluations,
                notes = it.notes,
            )
        }
        val first = stages.firstOrNull()

        return CompetitionDetail(
            recordId = recordId,
            program = cleanProgram,
            title = title.ifEmpty { cleanProgram },
            sourceUrl = sourceUrl,
            fetchedAt = fetchedAtUnix,
            currentStage = first?.key.orEmpty(),
            score = first?.score ?: findLastScore(html),
            scoreDate = first?.scoreDate.orEmpty(),
            scoreEvaluation = first?.title.orEmpty(),
            events = events,
            stages = stages,
            evaluations = first?.evaluations.orEmpty(),
            notes = first?.notes.orEmpty(),
        )
    }
}
