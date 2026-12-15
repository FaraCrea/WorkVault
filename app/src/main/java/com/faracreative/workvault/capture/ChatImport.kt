package com.faracreative.workvault.capture

import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Who
import com.faracreative.workvault.util.RuleEngine
import com.faracreative.workvault.util.Urls
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale

/** Mengimpor Ekspor Chat WhatsApp (.txt, tanpa media): menarik ratusan link lama sekaligus. */
object ChatImport {
    data class Result(val chat: String, val links: Int, val matched: Int, val added: Int)

    private val line = Regex("""^‎?\[?(\d{1,2}[/.]\d{1,2}[/.]\d{2,4}),?\s+(\d{1,2}[.:]\d{2})(?:[.:]\d{2})?(?:\s?[APap][Mm])?\]?\s*[-–]?\s*([^:]{1,80}?):\s(.*)$""")
    private val fmts = listOf("dd/MM/yy HH.mm", "dd/MM/yyyy HH.mm", "dd/MM/yy HH:mm", "dd/MM/yyyy HH:mm", "dd.MM.yy HH.mm", "d/M/yy HH.mm", "d/M/yyyy HH.mm")

    /** Baca ekspor chat dalam bentuk .txt maupun .zip (WhatsApp memberi .zip bila memilih "Sertakan media"). null bila bukan chat. */
    suspend fun importAny(input: InputStream, fileName: String): Result? {
        if (!fileName.endsWith(".zip", true)) return import(input, fileName)
        java.util.zip.ZipInputStream(input).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (!e.isDirectory && e.name.endsWith(".txt", true)) {
                    val label = if (fileName.startsWith("WhatsApp", true) || fileName.startsWith("Obrolan", true) || fileName.startsWith("Chat", true)) fileName else e.name.substringAfterLast('/')
                    return import(z, label)
                }
                e = z.nextEntry
            }
        }
        return null
    }

    /** Apakah .zip ini berisi chat WhatsApp? */
    fun zipHasChat(input: InputStream): Boolean {
        java.util.zip.ZipInputStream(input).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (!e.isDirectory && e.name.endsWith(".txt", true)) {
                    val buf = ByteArray(4096); val n = z.read(buf)
                    return n > 0 && looksLikeChat(String(buf, 0, n, Charsets.UTF_8))
                }
                e = z.nextEntry
            }
        }
        return false
    }

    fun chatNameFrom(fileName: String): String =
        fileName.removeSuffix(".txt").removeSuffix(".zip").replace(Regex("""^(WhatsApp Chat with|WhatsApp Chat dengan|Obrolan WhatsApp dengan|Chat WhatsApp dengan)\s*""", RegexOption.IGNORE_CASE), "").trim().ifBlank { "Chat WhatsApp" }

    fun looksLikeChat(sample: String): Boolean = sample.lineSequence().take(15).count { line.matches(it.trim()) } >= 2

    private fun parseTs(d: String, t: String): Long {
        val key = "$d $t"
        for (f in fmts) try { return SimpleDateFormat(f, Locale.US).apply { isLenient = false }.parse(key)!!.time } catch (_: Exception) {}
        return System.currentTimeMillis()
    }

    suspend fun import(input: InputStream, fileName: String): Result {
        val chat = chatNameFrom(fileName)
        data class M(val sender: String, val at: Long, val text: StringBuilder)
        val msgs = ArrayList<M>()
        input.bufferedReader(Charsets.UTF_8).forEachLine { raw ->
            val l = raw.replace("‎", "")
            val m = line.find(l)
            if (m != null) msgs += M(m.groupValues[3].trim(), parseTs(m.groupValues[1], m.groupValues[2]), StringBuilder(m.groupValues[4]))
            else if (msgs.isNotEmpty() && l.isNotBlank()) msgs.last().text.append('\n').append(l)
        }
        var links = 0; var matched = 0; var added = 0
        val s = Repo.settings
        val allowedChat = RuleEngine.allow(s, chat, true, "")  // mendaftarkan grup; kata kunci dicek per pesan
        for (m in msgs) {
            val urls = Urls.extract(m.text.toString())
            if (urls.isEmpty()) continue
            links += urls.size
            val rules = s.rules.value
            if (!allowedChat && rules.sources.firstOrNull { it.name.equals(chat, true) }?.allowed == false) continue
            if (rules.keywordMode && rules.keywords.none { it.isNotBlank() && m.text.toString().lowercase().contains(it.lowercase()) }) continue
            matched += urls.size
            for (u in urls) { if (added >= 3000) break; if (Repo.addLink(u, Who(m.sender, "WhatsApp", chat), at = m.at, enqueue = false) != null) added++ }
        }
        if (added > 0) com.faracreative.workvault.work.Jobs.enrichLinks(Repo.app)
        return Result(chat, links, matched, added)
    }
}
