package dev.visalan.instastopper.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.text.InputFilter
import android.text.InputType
import android.view.ActionMode
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Full-screen accessibility overlay. It swallows every touch.
 * Extra rows (like a phrase entry) go into [content] below the Leave button.
 */
class BlockOverlay(
    private val context: Context,
    private val onLeave: () -> Unit,
    private val onSubmit: (String) -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var errorView: TextView? = null
    private var input: EditText? = null

    val isShowing: Boolean get() = view != null

    fun show(phrase: String) {
        if (view != null) return
        val root = build(phrase)
        val lp = layoutParams(focusable = false)
        windowManager.addView(root, lp)
        view = root
        params = lp
    }

    fun hide() {
        val v = view ?: return
        view = null
        params = null
        errorView = null
        input?.let { hideKeyboard(it) }
        input = null
        try {
            windowManager.removeView(v)
        } catch (_: IllegalArgumentException) {
        }
    }

    fun showError() {
        errorView?.visibility = View.VISIBLE
        input?.setText("")
    }

    private fun build(phrase: String): View {
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            tag = CONTENT_TAG
        }
        val title = TextView(context).apply {
            text = "You said no reels."
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val leave = Button(context).apply {
            text = "Leave Reels"
            setOnClickListener { onLeave() }
        }
        val keepWatching = Button(context).apply {
            text = "Keep watching"
        }

        val phraseText = TextView(context).apply {
            text = "Type this to keep watching:\n$phrase"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val field = EditText(context).apply {
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            isLongClickable = false
            setTextIsSelectable(false)
            customSelectionActionModeCallback = NoActionMode
            customInsertionActionModeCallback = NoActionMode
            // Pasting and suggestion taps insert many characters in one change. Typing inserts one.
            filters = arrayOf(
                InputFilter { source, start, end, _, _, _ ->
                    if (end - start > 1) "" else null
                },
            )
        }
        val error = TextView(context).apply {
            text = "Not quite. Try again."
            setTextColor(Color.parseColor("#FF5252"))
            visibility = View.GONE
        }
        val submit = Button(context).apply {
            text = "Submit"
            setOnClickListener { onSubmit(field.text.toString()) }
        }
        val entry = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
            addView(phraseText, wrap())
            addView(
                field,
                LinearLayout.LayoutParams(dp(280), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) },
            )
            addView(error, wrap().apply { topMargin = dp(8) })
            addView(submit, wrap().apply { topMargin = dp(8) })
        }

        keepWatching.setOnClickListener {
            keepWatching.visibility = View.GONE
            entry.visibility = View.VISIBLE
            setFocusable(true)
            field.requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            field.post { imm.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT) }
        }

        errorView = error
        input = field

        content.addView(title, wrap())
        content.addView(leave, wrap().apply { topMargin = dp(24) })
        content.addView(keepWatching, wrap().apply { topMargin = dp(8) })
        content.addView(entry, wrap().apply { topMargin = dp(24) })

        return FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#F2000000"))
            isClickable = true
            isFocusable = false
            setOnTouchListener { _, _ -> true }
            addView(
                content,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )
        }
    }

    /** The window must be focusable for the keyboard to work, and only while the field is visible. */
    private fun setFocusable(focusable: Boolean) {
        val v = view ?: return
        val lp = params ?: return
        lp.flags = flags(focusable)
        windowManager.updateViewLayout(v, lp)
    }

    private fun hideKeyboard(target: View) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(target.windowToken, 0)
    }

    private fun wrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    )

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private fun flags(focusable: Boolean): Int {
        val base = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        return if (focusable) base else base or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    }

    private fun layoutParams(focusable: Boolean) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        flags(focusable),
        PixelFormat.TRANSLUCENT,
    ).apply {
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
    }

    /** Returning false from onCreateActionMode stops the paste menu from appearing. */
    private object NoActionMode : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?) = false
        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?) = false
        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?) = false
        override fun onDestroyActionMode(mode: ActionMode?) = Unit
    }

    companion object {
        const val CONTENT_TAG = "overlay_content"
    }
}
