package com.alhuda.smartclinic.logic

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** تطبيع عربي للبحث والمطابقة: همزات، ة/ه، ي/ى، تشكيل، أرقام عربية/فارسية. */
object Ar {
    fun norm(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        val sb = StringBuilder(s.length)
        var lastSpace = true
        for (ch in s) {
            if (ch in '\u064B'..'\u065F' || ch == '\u0670' || ch == '\u0640') continue
            val c: Char = when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ة' -> 'ه'
                'ى' -> 'ي'
                'ؤ' -> 'و'
                'ئ' -> 'ي'
                in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                else -> ch.lowercaseChar()
            }
            if (c.isWhitespace()) {
                if (!lastSpace) { sb.append(' '); lastSpace = true }
            } else {
                sb.append(c); lastSpace = false
            }
        }
        return sb.toString().trim()
    }

    /** مفتاح عمود/حقل: تطبيع + حذف أي شيء غير حرف أو رقم. */
    fun key(s: String?): String = norm(s).filter { it.isLetterOrDigit() }

    fun latinDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) sb.append(
            when (ch) {
                in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                else -> ch
            }
        )
        return sb.toString()
    }

    fun digits(s: String?): String = if (s == null) "" else latinDigits(s).filter { it in '0'..'9' }

    /** تطبيع رقم الهاتف المصري: +20 / 0020 / 20 / بدون صفر → 01xxxxxxxxx */
    fun phone(s: String?): String {
        var d = digits(s)
        if (d.startsWith("0020")) d = d.substring(4)
        if (d.startsWith("20") && d.length == 12) d = d.substring(2)
        if (d.length == 10 && d.startsWith("1")) d = "0$d"
        return d
    }

    fun whatsapp(phone: String?): String? {
        val p = phone(phone)
        if (p.length < 8) return null
        return if (p.startsWith("0")) "20" + p.substring(1) else p
    }

    fun doctorKey(s: String?): String = norm(s).replace(Regex("^د\\s*[/.]?\\s*"), "").trim()

    fun levenshtein(a: String, b: String, max: Int = 3): Int {
        if (abs(a.length - b.length) > max) return max + 1
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (cur[j] < rowMin) rowMin = cur[j]
            }
            if (rowMin > max) return max + 1
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }
}

object Dates {
    private val ymd = Regex("(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})")
    private val dmy = Regex("(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4})")
    val months = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")

    /** يحوّل أي تاريخ (نص أو رقم Excel) إلى yyyy-MM-dd أو null */
    fun iso(v: Any?): String? {
        if (v == null) return null
        if (v is Number) {
            val d = v.toDouble()
            if (d in 20000.0..80000.0) return LocalDate.of(1899, 12, 30).plusDays(d.toLong()).toString()
            return null
        }
        val s = Ar.latinDigits(v.toString().trim())
        if (s.isEmpty()) return null
        ymd.find(s)?.let { m ->
            val (y, mo, d) = m.destructured
            return safe(y.toInt(), mo.toInt(), d.toInt())
        }
        dmy.find(s)?.let { m ->
            val (d, mo, y) = m.destructured
            return safe(y.toInt(), mo.toInt(), d.toInt())
        }
        s.toDoubleOrNull()?.let { return iso(it) }
        return null
    }

    private fun safe(y: Int, m: Int, d: Int): String? = try {
        LocalDate.of(y, m, d).toString()
    } catch (e: Exception) { null }

    fun toDmy(iso: String?): String? {
        if (iso == null || iso.length < 10) return iso
        return iso.substring(8, 10) + "-" + iso.substring(5, 7) + "-" + iso.substring(0, 4)
    }

    fun pretty(iso: String?): String {
        if (iso.isNullOrEmpty() || iso.length < 10) return "—"
        val m = iso.substring(5, 7).toIntOrNull() ?: return iso
        return "${iso.substring(8, 10).toInt()} ${months[m - 1]} ${iso.substring(0, 4)}"
    }

    fun monthLabel(ym: String): String {
        val m = ym.substring(5, 7).toIntOrNull() ?: return ym
        return "${months[m - 1]} ${ym.substring(0, 4)}"
    }

    fun ym(iso: String?): String? = if (iso != null && iso.length >= 7) iso.substring(0, 7) else null

    fun addMonths(ym: String, n: Int): String {
        val d = LocalDate.parse("$ym-01").plusMonths(n.toLong())
        return d.toString().substring(0, 7)
    }

    fun daysBetween(fromIso: String, toIso: String): Long =
        java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(fromIso), LocalDate.parse(toIso))

    fun stamp(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US))

    fun fileStamp(): String =
        java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US))
}

object Money {
    private val sym = DecimalFormatSymbols(Locale.US)
    private val whole = DecimalFormat("#,##0", sym)
    private val frac = DecimalFormat("#,##0.##", sym)

    fun parse(v: Any?): Double? {
        if (v == null) return null
        if (v is Number) return v.toDouble()
        if (v is Boolean) return null
        var s = Ar.latinDigits(v.toString()).trim()
        if (s.isEmpty()) return null
        s = s.replace("٫", ".").replace("٬", "").replace(",", "").replace("جنيه", "").replace("ج", "")
            .replace("EGP", "", ignoreCase = true).replace(" ", "").replace("\u00A0", "")
        var neg = false
        if (s.endsWith("-")) { neg = true; s = s.dropLast(1) }
        if (s.startsWith("(") && s.endsWith(")")) { neg = true; s = s.substring(1, s.length - 1) }
        val d = s.toDoubleOrNull() ?: return null
        return if (neg) -d else d
    }

    fun fmt(d: Double?): String {
        if (d == null) return "—"
        val r = (d * 100).roundToLong() / 100.0
        return if (r == Math.floor(r)) whole.format(r) else frac.format(r)
    }

    fun egp(d: Double?): String = if (d == null) "—" else fmt(d) + " ج"

    fun int(n: Int): String = whole.format(n.toLong())
}
