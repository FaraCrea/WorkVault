package com.faracreative.workvault.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Source(val name: String, val type: String, val allowed: Boolean)

data class Rules(
    val wa: Boolean = true,
    val wab: Boolean = true,
    val outlook: Boolean = true,
    val keywordMode: Boolean = false,
    val sources: List<Source> = emptyList(),
    val keywords: List<String> = listOf("Penawaran", "Invoice", "Spesifikasi", "PO", "Katalog"),
) {
    fun toJson(): String = JSONObject().apply {
        put("wa", wa); put("wab", wab); put("outlook", outlook); put("kw", keywordMode)
        put("sources", JSONArray().also { a -> sources.forEach { a.put(JSONObject().put("n", it.name).put("t", it.type).put("a", it.allowed)) } })
        put("keywords", JSONArray(keywords))
    }.toString()

    companion object {
        fun fromJson(s: String?): Rules {
            if (s.isNullOrBlank()) return Rules()
            return try {
                val o = JSONObject(s)
                val src = o.optJSONArray("sources")?.let { a ->
                    (0 until a.length()).map { i -> a.getJSONObject(i).let { Source(it.getString("n"), it.optString("t", "Kontak"), it.optBoolean("a", true)) } }
                } ?: emptyList()
                val kw = o.optJSONArray("keywords")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: Rules().keywords
                Rules(o.optBoolean("wa", true), o.optBoolean("wab", true), o.optBoolean("outlook", true), o.optBoolean("kw", false), src, kw)
            } catch (e: Exception) { Rules() }
        }
    }
}

data class WatchTree(val uri: String, val label: String, val watermark: Long)

private fun migrateTheme(id: String) = when (id) { "malam", "hutan" -> "arang"; "senja" -> "mocha"; else -> id }

/** Pengaturan ringan (SharedPreferences) yang bisa diamati UI. */
class Settings(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("wv", Context.MODE_PRIVATE)

    // ---- cek harga otomatis (0 = mati)
    private val _priceHours = MutableStateFlow(p.getInt("priceHours", 72))
    val priceHours: StateFlow<Int> = _priceHours
    fun setPriceHours(v: Int) { _priceHours.value = v; p.edit().putInt("priceHours", v).apply() }
    private val _priceWifi = MutableStateFlow(p.getBoolean("priceWifi", true))
    val priceWifiOnly: StateFlow<Boolean> = _priceWifi
    fun setPriceWifiOnly(v: Boolean) { _priceWifi.value = v; p.edit().putBoolean("priceWifi", v).apply() }
    private val _priceCharging = MutableStateFlow(p.getBoolean("priceCharging", true))
    val priceChargingOnly: StateFlow<Boolean> = _priceCharging
    fun setPriceChargingOnly(v: Boolean) { _priceCharging.value = v; p.edit().putBoolean("priceCharging", v).apply() }
    private val _lastPrice = MutableStateFlow(p.getLong("lastPriceRun", 0))
    val lastPriceRun: StateFlow<Long> = _lastPrice
    fun markPriceRun() { val t = System.currentTimeMillis(); _lastPrice.value = t; p.edit().putLong("lastPriceRun", t).apply() }

    // ---- penyimpanan berkas: folder induk WorkVault (akar penyimpanan) (terlihat di File Manager)
    private val _shared = MutableStateFlow(p.getBoolean("sharedStorage", true))
    val sharedStorage: StateFlow<Boolean> = _shared
    fun setSharedStorage(v: Boolean) { _shared.value = v; p.edit().putBoolean("sharedStorage", v).apply() }

    // ---- cadangan & sinkron ke folder (mis. Google Drive)
    private val _syncTree = MutableStateFlow(p.getString("syncTree", null))
    val syncTree: StateFlow<String?> = _syncTree
    fun setSyncTree(v: String?) { _syncTree.value = v; p.edit().putString("syncTree", v).apply() }
    private val _autoBackup = MutableStateFlow(p.getInt("autoBackupDays", 0))
    val autoBackupDays: StateFlow<Int> = _autoBackup
    fun setAutoBackupDays(v: Int) { _autoBackup.value = v; p.edit().putInt("autoBackupDays", v).apply() }
    private val _backupFiles = MutableStateFlow(p.getBoolean("backupFiles", true))
    val backupIncludeFiles: StateFlow<Boolean> = _backupFiles
    fun setBackupIncludeFiles(v: Boolean) { _backupFiles.value = v; p.edit().putBoolean("backupFiles", v).apply() }
    private val _lastBackup = MutableStateFlow(p.getLong("lastBackup", 0))
    val lastBackup: StateFlow<Long> = _lastBackup
    private val _lastBackupMsg = MutableStateFlow(p.getString("lastBackupMsg", "") ?: "")
    val lastBackupMsg: StateFlow<String> = _lastBackupMsg
    fun markBackup(ok: Boolean, msg: String) {
        if (ok) { val t = System.currentTimeMillis(); _lastBackup.value = t; p.edit().putLong("lastBackup", t).apply() }
        _lastBackupMsg.value = msg; p.edit().putString("lastBackupMsg", msg).putLong("lastBackupTry", System.currentTimeMillis()).apply()
    }
    var lastBackupTry: Long
        get() = p.getLong("lastBackupTry", 0)
        set(v) { p.edit().putLong("lastBackupTry", v).apply() }
    var lastBackupRemind: Long
        get() = p.getLong("lastBackupRemind", 0)
        set(v) { p.edit().putLong("lastBackupRemind", v).apply() }

    // ---- aturan folder otomatis (chat/pengirim -> folder) & pencarian tersimpan
    private fun loadRules(): Map<String, String> = try { val o = org.json.JSONObject(p.getString("folderRules", "{}") ?: "{}"); o.keys().asSequence().associateWith { o.getString(it) } } catch (e: Exception) { emptyMap() }
    private val _folderRules = MutableStateFlow(loadRules())
    val folderRules: StateFlow<Map<String, String>> = _folderRules
    fun setRule(key: String, folder: String) { val m = _folderRules.value + (key to folder); _folderRules.value = m; p.edit().putString("folderRules", org.json.JSONObject(m as Map<*, *>).toString()).apply() }
    fun renameFolderInRules(old: String, new: String) {
        val m = _folderRules.value.mapValues { (_, v) -> if (v == old) new else v }
        _folderRules.value = m; p.edit().putString("folderRules", org.json.JSONObject(m as Map<*, *>).toString()).apply()
    }
    fun removeRule(key: String) { val m = _folderRules.value - key; _folderRules.value = m; p.edit().putString("folderRules", org.json.JSONObject(m as Map<*, *>).toString()).apply() }
    private fun loadSaved(): List<String> = try { val a = org.json.JSONArray(p.getString("savedSearches", "[]") ?: "[]"); (0 until a.length()).map { a.getString(it) } } catch (e: Exception) { emptyList() }
    private val _saved = MutableStateFlow(loadSaved())
    val savedSearches: StateFlow<List<String>> = _saved
    private fun putSaved(l: List<String>) { _saved.value = l; p.edit().putString("savedSearches", org.json.JSONArray(l).toString()).apply() }
    fun saveSearch(q: String) { val t = q.trim(); if (t.isNotEmpty() && t !in _saved.value) putSaved((listOf(t) + _saved.value).take(12)) }
    fun removeSearch(q: String) = putSaved(_saved.value - q)

    // ---- sertakan file yang KIRIM sendiri (folder "Sent" di WhatsApp Documents); bawaan mati
    private val _watchSent = MutableStateFlow(p.getBoolean("watchSent", false))
    val watchSent: StateFlow<Boolean> = _watchSent
    fun setWatchSent(v: Boolean) { _watchSent.value = v; p.edit().putBoolean("watchSent", v).apply() }

    // ---- deteksi link di clipboard saat aplikasi dibuka (bawaan nyala)
    private val _clipDetect = MutableStateFlow(p.getBoolean("clipDetect", true))
    val clipDetect: StateFlow<Boolean> = _clipDetect
    fun setClipDetect(v: Boolean) { _clipDetect.value = v; p.edit().putBoolean("clipDetect", v).apply() }
    var lastClip: String
        get() = p.getString("lastClip", "") ?: ""
        set(v) { p.edit().putString("lastClip", v).apply() }

    // ---- tag otomatis menurut situs (Instagram, Shopee, Maps, ...): bawaan nyala
    private val _autoTag = MutableStateFlow(p.getBoolean("autoTag", true))
    val autoTag: StateFlow<Boolean> = _autoTag
    fun setAutoTag(v: Boolean) { _autoTag.value = v; p.edit().putBoolean("autoTag", v).apply() }

    // ---- tangkapan layar: pasangkan dengan link (bawaan nyala), catat semua (bawaan mati), baca teks otomatis saat di-charge (bawaan mati)
    private val _pairShots = MutableStateFlow(p.getBoolean("pairShots", true))
    val pairShots: StateFlow<Boolean> = _pairShots
    fun setPairShots(v: Boolean) { _pairShots.value = v; p.edit().putBoolean("pairShots", v).apply() }
    private val _watchShots = MutableStateFlow(p.getBoolean("watchShots", false))
    val watchShots: StateFlow<Boolean> = _watchShots
    fun setWatchShots(v: Boolean) { _watchShots.value = v; p.edit().putBoolean("watchShots", v).apply() }
    private val _shotOcr = MutableStateFlow(p.getBoolean("shotOcr", false))
    val shotOcr: StateFlow<Boolean> = _shotOcr
    fun setShotOcr(v: Boolean) { _shotOcr.value = v; p.edit().putBoolean("shotOcr", v).apply() }
    var shotMark: Long
        get() = p.getLong("shotMark", 0L)
        set(v) { p.edit().putLong("shotMark", v).apply() }

    // ---- Sampah (tempat sampah 30 hari): on = hapus masuk Sampah dulu | off = langsung hapus permanen
    private val _trashOn = MutableStateFlow(p.getBoolean("trashEnabled", true))
    val trashEnabled: StateFlow<Boolean> = _trashOn
    fun setTrashEnabled(v: Boolean) { _trashOn.value = v; p.edit().putBoolean("trashEnabled", v).apply() }

    // ---- cara menyimpan file dari folder pantauan: "ref" = asli WhatsApp dulu (tanpa salinan) | "copy" = salin semua
    private val _storageMode = MutableStateFlow(p.getString("storageMode", "ref") ?: "ref")
    val storageMode: StateFlow<String> = _storageMode
    fun setStorageMode(v: String) { _storageMode.value = v; p.edit().putString("storageMode", v).apply() }
    private val _autoSecure = MutableStateFlow(p.getBoolean("autoSecure", true))
    val autoSecure: StateFlow<Boolean> = _autoSecure
    fun setAutoSecure(v: Boolean) { _autoSecure.value = v; p.edit().putBoolean("autoSecure", v).apply() }

    // ---- pembaruan otomatis (GitHub)
    private val _autoUpdate = MutableStateFlow(p.getBoolean("autoUpdate", true))
    val autoUpdate: StateFlow<Boolean> = _autoUpdate
    fun setAutoUpdate(v: Boolean) { _autoUpdate.value = v; p.edit().putBoolean("autoUpdate", v).apply() }
    var lastUpdateCheck: Long
        get() = p.getLong("lastUpdateCheck", 0L)
        set(v) { p.edit().putLong("lastUpdateCheck", v).apply() }
    var lastUpdateNotified: String
        get() = p.getString("lastUpdateNotified", "") ?: ""
        set(v) { p.edit().putString("lastUpdateNotified", v).apply() }

    // ---- PPN harga INAPROC (persen). Harga dasar = harga di halaman / (1 + PPN).
    private val _ppn = MutableStateFlow(p.getFloat("ppnPct", 12f).toDouble())
    val ppnPct: StateFlow<Double> = _ppn
    fun setPpnPct(v: Double) { _ppn.value = v; p.edit().putFloat("ppnPct", v.toFloat()).apply() }

    // ---- geser kiri/kanan di Beranda: "folder" (ganti folder) | "type" (ganti Semua/Link/File) | "off"
    private val _swipe = MutableStateFlow(p.getString("swipeMode", "folder") ?: "folder")
    val swipeMode: StateFlow<String> = _swipe
    fun setSwipeMode(v: String) { _swipe.value = v; p.edit().putString("swipeMode", v).apply() }

    // ---- status tindak lanjut (Baru/Diproses/Selesai): global, bawaan mati
    private val _showStatus = MutableStateFlow(p.getBoolean("showStatus", false))
    val showStatus: StateFlow<Boolean> = _showStatus
    fun setShowStatus(v: Boolean) { _showStatus.value = v; p.edit().putBoolean("showStatus", v).apply() }

    // ---- kunci aplikasi (memakai kunci layar HP: PIN / pola / sidik jari)
    private val _lock = MutableStateFlow(p.getBoolean("lockOn", false))
    val lockOn: StateFlow<Boolean> = _lock
    fun setLockOn(v: Boolean) { _lock.value = v; p.edit().putBoolean("lockOn", v).apply() }
    private val _blockShot = MutableStateFlow(p.getBoolean("blockShot", false))
    val blockShot: StateFlow<Boolean> = _blockShot
    fun setBlockShot(v: Boolean) { _blockShot.value = v; p.edit().putBoolean("blockShot", v).apply() }
    private val _lockSec =MutableStateFlow(p.getInt("lockSec", 30))
    val lockSec: StateFlow<Int> = _lockSec
    fun setLockSec(v: Int) { _lockSec.value = v; p.edit().putInt("lockSec", v).apply() }

    /** Kunci "Ingat PC ini": PC yang pernah masuk dengan kode tidak perlu mengetik kode lagi selama 30 hari. Kosong = belum ada. */
    var pcTrust: String
        get() = p.getString("pcTrust", "") ?: ""
        set(v) { p.edit().putString("pcTrust", v).apply() }

    var linkTipDismissed: Boolean
        get() = p.getBoolean("linkTipDismissed", false)
        set(v) { p.edit().putBoolean("linkTipDismissed", v).apply() }

    private val _theme = MutableStateFlow(migrateTheme(p.getString("theme", "zamrud") ?: "zamrud"))
    val theme: StateFlow<String> = _theme
    fun setTheme(v: String) { _theme.value = v; p.edit().putString("theme", v).apply() }

    private val _font = MutableStateFlow(p.getFloat("font", 1.0f))
    val fontScale: StateFlow<Float> = _font
    fun setFontScale(v: Float) { _font.value = v; p.edit().putFloat("font", v).apply() }

    private val _showSender = MutableStateFlow(p.getBoolean("showSender", true))
    val showSender: StateFlow<Boolean> = _showSender
    fun setShowSender(v: Boolean) { _showSender.value = v; p.edit().putBoolean("showSender", v).apply() }

    private val _rules = MutableStateFlow(Rules.fromJson(p.getString("rules", null)))
    val rules: StateFlow<Rules> = _rules
    @Synchronized fun updateRules(f: (Rules) -> Rules) {
        val n = f(_rules.value); _rules.value = n; p.edit().putString("rules", n.toJson()).apply()
    }

    private val _trees = MutableStateFlow(loadTrees())
    val trees: StateFlow<List<WatchTree>> = _trees
    private fun loadTrees(): List<WatchTree> = try {
        val a = JSONArray(p.getString("trees", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> WatchTree(o.getString("u"), o.optString("l", "Folder"), o.optLong("w", 0)) } }
    } catch (e: Exception) { emptyList() }
    @Synchronized fun updateTrees(f: (List<WatchTree>) -> List<WatchTree>) {
        val n = f(_trees.value); _trees.value = n
        p.edit().putString("trees", JSONArray().also { a -> n.forEach { a.put(JSONObject().put("u", it.uri).put("l", it.label).put("w", it.watermark)) } }.toString()).apply()
    }

    var lastFolder: String
        get() = p.getString("lastFolder", "") ?: ""
        set(v) { p.edit().putString("lastFolder", v).apply() }

    var foldersSeeded: Boolean
        get() = p.getBoolean("foldersSeeded", false)
        set(v) { p.edit().putBoolean("foldersSeeded", v).apply() }

    var autoFolderTried: Boolean
        get() = p.getBoolean("autoFolderTried", false)
        set(v) { p.edit().putBoolean("autoFolderTried", v).apply() }

    var onboardingDone: Boolean
        get() = p.getBoolean("onb", false)
        set(v) { p.edit().putBoolean("onb", v).apply() }

    private val _lastCapture = MutableStateFlow(p.getLong("lastCapture", 0))
    val lastCapture: StateFlow<Long> = _lastCapture
    fun markCapture() { val t = System.currentTimeMillis(); _lastCapture.value = t; p.edit().putLong("lastCapture", t).apply() }

    // Petunjuk pengirim untuk file: notifikasi WhatsApp menyebut nama file + pengirim.
    @Synchronized fun addHint(file: String, name: String, chat: String, source: String) {
        val a = try { JSONArray(p.getString("hints", "[]")) } catch (e: Exception) { JSONArray() }
        val out = JSONArray()
        for (i in maxOf(0, a.length() - 59) until a.length()) out.put(a.get(i))
        out.put(JSONObject().put("f", file).put("n", name).put("c", chat).put("s", source).put("t", System.currentTimeMillis()))
        p.edit().putString("hints", out.toString()).apply()
    }

    data class Hint(val file: String, val name: String, val chat: String, val source: String, val at: Long)

    @Synchronized fun findHint(displayName: String, now: Long): Hint? {
        val a = try { JSONArray(p.getString("hints", "[]")) } catch (e: Exception) { return null }
        val base = displayName.substringBeforeLast('.').lowercase()
        for (i in a.length() - 1 downTo 0) {
            val o = a.getJSONObject(i)
            val f = o.getString("f").lowercase()
            if (now - o.getLong("t") > 6 * 3600_000L) continue
            if (f.contains(base) || base.contains(f.substringBeforeLast('.'))) {
                return Hint(o.getString("f"), o.getString("n"), o.getString("c"), o.getString("s"), o.getLong("t"))
            }
        }
        return null
    }
}
