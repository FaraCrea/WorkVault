package com.faracreative.workvault.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Who
import com.faracreative.workvault.util.RuleEngine
import com.faracreative.workvault.util.Urls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Membaca notifikasi WhatsApp/Outlook saat tiba (hitungan milidetik) dan mengunci link ke database lokal
 * sebelum pengirim sempat "Hapus untuk semua". Digerakkan sistem: tidak ada bot yang berjalan terus.
 */
class NotifService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fileRe = Regex("""([\p{L}\p{N}_\-. ()\[\]]{2,}\.(?:pdf|docx?|xlsx?|csv|pptx?))""", RegexOption.IGNORE_CASE)

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private data class Msg(val sender: String, val text: String)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!Repo.isReady()) return
        val pkg = sbn.packageName
        val s = Repo.settings
        if (!RuleEngine.appAllowed(s, pkg)) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val source = when (pkg) { "com.whatsapp" -> "WhatsApp"; "com.whatsapp.w4b" -> "WhatsApp Business"; else -> "Outlook" }

        var chatTitle: String? = null; var isGroup = false
        val msgs = ArrayList<Msg>()
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        if (style != null) {
            chatTitle = style.conversationTitle?.toString(); isGroup = style.isGroupConversation || !chatTitle.isNullOrBlank()
            style.messages.forEach { m -> m.text?.toString()?.let { msgs += Msg(m.person?.name?.toString() ?: chatTitle ?: "", it) } }
        } else {
            val ex = n.extras
            val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val lines = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }
            val big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            val bodies = lines ?: listOfNotNull(big ?: text)
            val subject = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            bodies.forEach { b ->
                val m = Regex("""^(.{1,60}?):\s(.+)$""", RegexOption.DOT_MATCHES_ALL).find(b)
                if (pkg != "com.microsoft.office.outlook" && m != null) { isGroup = true; chatTitle = title; msgs += Msg(m.groupValues[1], m.groupValues[2]) }
                else msgs += Msg(title, b + (subject?.let { " $it" } ?: ""))
            }
        }
        if (msgs.isEmpty()) return

        val chatLabel = when {
            pkg == "com.microsoft.office.outlook" -> "Email"
            isGroup && !chatTitle.isNullOrBlank() -> chatTitle!!
            else -> "Pribadi"
        }
        scope.launch {
            for (m in msgs) {
                val sender = m.sender.ifBlank { chatTitle ?: "Tidak dikenal" }
                if (sender.equals("Anda", true) || sender.equals("You", true)) continue
                // petunjuk nama file -> pengirim (dipakai pemindai folder)
                fileRe.findAll(m.text).forEach { f -> s.addHint(f.groupValues[1].trim(), sender, chatLabel, source) }
                val urls = Urls.extract(m.text)
                if (urls.isEmpty()) continue
                val sourceName = if (chatLabel == "Pribadi" || chatLabel == "Email") sender else chatLabel
                if (!RuleEngine.allow(s, sourceName, chatLabel != "Pribadi" && chatLabel != "Email", m.text)) continue
                for (u in urls) Repo.addLink(u, Who(sender, source, chatLabel))
            }
        }
    }
}
