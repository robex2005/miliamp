<a id="english"></a>
<p align="center">
  <img src="docs/images/icon.png" width="140" alt="MiliAmp">
</p>

<h1 align="center">🔋 MiliAmp</h1>

<p align="center">
  <b>Battery current, power and health on Android. No ads, no account, no internet.</b><br>
  ⚡ live values · 🌙 Always On Display · 📊 daily history
</p>

<p align="center">
  <a href="https://github.com/robex2005/miliamp/actions/workflows/build.yml"><img src="https://github.com/robex2005/miliamp/actions/workflows/build.yml/badge.svg" alt="Build"></a>
  <a href="https://github.com/robex2005/miliamp/releases"><img src="https://img.shields.io/github/v/release/robex2005/miliamp" alt="Release"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg" alt="Android 8.0+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue.svg" alt="GPL-3.0"></a>
</p>

<p align="center">
  <a href="#installation">Installation</a> ·
  <a href="#first-run">First run</a> ·
  <a href="#always-on-display">Always On Display</a> ·
  <a href="#permissions">Permissions</a> ·
  <a href="#building">Building</a> ·
  <a href="CHANGELOG.md">Changelog</a> ·
  <a href="#romana"><img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1f7-1f1f4.svg" width="16" alt="RO"> Română</a>
</p>

---

MiliAmp shows how much current flows into or out of the battery, remembers every charge and puts the numbers on an always-on screen. The APK is just over 100 KB and uses no external libraries.

<p align="center">
  <img src="docs/images/app-en.png" width="820" alt="App screens: Now, History, current chart, Health and AOD">
</p>
<p align="center"><sub>Now, History, the current chart, Health and AOD. Emulator screenshots with sample data.</sub></p>

<p align="center">
  <img src="docs/images/aod-en.png" width="820" alt="Always On Display styles: Ring, Column, Wave, Segments and Dots">
</p>
<p align="center"><sub>The five AOD styles, drawn by the app's own code with sample values.</sub></p>

## What it does

- **Live:** power, current, voltage, temperature and time left, with charts for 5 minutes, 1 hour, 24 hours and 7 days.
- **Drain rate:** %/h with the screen on, screen off and combined.
- **Daily history:** how much you charged and used, plus charts for each session.
- **Chargers:** a 60-second test and a comparison of the ones you named.
- **Health:** capacity estimated from charges, against the design value.
- **App use:** estimated from what was on screen in the last 24 hours.
- **Alerts:** charge level, low battery and temperature.
- **Always On Display**, floating window, two widgets and CSV export.
- **Romanian and English**, light / dark / OLED themes, 8 colors, fonts and text sizes.

## Installation

1. Download the APK from [Releases](https://github.com/robex2005/miliamp/releases/latest).
2. Open it on your phone and allow installs from that source.

**With updates, through F-Droid:** open [robex2005.github.io/miliamp](https://robex2005.github.io/miliamp/) on your phone and tap **Add repository**, then install MiliAmp from the F-Droid app. This is the app's own repository, not the main F-Droid catalog. The APK is the same as in Releases.

Requires Android **8.0** or newer. Developed on a Samsung Galaxy S26 Ultra; on other phones, current readings depend on what the manufacturer reports.

## First run

| You want | Where |
|----------|-------|
| Continuous recording | Android → MiliAmp → Battery → **Unrestricted** |
| Notification only while charging | **Settings → Running in the background**, then turn off the “On battery” category |
| App use | grant **Usage access** |
| AOD or floating window | grant **Appear on top** |

Capacity shows up after one uninterrupted charge of at least 25%.

> **Option greyed out in Android settings?** App info → ⋮ → Allow restricted settings.

## Always On Display

The **AOD** tab has a preview that uses your real battery values.

| Option | Description |
|--------|-------------|
| When it appears | off, while charging or always, with a schedule |
| Once charged | stays on or disappears, at 100% or at the limit set on the phone |
| Style | Ring, Column, Wave, Segments, Dots |
| Info | three of your choice, the same in every style |
| Brightness | automatic, from the light sensor, or fixed, with dimming |
| Shortcuts | flashlight, camera and up to 5 apps |

- Double tap = close. **Press and hold** = open the flashlight, camera or an app.
- Content drifts very slowly against burn-in, and the screen goes black in a pocket.
- Turn off your phone's own AOD so they don't overlap.

## Permissions

| Permission | Why |
|------------|-----|
| Foreground service, start at boot | continuous monitoring |
| Notifications | live values and alerts |
| Appear on top | AOD and floating window (optional) |
| Usage access | app use (optional) |

**No internet**, location, contacts or notification access. History stays on the phone; Android backup, if enabled, may include it.

## Building

On Ubuntu 24.04, without Android Studio:

```bash
sudo apt install default-jdk aapt apksigner zipalign dalvik-exchange libandroid-23-java android-framework-res
./build.sh
```

<details>
<summary>Signing and technical details</summary>

- Without `miliamp.jks` the script creates a new key and saves its password in `miliamp.jks.pass`. An APK signed with a different key **won't install over** the one from Releases.
- Another file or password: the `KEYSTORE` and `KEYSTORE_PASS` variables. Never commit the key or its password.
- `./build.sh unsigned` stops before signing.
- The code compiles against API 23; newer calls go through `Compat.java`.

</details>

## Limitations

- Power is measured at the **battery**, not at the wall.
- App use is an estimate: Android doesn't provide the exact value.
- The AOD keeps the screen on, so “Always” uses more power than the phone's own.

## Changelog and license

Versions in [CHANGELOG.md](CHANGELOG.md). License **GPL-3.0**.

---

<a id="romana"></a>

## <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1f7-1f1f4.svg" width="16" alt="RO"> Română

<p align="center">
  <a href="#instalare">Instalare</a> ·
  <a href="#prima-pornire">Prima pornire</a> ·
  <a href="#always-on-display-1">Always On Display</a> ·
  <a href="#permisiuni">Permisiuni</a> ·
  <a href="#compilare">Compilare</a> ·
  <a href="CHANGELOG.md">Istoric</a> ·
  <a href="#english"><img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="16" alt="EN"> English ↑</a>
</p>

**Curentul, puterea și sănătatea bateriei, pe Android. Fără reclame, fără cont, fără internet.**

MiliAmp arată cât curent intră în baterie sau iese din ea, ține minte fiecare încărcare și afișează datele pe un ecran mereu aprins. APK-ul are puțin peste 100 KB și nu folosește biblioteci externe.

<p align="center">
  <img src="docs/images/app.png" width="820" alt="Ecranele aplicației: Acum, Istoric, graficul curentului, Sănătate și AOD">
</p>
<p align="center"><sub>Acum, Istoric, graficul curentului, Sănătate și AOD. Capturi din emulator, cu date de exemplu.</sub></p>

<p align="center">
  <img src="docs/images/aod.png" width="820" alt="Stilurile Always On Display: Inel, Coloană, Undă, Segmente și Puncte">
</p>
<p align="center"><sub>Cele cinci stiluri AOD, desenate de codul aplicației cu valori de exemplu.</sub></p>

### Ce face

- **Timp real:** putere, curent, tensiune, temperatură și timp rămas, cu grafice pe 5 minute, 1 oră, 24 de ore și 7 zile.
- **Ritm de consum:** %/h cu ecranul pornit, cu ecranul oprit și combinat.
- **Istoric pe zile:** cât ai încărcat și consumat, plus graficele fiecărei sesiuni.
- **Încărcătoare:** test de 60 de secunde și comparație între cele pe care le-ai denumit.
- **Sănătate:** capacitate estimată din încărcări, față de cea din fabrică.
- **Consum pe aplicații:** estimat din ce era pe ecran în ultimele 24 de ore.
- **Alarme:** nivel de încărcare, baterie scăzută și temperatură.
- **Always On Display**, fereastră flotantă, două widgeturi și export CSV.
- Interfață în **română și engleză**, teme deschisă / întunecată / OLED, 8 culori, fonturi și mărimi de text.

### Instalare

1. Descarcă APK-ul din [Releases](https://github.com/robex2005/miliamp/releases/latest).
2. Deschide-l pe telefon și permite instalarea din sursa respectivă.

**Cu actualizări, prin F-Droid:** deschide [robex2005.github.io/miliamp](https://robex2005.github.io/miliamp/) pe telefon și apasă **Add repository**, apoi instalează MiliAmp din aplicația F-Droid. E depozitul propriu al aplicației, nu catalogul principal F-Droid. APK-ul e același cu cel din Releases.

Cerințe: Android **8.0** sau mai nou. Aplicația e dezvoltată pe Samsung Galaxy S26 Ultra; pe alte telefoane, citirea curentului depinde de ce raportează producătorul.

### Prima pornire

| Ce vrei | Unde |
|---------|------|
| Înregistrare continuă | Android → MiliAmp → Baterie → **Fără restricții** |
| Notificare doar la încărcare | **Setări → Funcționare în fundal**, apoi oprește categoria „Pe baterie” |
| Consum pe aplicații | acordă **Acces la utilizare** |
| AOD sau fereastră flotantă | acordă **Afișare peste alte aplicații** |

Capacitatea apare după o încărcare neîntreruptă de cel puțin 25%.

> **Opțiune gri în setările Android?** Informații aplicație → ⋮ → Permite setările restricționate.

### Always On Display

Tabul **AOD** are previzualizare cu valorile reale ale bateriei.

| Opțiune | Descriere |
|---------|-----------|
| Când apare | oprit, la încărcare sau mereu, cu program orar |
| Când s-a încărcat | rămâne sau dispare, la 100% sau la limita din telefon |
| Stil | Inel, Coloană, Undă, Segmente, Puncte |
| Informații | trei la alegere, aceleași la toate stilurile |
| Luminozitate | automată, după senzorul de lumină, sau fixă, cu estompare |
| Scurtături | lanternă, cameră și până la 5 aplicații |

- Dublă atingere = închide. **Apăsare lungă** = deschide lanterna, camera sau o aplicație.
- Conținutul se deplasează foarte lent, împotriva burn-in-ului, iar în buzunar ecranul devine negru.
- Oprește AOD-ul telefonului, ca să nu se suprapună.

### Permisiuni

| Permisiune | De ce |
|------------|-------|
| Serviciu în prim-plan, pornire la boot | monitorizare continuă |
| Notificări | valori live și alarme |
| Afișare peste alte aplicații | AOD și fereastră flotantă (opțional) |
| Acces la utilizare | consum pe aplicații (opțional) |

**Nu cere internet**, locație, contacte sau acces la notificări. Istoricul rămâne pe telefon; copia de rezervă Android, dacă e pornită, îl poate include.

### Compilare

Pe Ubuntu 24.04, fără Android Studio:

```bash
sudo apt install default-jdk aapt apksigner zipalign dalvik-exchange libandroid-23-java android-framework-res
./build.sh
```

<details>
<summary>Semnare și detalii tehnice</summary>

- Fără `miliamp.jks`, scriptul creează o cheie nouă și îi salvează parola în `miliamp.jks.pass`. Un APK semnat cu altă cheie **nu se instalează peste** cel din Releases.
- Alt fișier sau altă parolă: variabilele `KEYSTORE` și `KEYSTORE_PASS`. Nu urca niciodată cheia sau parola în repo.
- `./build.sh unsigned` se oprește înainte de semnare.
- Codul se compilează cu API 23, iar apelurile mai noi trec prin `Compat.java`.

</details>

### Limite

- Puterea afișată este cea din **baterie**, nu cea luată din priză.
- Consumul pe aplicații este o estimare: Android nu oferă valoarea exactă.
- AOD-ul ține ecranul aprins, deci pe „Mereu” consumă mai mult decât cel al telefonului.

### Istoric și licență

Versiuni în [CHANGELOG.md](CHANGELOG.md). Licență **GPL-3.0**.
