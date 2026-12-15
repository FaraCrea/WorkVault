package com.faracreative.workvault.pc

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.faracreative.workvault.MainActivity
import com.faracreative.workvault.notif.Notifs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom

data class PcInfo(val on: Boolean = false, val url: String = "", val pin: String = "", val until: Long = 0, val error: String? = null)

object PcState {
    private val _s = MutableStateFlow(PcInfo())
    val state: StateFlow<PcInfo> = _s
    internal fun set(v: PcInfo) { _s.value = v }

    fun start(ctx: Context) { _s.value = PcInfo(); ContextCompat.startForegroundService(ctx, Intent(ctx, PcService::class.java).setAction("start")) }
    fun stop(ctx: Context) { ctx.startService(Intent(ctx, PcService::class.java).setAction("stop")) }
    /** Kirim arsip dari HP ke halaman PC yang sedang terbuka. @return false bila koneksi PC mati */
    fun push(ids: Collection<Long>): Boolean { val s = PcServer.live ?: return false; s.push(ids); return true }
    fun forgetPcs() { com.faracreative.workvault.data.Repo.settings.pcTrust = "" }
    fun extend(ctx: Context) { ctx.startService(Intent(ctx, PcService::class.java).setAction("extend")) }
}

/** Layanan latar depan sementara untuk server PC. Mati otomatis setelah 15 menit tidak dipakai agar baterai tetap irit; selama dipakai dari PC waktunya diperpanjang. */
class PcService : Service() {
    private var server: PcServer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val stopper = Runnable { shutdown() }
    private val ttl = 15 * 60_000L
    @Volatile private var lastBump = 0L
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    private var wakeLock: android.os.PowerManager.WakeLock? = null

    /** Ada permintaan dari PC: perpanjang waktu hidup (paling sering 1x per 20 detik). */
    private fun bump() {
        val now = System.currentTimeMillis(); if (now - lastBump < 20_000) return
        lastBump = now
        handler.post { if (server != null) { handler.removeCallbacks(stopper); handler.postDelayed(stopper, ttl); PcState.set(PcState.state.value.copy(until = System.currentTimeMillis() + ttl)) } }
    }

    /** Selama koneksi PC menyala, Wi-Fi dan prosesor dijaga tetap sigap supaya halaman di PC tidak tersendat saat layar HP mati. Dilepas saat koneksi mati. */
    private fun holdLocks() {
        runCatching {
            val wm = applicationContext.getSystemService(WIFI_SERVICE) as android.net.wifi.WifiManager
            @Suppress("DEPRECATION")
            wifiLock = wm.createWifiLock(if (Build.VERSION.SDK_INT >= 29) android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY else android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "wv:pc").apply { setReferenceCounted(false); acquire() }
        }
        runCatching {
            val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
            wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "wv:pc").apply { setReferenceCounted(false); acquire(4 * 3600_000L) }
        }
    }
    private fun dropLocks() { runCatching { wifiLock?.release() }; runCatching { wakeLock?.release() }; wifiLock = null; wakeLock = null }

    override fun onBind(i: Intent?): IBinder? = null

    /** Alamat lokal untuk PC: utamakan Wi-Fi, hotspot HP (ap/swlan), kabel USB (rndis/usb), lalu Ethernet. Data seluler diabaikan. */
    private fun localIp(): String? = try {
        // Nama antarmuka beragam antar merek HP; cukup singkirkan data seluler/VPN dan ambil alamat jaringan lokal (192.168.x, 10.x, 172.16-31.x).
        fun cellular(n: String) = n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("pdp") || n.startsWith("v4-") || n.startsWith("tun") || n.startsWith("ppp") || n.startsWith("dummy")
        fun rank(n: String) = when {
            n.startsWith("wlan") -> 0; n.startsWith("ap") || n.startsWith("swlan") -> 1; n.startsWith("rndis") || n.startsWith("usb") || n.startsWith("ncm") -> 2; n.startsWith("eth") -> 3; else -> 5
        }
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !cellular(it.name) }.sortedBy { rank(it.name) }
            .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>().firstOrNull { it.isSiteLocalAddress }?.hostAddress
    } catch (e: Exception) { null }

    private fun notif(url: String) = NotificationCompat.Builder(this, Notifs.CH_PC).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
        .setContentTitle("Koneksi PC aktif").setContentText(url + " · mati sendiri bila 15 menit tidak dipakai").setOngoing(true).setOnlyAlertOnce(true)
        .setContentIntent(android.app.PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE))
        .addAction(0, "Matikan", android.app.PendingIntent.getService(this, 1, Intent(this, PcService::class.java).setAction("stop"), android.app.PendingIntent.FLAG_IMMUTABLE))
        .build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "stop" -> { shutdown(); return START_NOT_STICKY }
            "extend" -> { if (server != null) { handler.removeCallbacks(stopper); handler.postDelayed(stopper, ttl); PcState.set(PcState.state.value.copy(until = System.currentTimeMillis() + ttl)) }; return START_NOT_STICKY }
        }
        val ip = localIp()
        // Wajib dipanggil cepat setelah startForegroundService.
        try {
            ServiceCompat.startForeground(this, 4242, notif(ip ?: "Mencari Wi-Fi…"), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        } catch (e: Exception) {
            PcState.set(PcInfo(error = "Android menolak menyalakan layanan: ${e.javaClass.simpleName}. Buka WorkVault lalu coba lagi.")); stopSelf(); return START_NOT_STICKY
        }
        if (ip == null) { PcState.set(PcInfo(error = "Belum ada jaringan lokal. Sambungkan HP ke Wi-Fi yang sama dengan PC, atau nyalakan Hotspot / Tethering USB, lalu coba lagi.")); shutdown(); return START_NOT_STICKY }
        if (server != null) return START_NOT_STICKY
        val pin = "%06d".format(SecureRandom().nextInt(1_000_000))
        var port = 8080; var srv: PcServer? = null
        for (p in 8080..8090) { try { srv = PcServer(p, pin) { bump() }.also { it.start() }; port = p; break } catch (_: Exception) { srv = null } }
        if (srv == null) { PcState.set(PcInfo(error = "Port 8080–8090 sedang dipakai aplikasi lain.")); shutdown(); return START_NOT_STICKY }
        server = srv; holdLocks()
        val url = "http://$ip:$port"
        PcState.set(PcInfo(on = true, url = url, pin = pin.substring(0, 3) + " " + pin.substring(3), until = System.currentTimeMillis() + ttl))
        (getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager).notify(4242, notif(url))
        handler.removeCallbacks(stopper); handler.postDelayed(stopper, ttl)
        return START_NOT_STICKY
    }

    private fun shutdown() {
        handler.removeCallbacks(stopper)
        server?.stop(); server = null; dropLocks()
        if (PcState.state.value.error == null) PcState.set(PcInfo())
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onDestroy() { server?.stop(); server = null; dropLocks(); handler.removeCallbacks(stopper); if (PcState.state.value.on) PcState.set(PcInfo()); super.onDestroy() }
}
