package cz.touchkeyboard.wear

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Second app icon "Switch keyboard": flips between TouchKeyboard and the classic keyboard
 * and closes at once, so it can be put on a watch button or in the app list.
 */
class SwitchActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val switcher = KeyboardSwitcher(this)
        val now = switcher.toggle()
        if (now != null) {
            Toast.makeText(applicationContext, getString(R.string.switched_to, switcher.label(now)), Toast.LENGTH_SHORT)
                .show()
        } else {
            // Not allowed yet: open the setup screen, which explains the one-time ADB step.
            startActivity(Intent(this, SetupActivity::class.java))
        }
        finish()
    }
}
