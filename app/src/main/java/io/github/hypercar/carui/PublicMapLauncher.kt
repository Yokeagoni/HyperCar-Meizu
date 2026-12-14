package io.github.hypercar.carui

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build

/** Use the installed app's public entry point. A denied display is not retried with elevated privileges. */
internal object PublicMapLauncher {
    fun launch(context: Context, provider: MapProvider, displayId: Int): String {
        if (Build.VERSION.SDK_INT < 29 || displayId <= 0) return "ERR unsupported display launch"
        return try {
            val pm = context.packageManager
            val intent = pm.getLaunchIntentForPackage(provider.packageName)
                ?: return "ERR public launcher unavailable"
            val target = pm.resolveActivity(intent, 0)?.activityInfo
                ?: return "ERR public launcher unavailable"
            if (!target.exported || !target.enabled || target.packageName != provider.packageName)
                return "ERR public launcher not accessible"
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val manager = context.getSystemService(ActivityManager::class.java)
                ?: return "ERR activity manager unavailable"
            if (!manager.isActivityStartAllowedOnDisplay(context, displayId, intent))
                return "ERR Android denied launch on this display"
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(displayId)
            context.startActivity(intent, options.toBundle())
            "OK"
        } catch (error: Exception) {
            "ERR public launcher: ${error.javaClass.simpleName}: ${error.message}"
        }
    }
}
