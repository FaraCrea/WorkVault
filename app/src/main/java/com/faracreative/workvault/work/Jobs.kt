package com.faracreative.workvault.work

import android.content.Context
import android.provider.MediaStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.notif.Notifs
import com.faracreative.workvault.capture.Watcher
import kotlinx.coroutines.delay
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Semua pekerjaan latar belakang dijadwalkan lewat WorkManager dengan batasan baterai.
 * Tidak ada layanan yang terus hidup dan tidak ada polling: semuanya digerakkan kejadian.
 */
object Jobs {
    private val battery = Constraints.Builder().setRequiresBatteryNotLow(true)

    // Membaca satu halaman link itu ringan (satu unduhan teks), jadi hanya butuh jaringan; tidak menunggu baterai.
    private fun linkConstraints() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Antrean pembacaan halaman: satu pekerja berurutan; item baru yang masuk saat berjalan ikut terproses (loop mengecek ulang). */
    fun enrichLinks(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<EnrichLinksWorker>().setConstraints(linkConstraints()).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("enrich_links", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    /** Percobaan ulang untuk halaman yang gagal dibaca (jaringan putus, dll). */
    fun enrichLinksLater(ctx: Context, minutes: Long) {
        val req = OneTimeWorkRequestBuilder<EnrichLinksWorker>().setConstraints(linkConstraints()).setInitialDelay(minutes, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("enrich_links_retry", ExistingWorkPolicy.REPLACE, req)
    }

    fun enrichFilesLater(ctx: Context, minutes: Long) {
        val req = OneTimeWorkRequestBuilder<EnrichFilesWorker>().setInitialDelay(minutes, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("enrich_files_later", ExistingWorkPolicy.REPLACE, req)
    }

    fun enrichFiles(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<EnrichFilesWorker>()
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("enrich_files", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    /** Baca teks tangkapan layar: hanya saat HP di-charge. */
    fun enrichShots(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<EnrichFilesWorker>().setConstraints(Constraints.Builder().setRequiresCharging(true).build()).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("enrich_shots", ExistingWorkPolicy.REPLACE, req)
    }

    /** Pemicu berbasis kejadian: dijalankan sistem hanya saat MediaStore berubah (file baru mendarat). */
    fun armContentTrigger(ctx: Context) {
        // Pencatatan file baru ringan (hanya daftar folder + sidik jari), jadi TIDAK menunggu baterai; pembacaan isi (OCR) tetap menunggu baterai tidak lemah.
        val c = Constraints.Builder()
            .addContentUriTrigger(MediaStore.Files.getContentUri("external"), true)
            .setTriggerContentUpdateDelay(20, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(3, TimeUnit.MINUTES).build()
        val req = OneTimeWorkRequestBuilder<ScanWorker>().setConstraints(c).addTag("trigger").build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("scan_trigger", ExistingWorkPolicy.REPLACE, req)
    }

    fun scheduleAll(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        // Cadangan bila pemicu terlewat: 6 jam sekali, hanya saat baterai tidak lemah.
        wm.enqueueUniquePeriodicWork("scan_periodic", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ScanWorker>(6, TimeUnit.HOURS).build())
        wm.enqueueUniquePeriodicWork("purge_daily", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<PurgeWorker>(24, TimeUnit.HOURS).setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build())
        wm.enqueueUniquePeriodicWork("backup_remind", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BackupReminderWorker>(1, TimeUnit.DAYS).setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build())
        wm.enqueueUniquePeriodicWork("update_check", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.DAYS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build()).build())
        schedulePrice(ctx)
        scheduleBackup(ctx)
        armContentTrigger(ctx)
    }

    /** Cek harga otomatis sesuai pengaturan: mati / 12 jam / 1, 3, 7 hari. Syarat Wi-Fi dan di-charge bisa dimatikan. */
    fun schedulePrice(ctx: Context) {
        val wm = WorkManager.getInstance(ctx); val s = Repo.settings
        val hours = s.priceHours.value
        if (hours <= 0) { wm.cancelUniqueWork("price_auto"); return }
        val c = Constraints.Builder().setRequiresBatteryNotLow(true)
            .setRequiredNetworkType(if (s.priceWifiOnly.value) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(s.priceChargingOnly.value).build()
        wm.enqueueUniquePeriodicWork("price_auto", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<PriceWorker>(hours.toLong(), TimeUnit.HOURS).setConstraints(c).build())
        wm.cancelUniqueWork("price_daily")
    }

    /** Cadangan otomatis ke folder pilihan (harian / mingguan): hanya saat di-charge + Wi-Fi + baterai tidak lemah. */
    fun scheduleBackup(ctx: Context) {
        val wm = WorkManager.getInstance(ctx); val s = Repo.settings
        val days = s.autoBackupDays.value
        if (days <= 0 || s.syncTree.value == null) { wm.cancelUniqueWork("backup_auto"); return }
        val c = Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresCharging(true).setRequiredNetworkType(NetworkType.UNMETERED).build()
        wm.enqueueUniquePeriodicWork("backup_auto", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<BackupWorker>(days.toLong(), TimeUnit.DAYS).setConstraints(c).build())
    }

    fun scanNow(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork("scan_now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ScanWorker>().build())
    }

    fun scheduleReminder(ctx: Context, id: Long, at: Long) {
        val delay = (at - System.currentTimeMillis()).coerceAtLeast(1000)
        val req = OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putLong("id", id).build()).addTag("remind_$id").build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("remind_$id", ExistingWorkPolicy.REPLACE, req)
    }

    fun cancelReminder(ctx: Context, id: Long) { WorkManager.getInstance(ctx).cancelUniqueWork("remind_$id") }
}

class EnrichLinksWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val tried = HashSet<Long>()
        var needRetry = false
        while (true) {
            val batch = Repo.dao.pendingEnrich().filter { it.kind == "link" && it.id !in tried }.take(25)
            if (batch.isEmpty()) break
            for (it in batch) {
                tried += it.id
                try { Repo.enrich(it.id) }
                catch (e: IOException) {
                    if (it.enrichTries >= 2) Repo.markEnrichGaveUp(it.id)
                    else { Repo.dao.byId(it.id)?.let { x -> Repo.dao.update(x.copy(enrichTries = x.enrichTries + 1)) }; needRetry = true }
                } catch (e: Exception) { Repo.markEnrichGaveUp(it.id) }
                delay(300)
            }
        }
        if (needRetry) Jobs.enrichLinksLater(applicationContext, 5)
        return Result.success()
    }
}

class EnrichFilesWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val tried = HashSet<Long>()
        // Tidak sedang di-charge: baca isi paling banyak 12 file per giliran lalu istirahat 30 menit, supaya tumpukan besar (mis. ratusan file lama) tidak menguras baterai.
        // Sedang di-charge: selesaikan semuanya.
        val bm = applicationContext.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
        val charging = bm.isCharging
        val limit = if (charging) Int.MAX_VALUE else 12
        // tangkapan layar hanya dibaca saat di-charge
        fun ok(it: com.faracreative.workvault.data.Item) = it.kind == "file" && (charging || !com.faracreative.workvault.capture.Shots.isShot(it.origPath))
        var done = 0
        while (done < limit) {
            val batch = Repo.dao.pendingEnrich().filter { ok(it) && it.id !in tried }.take(minOf(10, limit - done))
            if (batch.isEmpty()) break
            for (it in batch) { tried += it.id; done++; try { Repo.enrich(it.id) } catch (e: Throwable) { Repo.markEnrichGaveUp(it.id) } }
        }
        if (done >= limit && Repo.dao.pendingEnrich().any { ok(it) && it.id !in tried }) Jobs.enrichFilesLater(applicationContext, 30)
        return Result.success()
    }
}

class ScanWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        try { Watcher.scanAll(applicationContext, false) } catch (_: Throwable) {}
        try { com.faracreative.workvault.capture.Shots.scan(applicationContext) } catch (_: Throwable) {}
        if (tags.contains("trigger")) Jobs.armContentTrigger(applicationContext)
        return Result.success()
    }
}

class PriceWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        if (Repo.settings.priceHours.value <= 0) return Result.success()
        for (it in Repo.dao.activeInaproc()) { Repo.refreshPrice(it.id, notify = true); delay(1500) }
        Repo.settings.markPriceRun()
        return Result.success()
    }
}

class BackupWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val s = Repo.settings
        val tree = s.syncTree.value ?: return Result.success()
        return try {
            val msg = com.faracreative.workvault.export.BackupManager.syncToTree(applicationContext, android.net.Uri.parse(tree), s.backupIncludeFiles.value)
            s.markBackup(true, msg); Result.success()
        } catch (e: Exception) {
            s.markBackup(false, "Gagal: ${e.message}")
            Notifs.backup(applicationContext, "Cadangan otomatis gagal: ${e.message ?: "folder tujuan tidak bisa diakses"}. Buka WorkVault → Pengaturan → Cadangan.")
            Result.success()
        }
    }
}

/** Pengingat cadangan: bila cadangan otomatis mati/lama tidak berjalan. Paling sering 1x tiap 3 hari. */
class BackupReminderWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val s = Repo.settings
        if (Repo.dao.activeList().isEmpty()) return Result.success()
        val now = System.currentTimeMillis(); val day = 86_400_000L
        if (now - s.lastBackupRemind < 3 * day) return Result.success()
        val last = s.lastBackup.value
        val limit = if (s.autoBackupDays.value > 0) 2L * s.autoBackupDays.value * day else 7 * day
        if (last == 0L || now - last > limit) {
            val ago = if (last == 0L) "belum pernah" else "${(now - last) / day} hari lalu"
            Notifs.backup(applicationContext, if (s.autoBackupDays.value > 0) "Cadangan otomatis terakhir berjalan $ago. Cek folder tujuan dan izin." else "Cadangan terakhir: $ago. Cadangkan arsipmu agar aman.")
            s.lastBackupRemind = now
        }
        return Result.success()
    }
}

class PurgeWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result { Repo.purgeExpiredTrash(); return Result.success() }
}

class ReminderWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong("id", -1)
        val it = Repo.dao.byId(id) ?: return Result.success()
        if (it.deletedAt == null && it.status != "selesai") Notifs.reminder(applicationContext, it.title, id)
        Repo.dao.update(it.copy(remindAt = null))
        return Result.success()
    }
}

/** Cek rilis baru di GitHub 1x sehari (Wi-Fi, baterai tidak lemah). Menampilkan notifikasi sekali per versi. */
class UpdateCheckWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        if (!Repo.settings.autoUpdate.value) return Result.success()
        val r = com.faracreative.workvault.update.Updater.check(applicationContext, silent = true)
        if (r is com.faracreative.workvault.update.UpdateState.Available && Repo.settings.lastUpdateNotified != r.info.version) {
            Notifs.update(applicationContext, r.info.version); Repo.settings.lastUpdateNotified = r.info.version
        }
        return Result.success()
    }
}
