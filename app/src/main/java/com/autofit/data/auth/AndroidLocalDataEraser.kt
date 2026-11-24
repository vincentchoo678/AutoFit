package com.autofit.data.auth

import android.app.ActivityManager
import android.content.Context
import com.autofit.domain.auth.LocalDataEraser

/**
 * "Erase data on this phone" (Delete account dialog, unchecked by default). Uses the system wipe, the same as
 * Settings > Apps > Clear storage: every table, preference and file goes, and Android closes the app.
 */
class AndroidLocalDataEraser(private val context: Context) : LocalDataEraser {
    override suspend fun eraseAll() {
        context.getSystemService(ActivityManager::class.java)?.clearApplicationUserData()
    }
}
