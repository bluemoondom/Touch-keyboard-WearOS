# TouchKeyboard – klávesnice pro psaní prstem na Wear OS

*English version: [README.md](README.md)*

Na hodinkách prstem nakreslíte písmeno nebo číslici. Malá neuronová síť ji rozpozná a napíše do právě otevřeného
textového pole: do zprávy, hledání, hesla k Wi-Fi nebo poznámky. TouchKeyboard je běžná androidí klávesnice
(metoda zadávání), takže funguje ve všech aplikacích. Mezi ní a klasickou klávesnicí můžete kdykoli přepínat.

Rozpoznávání je beze změny převzaté z projektu
[micropython-touch-keyboard](https://github.com/bluemoondom/micropython-touch-keyboard). To je USB klávesnice pro psaní
prstem pro RP2350 s kulatým displejem 1,28″. Používá stejné váhy `emnist_w.bin` a stejný převod kresby na obrázek
28×28, jen přepsaný do Kotlinu. Fossil Gen 6 má stejně velký displej (1,28″, 32,5 mm), takže se píše stejně jako na RP2350.

Cílové zařízení je **Fossil Gen 6 Wellness** (Wear OS 3.5, Android 11). Klávesnice by měla fungovat na všech kulatých
hodinkách s Wear OS 3+. Jazyky: **čeština, angličtina, francouzština, němčina**.

![Obrazovky TouchKeyboard](docs/screens.png)

![Čeština, francouzština a němčina](docs/watch-languages.png)

## Co umí

- **Psaní prstem:** síť MLP 784→192→47 natrénovaná na EMNIST Balanced rozpoznává písmena A–Z a číslice 0–9.
  Běží přímo v hodinkách, bez internetu a bez oprávnění.
- **Oprava jedním ťuknutím:** po každém znaku ukáže řádek nad kreslicí plochou další nejpravděpodobnější znaky.
  Ťuknutím jeden z nich nahradí právě napsaný znak, takže záměnu `0`/`O`, `1`/`I` nebo `5`/`S` opravíte
  na jedno ťuknutí.
- **Režimy ABC / 123 / VŠE** jako na RP2350. Omezení sady znaků odstraní většinu záměn. Pole pro čísla
  a telefon začínají v režimu 123.
- **Klávesa velikosti písmen:** `Aa` se řídí polem (velké písmeno na začátku věty), `AA` znamená trvale velká
  a `aa` malá. Stisk hned po napsání písmena změní i to písmeno.
- **Klávesa `á`** postupně mění znak před kurzorem na jeho varianty s diakritikou:
  e → é → ě → è → ê → ë, u → ú → ů → ù → û → ü, s → š → ß atd. (nejdřív čeština, pak francouzština a němčina).
- **Rychlá interpunkce:** když není co opravovat, řádek nabízí `. , ? ! @`. V jiných polích se přizpůsobí:
  e-mail `@ . - _ ,`, webová adresa `. / : - _`, číslo `. , - + :`, telefon `+ * # - ,`.
- **⌫** během kreslení maže poslední tah, jinak maže text. Při podržení maže opakovaně.
- **✓** udělá, co pole čeká (Odeslat, Hledat, Hotovo). Ve víceřádkovém poli ukazuje ↵ a vloží nový řádek.
- **⌨** přepne zpět na klasickou klávesnici (viz [Přepínání klávesnic](#přepínání-klávesnic)).
- Hesla se zobrazují jako tečky.
- Angličtina, čeština, francouzština a němčina podle jazyka hodinek.
- Žádné knihovny: jen Android a standardní knihovna Kotlinu.

## Jak dobře rozpoznává

Výsledky jsou změřené na 496 simulovaných tazích prstem: dvě tahová písma s náhodnou velikostí, sklonem a třesem ruky.
Nejde o skutečný rukopis, čísla berte orientačně.

| Nakresleno | Správně hned | Správně mezi nabídnutými opravami |
|---|---|---|
| Velká písmena A–Z (režim ABC) | 98 % | 99 % |
| Číslice 0–9 (režim 123) | 84 % | 88 % |
| Malá písmena (režim ABC) | 86 % | 97 % |

V režimu VŠE dopadají číslice mnohem hůř (56 %), protože 0/O, 1/I, 5/S a 8/B vypadají pro síť stejně. Na běžný text
proto používejte ABC a na čísla přepněte na 123, případně ťukněte na opravu. Model nezná diakritiku ani
interpunkci, ty doplňuje klávesa `á` a řádek s interpunkcí.

## Instalace

Aplikaci dostanete do hodinek dvěma způsoby. Pro oba je nejdřív potřeba zapnout v hodinkách ladění.

### 1. Zapnout ladění na hodinkách
1. **Nastavení → Systém → Informace → Verze**, 7× klepněte na **Číslo sestavení**, dokud se neobjeví „Jste vývojář“.
2. **Nastavení → Možnosti pro vývojáře**: zapněte **Ladění ADB** a **Ladění přes Wi-Fi**.
   Po chvíli hodinky ukážou svou adresu, např. `192.168.1.23:5555`.
3. Hodinky a počítač musí být ve **stejné Wi-Fi**.

Pokud hodinky místo „Ladění přes Wi-Fi“ nabízejí **Bezdrátové ladění** (Wireless debugging), zvolte v něm
„Spárovat nové zařízení“ a nejdřív zadejte `adb pair <IP:port_pro_párování> <kód>`, potom `adb connect <IP:port>` jako níže.

### 2a. Hotové APK přes TinyADB (Windows, bez Android Studia)

Stačí soubor **`app-touchkeyboard-for-install-with-adb.apk`** a **TinyADB** (Tiny ADB and Fastboot).
TinyADB je malý zip s `adb` pro Windows, bez celého Android SDK. Stejně fungují i oficiální
[SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) od Googlu.

1. Stáhněte **TinyADB** pro Windows z [tinyadb.com](https://www.tinyadb.com/) a rozbalte zip do složky,
   např. `C:\TinyADB` (obsahuje `adb.exe`, `fastboot.exe` a několik souborů DLL). Nic se neinstaluje.
2. Zkopírujte `app-touchkeyboard-for-install-with-adb.apk` do stejné složky. Otevřete ji v Průzkumníku souborů,
   do adresního řádku napište `cmd` a stiskněte Enter. V té složce se otevře příkazový řádek.
3. Připojte se k hodinkám (použijte adresu, kterou ukazují):

   `adb connect 192.168.1.23:5555`

   Napoprvé se hodinky zeptají **Povolit ladění?** Potvrďte to a zaškrtněte „Vždy povolit z tohoto počítače“.
   Když adb hlásí `failed to authenticate` nebo `unauthorized`, potvrďte dotaz na hodinkách a příkaz zopakujte.
   `adb devices` pak má vypsat `192.168.1.23:5555   device`.
4. Nainstalujte aplikaci:

   `adb -e install app-touchkeyboard-for-install-with-adb.apk`

   `-e` pošle příkaz zařízení připojenému přes Wi-Fi (TCP/IP). Jakmile se vypíše **Success**, jsou v seznamu
   aplikací v hodinkách dvě nové ikony: **TouchKeyboard** a **Přepnout klávesnici**. Pokud je přes Wi-Fi připojeno
   víc zařízení, použijte místo toho `adb -s 192.168.1.23:5555 install …`.
5. Spojení nechte otevřené pro krok 3 níže.

**Aktualizace na novější APK:** přidejte `-r`, nastavení zůstane zachované:

```
adb -e install -r app-touchkeyboard-for-install-with-adb.apk
```

Když adb hlásí `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, je nové APK podepsané jiným klíčem (například je sestavené
na jiném počítači). Starou aplikaci pak nejdřív odinstalujte příkazem `adb -e uninstall cz.touchkeyboard.wear`,
nainstalujte novou a zopakujte krok 3.

### 2b. Sestavení ze zdrojáků v Android Studiu

1. Nainstalujte **Android Studio** (zdarma) z https://developer.android.com/studio a otevřete tuto složku
   (**File → Open → TouchKeyboard**). Počkejte, až se projekt nastaví. Napoprvé se stahuje Gradle a může to
   trvat několik minut.
2. V Android Studiu otevřete dole záložku **Terminal** a spusťte `adb connect 192.168.1.23:5555`.
   Pokud se `adb` nenajde, použijte celou cestu: ve Windows `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`,
   v macOS `~/Library/Android/sdk/platform-tools/adb`. Na hodinkách připojení povolte.
3. Nahoře vyberte hodinky (např. *Fossil Gen 6*) a klikněte na zelené **▶ Run**. Aplikace se nainstaluje
   a otevře obrazovku TouchKeyboard.

Vlastní APK pro možnost 2a (TinyADB) vytvoříte přes **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
Soubor se uloží do `app/build/outputs/apk/`.

### 3. Zapnutí klávesnice (jednorázově)

Se stále otevřeným spojením přes adb spusťte tyto tři příkazy:

```
adb -e shell ime enable cz.touchkeyboard.wear/.TouchKeyboardIme
adb -e shell ime set cz.touchkeyboard.wear/.TouchKeyboardIme
adb -e shell pm grant cz.touchkeyboard.wear android.permission.WRITE_SECURE_SETTINGS
```

- `ime enable` přidá TouchKeyboard mezi klávesnice hodinek a `ime set` z ní udělá aktivní klávesnici.
- `pm grant` je volitelný. Umožní ikoně **Přepnout klávesnici** a tlačítku v aplikaci TouchKeyboard přepínat
  klávesnici samy. Android nedovolí aplikaci o toto oprávnění požádat na obrazovce, udělit ho jde jen přes adb.
  Oprávnění dovoluje měnit systémová nastavení a aplikace ho používá jen k nastavení aktivní klávesnice.

Pak zadejte `adb disconnect` a v hodinkách **Ladění ADB** zase vypněte (šetří baterii). Všechno zůstane nastavené.

Místo `ime enable` / `ime set` můžete použít i nastavení hodinek, část o klávesnici (názvy nabídek se mezi
hodinkami liší). Tlačítko **Nastavení klávesnice** v aplikaci TouchKeyboard je otevře, pokud je hodinky mají.

## Přepínání klávesnic

| Jak | Kam | Potřebuje `pm grant` |
|---|---|---|
| **Klávesa ⌨** na TouchKeyboard | zpět na předchozí klávesnici (obvykle vestavěnou) | ne |
| Ikona **Přepnout klávesnici** v seznamu aplikací | TouchKeyboard ⇄ klasická, ukáže „Klávesnice: …“ | ano |
| Aplikace **TouchKeyboard** → *Přepnout na …* / *Použít TouchKeyboard* | oběma směry | ano |
| `adb -e shell ime set …` | libovolná klávesnice | ne |

**Tip:** mnoho hodinek s Wear OS umí dát aplikaci na jedno z bočních tlačítek (v nastavení hodinek pro tlačítka
nebo gesta). Dejte na tlačítko **Přepnout klávesnici** a jedním stiskem budete střídat psaní prstem a klasickou klávesnici.

Jestli má vestavěná klávesnice vlastní klávesu pro návrat na TouchKeyboard, záleží na ní. Ikona
**Přepnout klávesnici** po `pm grant` funguje vždy.

Natrvalo se k původní klávesnici vrátíte takto: `adb -e shell ime list -s` vypíše klávesnice, pak zadejte
`adb -e shell ime set <její id>`. Nebo TouchKeyboard jednoduše odinstalujte: `adb -e uninstall cz.touchkeyboard.wear`.

## Ovládání

| Kde | Co dělá |
|---|---|
| Horní řádek | konec textu před kurzorem (nebo nápověda pole) |
| Řádek malých tlačítek | opravy posledního znaku, nebo rychlá interpunkce |
| Tmavá plocha | nakreslete jeden znak; napíše se 0,7 s po zvednutí prstu. Znaky z více tahů (E, F, H…) nevadí, pauza se s každým tahem počítá znovu |
| `ABC` / `123` / `VŠE` | jaké znaky mohou vyjít; změna platí i pro písmeno, které je ještě nakreslené |
| `á` | další diakritika znaku před kurzorem |
| `␣` | mezera (nejdřív napíše písmeno, které je ještě nakreslené) |
| `⌫` | poslední tah, nebo jeden znak; podržením maže dál |
| `⌨` | zpět na klasickou klávesnici |
| `Aa` / `AA` / `aa` | automaticky / trvale velká / malá písmena |
| `✓` / `↵` | odeslat / hotovo, nebo nový řádek |
| Tah od levého okraje doprava | skryje klávesnici (jako „zpět“ jinde ve Wear OS) |

## Kde co změnit

| Soubor | Co obsahuje |
|---|---|
| `ui/KeyboardView.kt` | kreslení, dotyky, pauza před rozpoznáním (`IDLE_MS`, 700 ms jako na RP2350), barvy |
| `ui/KeyboardLayout.kt` | umístění a velikost všech prvků na kulatém displeji |
| `TouchKeyboardIme.kt` | co dělají klávesy, opravy, počet nabízených znaků (`MAX_ALTERNATIVES`) |
| `CharTools.kt` | pořadí diakritiky, sady interpunkce, pravidla velkých písmen |
| `recognizer/EmnistNet.kt` | síť (čte soubor EMK2 `assets/emnist_w.bin`) |
| `recognizer/InkRasterizer.kt` | tahy → obrázek 28×28, totožné s `rasterize()` na RP2350 |
| `KeyboardSwitcher.kt` | přepínání klávesnic |
| `res/values*/strings.xml` | texty v angličtině, češtině, francouzštině a němčině |

Model přetrénovaný pro micropython-touch-keyboard ve stejném formátu EMK2 stačí nakopírovat do
`app/src/main/assets/emnist_w.bin`, kód se měnit nemusí. Seznam tříd se čte ze souboru.

Technické údaje: Kotlin, jen Android framework (bez AndroidX), minSdk 30 (Android 11), `InputMethodService`
s jedním vlastním `View`.

*Obrázky jsou simulované obrazovky hodinek vykreslené z rozložení a barev klávesnice
(416 × 416 px, rozlišení Fossil Gen 6). Nabízené opravy jsou skutečné výstupy modelu.*
