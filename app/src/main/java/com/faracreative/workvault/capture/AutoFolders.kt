package com.faracreative.workvault.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File

/** Deteksi otomatis folder dokumen WhatsApp (dan WhatsApp Business) di HP. */
object AutoFolders {
    data class Found(val label: String, val path: String)

    fun hasAccess(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /** Layar izin "Akses semua file" milik WorkVault (Android 11+). Android 10 ke bawah memakai dialog izin biasa. */
    fun accessIntent(ctx: Context): Intent? =
        if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        else null

    fun detect(): List<Found> {
        val root = Environment.getExternalStorageDirectory()
        val c = listOf(
            Found("WhatsApp Documents", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents"),
            Found("WhatsApp Documents", "WhatsApp/Media/WhatsApp Documents"),
            Found("WhatsApp Business Documents", "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Documents"),
            Found("WhatsApp Business Documents", "WhatsApp Business/Media/WhatsApp Business Documents"),
        )
        val seen = HashSet<String>()
        return c.map { Found(it.label, File(root, it.path).absolutePath) }.filter { File(it.path).isDirectory && seen.add(it.label) }
    }

    fun downloads(): Found? = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).takeIf { it.isDirectory }?.let { Found("Download", it.absolutePath) }
}
