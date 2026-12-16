package com.kysmonitor.app.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val trLocale = Locale("tr", "TR")
    private const val UNIX_2000_OFFSET = 946684800L

    fun toUnixSeconds(value: Long?): Long? {
        if (value == null || value <= 0L) return null
        return if (value < 1_000_000_000L) value + UNIX_2000_OFFSET else value
    }

    fun formatTimestamp(value: Long?): String {
        val unix = toUnixSeconds(value) ?: return "—"
        val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", trLocale)
        return fmt.format(Date(unix * 1000L))
    }

    fun parseDateMillis(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val s = raw.trim()
        s.toLongOrNull()?.let { num ->
            return (toUnixSeconds(num) ?: 0L) * 1000L
        }
        val patterns = listOf(
            "dd.MM.yyyy HH:mm:ss",
            "dd.MM.yyyy HH:mm",
            "dd.MM.yyyy",
            "dd/MM/yyyy HH:mm:ss",
            "dd/MM/yyyy HH:mm",
            "dd/MM/yyyy",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
        )
        for (pattern in patterns) {
            try {
                val parsed = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(s)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    fun formatDateString(raw: String?): String {
        if (raw.isNullOrBlank()) return "—"
        val ms = parseDateMillis(raw)
        if (ms <= 0L) return raw
        return SimpleDateFormat("dd.MM.yyyy HH:mm", trLocale).format(Date(ms))
    }

    fun normalizeTurkishSearch(text: String?): String {
        if (text.isNullOrEmpty()) return ""
        return text
            .replace('İ', 'i')
            .replace('I', 'i')
            .replace('ı', 'i')
            .replace('Ş', 's')
            .replace('ş', 's')
            .replace('Ç', 'c')
            .replace('ç', 'c')
            .replace('Ö', 'o')
            .replace('ö', 'o')
            .replace('Ü', 'u')
            .replace('ü', 'u')
            .replace('Ğ', 'g')
            .replace('ğ', 'g')
            .lowercase(Locale.ROOT)
    }

    fun statusTitle(statusKey: String): String = when (statusKey) {
        "success" -> "Başarılı"
        "fail" -> "Başarısız"
        "appeal" -> "İtiraz"
        "evaluation" -> "Değerlendirme"
        "winner" -> "Kazanan"
        "applied" -> "Başvuru Alındı"
        else -> "Değerlendirme"
    }
}
