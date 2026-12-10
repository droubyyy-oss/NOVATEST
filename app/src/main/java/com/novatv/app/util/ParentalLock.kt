package com.novatv.app.util

import android.app.Activity
import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.Toast
import java.security.MessageDigest

/**
 * Parental control: one 4-digit PIN, and a lock per section.
 * The PIN is stored as a SHA-256 hash, never as plain digits.
 */
object ParentalLock {
    enum class Section(val key: String, val title: String, val desc: String) {
        LIVE("live", "قسم البث المباشر", "طلب الرمز السري عند فتح البث المباشر"),
        MOVIES("movies", "قسم الأفلام", "طلب الرمز السري عند فتح مكتبة الأفلام"),
        SERIES("series", "قسم المسلسلات", "طلب الرمز السري عند فتح مكتبة المسلسلات"),
        CUSTOMIZE("customize", "شاشة تخصيص الواجهة", "منع تعديل ألوان أو إعدادات الشاشة الرئيسية بدون الرمز"),
        PLAYLISTS("playlists", "تغيير القائمة وإضافة القوائم", "حماية قوائم الاشتراك ومنع التبديل أو الإضافة بدون الرمز"),
        SETTINGS("settings", "إعدادات التطبيق", "طلب الرمز السري قبل الدخول لإعدادات التطبيق")
    }

    private const val PREF = "aljoud_parental"

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("aljoud:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun hasPin(ctx: Context) = !p(ctx).getString("pin", null).isNullOrBlank()

    fun setPin(ctx: Context, pin: String) = p(ctx).edit().putString("pin", hash(pin)).apply()

    fun check(ctx: Context, pin: String) = p(ctx).getString("pin", null) == hash(pin)

    /** Removes the PIN and unlocks every section. */
    fun clear(ctx: Context) = p(ctx).edit().clear().apply()

    fun isLocked(ctx: Context, s: Section) = hasPin(ctx) && p(ctx).getBoolean("lock_${s.key}", false)

    fun setLocked(ctx: Context, s: Section, locked: Boolean) = p(ctx).edit().putBoolean("lock_${s.key}", locked).apply()

    /** Runs [onOk] right away when the section is open, otherwise after the right PIN is entered. */
    fun require(activity: Activity, section: Section, onOk: () -> Unit) {
        if (!isLocked(activity, section)) { onOk(); return }
        askPin(activity, "${section.title} مقفل", onOk)
    }

    /** Asks for the current PIN (used for any protected action). */
    fun askPin(activity: Activity, title: String, onOk: () -> Unit) {
        val input = pinField(activity, "أدخل الرمز السري (4 أرقام)")
        com.novatv.app.ui.AjDialog.form(activity, title, listOf(input), "فتح", com.novatv.app.R.drawable.ic_lock) { h ->
            if (check(activity, input.text.toString())) { h.dismiss(); onOk() }
            else { input.setText(""); Toast.makeText(activity, "الرمز السري غير صحيح", Toast.LENGTH_SHORT).show() }
        }
    }

    /** New PIN: typed twice in the same window to avoid typos. */
    fun askNewPin(activity: Activity, onDone: () -> Unit) {
        val first = pinField(activity, "الرمز الجديد (4 أرقام)")
        val second = pinField(activity, "أعد كتابة الرمز للتأكيد")
        com.novatv.app.ui.AjDialog.form(activity, "تعيين الرمز السري (PIN)", listOf(first, second), "حفظ", com.novatv.app.R.drawable.ic_lock) { h ->
            val pin = first.text.toString()
            when {
                pin.length != 4 -> Toast.makeText(activity, "الرمز لازم يكون 4 أرقام", Toast.LENGTH_SHORT).show()
                second.text.toString() != pin -> Toast.makeText(activity, "الرمزان غير متطابقين", Toast.LENGTH_SHORT).show()
                else -> {
                    setPin(activity, pin)
                    Toast.makeText(activity, "تم حفظ الرمز السري", Toast.LENGTH_SHORT).show()
                    h.dismiss()
                    onDone()
                }
            }
        }
    }

    private fun pinField(ctx: Context, hintText: String) = EditText(ctx).apply {
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        filters = arrayOf(InputFilter.LengthFilter(4))
        gravity = Gravity.CENTER
        textSize = 20f
        hint = hintText
        setTextColor(0xFFFFFFFF.toInt())
        setHintTextColor(0xFF8892B0.toInt())
        setBackgroundResource(com.novatv.app.R.drawable.bg_aj_pill)
        val pad = (14 * ctx.resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, pad)
        layoutParams = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = pad / 2 }
    }
}
