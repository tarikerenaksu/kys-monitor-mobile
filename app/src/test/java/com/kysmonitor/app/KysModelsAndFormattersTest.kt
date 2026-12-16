package com.kysmonitor.app

import com.kysmonitor.app.data.parser.T3Classifier
import com.kysmonitor.app.data.parser.T3HtmlParser
import com.kysmonitor.app.util.Formatters
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KysModelsAndFormattersTest {

    @Test
    fun htmlParser_extractsCsrfBothOrdersAndCleansEntities() {
        val h1 = """<input type="hidden" name="csrfmiddlewaretoken" value="abc123">"""
        val h2 = """<input value='xyz789' name='csrfmiddlewaretoken'>"""
        assertEquals("abc123", T3HtmlParser.extractCsrf(h1))
        assertEquals("xyz789", T3HtmlParser.extractCsrf(h2))
        assertEquals("Merhaba & 'KYS' A", T3HtmlParser.cleanHtml("<b>Merhaba&nbsp;&amp;&nbsp;&#039;KYS&#39; &#65;</b>"))
    }

    @Test
    fun htmlParser_prefersPdfOverLoginUrl() {
        val html = """<a href="/en/accounts/login/">Login</a><a href="/media/cert_55.pdf">PDF</a>"""
        assertEquals("https://t3kys.com/media/cert_55.pdf", T3HtmlParser.extractUrl(html))
    }

    @Test
    fun htmlParser_parsesMultiStageCompetitionDetail() {
        val html = """
            <div class="timeline-item">
              <span class="text-dark-75 fw-bold">KTR Hakem Değerlendirme Durumu</span>
              <span style="color:#9d9999">12.06.2026</span>
              <div>Puan : 88.5</div>
              <button data-bs-target="#kt_tab_pane_3_101">Hakem Formu</button>
            </div>
            <div class="timeline-item">
              <span class="text-dark-75 fw-bold">ÖTR Hakem Değerlendirme Durumu</span>
              <span style="color:#9d9999">10.04.2026</span>
              <div>Puan : 82</div>
              <button data-bs-target="#kt_tab_pane_3_100">Hakem Formu</button>
            </div>
            <div id="kt_tab_pane_3_101" class="modal">
              <h5 class="modal-title">KTR Hakem Değerlendirme Durumu</h5>
              <div>Hakem Puanı: 88.5</div>
              <div class="card border-top-0">
                <div class="card-label">Teknik Tasarım</div>
                <div class="card-body">45</div>
              </div>
              <div class="card border-top-0">
                <div class="card-label">Hakem Geri Bildirim</div>
                <div class="card-body">İyi çalışma.<br/>Testleri artırın.</div>
              </div>
            </div>
            <div id="kt_tab_pane_3_100" class="modal">
              <h5 class="modal-title">ÖTR Hakem Değerlendirme Durumu</h5>
              <div>Hakem Puanı: 82</div>
            </div>
        """.trimIndent()

        val detail = T3HtmlParser.parseCompetitionDetailHtml(
            html = html,
            recordId = "5377502",
            fallbackProgram = "2026 İHA Yarışması",
            sourceUrl = "https://t3kys.com/tr/mainpage/applications/evaluations/5377502/",
            fetchedAtUnix = 1790000000L,
        )
        assertEquals("KTR", detail.currentStage)
        assertEquals("88.5", detail.score)
        assertEquals(2, detail.stages.size)
        assertEquals(2, detail.events.size)
        assertEquals("Teknik Tasarım", detail.evaluations[0].name)
        assertEquals("45", detail.evaluations[0].score)
        assertEquals("İyi çalışma.\nTestleri artırın.", detail.notes[0])
    }

    @Test
    fun classifier_handlesAppealEliminationAndYearsAccurately() {
        // Real T3 status: "Başarısız/ İtiraz Durumu" -> appeal takes precedence
        val appeal = T3Classifier.classify(
            "2026 Sıfır Atık Yarışması",
            "2026 Ön Değerlendirme Başarısız/ İtiraz Durumu",
            currentYear = 2026,
        )
        assertEquals("appeal", appeal.statusKey)
        assertEquals(2026, appeal.year)

        // Eliminated after prior success in movements -> fail
        val elim = T3Classifier.classify(
            "2026 Roket Yarışması",
            "Elendi",
            "ÖTR Başarılı; KTR Başarısız",
            isEliminated = true,
            currentYear = 2026,
        )
        assertEquals("fail", elim.statusKey)

        // Past year unresolved -> fail
        val past = T3Classifier.classify("2024 İHA", "Final Değerlendirme", currentYear = 2026)
        assertEquals("fail", past.statusKey)

        // Embedded digits ignored for year extraction
        assertNull(T3Classifier.extractYear("ID 2026991"))
    }

    @Test
    fun classifier_diffsStateChanges() {
        val old = T3Classifier.makeState(
            JSONObject("""{"id":1,"program":"2026 İHA","status":"Değerlendirme","is_eliminated":false}""")
        )
        val cur = T3Classifier.makeState(
            JSONObject("""{"id":1,"program":"2026 İHA","status":"Finalist","is_eliminated":false}""")
        )
        val diffs = T3Classifier.compareStates(old, cur)
        assertEquals(1, diffs.size)
        assertEquals("status", diffs[0].field)
        assertEquals("Değerlendirme", diffs[0].oldValue)
        assertEquals("Finalist", diffs[0].newValue)
    }

    @Test
    fun formatters_parseTurkishDatesAndNormalizeSearch() {
        val tr = Formatters.parseDateMillis("15.03.2026 14:30:00")
        val iso = Formatters.parseDateMillis("2026-03-15T14:30:00")
        assertTrue(tr > 0L)
        assertEquals(tr, iso)
        assertEquals("itu sampiyonluk ogrenci", Formatters.normalizeTurkishSearch("İTÜ Şampiyonluk Öğrenci"))
    }
}
