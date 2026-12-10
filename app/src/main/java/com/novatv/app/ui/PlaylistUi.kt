package com.novatv.app.ui

import android.app.Activity
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.lifecycle.LifecycleCoroutineScope
import com.novatv.app.R
import com.novatv.app.data.Playlist
import com.novatv.app.data.PlaylistRepo
import com.novatv.app.data.source.LiveTvProvider
import com.novatv.app.data.source.Repo
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Playlist screens shared by Settings and the home "تغيير القائمة" button. */
object PlaylistUi {
    private const val FREE = "المحتوى المجاني — Shoffree، ArabSeed، Cima4U، Akwam والقنوات العامة"

    private fun label(p: Playlist) = "${p.name} — ${if (p.isXtream) "Xtream Codes API" else "رابط M3U"}"

    /** Call after the active playlist changed: drop cached content. */
    private fun changed(act: Activity, onChanged: () -> Unit) {
        Repo.clearCache()
        LiveTvProvider.clearCache()
        onChanged()
    }

    /** Manage: switch the active playlist, add one, or delete one. */
    fun manager(act: Activity, scope: LifecycleCoroutineScope, onChanged: () -> Unit) {
        AjDialog.menu(
            act, "إدارة وتبديل قوائم التشغيل",
            listOf(
                "تبديل القائمة النشطة — الحالية: " + (PlaylistRepo.active(act)?.name ?: "المحتوى المجاني"),
                "إضافة قائمة تشغيل جديدة — Xtream Codes أو رابط M3U",
                "حذف قائمة — إزالة قائمة محفوظة"
            ),
            R.drawable.ic_playlist
        ) { which ->
            when (which) {
                0 -> switcher(act, onChanged)
                1 -> add(act, scope, onChanged)
                2 -> delete(act, onChanged)
            }
        }
    }

    fun switcher(act: Activity, onChanged: () -> Unit) {
        val lists = PlaylistRepo.all(act)
        val options = listOf(FREE) + lists.map { label(it) }
        AjDialog.choose(act, "اختر القائمة", options, PlaylistRepo.activeIndex(act) + 1, R.drawable.ic_playlist) { which ->
            PlaylistRepo.setActive(act, which - 1)
            Toast.makeText(act, "تم التبديل إلى: " + (if (which == 0) "المحتوى المجاني" else lists[which - 1].name), Toast.LENGTH_SHORT).show()
            changed(act, onChanged)
        }
    }

    private fun delete(act: Activity, onChanged: () -> Unit) {
        val lists = PlaylistRepo.all(act)
        if (lists.isEmpty()) {
            Toast.makeText(act, "لا توجد قوائم محفوظة", Toast.LENGTH_SHORT).show(); return
        }
        AjDialog.menu(act, "حذف قائمة", lists.map { label(it) }, R.drawable.ic_nav_trash) { which ->
            AjDialog.confirm(act, "حذف القائمة", "سيتم حذف \"${lists[which].name}\" من التطبيق. متأكد؟", "حذف", {
                PlaylistRepo.remove(act, which)
                changed(act, onChanged)
            }, R.drawable.ic_nav_trash)
        }
    }

    fun add(act: Activity, scope: LifecycleCoroutineScope, onChanged: () -> Unit) {
        AjDialog.menu(
            act, "إضافة قائمة تشغيل جديدة",
            listOf(
                "Xtream Codes API — اسم المستخدم وكلمة المرور وعنوان الخادم",
                "رابط M3U — رابط قائمة القنوات",
                "كود التفعيل السريع — قريباً"
            ),
            R.drawable.ic_customize
        ) { which ->
            when (which) {
                0 -> addXtream(act, scope, onChanged)
                1 -> addM3u(act, scope, onChanged)
                else -> Toast.makeText(act, "كود التفعيل السريع: قريباً", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun field(act: Activity, hint: String, password: Boolean = false) = EditText(act).apply {
        this.hint = hint
        inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        isSingleLine = true
        setTextColor(0xFFFFFFFF.toInt())
        setHintTextColor(0xFF8892B0.toInt())
        textSize = 14f
        setBackgroundResource(R.drawable.bg_aj_pill)
        val pad = (14 * act.resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, pad)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = (10 * act.resources.displayMetrics.density).toInt() }
    }

    private fun addXtream(act: Activity, scope: LifecycleCoroutineScope, onChanged: () -> Unit) {
        val name = field(act, "اسم القائمة (مثال: الجود A1)")
        val server = field(act, "عنوان الخادم (مثال: http://example.com:8080)")
        val user = field(act, "اسم المستخدم")
        val pass = field(act, "كلمة المرور", password = true)
        AjDialog.form(act, "Xtream Codes API", listOf(name, server, user, pass), "تسجيل الدخول", R.drawable.ic_playlist) { h ->
            if (server.text.isBlank() || user.text.isBlank() || pass.text.isBlank()) {
                Toast.makeText(act, "عبّي الخادم واسم المستخدم وكلمة المرور", Toast.LENGTH_SHORT).show()
                return@form
            }
            h.primary.isEnabled = false
            h.primary.text = "جاري التحقق..."
            scope.launch {
                PlaylistRepo.loginXtream(name.text.toString(), server.text.toString(), user.text.toString(), pass.text.toString())
                    .onSuccess { saved(act, it, onChanged); h.dismiss() }
                    .onFailure {
                        h.primary.isEnabled = true; h.primary.text = "تسجيل الدخول"
                        Toast.makeText(act, "فشل: ${it.message}", Toast.LENGTH_LONG).show()
                    }
            }
        }
    }

    private fun addM3u(act: Activity, scope: LifecycleCoroutineScope, onChanged: () -> Unit) {
        val name = field(act, "اسم القائمة")
        val url = field(act, "رابط M3U (يبدأ بـ http)")
        AjDialog.form(act, "رابط M3U", listOf(name, url), "إضافة", R.drawable.ic_playlist) { h ->
            h.primary.isEnabled = false
            h.primary.text = "جاري الفحص..."
            scope.launch {
                PlaylistRepo.checkM3u(name.text.toString(), url.text.toString())
                    .onSuccess { saved(act, it, onChanged); h.dismiss() }
                    .onFailure {
                        h.primary.isEnabled = true; h.primary.text = "إضافة"
                        Toast.makeText(act, "فشل: ${it.message}", Toast.LENGTH_LONG).show()
                    }
            }
        }
    }

    private fun saved(act: Activity, p: Playlist, onChanged: () -> Unit) {
        PlaylistRepo.save(act, p)
        val what = if (p.isXtream) "البث المباشر والأفلام والمسلسلات" else "البث المباشر"
        Toast.makeText(act, "تمت إضافة \"${p.name}\" وتفعيلها — $what من اشتراكك", Toast.LENGTH_LONG).show()
        changed(act, onChanged)
    }

    fun subscription(act: Activity) {
        val p = PlaylistRepo.active(act)
        if (p == null) {
            AjDialog.message(act, "تفاصيل الاشتراك الحالي",
                "القائمة النشطة حالياً: المحتوى المجاني.\nلإضافة اشتراكك استخدم \"إضافة قائمة تشغيل جديدة\".", icon = R.drawable.ic_nav_info)
            return
        }
        val expiry = if (p.expiry > 0) SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(p.expiry * 1000)) else "Unlimited"
        val msg = buildString {
            append("اسم القائمة: ${p.name}\n")
            append("نوع الاشتراك: ${if (p.isXtream) "Xtream Codes API" else "رابط M3U"}\n")
            if (p.isXtream) append("اسم المستخدم: ${p.username}\n")
            append("عنوان الخادم (DNS): •••••••••••• (محمي)\n")
            append("تاريخ الانتهاء: $expiry\n")
            append("حالة الاتصال: ${if (p.status.equals("Active", true)) "نشط ومتصل" else p.status}")
        }
        AjDialog.message(act, "تفاصيل الاشتراك الحالي", msg, "إغلاق", icon = R.drawable.ic_nav_info)
    }

}
