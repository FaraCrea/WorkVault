package com.faracreative.workvault.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.faracreative.workvault.data.Item
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.util.Fmt
import com.faracreative.workvault.util.safeName
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Ekspor ZIP / Excel / CSV / cadangan, serta "kirim bersih" (tanpa pengirim dan data tersembunyi). */
object Exporter {
    private fun dir(ctx: Context, sub: String): File = File(ctx.cacheDir, sub).apply { mkdirs() }

    fun uriFor(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun clearOld(ctx: Context) {
        val cut = System.currentTimeMillis() - 3600_000L
        listOf("export", "share").forEach { s -> dir(ctx, s).listFiles()?.filter { it.lastModified() < cut }?.forEach { it.delete() } }
    }

    // ------------------------------------------------------------------ pembersihan metadata
    private val EXIF_TAGS = listOf(
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE, ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_LENS_MAKE, ExifInterface.TAG_BODY_SERIAL_NUMBER, ExifInterface.TAG_CAMERA_OWNER_NAME
    )

    /** Salinan bersih untuk dikirim: foto tanpa EXIF/GPS, dokumen Office tanpa nama penulis. Jenis lain disalin apa adanya. */
    fun cleanCopy(ctx: Context, it: Item, into: File): File? {
        val src = Repo.fileOf(it) ?: return null
        val out = File(into, it.title.safeName())
        val ext = it.title.substringAfterLast('.', "").lowercase()
        try {
            when {
                ext in setOf("jpg", "jpeg") -> {
                    src.copyTo(out, true)
                    val ex = ExifInterface(out.absolutePath); EXIF_TAGS.forEach { t -> ex.setAttribute(t, null) }; ex.saveAttributes()
                }
                ext in setOf("docx", "xlsx", "pptx") -> stripOffice(src, out)
                else -> src.copyTo(out, true)
            }
        } catch (e: Exception) { src.copyTo(out, true) }
        return out
    }

    private fun stripOffice(src: File, dst: File) {
        ZipFile(src).use { z -> ZipOutputStream(dst.outputStream()).use { zo ->
            z.entries().asSequence().forEach { e ->
                zo.putNextEntry(ZipEntry(e.name))
                if (!e.isDirectory) {
                    val bytes = z.getInputStream(e).readBytes()
                    if (e.name == "docProps/core.xml" || e.name == "docProps/app.xml") {
                        var s = bytes.toString(Charsets.UTF_8)
                        listOf("dc:creator", "cp:lastModifiedBy", "Company", "Manager", "dc:title", "dc:subject", "cp:keywords", "dc:description").forEach { t ->
                            s = s.replace(Regex("<$t([^>]*)>[^<]*</$t>"), "<$t$1></$t>")
                        }
                        zo.write(s.toByteArray())
                    } else zo.write(bytes)
                }
                zo.closeEntry()
            }
        } }
    }

    // ------------------------------------------------------------------ CSV & XLSX
    private fun headers(clean: Boolean) = buildList {
        add("Judul"); add("Tipe"); add("Folder"); add("Status"); add("Link / Nama berkas"); add("Merek"); add("Penyedia"); add("TKDN")
        add("Harga sebelum PPN"); add("PPN"); add("Total + PPN"); add("Sumber harga"); add("Ukuran"); add("Tanggal")
        if (!clean) add("Dikirim oleh")
        add("Tag"); add("Catatan")
    }

    private suspend fun rows(items: List<Item>, clean: Boolean): List<List<Any?>> = items.map { it ->
        val senders = if (clean) "" else Repo.dao.sendersFor(it.id).joinToString("; ") { s -> s.name + " (" + s.source + " · " + s.chat + ")" }
        buildList<Any?> {
            add(it.title); add(typeLabel(it)); add(it.folder); add(statusLabel(it.status)); add(it.url ?: it.title)
            add(it.brand ?: ""); add(it.vendor ?: ""); add(it.tkdn ?: "")
            if (it.sub == "inaproc" && it.dpp > 0) { add(it.dpp); add(Math.round(it.dpp * it.rate)); add(it.total); add(if (it.priceSrc == "page") "Dibaca dari halaman" else "Estimasi") }
            else if (it.gross > 0) { add(""); add(""); add(it.gross); add(if (it.priceSrc == "manual") "Dicatat manual" else "Dibaca dari halaman") }
            else { add(""); add(""); add(""); add("") }
            add(if (it.kind == "file") Fmt.size(it.size) else ""); add(Fmt.dateTime(it.createdAt))
            if (!clean) add(senders)
            add(it.tagList.joinToString(", ") { t -> "#$t" }); add(it.note ?: "")
        }
    }

    fun typeLabel(it: Item) = when (it.sub) { "inaproc" -> "INAPROC"; "maps" -> "Google Maps"; "shopee" -> "Shopee"; "tokopedia" -> "Tokopedia"; "web" -> "Link web"; "pdf" -> "PDF"; "xlsx" -> "Excel"; "doc" -> "Dokumen"; "img" -> "Foto"; else -> "Berkas" }
    fun statusLabel(s: String) = when (s) { "proses" -> "Diproses"; "selesai" -> "Selesai"; else -> "Baru" }

    private fun csvCell(v: Any?): String { val s = v?.toString() ?: ""; return if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s }

    suspend fun csv(ctx: Context, items: List<Item>, name: String, clean: Boolean): File {
        val f = File(dir(ctx, "export"), name.safeName() + "_" + Fmt.stamp() + ".csv")
        val sb = StringBuilder("\uFEFF").append(headers(clean).joinToString(",") { csvCell(it) }).append("\r\n")
        rows(items, clean).forEach { r -> sb.append(r.joinToString(",") { csvCell(it) }).append("\r\n") }
        f.writeText(sb.toString()); return f
    }

    private fun xmlEsc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "")
    private fun colName(i: Int): String { var n = i; var s = ""; do { s = ('A' + n % 26) + s; n = n / 26 - 1 } while (n >= 0); return s }

    /**
     * Excel (.xlsx) tanpa pustaka tambahan. Tampilan: baris judul tebal berwarna + dibekukan, filter otomatis, lebar kolom pas,
     * angka berformat ribuan (tetap angka agar bisa dijumlah/diurutkan), link bisa diklik.
     */
    suspend fun xlsx(ctx: Context, items: List<Item>, name: String, clean: Boolean, stamp: Boolean = true): File {
        val f = File(dir(ctx, "export"), name.safeName() + (if (stamp) "_" + Fmt.stamp() else "") + ".xlsx")
        val head = headers(clean)
        val all = listOf<List<Any?>>(head) + rows(items, clean)
        val lastCol = colName(head.size - 1)
        val widths = mutableListOf(40, 12, 18, 11, 48, 22, 22, 9, 18, 14, 18, 20, 10, 18).also { if (!clean) it.add(30); it.add(18); it.add(36) }
        val cols = widths.mapIndexed { k, w -> "<col min=\"${k + 1}\" max=\"${k + 1}\" width=\"$w\" customWidth=\"1\"/>" }.joinToString("")
        val moneyCols = setOf(8, 9, 10)
        val linkCol = 4
        val sheet = StringBuilder("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols>$cols</cols><sheetData>""")
        all.forEachIndexed { r, row ->
            sheet.append(if (r == 0) "<row r=\"1\" ht=\"24\" customHeight=\"1\">" else "<row r=\"${r + 1}\">")
            row.forEachIndexed { c, v ->
                val ref = colName(c) + (r + 1)
                when {
                    r == 0 -> sheet.append("<c r=\"$ref\" s=\"1\" t=\"inlineStr\"><is><t>${xmlEsc(v?.toString() ?: "")}</t></is></c>")
                    (v is Long || v is Int) -> sheet.append("<c r=\"$ref\"${if (c in moneyCols) " s=\"2\"" else ""}><v>$v</v></c>")
                    c == linkCol && v is String && v.startsWith("http") && v.length < 250 ->
                        sheet.append("<c r=\"$ref\" s=\"3\" t=\"str\"><f>HYPERLINK(\"${xmlEsc(v.replace("\"", "%22"))}\",\"${xmlEsc(v.replace("\"", "%22"))}\")</f><v>${xmlEsc(v)}</v></c>")
                    else -> sheet.append("<c r=\"$ref\" s=\"4\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xmlEsc(v?.toString() ?: "")}</t></is></c>")
                }
            }
            sheet.append("</row>")
        }
        sheet.append("</sheetData><autoFilter ref=\"A1:$lastCol${all.size}\"/></worksheet>")
        val styles = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="3"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font><font><u/><sz val="11"/><color rgb="FF0563C1"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF0B8A4E"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="5"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf><xf numFmtId="3" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
            put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Arsip" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            put("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            put("xl/styles.xml", styles)
            put("xl/worksheets/sheet1.xml", sheet.toString())
        }
        return f
    }

    // ------------------------------------------------------------------ ZIP folder
    suspend fun zip(ctx: Context, items: List<Item>, name: String, clean: Boolean): File {
        val f = File(dir(ctx, "export"), name.safeName() + "_" + Fmt.stamp() + ".zip")
        val tmp = dir(ctx, "share").let { File(it, "z${System.nanoTime()}").apply { mkdirs() } }
        val used = HashSet<String>()
        ZipOutputStream(f.outputStream()).use { z ->
            items.filter { it.kind == "file" }.forEach { it ->
                val src = if (clean) cleanCopy(ctx, it, tmp) else Repo.fileOf(it)
                if (src != null) {
                    var n = it.title.safeName(); var k = 1
                    while (!used.add(it.folder.safeName() + "/" + n)) { n = it.title.substringBeforeLast('.') + "_" + (++k) + "." + it.title.substringAfterLast('.', "bin"); }
                    z.putNextEntry(ZipEntry(it.folder.safeName() + "/" + n)); src.inputStream().use { i -> i.copyTo(z) }; z.closeEntry()
                }
            }
            val links = items.filter { it.kind == "link" }
            if (links.isNotEmpty()) {
                z.putNextEntry(ZipEntry("daftar-link.txt"))
                z.write(links.joinToString("\r\n\r\n") { it.title + "\r\n" + (it.url ?: "") + (if (it.sub == "inaproc" && it.dpp > 0) "\r\nTotal + PPN: " + Fmt.rupiah(it.total) else "") }.toByteArray())
                z.closeEntry()
            }
            z.putNextEntry(ZipEntry("daftar.csv"))
            val sb = StringBuilder("\uFEFF").append(headers(clean).joinToString(",") { csvCell(it) }).append("\r\n")
            rows(items, clean).forEach { r -> sb.append(r.joinToString(",") { csvCell(it) }).append("\r\n") }
            z.write(sb.toString().toByteArray()); z.closeEntry()
        }
        tmp.deleteRecursively()
        return f
    }

    // ------------------------------------------------------------------ bagikan
    fun shareFiles(ctx: Context, files: List<File>, mime: String = "*/*", subject: String? = null, text: String? = null) {
        val uris = ArrayList(files.map { uriFor(ctx, it) })
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.type = if (uris.size == 1) mime else "*/*"
        subject?.let { i.putExtra(Intent.EXTRA_SUBJECT, it) }; text?.let { i.putExtra(Intent.EXTRA_TEXT, it) }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Kirim ke…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareText(ctx: Context, text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(i, "Kirim ke…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Siapkan berkas untuk dibagikan; bersih = tanpa data tersembunyi. */
    fun prepareShare(ctx: Context, items: List<Item>, clean: Boolean): List<File> {
        val tmp = File(dir(ctx, "share"), "s${System.nanoTime()}").apply { mkdirs() }
        return items.filter { it.kind == "file" }.mapNotNull { if (clean) cleanCopy(ctx, it, tmp) else Repo.fileOf(it)?.let { src -> File(tmp, it.title.safeName()).also { d -> src.copyTo(d, true) } } }
    }
}
