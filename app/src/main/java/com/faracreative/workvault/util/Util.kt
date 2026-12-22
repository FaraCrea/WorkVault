package com.faracreative.workvault.util

import java.io.InputStream
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Urls {
    private val re = Regex("""https?://[^\s<>"'`]+""", RegexOption.IGNORE_CASE)
    private val tracking = Regex("""^(utm_[a-z]+|fbclid|gclid|mc_cid|mc_eid|igshid|si)$""", RegexOption.IGNORE_CASE)

    fun trim(s: String) = s.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'', '>')

    fun extract(text: String): List<String> =
        re.findAll(text).map { trim(it.value) }.filter { it.length > 10 }.distinct().toList()

    fun normalize(url: String): String {
        return try {
            val u = URI(url.trim())
            val host = (u.host ?: return url.trim().lowercase()).lowercase().removePrefix("www.")
            val q = u.rawQuery?.split("&")?.filter { it.isNotBlank() && !tracking.matches(it.substringBefore('=')) }?.joinToString("&")
            val path = (u.rawPath ?: "").trimEnd('/')
            "${(u.scheme ?: "https").lowercase()}://$host$path" + (if (!q.isNullOrEmpty()) "?$q" else "")
        } catch (e: Exception) {
            url.trim().lowercase().substringBefore('#').trimEnd('/')
        }
    }

    fun host(url: String): String = try { URI(url).host?.lowercase()?.removePrefix("www.") ?: "" } catch (e: Exception) { "" }

    fun classify(url: String): String {
        val h = host(url); val u = url.lowercase()
        return when {
            h.endsWith("inaproc.id") -> "inaproc"
            h.endsWith("shp.ee") || h.endsWith("shopee.co.id") || h.endsWith("shopee.com") || h == "shope.ee" -> "shopee"
            h.endsWith("tokopedia.com") || h == "tokopedia.link" -> "tokopedia"
            h == "maps.app.goo.gl" -> "maps"
            h.endsWith("goo.gl") && u.contains("/maps") -> "maps"
            h.startsWith("maps.google.") -> "maps"
            h.contains("google.") && u.contains("/maps") -> "maps"
            else -> "web"
        }
    }

    /** Tag otomatis menurut situs; null bila situs umum. */
    fun siteTag(url: String): String? {
        val h = host(url)
        fun on(vararg d: String) = d.any { h == it || h.endsWith(".$it") }
        return when {
            on("instagram.com", "instagr.am") -> "Instagram"
            on("tiktok.com") -> "TikTok"
            on("youtube.com", "youtu.be") -> "YouTube"
            on("facebook.com", "fb.com", "fb.watch") -> "Facebook"
            on("x.com", "twitter.com", "t.co") -> "X"
            on("threads.net", "threads.com") -> "Threads"
            on("linkedin.com", "lnkd.in") -> "LinkedIn"
            on("wa.me", "whatsapp.com") -> "WhatsApp"
            on("t.me", "telegram.me") -> "Telegram"
            on("drive.google.com", "docs.google.com") -> "Google Drive"
            on("lazada.co.id") -> "Lazada"
            on("bukalapak.com") -> "Bukalapak"
            on("blibli.com") -> "Blibli"
            else -> when (classify(url)) { "inaproc" -> "INAPROC"; "shopee" -> "Shopee"; "tokopedia" -> "Tokopedia"; "maps" -> "Maps"; else -> null }
        }
    }

    fun prettySlug(s: String): String = s.trim('-', '/').split('-', '_').filter { it.isNotBlank() }
        .joinToString(" ") { w -> if (w.length <= 3) w.uppercase() else w.replaceFirstChar { it.uppercase() } }

    fun titleFromUrl(url: String): String = try {
        val u = URI(url); val last = (u.path ?: "").trimEnd('/').substringAfterLast('/')
        if (last.isNotBlank()) URLDecoder.decode(prettySlug(last), "UTF-8") else (u.host ?: url)
    } catch (e: Exception) { url }
}

object Fmt {
    private val loc = Locale("id", "ID")

    fun rupiah(n: Long): String {
        val s = Math.abs(n).toString(); val sb = StringBuilder()
        s.reversed().forEachIndexed { i, c -> if (i > 0 && i % 3 == 0) sb.append('.'); sb.append(c) }
        return (if (n < 0) "-Rp " else "Rp ") + sb.reverse()
    }

    fun size(b: Long): String = when {
        b >= 1_048_576 -> String.format(loc, "%.1f MB", b / 1_048_576.0)
        b >= 1024 -> "${b / 1024} KB"
        else -> "$b B"
    }

    private fun startOfDay(ts: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ts; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun dayLabel(ts: Long, now: Long = System.currentTimeMillis()): String {
        val d = (startOfDay(now) - startOfDay(ts)) / 86_400_000L
        return when { d <= 0L -> "Hari ini"; d == 1L -> "Kemarin"; d < 7 -> "Minggu ini"; else -> "Lebih lama" }
    }

    fun time(ts: Long, now: Long = System.currentTimeMillis()): String {
        val d = Date(ts)
        return when (dayLabel(ts, now)) {
            "Hari ini" -> if (now - ts < 60_000) "Baru saja" else SimpleDateFormat("HH.mm", loc).format(d)
            "Kemarin" -> "Kemarin"
            else -> SimpleDateFormat("dd MMM", loc).format(d)
        }
    }

    /** Tanggal ringkas untuk kartu: "Hari ini", "Kemarin", "12 Nov". */
    fun dayShort(ts: Long, now: Long = System.currentTimeMillis()): String {
        val d = (startOfDay(now) - startOfDay(ts)) / 86_400_000L
        return when { d <= 0L -> "Hari ini"; d == 1L -> "Kemarin"; else -> SimpleDateFormat("d MMM", loc).format(Date(ts)) }
    }
    fun dateTime(ts: Long): String = SimpleDateFormat("dd MMM yyyy, HH.mm", loc).format(Date(ts))
    fun date(ts: Long): String = SimpleDateFormat("dd MMM", loc).format(Date(ts))
    fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())

    /** Label pengingat yang ramah: "Besok, 09.00", "Hari ini, 15.30", "14 Nov, 09.00". */
    fun remind(ts: Long, now: Long = System.currentTimeMillis()): String {
        val hm = SimpleDateFormat("HH.mm", loc).format(Date(ts))
        val d = (startOfDay(ts) - startOfDay(now)) / 86_400_000L
        return when { d == 0L -> "Hari ini, $hm"; d == 1L -> "Besok, $hm"; else -> SimpleDateFormat("dd MMM", loc).format(Date(ts)) + ", $hm" }
    }
}

object Hash {
    fun sha256(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256"); val buf = ByteArray(32 * 1024)
        while (true) { val n = input.read(buf); if (n <= 0) break; md.update(buf, 0, n) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

/** Baca paling banyak [n] byte. Pengganti InputStream.readNBytes(int) yang baru ada di API 33 (minSdk 26). */
fun InputStream.readUpTo(n: Int): ByteArray {
    val buf = ByteArray(n); var off = 0
    while (off < n) { val r = read(buf, off, n - off); if (r < 0) break; off += r }
    return if (off == n) buf else buf.copyOf(off)
}

fun String.safeName(): String =
    replace(Regex("""[\\/:*?"<>|\u0000-\u001f]"""), "_").trim().ifBlank { "berkas" }.take(120)

fun subFromName(name: String, mime: String?): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        ext == "pdf" || mime == "application/pdf" -> "pdf"
        ext in setOf("xls", "xlsx", "csv", "ods") -> "xlsx"
        ext in setOf("doc", "docx", "odt", "rtf", "ppt", "pptx", "txt") -> "doc"
        ext in setOf("jpg", "jpeg", "png", "webp", "heic", "gif") || mime?.startsWith("image/") == true -> "img"
        ext in setOf("zip", "rar", "7z") -> "zip"
        else -> "other"
    }
}
