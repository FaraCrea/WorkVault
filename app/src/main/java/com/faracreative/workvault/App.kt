package com.faracreative.workvault

import android.app.Application
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.notif.Notifs
import com.faracreative.workvault.work.Jobs
import kotlinx.coroutines.launch

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Catat galat fatal ke berkas supaya bisa dilihat/disalin dari halaman Tentang (membantu bila ada masalah).
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { java.io.File(filesDir, "crash.txt").writeText("${java.util.Date()}  v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nthread: ${t.name}\n" + android.util.Log.getStackTraceString(e).take(6000)) } catch (_: Throwable) {}
            prev?.uncaughtException(t, e)
        }
        Repo.init(this)
        Notifs.createChannels(this)
        Repo.scope.launch { Repo.ensureFolders() }
        Jobs.scheduleAll(this)
    }
}
