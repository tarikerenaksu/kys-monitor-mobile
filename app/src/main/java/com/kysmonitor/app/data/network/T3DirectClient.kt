package com.kysmonitor.app.data.network

import com.kysmonitor.app.data.model.CompetitionDetail
import com.kysmonitor.app.data.model.DownloadedCertificate
import com.kysmonitor.app.data.parser.T3HtmlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class AuthExpiredException(message: String) : IOException(message)

private class MemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableMap<String, Cookie>>()

    fun clear() = store.clear()

    fun hasCookie(name: String): Boolean =
        store.values.any { map -> map[name]?.value?.isNotEmpty() == true }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val map = store.getOrPut(url.host) { ConcurrentHashMap() }
        for (c in cookies) {
            map[c.name] = c
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val result = mutableListOf<Cookie>()
        for ((host, map) in store) {
            if (url.host == host || url.host.endsWith(".$host")) {
                for (c in map.values) {
                    if (c.expiresAt >= now) result.add(c)
                }
            }
        }
        return result
    }
}

class T3DirectClient {
    companion object {
        const val BASE_URL = "https://t3kys.com"
        private const val T3_URL = "$BASE_URL/tr/applications/"
        private const val LOGIN_URL = "$BASE_URL/en/accounts/login/?next=/en/"
        private const val APPLICATIONS_API =
            "$BASE_URL/tr/mainpage/table-api/my-applications/v2/?format=datatables"
        private const val PAGE_SIZE = 25
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }

    private val cookieJar = MemoryCookieJar()

    private val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val noRedirectClient = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    @Volatile
    var isLoggedIn: Boolean = false
        private set

    fun clearSession() {
        cookieJar.clear()
        isLoggedIn = false
    }

    private fun baseRequest(url: String): Request.Builder = Request.Builder()
        .url(url)
        .header("User-Agent", USER_AGENT)
        .header("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.8")

    private fun isWafBlocked(code: Int, bodyPreview: String): Boolean {
        if (code != 202 && code != 403) return false
        val low = bodyPreview.lowercase()
        return "challenge.js" in low || "awswaf" in low || "aws-waf-token" in low
    }

    suspend fun login(email: String, password: String) = withContext(Dispatchers.IO) {
        if (email.isBlank() || password.isBlank()) {
            throw IOException("Kullanıcı adı/e-posta ve parola gerekli.")
        }
        clearSession()

        // 1) GET login page for CSRF token + initial cookies
        val getReq = baseRequest(LOGIN_URL)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .get()
            .build()

        val html = client.newCall(getReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (isWafBlocked(resp.code, body)) {
                throw IOException("Sunucu WAF doğrulaması döndürdü. Lütfen biraz sonra tekrar deneyin.")
            }
            if (!resp.isSuccessful) {
                throw IOException("Giriş sayfası alınamadı (HTTP ${resp.code}).")
            }
            body
        }

        val csrf = T3HtmlParser.extractCsrf(html)
            ?: throw IOException("Giriş güvenlik belirteci (CSRF) bulunamadı.")

        // 2) POST credentials
        val form = FormBody.Builder()
            .add("csrfmiddlewaretoken", csrf)
            .add("login", email.trim())
            .add("password", password)
            .build()

        val postReq = baseRequest(LOGIN_URL)
            .header("Referer", LOGIN_URL)
            .header("Origin", BASE_URL)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .post(form)
            .build()

        noRedirectClient.newCall(postReq).execute().use { resp ->
            if (resp.code == 202 || resp.code == 403) {
                throw IOException("Giriş isteği reddedildi (HTTP ${resp.code}).")
            }
            if (resp.code !in listOf(200, 301, 302, 303)) {
                throw IOException("Giriş başarısız (HTTP ${resp.code}).")
            }
        }

        if (!cookieJar.hasCookie("sessionid")) {
            throw IOException("Giriş başarısız. E-posta/kullanıcı adı veya parolanızı kontrol edin.")
        }
        isLoggedIn = true
    }

    suspend fun fetchRawApplications(): List<JSONObject> = withContext(Dispatchers.IO) {
        if (!isLoggedIn) throw AuthExpiredException("Aktif oturum yok.")
        val rows = mutableListOf<JSONObject>()
        val seenIds = mutableSetOf<String>()
        var start = 0
        var draw = 1

        while (draw <= 50) {
            val url = "$APPLICATIONS_API&draw=$draw&start=$start&length=$PAGE_SIZE&search="
            val req = baseRequest(url)
                .header("Referer", T3_URL)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/plain, */*")
                .get()
                .build()

            val body = client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (isWafBlocked(resp.code, text)) {
                    throw IOException("Başvuru API'sinde WAF engeli.")
                }
                if (resp.code == 401 || resp.code == 403) {
                    isLoggedIn = false
                    throw AuthExpiredException("Oturum süresi doldu (HTTP ${resp.code}).")
                }
                if (!resp.isSuccessful) {
                    throw IOException("Başvurular alınamadı (HTTP ${resp.code}).")
                }
                text
            }

            val json = try {
                JSONObject(body)
            } catch (_: Exception) {
                isLoggedIn = false
                throw AuthExpiredException("Oturum yenilenmesi gerekiyor.")
            }
            val dataArr = json.optJSONArray("data")
                ?: throw IOException("API yanıtında başvuru listesi bulunamadı.")
            val pageCount = dataArr.length()
            val total = json.optInt("recordsFiltered", json.optInt("recordsTotal", rows.size + pageCount))

            var added = 0
            for (i in 0 until pageCount) {
                val rec = dataArr.optJSONObject(i) ?: continue
                val id = rec.opt("id")?.toString()?.trim().orEmpty()
                if (id.isEmpty() || !seenIds.add(id)) continue
                rows.add(rec)
                added++
            }

            if (pageCount == 0 || rows.size >= total || pageCount < PAGE_SIZE || added == 0) {
                break
            }
            start += pageCount
            draw++
        }
        rows
    }

    suspend fun fetchCompetitionDetail(recordId: String, fallbackProgram: String = ""): CompetitionDetail =
        withContext(Dispatchers.IO) {
            if (!isLoggedIn) throw AuthExpiredException("Aktif oturum yok.")
            val url = "$BASE_URL/tr/mainpage/applications/evaluations/$recordId/"
            val req = baseRequest(url)
                .header("Referer", T3_URL)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .get()
                .build()

            val html = client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (isWafBlocked(resp.code, text)) throw IOException("Detay sayfasında WAF engeli.")
                if (resp.code == 401 || resp.code == 403) {
                    isLoggedIn = false
                    throw AuthExpiredException("Detay oturumu reddedildi (HTTP ${resp.code}).")
                }
                if (resp.request.url.encodedPath.contains("/accounts/login")) {
                    isLoggedIn = false
                    throw AuthExpiredException("Oturum süresi doldu.")
                }
                if (!resp.isSuccessful) throw IOException("Detay alınamadı (HTTP ${resp.code}).")
                text
            }

            T3HtmlParser.parseCompetitionDetailHtml(
                html = html,
                recordId = recordId,
                fallbackProgram = fallbackProgram,
                sourceUrl = url,
            )
        }

    suspend fun downloadCertificate(
        certificateUrl: String,
        suggestedBaseName: String,
        email: String,
        password: String,
    ): DownloadedCertificate = withContext(Dispatchers.IO) {
        var currentUrl = T3HtmlParser.extractUrl(certificateUrl)
        if (currentUrl.isEmpty()) throw IOException("Geçerli sertifika bağlantısı bulunamadı.")

        var relogged = false
        for (attempt in 0..2) {
            if (!isLoggedIn) {
                login(email, password)
            }
            val req = baseRequest(currentUrl)
                .header("Referer", T3_URL)
                .header("Accept", "application/pdf,application/octet-stream,image/*,text/html;q=0.9,*/*;q=0.8")
                .get()
                .build()

            var nextUrl: String? = null
            var shouldRelogin = false

            val downloaded = client.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    if (!relogged) {
                        shouldRelogin = true
                        return@use null
                    }
                    throw AuthExpiredException("Sertifika yetki hatası (HTTP ${resp.code}).")
                }
                if (!resp.isSuccessful) {
                    throw IOException("Sertifika indirilemedi (HTTP ${resp.code}).")
                }

                val ctype = (resp.header("Content-Type") ?: "application/octet-stream")
                    .substringBefore(";").trim().lowercase()

                if (ctype.startsWith("text/html")) {
                    val html = resp.body?.string().orEmpty()
                    val extracted = T3HtmlParser.extractUrl(html)
                    if (extracted.isNotEmpty() && extracted != currentUrl) {
                        nextUrl = extracted
                        return@use null
                    }
                    if (!relogged) {
                        shouldRelogin = true
                        return@use null
                    }
                    throw AuthExpiredException("Sertifika yerine giriş sayfası döndü.")
                }

                val bytes = resp.body?.bytes() ?: throw IOException("Sertifika içeriği boş.")
                val (ext, outMime) = when {
                    "jpeg" in ctype || "jpg" in ctype -> ".jpg" to "image/jpeg"
                    "png" in ctype -> ".png" to "image/png"
                    else -> ".pdf" to "application/pdf"
                }
                val safeName = suggestedBaseName
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .trim('_', '.')
                    .ifEmpty { "KYS_Sertifika" }
                    .take(100) + ext
                DownloadedCertificate(bytes = bytes, fileName = safeName, mimeType = outMime)
            }

            if (downloaded != null) return@withContext downloaded
            if (nextUrl != null) {
                currentUrl = nextUrl!!
                continue
            }
            if (shouldRelogin) {
                relogged = true
                login(email, password)
                continue
            }
        }
        throw IOException("Sertifika indirilemedi.")
    }
}
