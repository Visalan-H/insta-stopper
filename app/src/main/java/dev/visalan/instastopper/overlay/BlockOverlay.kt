package dev.visalan.instastopper.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Full-screen accessibility overlay. It swallows every touch.
 * Extra rows (like a phrase entry) go into [content] below the Leave button.
 */
class BlockOverlay(private val context: Context, private val onLeave: () -> Unit) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: View? = null

    val isShowing: Boolean get() = view != null

    fun show() {
        if (view != null) return
        val root = build()
        windowManager.addView(root, layoutParams())
        view = root
    }

    fun hide() {
        val v = view ?: return
        view = null
        try {
            windowManager.removeView(v)
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun build(): View {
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
        content.addView(title, wrap())
        content.addView(leave, wrap().apply { topMargin = dp(24) })

        return android.widget.FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#F2000000"))
            isClickable = true
            isFocusable = false
            setOnTouchListener { _, _ -> true }
            addView(
                content,
                android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )
        }
    }

    private fun wrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    )

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    )

    companion object {
        const val CONTENT_TAG = "overlay_content"
    }
}
