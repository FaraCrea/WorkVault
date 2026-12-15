package com.faracreative.workvault.util

import com.faracreative.workvault.data.Settings
import com.faracreative.workvault.data.Source

/** Menentukan apakah sebuah pesan/file ditangkap, sesuai Aturan sumber. Sumber baru otomatis tercatat. */
object RuleEngine {
    fun appAllowed(s: Settings, pkg: String): Boolean {
        val r = s.rules.value
        return when (pkg) {
            "com.whatsapp" -> r.wa
            "com.whatsapp.w4b" -> r.wab
            "com.microsoft.office.outlook" -> r.outlook
            "com.android.shell" -> com.faracreative.workvault.BuildConfig.DEBUG  // hanya build debug: uji lewat `cmd notification post`
            else -> false
        }
    }

    /** @param sourceName nama grup (jika grup) atau nama kontak. */
    fun allow(s: Settings, sourceName: String, isGroup: Boolean, text: String): Boolean {
        val name = sourceName.trim()
        if (name.isBlank()) return true
        var r = s.rules.value
        var src = r.sources.firstOrNull { it.name.equals(name, true) }
        if (src == null) {
            s.updateRules { it.copy(sources = it.sources + Source(name, if (isGroup) "Grup" else "Kontak", true)) }
            r = s.rules.value
            src = Source(name, "", true)
        }
        if (!src.allowed) return false
        if (r.keywordMode) {
            val t = text.lowercase()
            if (r.keywords.none { it.isNotBlank() && t.contains(it.lowercase()) }) return false
        }
        return true
    }
}
