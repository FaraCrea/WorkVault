package com.faracreative.workvault.net

import com.faracreative.workvault.util.Urls
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

data class Page(val finalUrl: String, val html: String)

/** Pengambil halaman teks saja: tanpa gambar/video, ukuran dibatasi, hemat baterai & kuota. */
object Fetcher {
    private const val UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
    private const val MAX_BYTES = 1_500_000

    fun fetch(url: String, maxRedirects: Int = 6): Page {
        var cur = url
        repeat(maxRedirects + 1) {
            val c = URL(cur).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 12_000; c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml")
            c.setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en;q=0.7")
            try {
                val code = c.responseCode
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: throw java.io.IOException("redirect tanpa lokasi")
                    cur = URL(URL(cur), loc).toString(); return@repeat
                }
                if (code >= 400) throw java.io.IOException("HTTP $code")
                val ct = c.contentType ?: ""
                if (ct.isNotEmpty() && !ct.contains("html", true) && !ct.contains("text", true) && !ct.contains("json", true)) {
                    return Page(cur, "")
                }
                val cs = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(ct)?.groupValues?.get(1) ?: "UTF-8"
                val out = ByteArrayOutputStream()
                c.inputStream.use { ins ->
                    val buf = ByteArray(16 * 1024)
                    while (out.size() < MAX_BYTES) { val n = ins.read(buf); if (n <= 0) break; out.write(buf, 0, n) }
                }
                return Page(cur, String(out.toByteArray(), charset(runCatching { java.nio.charset.Charset.forName(cs) }.getOrDefault(Charsets.UTF_8).name())))
            } finally { c.disconnect() }
        }
        throw java.io.IOException("terlalu banyak pengalihan")
    }
}

/** Halaman pendek (mis. shp.ee) yang mengalihkan lewat JavaScript: ikuti alamat tujuan yang tertulis di dalamnya. */
fun Fetcher.followJs(p: Page): Page {
    val m = Regex("""httpUrl:"([^"]+)"""").find(p.html) ?: return p
    val u = m.groupValues[1].replace("\\/", "/").replace("\\u0026", "&")
    return runCatching { fetch(u) }.getOrDefault(p)
}

data class Parsed(
    val title: String? = null,
    val text: String = "",
    val brand: String? = null,
    val tkdn: String? = null,
    val vendor: String? = null,
    val dpp: Long = 0,
    val rate: Double = 0.11,
    val priceSrc: String = "",
    val gross: Long = 0,
    val image: String? = null,
    val address: String? = null,
    val rating: String? = null,
    val hours: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val finalUrl: String? = null,
)

object Parsers {
    private fun meta(html: String, key: String): String? {
        val r1 = Regex("""<meta[^>]+(?:property|name)=["']$key["'][^>]*content=["']([^"']*)["']""", RegexOption.IGNORE_CASE).find(html)
        val r2 = Regex("""<meta[^>]+content=["']([^"']*)["'][^>]*(?:property|name)=["']$key["']""", RegexOption.IGNORE_CASE).find(html)
        return (r1 ?: r2)?.groupValues?.get(1)?.let(::decode)?.trim()?.ifBlank { null }
    }

    fun decode(s: String): String = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&nbsp;", " ").replace(Regex("""&#(\d+);""")) { it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: "" }

    private fun htmlTitle(html: String): String? =
        meta(html, "og:title") ?: Regex("""<title[^>]*>([^<]*)</title>""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)?.let(::decode)?.trim()

    fun visibleText(html: String, cap: Int = 20_000): String {
        var s = html.replace(Regex("""<(script|style|noscript|svg|head)[\s\S]*?</\1>""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""<[^>]+>"""), " ")
        s = decode(s).replace(Regex("""\s+"""), " ").trim()
        return if (s.length > cap) s.take(cap) else s
    }

    // ---------------- INAPROC ----------------
    /** [ppn] = tarif PPN pengguna (mis. 0.12). Harga dasar = harga di halaman (termasuk PPN) / (1 + ppn). */
    fun inaproc(page: Page, url: String, ppn: Double = 0.12): Parsed {
        val raw = page.html
        val h = raw.replace("\\\"", "\"")
        var title = htmlTitle(raw)?.removePrefix("Jual ")?.substringBefore(" | INAPROC")?.trim()
        if (title.isNullOrBlank()) title = Urls.titleFromUrl(url)

        var dpp = 0L; val rate = ppn; var src = ""; var gross = 0L
        val m = Regex(""""price":(\d+(?:\.\d+)?),"taxablePrice":[\d.eE+-]+,"priceWithTax":(\d+(?:\.\d+)?)""").find(h)
        if (m != null) {
            val p = m.groupValues[1].toDouble(); val t = m.groupValues[2].toDouble()
            if (t > 0) { gross = Math.round(t); dpp = Math.round(t / (1.0 + ppn)) } else dpp = Math.round(p)
            src = "page"
        } else {
            val pt = Regex(""""priceWithTax":(\d+(?:\.\d+)?)""").find(h)?.groupValues?.get(1)?.toDoubleOrNull()
            val pp = Regex(""""price":(\d+(?:\.\d+)?)""").find(h)?.groupValues?.get(1)?.toDoubleOrNull()
            when {
                pt != null && pt > 0 -> { gross = Math.round(pt); dpp = Math.round(pt / (1.0 + ppn)); src = "page" }
                pp != null && pp > 0 -> { dpp = Math.round(pp); src = "calc" }
            }
        }
        val brand = Regex(""""brandName":"([^"]+)"""").find(h)?.groupValues?.get(1)?.replace(Regex("""\s*\+?\s*LOGO$""", RegexOption.IGNORE_CASE), "")?.trim()
        val desc = meta(raw, "description") ?: ""
        var tkdn = Regex("""TKDN:?\s*([\d.,]+)\s*%""", RegexOption.IGNORE_CASE).find(desc)?.groupValues?.get(1)
            ?: Regex(""""tkdn":([\d.]+)""").find(h)?.groupValues?.get(1)
        tkdn = tkdn?.replace('.', ',')?.let { if (it.endsWith(",0") || it == "0") "0%" else "$it%" }
        val slug = runCatching { java.net.URI(url).path.trim('/').substringBefore('/') }.getOrNull()
        val vendor = slug?.takeIf { it.isNotBlank() }?.let { Urls.prettySlug(it) }
        val cleanDesc = desc.replace(Regex("""\s*TKDN:.*$""", RegexOption.IGNORE_CASE), "").replace("...", "").trim()
        val text = listOfNotNull(title, brand, vendor, cleanDesc).joinToString(". ")
        return Parsed(title, text, brand, tkdn, vendor, dpp, rate, src, gross = gross, finalUrl = page.finalUrl)
    }

    // ---------------- Google Maps ----------------
    fun maps(page: Page, url: String): Parsed {
        val fu = page.finalUrl
        val dec = runCatching { URLDecoder.decode(fu, "UTF-8") }.getOrDefault(fu)
        val name = Regex("""/maps/place/([^/@?]+)""").find(dec)?.groupValues?.get(1)?.replace('+', ' ')?.trim()
        val coord = Regex("""@(-?\d+\.\d+),(-?\d+\.\d+)""").find(dec) ?: Regex("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)""").find(dec)
            ?: Regex("""[?&]q=(-?\d+\.\d+),(-?\d+\.\d+)""").find(dec)
        val lat = coord?.groupValues?.get(1)?.toDoubleOrNull(); val lng = coord?.groupValues?.get(2)?.toDoubleOrNull()
        val ogTitle = meta(page.html, "og:title")?.takeIf { !it.equals("Google Maps", true) }
        val ogDesc = meta(page.html, "og:description") ?: ""
        val title = name ?: ogTitle ?: "Lokasi Google Maps"
        var address: String? = null; var rating: String? = null; var hours: String? = null
        if (ogDesc.isNotBlank()) {
            val parts = ogDesc.split(" · ", " - ", "\n").map { it.trim() }.filter { it.isNotBlank() }
            rating = parts.firstOrNull { Regex("""^\d[.,]\d""").containsMatchIn(it) || it.contains("★") }
            hours = parts.firstOrNull { it.contains("Buka", true) || it.contains("Tutup", true) || it.contains("Open", true) || it.contains("Closed", true) }
            address = parts.filter { it != rating && it != hours }.maxByOrNull { p -> (if (Regex("""\d""").containsMatchIn(p)) 20 else 0) + (if (p.contains("Jl", true)) 20 else 0) + p.length.coerceAtMost(60) }
        }
        if (address == null && lat != null) address = "Koordinat $lat, $lng"
        return Parsed(title, listOfNotNull(title, address, ogDesc.ifBlank { null }).joinToString(". "), address = address, rating = rating, hours = hours, lat = lat, lng = lng, finalUrl = fu)
    }

    // ---------------- Shopee / Tokopedia (marketplace) ----------------
    /** Judul, deskripsi, penjual, harga (bila ada di meta/JSON-LD), dan gambar utama dari tag Open Graph. */
    fun market(page: Page, url: String): Parsed {
        val h = page.html
        val ogTitle = meta(h, "og:title") ?: htmlTitle(h) ?: ""
        val ogDesc = meta(h, "og:description") ?: meta(h, "description") ?: ""
        val image = meta(h, "og:image")?.takeIf { it.startsWith("http") }
        val seller = Regex("""@([A-Za-z0-9_.]+)""").find(ogDesc)?.groupValues?.get(1) ?: Regex("""^(.+?) on Shopee Video""").find(ogTitle)?.groupValues?.get(1)
        val caption = ogDesc.substringBefore(" | ").trim()
        val tags = Regex("""#\w+""").findAll(caption).joinToString(" ") { it.value }
        val clean = caption.replace(Regex("""\s*#\w+"""), "").trim()
        val generic = ogTitle.isBlank() || ogTitle.startsWith("Shopee Indonesia") || ogTitle.startsWith("Tokopedia")
        val title = when {
            ogTitle.contains("Shopee Video", true) && clean.isNotBlank() -> clean
            !generic -> ogTitle.removePrefix("Jual ").substringBefore(" | ").substringBefore(" - Tokopedia").substringBefore(" | Tokopedia").trim()
            else -> Urls.titleFromUrl(page.finalUrl)
        }
        val price = (meta(h, "product:price:amount") ?: meta(h, "og:price:amount"))?.replace(Regex("""[^\d.]"""), "")?.toDoubleOrNull()
            ?: Regex(""""(?:lowPrice|price)"\s*:\s*"?(\d+(?:\.\d+)?)"?""").find(h)?.groupValues?.get(1)?.toDoubleOrNull()
        val text = listOfNotNull(title, ogDesc.takeIf { it.isNotBlank() && it != title }, seller?.let { "penjual @$it" }, tags.ifBlank { null }).joinToString(". ")
        // Halaman produk menyertakan daftar varian dan lokasi toko di data tertanam (harga sendiri biasanya null).
        val variants = Regex(""""tier_variations":\[\{"name":"([^"]*)","options":\[([^\]]*)\]""").find(h)?.let { m ->
            val opts = Regex(""""([^"]*)"""").findAll(m.groupValues[2]).map { it.groupValues[1].replace(Regex("""\s+"""), " ").trim() }.filter { it.isNotBlank() }.toList()
            if (opts.isEmpty()) null else m.groupValues[1] + " (" + opts.size + " pilihan): " + opts.joinToString(", ").take(240)
        }
        val loc = Regex(""""shop_location":"([^"]+)"""").find(h)?.groupValues?.get(1)?.lowercase()?.split(' ')?.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        val gross = price?.let { Math.round(it) } ?: 0
        val text2 = listOfNotNull(text, variants, loc?.let { "toko di $it" }).joinToString(". ")
        return Parsed(title, text2, vendor = seller?.let { "@$it" }, brand = variants, dpp = gross, rate = 0.0, priceSrc = if (gross > 0) "page" else "", gross = gross, image = image, address = loc, finalUrl = page.finalUrl)
    }

    // ---------------- Web umum / Drive ----------------
    fun web(page: Page, url: String): Parsed {
        val title = htmlTitle(page.html)?.ifBlank { null } ?: Urls.titleFromUrl(url)
        val desc = meta(page.html, "description") ?: meta(page.html, "og:description") ?: ""
        val body = visibleText(page.html)
        val image = (meta(page.html, "og:image") ?: meta(page.html, "twitter:image"))?.takeIf { it.startsWith("http") }
        return Parsed(title, listOf(title, desc, body).filter { it.isNotBlank() }.joinToString(". ").take(20_000), image = image, finalUrl = page.finalUrl)
    }
}
