package cz.touchkeyboard.wear

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager

/**
 * Switches the watch between TouchKeyboard and the classic keyboard.
 *
 * Writing the default keyboard needs android.permission.WRITE_SECURE_SETTINGS, which an
 * app cannot ask for on screen; it is granted once over ADB:
 *   adb shell pm grant cz.touchkeyboard.wear android.permission.WRITE_SECURE_SETTINGS
 */
class KeyboardSwitcher(private val context: Context) {

    private val imm = context.getSystemService(InputMethodManager::class.java)
    private val prefs = context.getSharedPreferences(TouchKeyboardIme.PREFS, Context.MODE_PRIVATE)

    /** "cz.touchkeyboard.wear/.TouchKeyboardIme" */
    val ourId: String = ComponentName(context, TouchKeyboardIme::class.java).flattenToShortString()

    val isEnabled: Boolean
        get() = imm.enabledInputMethodList.any { it.packageName == context.packageName }

    val currentId: String?
        get() = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)

    val isActive: Boolean
        get() = currentId?.let { ComponentName.unflattenFromString(it)?.packageName } == context.packageName

    val canSwitch: Boolean
        get() = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun label(id: String?): String {
        if (id == null) return "?"
        if (id == ourId) return context.getString(R.string.app_name)
        val info: InputMethodInfo? = imm.inputMethodList.firstOrNull { it.id == id }
        return info?.loadLabel(context.packageManager)?.toString() ?: id.substringBefore('/')
    }

    /** The keyboard to go back to: the one used before TouchKeyboard, else Gboard, else any other. */
    fun otherId(): String? {
        val enabled = imm.enabledInputMethodList.map { it.id }.filter { it != ourId }
        val saved = prefs.getString(PREF_OTHER, null)
        if (saved != null && saved in enabled) return saved
        return enabled.firstOrNull { it.startsWith(GBOARD_PACKAGE) } ?: enabled.firstOrNull()
    }

    /**
     * Flips between TouchKeyboard and the other keyboard.
     * @return id of the keyboard that is now active, or null if switching is not allowed.
     */
    fun toggle(): String? {
        if (!canSwitch) return null
        val target = if (isActive) otherId() ?: return null else ourId
        return if (activate(target)) target else null
    }

    fun activate(target: String): Boolean {
        if (!canSwitch) return false
        val cr = context.contentResolver
        return try {
            val current = currentId
            if (target == ourId) {
                if (current != null && current != ourId) prefs.edit().putString(PREF_OTHER, current).apply()
                // Make sure TouchKeyboard is in the list of enabled keyboards.
                val enabled = Settings.Secure.getString(cr, Settings.Secure.ENABLED_INPUT_METHODS) ?: ""
                val ids = enabled.split(':').filter { it.isNotEmpty() }
                if (ids.none { it.substringBefore(';') == ourId }) {
                    Settings.Secure.putString(cr, Settings.Secure.ENABLED_INPUT_METHODS, (ids + ourId).joinToString(":"))
                }
            }
            Settings.Secure.putString(cr, Settings.Secure.DEFAULT_INPUT_METHOD, target)
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot switch keyboard", e)
            false
        }
    }

    companion object {
        private const val TAG = "TouchKeyboard"
        private const val PREF_OTHER = "other_keyboard"
        private const val GBOARD_PACKAGE = "com.google.android.inputmethod.latin"
    }
}
