# TouchKeyboard – handwriting keyboard for Wear OS

*Česká verze: [README.cs.md](README.cs.md)*

Draw a letter or digit on the watch with your finger. A small neural network recognises it and types it into
whatever text field is open: messages, search, Wi-Fi passwords, notes. TouchKeyboard is a normal
Android keyboard (input method), so it works in every app. You can switch between it and the classic
keyboard at any time.

The recogniser is taken unchanged from
[micropython-touch-keyboard](https://github.com/bluemoondom/micropython-touch-keyboard), a handwriting USB keyboard
for the RP2350 with a 1.28″ round display. It uses the same `emnist_w.bin` weights and the same drawing-to-28×28
preprocessing, ported to Kotlin. The Fossil Gen 6 screen has the same size (1.28″, 32.5 mm), so you draw letters
just as on the RP2350.

Made for the **Fossil Gen 6 Wellness** (Wear OS 3.5, Android 11). It should work on any round Wear OS 3+ watch.

![TouchKeyboard screens](docs/screens.png)

![Czech, French and German](docs/watch-languages.png)

## Features

- **Handwriting:** an MLP 784→192→47 trained on EMNIST Balanced recognises letters A–Z and digits 0–9. It runs on
  the watch, offline, with no internet and no permissions.
- **One-tap corrections:** after each character, the row above the drawing area shows the next most likely
  characters. Tap one to replace the character just typed, so `0`/`O`, `1`/`I` and `5`/`S` mix-ups are fixed
  in one tap.
- **ABC / 123 / ALL modes**, as on the RP2350. Limiting the character set avoids most mix-ups. Number and
  phone fields start in 123.
- **Case key:** `Aa` follows the field (a capital at the start of a sentence), `AA` is caps lock, `aa` is lower case.
  Pressing it right after a letter also changes that letter.
- **Accent key `á`** cycles the character before the cursor through its accented forms:
  e → é → ě → è → ê → ë, u → ú → ů → ù → û → ü, s → š → ß, and so on (Czech first, then French and German).
- **Quick punctuation:** when there is nothing to correct, the row shows `. , ? ! @`. In other fields it adapts:
  e-mail `@ . - _ ,`, web address `. / : - _`, number `. , - + :`, phone `+ * # - ,`.
- **⌫** removes the last stroke while you are still drawing; otherwise it deletes text. Hold it to repeat.
- **✓** does what the field expects (Send, Search, Done). In multi-line fields it shows ↵ and adds a new line.
- **⌨** switches back to the classic keyboard (see [Switching keyboards](#switching-keyboards)).
- Passwords are shown as dots.
- English, Czech, French and German, following the watch language.
- No libraries: only the Android framework and the Kotlin standard library.

## How well it recognises

Measured on 496 simulated finger strokes (two stroke fonts, random size, slant and tremor). These are not real
handwriting, so treat the numbers as a guide.

| Drawn | Correct right away | Correct among the shown corrections |
|---|---|---|
| Capitals A–Z (ABC mode) | 98 % | 99 % |
| Digits 0–9 (123 mode) | 84 % | 88 % |
| Lower-case letters (ABC mode) | 86 % | 97 % |

In ALL mode digits do much worse (56 %), because 0/O, 1/I, 5/S and 8/B look the same to the network. For mixed
text, use ABC and switch to 123 for numbers, or tap the correction. The model has no accents or punctuation;
the `á` key and the punctuation row cover those.

## Installation

There are two ways to get the app onto the watch. Both need debugging enabled on the watch first.

### 1. Enable debugging on the watch
1. **Settings → System → About → Versions**, tap **Build number** 7 times until you see “You are now a developer”.
2. **Settings → Developer options**: turn on **ADB debugging** and **Debug over Wi-Fi**.
   After a moment the watch shows its address, e.g. `192.168.1.23:5555`.
3. The watch and the computer must be on the **same Wi-Fi**.

If your watch offers **Wireless debugging** instead of Debug over Wi-Fi, use “Pair new device” there and run
`adb pair <IP:pairing port> <code>` first, then `adb connect <IP:port>` as below.

### 2a. Install the ready-made APK with TinyADB (Windows, no Android Studio)

For this you only need the file **`app-touchkeyboard-for-install-with-adb.apk`** and **TinyADB**
(Tiny ADB and Fastboot). TinyADB is a small zip with `adb` for Windows, without the whole Android SDK.
Google’s official [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) work the same way.

1. Download **TinyADB** for Windows from [tinyadb.com](https://www.tinyadb.com/) and extract the zip
   into a folder, e.g. `C:\TinyADB` (it contains `adb.exe`, `fastboot.exe` and a few DLL files). Nothing needs to be installed.
2. Copy `app-touchkeyboard-for-install-with-adb.apk` into the same folder, open that folder in File Explorer,
   type `cmd` into the address bar and press Enter. A command prompt opens in that folder.
3. Connect to the watch (use the address your watch shows):

   `adb connect 192.168.1.23:5555`

   The first time, the watch asks **Allow debugging?** Confirm it and tick “Always allow from this computer”.
   If adb reports `failed to authenticate` or `unauthorized`, confirm the prompt on the watch and run the command again.
   `adb devices` should then list `192.168.1.23:5555   device`.
4. Install the app:

   `adb -e install app-touchkeyboard-for-install-with-adb.apk`

   `-e` sends the command to the device connected over Wi-Fi (TCP/IP). When it prints **Success**,
   the app list on the watch has two new icons: **TouchKeyboard** and **Switch keyboard**. If more devices are
   connected over Wi-Fi, use `adb -s 192.168.1.23:5555 install …` instead.
5. Keep the connection open for step 3 below.

**Updating to a newer APK:** add `-r` to keep the settings:

```
adb -e install -r app-touchkeyboard-for-install-with-adb.apk
```

If adb reports `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, the new APK was signed with a different key
(for example, built on another computer). Remove the old app first with `adb -e uninstall cz.touchkeyboard.wear`,
then install again and repeat step 3.

### 2b. Build from source in Android Studio

1. Install **Android Studio** (free) from https://developer.android.com/studio and open this folder
   (**File → Open → TouchKeyboard**). Wait until the project has set itself up; the first time this downloads
   Gradle and can take several minutes.
2. In Android Studio, open the **Terminal** tab at the bottom and run `adb connect 192.168.1.23:5555`.
   If `adb` is not found, use the full path: on Windows `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`,
   on macOS `~/Library/Android/sdk/platform-tools/adb`. Allow the connection on the watch.
3. Select the watch at the top (e.g. *Fossil Gen 6*) and click the green **▶ Run**. The app installs and
   opens the TouchKeyboard screen.

To create your own APK for option 2a (TinyADB), use **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
The file is saved in `app/build/outputs/apk/`.

### 3. Turn the keyboard on (once)

Still connected with adb, run these three commands:

```
adb -e shell ime enable cz.touchkeyboard.wear/.TouchKeyboardIme
adb -e shell ime set cz.touchkeyboard.wear/.TouchKeyboardIme
adb -e shell pm grant cz.touchkeyboard.wear android.permission.WRITE_SECURE_SETTINGS
```

- `ime enable` adds TouchKeyboard to the watch’s keyboards, and `ime set` makes it the active one.
- `pm grant` is optional. It lets the **Switch keyboard** icon and the button in the TouchKeyboard app change the
  keyboard by themselves. Android does not let an app ask for this permission on screen; it can only be granted
  over adb. It allows the app to change system settings, and the app uses it only to set the active keyboard.

Then run `adb disconnect` and turn **ADB debugging** off on the watch again (it saves battery). Everything stays set.

Instead of `ime enable` / `ime set` you can also use the watch’s own settings, in the keyboard section
(the menu names differ between watches). The **Keyboard settings** button in the TouchKeyboard app opens them
if the watch has them.

## Switching keyboards

| Way | Direction | Needs `pm grant` |
|---|---|---|
| **⌨ key** on TouchKeyboard | back to the keyboard used before (normally the built-in one) | no |
| **Switch keyboard** icon in the app list | flips TouchKeyboard ⇄ classic, shows “Keyboard: …” | yes |
| **TouchKeyboard** app → *Switch to …* / *Use TouchKeyboard* | either way | yes |
| `adb -e shell ime set …` | any keyboard | no |

**Tip:** many Wear OS watches let you put an app on one of the extra buttons (in the watch settings for buttons
or gestures). Put **Switch keyboard** on a button, and one press flips between handwriting and the classic keyboard.

Whether the built-in keyboard has its own key to come back to TouchKeyboard depends on that keyboard. The
**Switch keyboard** icon always works once `pm grant` is done.

To return to the original keyboard for good, run `adb -e shell ime list -s` to list the keyboards, then
`adb -e shell ime set <its id>`. Or simply uninstall TouchKeyboard: `adb -e uninstall cz.touchkeyboard.wear`.

## Using it

| Where | What it does |
|---|---|
| Top line | the end of the text before the cursor (or the field’s hint) |
| Row of small chips | corrections for the last character, or quick punctuation |
| Dark area | draw one character; it is typed 0.7 s after you lift your finger. Characters with several strokes (E, F, H…) are fine, since the pause restarts with every stroke |
| `ABC` / `123` / `ALL` | which characters may come out; a change also applies to the letter still on screen |
| `á` | next accent of the character before the cursor |
| `␣` | space (types the letter still on screen first) |
| `⌫` | last stroke, or one character; hold to repeat |
| `⌨` | back to the classic keyboard |
| `Aa` / `AA` / `aa` | automatic case / caps lock / lower case |
| `✓` / `↵` | send / done, or a new line |
| Swipe from the left edge to the right | hide the keyboard (like “back” elsewhere on Wear OS) |

## Where to change things

| File | What it contains |
|---|---|
| `ui/KeyboardView.kt` | drawing, touch, pause before recognition (`IDLE_MS`, 700 ms as on the RP2350), colours |
| `ui/KeyboardLayout.kt` | position and size of everything on the round screen |
| `TouchKeyboardIme.kt` | what the keys do, corrections, number of alternatives (`MAX_ALTERNATIVES`) |
| `CharTools.kt` | accent cycles, punctuation sets, case rules |
| `recognizer/EmnistNet.kt` | the network (reads the EMK2 file `assets/emnist_w.bin`) |
| `recognizer/InkRasterizer.kt` | strokes → 28×28 image, identical to `rasterize()` on the RP2350 |
| `KeyboardSwitcher.kt` | switching between keyboards |
| `res/values*/strings.xml` | texts in English, Czech, French and German |

A model retrained for micropython-touch-keyboard in the same EMK2 format can be dropped into
`app/src/main/assets/emnist_w.bin` without changing any code. The class list is read from the file.

Technical details: Kotlin, Android framework only (no AndroidX), minSdk 30 (Android 11), `InputMethodService`
with a single custom `View`.

*The images are simulated watch screens drawn from the keyboard’s own layout and colours
(416 × 416 px, the Fossil Gen 6 resolution). The corrections shown are real outputs of the model.*
