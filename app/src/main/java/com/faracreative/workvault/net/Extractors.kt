package com.faracreative.workvault.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.faracreative.workvault.util.readUpTo
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.zip.ZipFile
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.awaitT(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
}

/** Ekstraksi teks isi berkas untuk pencarian offline (OCR di perangkat, tanpa internet). */
object Extractors {
    private const val CAP = 20_000

    suspend fun extract(ctx: Context, f: File, sub: String, name: String): String = try {
        val ext = name.substringAfterLast('.', "").lowercase()
        when {
            sub == "img" -> ocrImage(f)
            sub == "pdf" -> ocrPdf(f)
            ext == "xlsx" -> xlsx(f)
            ext == "docx" -> docx(f)
            ext == "pptx" -> pptx(f)
            ext == "zip" -> zipNames(f)
            ext in setOf("csv", "txt") -> f.inputStream().use { it.readUpTo(CAP * 2) }.toString(Charsets.UTF_8).take(CAP)
            else -> ""
        }
    } catch (e: Throwable) { "" }

    private suspend fun recognize(bmp: Bitmap): String {
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try { rec.process(InputImage.fromBitmap(bmp, 0)).awaitT().text } finally { rec.close() }
    }

    private suspend fun ocrImage(f: File): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 2200 || bounds.outHeight / sample > 2200) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return ""
        return try { recognize(bmp).take(CAP) } finally { bmp.recycle() }
    }

    private suspend fun ocrPdf(f: File): String {
        val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
        val sb = StringBuilder()
        PdfRenderer(pfd).use { r ->
            for (i in 0 until minOf(3, r.pageCount)) {
                r.openPage(i).use { p ->
                    val w = 1400; val h = (w.toFloat() / p.width * p.height).toInt().coerceAtMost(2400)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); bmp.eraseColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    try { sb.append(recognize(bmp)).append('\n') } finally { bmp.recycle() }
                }
                if (sb.length > CAP) break
            }
        }
        return sb.toString().take(CAP)
    }

    private fun zipText(f: File, pick: (String) -> Boolean, extract: (String) -> String): String {
        val sb = StringBuilder()
        ZipFile(f).use { z ->
            z.entries().asSequence().filter { !it.isDirectory && pick(it.name) }.sortedBy { it.name }.forEach { e ->
                if (sb.length < CAP) sb.append(extract(z.getInputStream(e).readBytes().toString(Charsets.UTF_8))).append(' ')
            }
        }
        return sb.toString().replace(Regex("""\s+"""), " ").trim().take(CAP)
    }

    /** ZIP biasa tidak diekstrak; daftar nama berkas di dalamnya diindeks agar bisa dicari. */
    private fun zipNames(f: File): String {
        val names = ArrayList<String>()
        ZipFile(f).use { z -> z.entries().asSequence().filter { !it.isDirectory }.take(400).forEach { names += it.name } }
        return ("Isi ZIP (${names.size} berkas): " + names.joinToString(", ")).take(CAP)
    }

    private fun xlsx(f: File) = zipText(f, { it == "xl/sharedStrings.xml" || it == "xl/workbook.xml" }) { x ->
        Regex("""<t[^>]*>([^<]*)</t>|<sheet [^>]*name="([^"]*)"""").findAll(x).joinToString(" ") { Parsers.decode(it.groupValues[1].ifEmpty { it.groupValues[2] }) }
    }

    private fun docx(f: File) = zipText(f, { it == "word/document.xml" }) { x ->
        Parsers.decode(x.replace("</w:p>", "\n").replace(Regex("""<[^>]+>"""), ""))
    }

    private fun pptx(f: File) = zipText(f, { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }) { x ->
        Regex("""<a:t>([^<]*)</a:t>""").findAll(x).joinToString(" ") { Parsers.decode(it.groupValues[1]) }
    }
}
