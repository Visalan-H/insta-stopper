package dev.visalan.instastopper.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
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
import dev.visalan.instastopper.ui.theme.PaletteInt

/**
 * Full-screen accessibility overlay. It swallows every touch.
 * Extra rows (like a phrase entry) go into [content] below the Leave button.
 */
class BlockOverlay(
    private val context: Context,
    private val onLeave: () -> Unit,
    private val onRead: () -> Unit,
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
            textSize = 32f
            setTextColor(PaletteInt.TEXT_PRIMARY)
            gravity = Gravity.CENTER
        }
        val read = Button(context).apply {
            stylePrimary()
            text = "Read book"
            setOnClickListener { onRead() }
        }
        val leave = Button(context).apply {
            styleOutlined()
            text = "Leave Reels"
            setOnClickListener { onLeave() }
        }
        val keepWatching = Button(context).apply {
            styleQuiet()
            text = "Keep watching"
        }

        val phraseText = TextView(context).apply {
            text = "Type this to keep watching\n\n$phrase"
            textSize = 18f
            setLineSpacing(0f, 1.2f)
            setTextColor(PaletteInt.TEXT_PRIMARY)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(PaletteInt.SURFACE, PaletteInt.OUTLINE)
        }
        val field = EditText(context).apply {
            setTextColor(PaletteInt.TEXT_PRIMARY)
            setHintTextColor(PaletteInt.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(PaletteInt.SURFACE, PaletteInt.OUTLINE)
            highlightColor = PaletteInt.OUTLINE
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
            textSize = 16f
            setTextColor(PaletteInt.TEXT_PRIMARY)
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
        }
        val submit = Button(context).apply {
            stylePrimary()
            text = "Submit"
            setOnClickListener { onSubmit(field.text.toString()) }
        }
        val entry = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
            addView(phraseText, wide())
            addView(field, wide().apply { topMargin = dp(12) })
            addView(error, wrap().apply { topMargin = dp(8) })
            addView(submit, button().apply { topMargin = dp(12) })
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

        content.addView(title, wide())
        content.addView(read, button().apply { topMargin = dp(40) })
        content.addView(leave, button().apply { topMargin = dp(12) })
        content.addView(keepWatching, button().apply { topMargin = dp(24) })
        content.addView(entry, wide().apply { topMargin = dp(24) })

        return FrameLayout(context).apply {
            setBackgroundColor(PaletteInt.OVERLAY_BACKGROUND)
            isClickable = true
            isFocusable = false
            setOnTouchListener { _, _ -> true }
            addView(
                content,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ).apply { setMargins(dp(24), dp(24), dp(24), dp(24)) },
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

    private fun rounded(fill: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(14).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun Button.stylePrimary() {
        isAllCaps = false
        textSize = 16f
        stateListAnimator = null
        setTextColor(PaletteInt.BACKGROUND)
        background = rounded(PaletteInt.TEXT_PRIMARY)
    }

    private fun Button.styleOutlined() {
        isAllCaps = false
        textSize = 16f
        stateListAnimator = null
        setTextColor(PaletteInt.TEXT_PRIMARY)
        background = rounded(PaletteInt.BACKGROUND, PaletteInt.OUTLINE)
    }

    /** Text only, so the way back to Reels stays visible but never competes with the other two. */
    private fun Button.styleQuiet() {
        isAllCaps = false
        textSize = 16f
        stateListAnimator = null
        setTextColor(PaletteInt.TEXT_SECONDARY)
        background = null
    }

    private fun button() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56))

    private fun wide() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    )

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
