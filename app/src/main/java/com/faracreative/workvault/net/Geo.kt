package com.faracreative.workvault.net

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan
import kotlin.math.cos

/**
 * Info lokasi dari koordinat memakai OpenStreetMap (Nominatim + tile peta). Halaman Google Maps tidak memuat nama/alamat
 * tanpa JavaScript, jadi nama, alamat, dan gambar peta diambil dari OSM. Hanya koordinat yang dikirim (tanpa data pribadi).
 */
object Geo {
    private const val UA = "WorkVault/1.4 (aplikasi arsip pribadi Android)"

    data class Place(val name: String?, val address: String?)

    private fun get(url: String, timeout: Int = 12_000): ByteArray? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = timeout; c.readTimeout = timeout
        c.setRequestProperty("User-Agent", UA); c.setRequestProperty("Accept-Language", "id,en;q=0.7")
        try { if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null } finally { c.disconnect() }
    } catch (e: Exception) { null }

    /** Unduh gambar (maks ~1 MB), kecilkan ke lebar 640 px, simpan JPEG. */
    fun image(url: String, out: File): Boolean {
        val b = get(url, 12_000) ?: return false
        if (b.size > 1_500_000) return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 640) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return false
        out.parentFile?.mkdirs()
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        bmp.recycle(); return true
    }

    fun reverse(lat: Double, lng: Double): Place? {
        val raw = get("https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&addressdetails=1&accept-language=id&lat=$lat&lon=$lng")?.toString(Charsets.UTF_8) ?: return null
        return try {
            val j = JSONObject(raw)
            if (j.has("error")) return null
            val display = j.optString("display_name").replace(Regex(""",\s*Indonesia$"""), "").ifBlank { null }
            val a = j.optJSONObject("address")
            val poi = j.optString("name").ifBlank { null }
            val road = a?.optString("road")?.ifBlank { null }
            val area = listOf("suburb", "village", "neighbourhood", "city_district", "town", "city", "county").firstNotNullOfOrNull { k -> a?.optString(k)?.ifBlank { null } }
            val name = poi ?: listOfNotNull(road, area).joinToString(", ").ifBlank { null } ?: display?.split(",")?.take(2)?.joinToString(",")?.trim()
            Place(name, display)
        } catch (e: Exception) { null }
    }

    private fun tileXY(lat: Double, lng: Double, z: Int): Pair<Double, Double> {
        val n = (1 shl z).toDouble()
        val x = (lng + 180.0) / 360.0 * n
        val r = Math.toRadians(lat)
        val y = (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * n
        return x to y
    }

    /** Gambar peta kecil (2x2 tile OSM) dengan pin merah di titik lokasi, disimpan sebagai JPEG. */
    fun thumb(lat: Double, lng: Double, out: File): Boolean {
        val z = 16
        val (tx, ty) = tileXY(lat, lng, z)
        val fx = tx - floor(tx); val fy = ty - floor(ty)
        val x0 = floor(tx).toInt() + (if (fx >= 0.5) 0 else -1)
        val y0 = floor(ty).toInt() + (if (fy >= 0.5) 0 else -1)
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp); cv.drawColor(Color.rgb(235, 235, 235))
        var got = 0
        for (dx in 0..1) for (dy in 0..1) {
            val b = get("https://tile.openstreetmap.org/$z/${x0 + dx}/${y0 + dy}.png", 10_000) ?: continue
            val t = BitmapFactory.decodeByteArray(b, 0, b.size) ?: continue
            cv.drawBitmap(t, dx * 256f, dy * 256f, null); t.recycle(); got++
        }
        if (got < 3) { bmp.recycle(); return false }
        val px = ((tx - x0) * 256).toFloat(); val py = ((ty - y0) * 256).toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.argb(70, 0, 0, 0); cv.drawCircle(px, py + 3f, 13f, p)
        p.color = Color.WHITE; cv.drawCircle(px, py - 14f, 15f, p)
        p.color = Color.rgb(220, 38, 38); cv.drawCircle(px, py - 14f, 11f, p)
        val path = android.graphics.Path().apply { moveTo(px - 9f, py - 8f); lineTo(px + 9f, py - 8f); lineTo(px, py + 4f); close() }
        cv.drawPath(path, p)
        p.color = Color.WHITE; cv.drawCircle(px, py - 14f, 4f, p)
        // potong menjadi 512x320 berpusat di titik
        val top = (py - 160f).toInt().coerceIn(0, 512 - 320)
        val crop = Bitmap.createBitmap(bmp, 0, top, 512, 320)
        out.parentFile?.mkdirs()
        out.outputStream().use { crop.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        bmp.recycle(); crop.recycle()
        return true
    }
}
