package com.novatv.app.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.novatv.app.R
import com.novatv.app.databinding.DialogAjBinding
import com.novatv.app.databinding.ItemAjChoiceBinding

/**
 * ALJOUD+ popups, styled by the active theme (replaces the plain Android dialogs).
 * Choices use square check boxes with a tick.
 * An option written "Title — description" shows the description on a second line.
 */
object AjDialog {

    class Handle(val dialog: Dialog, val binding: DialogAjBinding) {
        val primary: TextView get() = binding.ajDialogPrimary
        fun dismiss() = dialog.dismiss()
    }

    private fun base(act: Activity, title: String, icon: Int?): Handle {
        val b = DialogAjBinding.inflate(LayoutInflater.from(act))
        val d = Dialog(act, R.style.Theme_VpnDialog)
        d.setContentView(b.root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val dm = act.resources.displayMetrics
        val maxW = (560 * dm.density).toInt()
        d.window?.setLayout(minOf(maxW, (dm.widthPixels * 0.92f).toInt()), ViewGroup.LayoutParams.WRAP_CONTENT)
        b.ajDialogTitle.text = title
        if (icon != null) { b.ajDialogIcon.setImageResource(icon); b.ajDialogIcon.visibility = View.VISIBLE }
        b.ajDialogClose.setOnClickListener { d.dismiss() }
        b.ajDialogButtons.visibility = View.GONE
        // keep long lists inside the screen
        b.root.post {
            val maxH = (dm.heightPixels * 0.55f).toInt()
            if (b.ajDialogScroll.height > maxH) {
                b.ajDialogScroll.layoutParams = b.ajDialogScroll.layoutParams.apply { height = maxH }
            }
        }
        return Handle(d, b)
    }

    private fun buttons(h: Handle, primary: String?, secondary: String?, onPrimary: ((Handle) -> Unit)?, autoDismiss: Boolean, onSecondary: (() -> Unit)? = null) {
        val b = h.binding
        if (primary == null && secondary == null) return
        b.ajDialogButtons.visibility = View.VISIBLE
        if (primary != null) {
            b.ajDialogPrimary.text = primary
            b.ajDialogPrimary.setOnClickListener {
                if (autoDismiss) h.dismiss()
                onPrimary?.invoke(h)
            }
        } else b.ajDialogPrimary.visibility = View.GONE
        if (secondary != null) {
            b.ajDialogSecondary.text = secondary
            b.ajDialogSecondary.setOnClickListener { h.dismiss(); onSecondary?.invoke() }
        } else b.ajDialogSecondary.visibility = View.GONE
    }

    private fun addRow(h: Handle, text: String, checked: Boolean?, arrow: Boolean, onClick: () -> Unit): View {
        val row = ItemAjChoiceBinding.inflate(LayoutInflater.from(h.dialog.context), h.binding.ajDialogContent, false)
        val title = text.substringBefore(" — ")
        val sub = text.substringAfter(" — ", "")
        row.ajChoiceTitle.text = title
        if (sub.isNotBlank()) { row.ajChoiceSub.text = sub; row.ajChoiceSub.visibility = View.VISIBLE }
        if (checked == null) row.ajChoiceBox.visibility = View.GONE
        else {
            row.ajChoiceBox.isSelected = checked
            row.root.isSelected = checked
            row.ajChoiceTick.visibility = if (checked) View.VISIBLE else View.INVISIBLE
        }
        if (arrow) row.ajChoiceArrow.visibility = View.VISIBLE
        row.root.setOnClickListener { onClick() }
        h.binding.ajDialogContent.addView(row.root)
        h.binding.ajDialogScroll.visibility = View.VISIBLE
        return row.root
    }

    /** A message with up to two buttons. */
    fun message(
        act: Activity, title: String, message: String,
        primary: String? = "حسناً", secondary: String? = null,
        icon: Int? = null, onPrimary: (() -> Unit)? = null, onSecondary: (() -> Unit)? = null
    ): Handle {
        val h = base(act, title, icon)
        h.binding.ajDialogMessage.text = message
        h.binding.ajDialogMessage.visibility = View.VISIBLE
        h.binding.ajDialogScroll.visibility = View.VISIBLE
        buttons(h, primary, secondary, { onPrimary?.invoke() }, true, onSecondary)
        h.dialog.show()
        h.binding.ajDialogPrimary.requestFocus()
        return h
    }

    /** Yes/No question. */
    fun confirm(act: Activity, title: String, message: String, yes: String, onYes: () -> Unit, icon: Int? = null) =
        message(act, title, message, yes, "إلغاء", icon, onYes)

    /** Pick one option; the current one has a ticked square. Picking closes the popup. */
    fun choose(act: Activity, title: String, options: List<String>, current: Int, icon: Int? = null, onPick: (Int) -> Unit): Handle {
        val h = base(act, title, icon)
        var focus: View? = null
        options.forEachIndexed { i, text ->
            val v = addRow(h, text, i == current, false) {
                h.dismiss()
                if (i != current) onPick(i)
            }
            if (i == current || focus == null) focus = if (i == current) v else focus ?: v
        }
        h.dialog.show()
        focus?.requestFocus()
        return h
    }

    /** Several on/off options; saved with the main button. */
    fun multi(act: Activity, title: String, options: List<String>, checked: BooleanArray, icon: Int? = null, onSave: (BooleanArray) -> Unit): Handle {
        val h = base(act, title, icon)
        options.forEachIndexed { i, text ->
            lateinit var v: View
            v = addRow(h, text, checked[i], false) {
                checked[i] = !checked[i]
                v.isSelected = checked[i]
                v.findViewById<View>(R.id.ajChoiceBox).isSelected = checked[i]
                v.findViewById<View>(R.id.ajChoiceTick).visibility = if (checked[i]) View.VISIBLE else View.INVISIBLE
            }
        }
        buttons(h, "حفظ", "إلغاء", { onSave(checked) }, true)
        h.dialog.show()
        return h
    }

    /** A menu of actions (no check boxes). */
    fun menu(act: Activity, title: String, items: List<String>, icon: Int? = null, onPick: (Int) -> Unit): Handle {
        val h = base(act, title, icon)
        var first: View? = null
        items.forEachIndexed { i, text ->
            val v = addRow(h, text, null, true) { h.dismiss(); onPick(i) }
            if (first == null) first = v
        }
        h.dialog.show()
        first?.requestFocus()
        return h
    }

    /** A form: any views (text fields) + a main button that does NOT close by itself (for validation). */
    fun form(act: Activity, title: String, views: List<View>, primary: String, icon: Int? = null, onPrimary: (Handle) -> Unit): Handle {
        val h = base(act, title, icon)
        views.forEach { h.binding.ajDialogContent.addView(it) }
        h.binding.ajDialogScroll.visibility = View.VISIBLE
        buttons(h, primary, "إلغاء", onPrimary, false)
        h.dialog.show()
        views.firstOrNull()?.requestFocus()
        return h
    }
}
