package com.multiapp

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import com.multiapp.data.AlarmImport
import com.multiapp.data.AlarmText

/**
 * Reads the alarm list of ONE other clock app, once, after the person asked for it in Uhr › ⋮ › „Aus anderer Uhr-App …“:
 * opens that app, scrolls through its list, then switches itself off and disappears from Android's settings.
 * The component is disabled in the manifest and only on during such a request; it never looks at any other app.
 */
class AlarmReadService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var pkg = ""
    private var found = listOf<AlarmText.Found>()
    private var label: TextView? = null
    private var last = ""
    private var steps = 0
    private var tries = 0
    private var done = false

    override fun onServiceConnected() {
        val p = AlarmImport.requested(this)
        if (p == null) { quit(); return }
        pkg = p
        AlarmImport.open(this, p)
        main.postDelayed({ toTop(0) }, 1500)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        hideLabel()
        super.onDestroy()
    }

    /** The clock app's window; null while something else (or nothing) is in front. */
    private fun root(): AccessibilityNodeInfo? = rootInActiveWindow?.takeIf { it.packageName?.toString() == pkg }

    private fun toTop(n: Int) {
        val r = root()
        if (r == null) {
            // still starting, or a question of that app is in front
            if (++tries > 20) finish() else main.postDelayed({ toTop(n) }, 500)
            return
        }
        showLabel("Wecker werden gelesen …")
        if (n < 30 && list(r)?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) == true) main.postDelayed({ toTop(n + 1) }, 250)
        else main.postDelayed({ readPage() }, 400)
    }

    private fun readPage() {
        val r = root()
        if (r == null) { finish(); return }
        val pieces = ArrayList<AlarmText.Piece>(); val toggles = ArrayList<AlarmText.Toggle>()
        walk(r, 0, pieces, toggles)
        val sign = pieces.joinToString("|") { it.text + it.t }
        if (sign != last) {
            found = AlarmText.merge(found + AlarmText.clock(pieces, toggles))
            showLabel(if (found.isEmpty()) "Wecker werden gelesen …" else "${found.size} Wecker gelesen …")
        }
        val more = sign != last && ++steps < 60 && list(r)?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true
        last = sign
        if (more) main.postDelayed({ readPage() }, 600) else finish()
    }

    /** The biggest thing that scrolls up and down. */
    private fun list(n: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null; var size = 0
        fun look(x: AccessibilityNodeInfo, d: Int) {
            if (x.isScrollable && x.className?.contains("Pager") != true) {
                val b = Rect().also { x.getBoundsInScreen(it) }
                if (b.height() > size) { size = b.height(); best = x }
            }
            if (d < 40) for (i in 0 until x.childCount) x.getChild(i)?.let { look(it, d + 1) }
        }
        look(n, depth)
        return best
    }

    private fun walk(n: AccessibilityNodeInfo, depth: Int, pieces: MutableList<AlarmText.Piece>, toggles: MutableList<AlarmText.Toggle>) {
        if (!n.isVisibleToUser) return
        val b = Rect().also { n.getBoundsInScreen(it) }
        if (n.className?.endsWith("Switch") == true) toggles += AlarmText.Toggle(b.centerY(), n.isChecked)
        else {
            val t = (n.text ?: if (n.childCount == 0) n.contentDescription else null)?.toString()?.trim().orEmpty()
            if (t.isNotEmpty() && b.height() > 0) pieces += AlarmText.Piece(t, b.left, b.top, b.right, b.bottom)
        }
        if (depth < 40) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1, pieces, toggles) }
    }

    private fun finish() {
        if (done) return
        done = true
        AlarmImport.fromClock = true; AlarmImport.pictures = 0
        AlarmImport.show(found)
        // back into the window it was started from
        val uhr = com.multiapp.ui.Mod.UHR.name
        startActivity(if (com.multiapp.data.Windows.active is AreaActivity) com.multiapp.data.AreaWin.intent(this, uhr)
            else Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open", uhr))
        quit()
    }

    private fun quit() {
        hideLabel()
        AlarmImport.endRequest(this)
        disableSelf()
    }

    private fun showLabel(text: String) {
        label?.let { it.text = text; return }
        val d = resources.displayMetrics.density
        val v = TextView(this).apply {
            this.text = text; textSize = 15f; setTextColor(0xFFE3E2E9.toInt())
            setPadding((20 * d).toInt(), (14 * d).toInt(), (20 * d).toInt(), (14 * d).toInt())
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 18 * d; setColor(0xFF2D2E34.toInt()) }
        }
        val p = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT)
            .apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = (90 * d).toInt() }
        if (runCatching { getSystemService(WindowManager::class.java)!!.addView(v, p) }.isSuccess) label = v
    }

    private fun hideLabel() {
        label?.let { v -> runCatching { getSystemService(WindowManager::class.java)!!.removeView(v) } }
        label = null
    }
}
