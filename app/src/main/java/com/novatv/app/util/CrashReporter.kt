package com.novatv.app.util

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.widget.Toast

/**
 * Saves the last crash so it can be shown on the next launch.
 * Lets the user screenshot/copy the real error instead of the app just closing.
 */
object CrashReporter {
    private const val PREF = "aljoud_crash"
    private const val KEY = "last_crash"

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val trace = Log.getStackTraceString(error).take(6000)
                app.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .edit().putString(KEY, "Thread: ${thread.name}\n$trace").commit()
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun showIfCrashed(activity: Activity) {
        val prefs = activity.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val trace = prefs.getString(KEY, null) ?: return
        prefs.edit().remove(KEY).apply()
        com.novatv.app.ui.AjDialog.message(
            activity, "التطبيق توقف آخر مرة",
            "صوّر هالرسالة وابعتها عشان نصلّح المشكلة:\n\n$trace",
            primary = "نسخ", secondary = "إغلاق", icon = com.novatv.app.R.drawable.ic_nav_info
        ) {
            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("crash", trace))
            Toast.makeText(activity, "تم النسخ", Toast.LENGTH_SHORT).show()
        }
    }
}
