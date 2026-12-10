package com.novatv.app.ui

import android.app.Activity
import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Remote-friendly search bar of the Movies / Series pages.
 * With a search open, the top row reads from right to left:
 *   sort  →  X (clears the text, opens the keyboard)  →  text box (OK opens the keyboard)  →  back (closes the search).
 * Up from the first row of the grid always returns to the search bar.
 */
class VodSearchNav(
    private val act: Activity,
    private val back: View,
    private val toggle: View,
    private val expanded: View,
    private val edit: EditText,
    private val clear: View,
    private val spacer: View,
    private val sort: View,
    private val grid: RecyclerView
) {
    private val open get() = expanded.visibility == View.VISIBLE

    fun setup() {
        back.setOnClickListener { if (open) closeSearch() else act.finish() }
        toggle.setOnClickListener { openSearch() }
        clear.setOnClickListener {
            edit.setText("")
            edit.requestFocus()
            showKeyboard()
        }
        edit.setOnClickListener { showKeyboard() }
        edit.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_SEARCH || id == EditorInfo.IME_ACTION_DONE) { hideKeyboard(); focusGrid(); true } else false
        }
        edit.setOnKeyListener { _, code, ev ->
            if (ev.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (code) {
                KeyEvent.KEYCODE_DPAD_RIGHT -> { clear.requestFocus(); true }
                KeyEvent.KEYCODE_DPAD_LEFT -> { back.requestFocus(); true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { hideKeyboard(); focusGrid(); true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> { showKeyboard(); true }
                else -> false
            }
        }
        clear.setOnKeyListener { _, code, ev ->
            if (ev.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { edit.requestFocus(); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { sort.requestFocus(); true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { focusGrid(); true }
                else -> false
            }
        }
        sort.setOnKeyListener { _, code, ev ->
            if (ev.action == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_DPAD_LEFT) {
                (if (open) clear else toggle).requestFocus(); true
            } else false
        }
        back.setOnKeyListener { _, code, ev ->
            if (ev.action == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                (if (open) edit else toggle).requestFocus(); true
            } else false
        }
    }

    private fun openSearch() {
        toggle.visibility = View.GONE
        spacer.visibility = View.GONE
        expanded.visibility = View.VISIBLE
        edit.requestFocus()
        showKeyboard()
    }

    /** Back to the normal list of the same category, as if nothing was searched. */
    private fun closeSearch() {
        hideKeyboard()
        edit.setText("")
        expanded.visibility = View.GONE
        toggle.visibility = View.VISIBLE
        spacer.visibility = View.VISIBLE
        toggle.requestFocus()
    }

    /** Call from Activity.dispatchKeyEvent: Up from the grid's first row goes to the search bar. */
    fun onKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.keyCode != KeyEvent.KEYCODE_DPAD_UP) return false
        val f = act.currentFocus ?: return false
        val item = grid.findContainingItemView(f) ?: return false
        val pos = grid.getChildAdapterPosition(item)
        val cols = (grid.layoutManager as? GridLayoutManager)?.spanCount ?: 1
        if (pos < 0 || pos >= cols) return false
        (if (open) edit else toggle).requestFocus()
        return true
    }

    private fun focusGrid() {
        val first = grid.layoutManager?.findViewByPosition(
            (grid.layoutManager as? GridLayoutManager)?.findFirstVisibleItemPosition()?.coerceAtLeast(0) ?: 0
        )
        (first ?: grid).requestFocus()
    }

    private fun showKeyboard() {
        edit.post {
            val imm = act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideKeyboard() {
        val imm = act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(edit.windowToken, 0)
    }
}
