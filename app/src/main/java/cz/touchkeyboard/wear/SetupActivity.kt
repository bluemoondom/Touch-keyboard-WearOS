package cz.touchkeyboard.wear

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * App icon "TouchKeyboard": shows which keyboard is active, switches between
 * TouchKeyboard and the classic one, explains the one-time ADB steps and has a test field.
 * Plain Android views, so the app needs no libraries at all.
 */
class SetupActivity : Activity() {

    private lateinit var switcher: KeyboardSwitcher
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView
    private lateinit var toggle: Button
    private lateinit var help: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        switcher = KeyboardSwitcher(this)

        val w = resources.displayMetrics.widthPixels
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((w * 0.12f).toInt(), (w * 0.13f).toInt(), (w * 0.12f).toInt(), (w * 0.22f).toInt())
        }

        col.addView(text(getString(R.string.app_name), 17f, Color.WHITE, bold = true))
        status = text("", 13f, Color.rgb(220, 210, 120))
        col.addView(status, margins(top = 6))

        toggle = pill(Color.rgb(0, 120, 115)).apply { setOnClickListener { onToggle() } }
        col.addView(toggle, margins(top = 10))

        col.addView(pill(Color.rgb(40, 44, 54)).apply {
            text = getString(R.string.btn_settings)
            setOnClickListener { openKeyboardSettings() }
        }, margins(top = 6))

        help = text("", 11f, Color.rgb(170, 180, 190))
        col.addView(help, margins(top = 10))

        val field = EditText(this).apply {
            hint = getString(R.string.try_here)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_DONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        col.addView(field, margins(top = 8))

        col.addView(text(getString(R.string.about_model), 10f, Color.rgb(120, 130, 140)), margins(top = 10))

        scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            addView(col)
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        updateState()
        scroll.requestFocus()   // lets the crown scroll the page
    }

    private fun updateState() {
        val enabled = switcher.isEnabled
        val active = switcher.isActive
        status.text = if (!enabled) getString(R.string.status_not_enabled)
        else getString(R.string.status_active, switcher.label(switcher.currentId))

        val other = switcher.otherId()
        toggle.text = if (active && other != null) getString(R.string.btn_use_other, switcher.label(other))
        else getString(R.string.btn_use_touch)
        toggle.visibility = if (active && other == null) View.GONE else View.VISIBLE

        val lines = ArrayList<String>()
        if (!switcher.canSwitch) {
            lines += getString(R.string.help_grant)
            if (!enabled) lines += "adb -e shell ime enable ${switcher.ourId}"
            lines += "adb -e shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
        }
        help.text = lines.joinToString("\n")
        help.typeface = Typeface.MONOSPACE
        help.visibility = if (lines.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun onToggle() {
        if (switcher.canSwitch) {
            val now = switcher.toggle()
            updateState()
            if (now == null) {
                help.text = getString(R.string.switch_failed)
                help.visibility = View.VISIBLE
            }
        } else {
            // Without the permission the system's keyboard picker is the only way (if the watch has one).
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }
    }

    private fun openKeyboardSettings() {
        try {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
            }
        }
    }

    // ---- small view helpers ----------------------------------------------------------

    private fun text(s: String, sp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        gravity = Gravity.CENTER_HORIZONTAL
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun pill(color: Int) = Button(this).apply {
        isAllCaps = false
        setTextColor(Color.rgb(200, 255, 250))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        background = GradientDrawable().apply {
            cornerRadius = 100f * resources.displayMetrics.density
            setColor(color)
        }
        val p = (8 * resources.displayMetrics.density).toInt()
        setPadding(p * 2, p, p * 2, p)
        minHeight = (40 * resources.displayMetrics.density).toInt()
    }

    private fun margins(top: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = (top * resources.displayMetrics.density).toInt() }
}
