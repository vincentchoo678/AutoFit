package com.autofit.data.auth

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.util.Log
import com.autofit.BuildConfig
import com.autofit.domain.auth.LocalDataEraser
import java.io.File

/**
 * "Erase data on this phone" (Delete account dialog, unchecked by default). Uses the system wipe, the same as
 * Settings > Apps > Clear storage: every table, preference and file goes, and Android closes the app.
 * If the system wipe refuses, the app deletes its databases, preferences and files itself and closes, so a ticked erase
 * never silently leaves data behind (the account is already gone by then).
 */
class AndroidLocalDataEraser(private val context: Context) : LocalDataEraser {
    override suspend fun eraseAll() {
        val wiped = context.getSystemService(ActivityManager::class.java)?.clearApplicationUserData() == true
        if (wiped) return
        if (BuildConfig.DEBUG) Log.d("AutoFitAuth", "system wipe refused; deleting app data directly")
        context.databaseList().forEach { context.deleteDatabase(it) }
        File(context.applicationInfo.dataDir, "shared_prefs").listFiles()?.forEach { context.deleteSharedPreferences(it.nameWithoutExtension) }
        context.filesDir.deleteRecursively()
        context.noBackupFilesDir.deleteRecursively()
        context.cacheDir.deleteRecursively()
        Process.killProcess(Process.myPid())
    }
}
