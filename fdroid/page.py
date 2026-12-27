"""Writes the landing page and QR code of the F-Droid repository."""
import sys, segno
url, fp, out = sys.argv[1:]
full = f"{url}?fingerprint={fp}"
segno.make(full, error="m").save(f"{out}/qr.svg", scale=6, border=3, dark="#000", light="#fff")
open(f"{out}/index.html", "w", encoding="utf-8").write(f"""<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>MiliAmp – F-Droid repository</title><link rel="icon" href="icon.png">
<style>
body{{margin:0 auto;max-width:640px;padding:32px 20px;background:#171516;color:#ececec;font:16px/1.55 system-ui,sans-serif}}
a{{color:#e9945c}}h1{{font-size:28px;margin:12px 0 4px}}h2{{font-size:19px;margin:32px 0 8px}}
.b{{display:inline-block;padding:12px 20px;border-radius:12px;background:#e9945c;color:#171516;font-weight:600;text-decoration:none}}
code{{display:block;padding:12px;border-radius:10px;background:#242223;overflow-wrap:anywhere;font-size:14px}}img{{display:block}}
</style></head><body>
<img src="icon.png" width="88" height="88" alt=""><h1>MiliAmp</h1>
<p>Battery current, power and health on Android. <a href="https://github.com/robex2005/miliamp">Source code</a></p>
<h2>Add to F-Droid</h2>
<p>On your phone, tap the button. From a computer, scan the code with the F-Droid app.</p>
<p><a class="b" href="{full.replace('https://', 'fdroidrepos://')}">Add repository</a></p>
<img src="qr.svg" width="240" height="240" alt="QR code of the repository address">
<p>Or copy the address into F-Droid → Settings → Repositories → +</p><code>{full}</code>
<h2 lang="ro">Adaugă în F-Droid</h2>
<p lang="ro">Pe telefon, apasă butonul de mai sus. De pe calculator, scanează codul din aplicația F-Droid sau copiază adresa în F-Droid → Setări → Depozite → +</p>
</body></html>
""")
