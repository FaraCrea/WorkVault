package com.faracreative.workvault.notif

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.faracreative.workvault.MainActivity
import com.faracreative.workvault.util.Fmt

object Notifs {
    const val CH_PRICE = "price"
    const val CH_REMIND = "remind"
    const val CH_PC = "pc"
    const val CH_BACKUP = "backup"
    const val CH_UPDATE = "update"

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PRICE, "Harga berubah", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Kabar saat harga produk INAPROC yang disimpan berubah" })
        nm.createNotificationChannel(NotificationChannel(CH_REMIND, "Pengingat", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Pengingat tindak lanjut arsip" })
        nm.createNotificationChannel(NotificationChannel(CH_PC, "Koneksi PC", NotificationManager.IMPORTANCE_LOW).apply { description = "Tampil selama koneksi PC aktif" })
        nm.createNotificationChannel(NotificationChannel(CH_UPDATE, "Pembaruan aplikasi", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Kabar saat versi WorkVault yang lebih baru tersedia" })
        nm.createNotificationChannel(NotificationChannel(CH_BACKUP, "Cadangan", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Pengingat dan kabar cadangan arsip" })
    }

    fun canPost(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(ctx: Context, id: Long): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP; putExtra("openId", id) }
        return PendingIntent.getActivity(ctx, id.toInt(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun post(ctx: Context, nid: Int, n: android.app.Notification) {
        if (!canPost(ctx)) return
        try { NotificationManagerCompat.from(ctx).notify(nid, n) } catch (_: SecurityException) {}
    }

    fun priceChanged(ctx: Context, title: String, old: Long, new: Long, id: Long) {
        val up = new > old
        val n = NotificationCompat.Builder(ctx, CH_PRICE).setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(if (up) "Harga naik" else "Harga turun")
            .setContentText("$title: ${Fmt.rupiah(old)} → ${Fmt.rupiah(new)}")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title\n${Fmt.rupiah(old)} → ${Fmt.rupiah(new)} (${if (up) "naik" else "turun"} ${Fmt.rupiah(Math.abs(new - old))})"))
            .setContentIntent(openApp(ctx, id)).setAutoCancel(true).build()
        post(ctx, 10_000 + (id % 50_000).toInt(), n)
    }

    fun priceTarget(ctx: Context, title: String, now: Long, target: Long, id: Long) {
        val n = NotificationCompat.Builder(ctx, CH_PRICE).setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle("Harga mencapai batas")
            .setContentText("$title: ${Fmt.rupiah(now)} (batas ${Fmt.rupiah(target)})")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title — total sekarang ${Fmt.rupiah(now)}, di bawah atau sama dengan batasmu ${Fmt.rupiah(target)}."))
            .setContentIntent(openApp(ctx, id)).setAutoCancel(true).build()
        post(ctx, 10_000 + (id % 50_000).toInt(), n)
    }

    fun update(ctx: Context, version: String) {
        val i = Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP; putExtra("openUpdate", true) }
        val pi = PendingIntent.getActivity(ctx, 77, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CH_UPDATE).setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("WorkVault $version tersedia").setContentText("Ketuk untuk melihat yang baru dan memperbarui.")
            .setContentIntent(pi).setAutoCancel(true).build()
        post(ctx, 7700, n)
    }

    fun backup(ctx: Context, text: String) {
        val n = NotificationCompat.Builder(ctx, CH_BACKUP).setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Cadangan WorkVault").setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(ctx, 0)).setAutoCancel(true).build()
        post(ctx, 90_001, n)
    }

    fun reminder(ctx: Context, title: String, id: Long) {
        val n = NotificationCompat.Builder(ctx, CH_REMIND).setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Pengingat arsip").setContentText(title)
            .setContentIntent(openApp(ctx, id)).setAutoCancel(true).build()
        post(ctx, 70_000 + (id % 50_000).toInt(), n)
    }
}
