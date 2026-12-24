"""Startet die Release-APK im Emulator, klickt sich durch und prüft auf Abstürze."""
import base64, io, re, subprocess, sys, time


def adb(*args, binary=False):
    out = subprocess.run(["adb", *args], capture_output=True, check=False).stdout
    return out if binary else out.decode(errors="replace")


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    for m in re.finditer(r'text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)]\[(\d+),(\d+)]"', xml):
        t, d, a, b, c, e = m.groups()
        yield t or d, (int(a) + int(c)) // 2, (int(b) + int(e)) // 2


def tap(label, wait=1.5):
    for _ in range(10):
        for text, x, y in nodes():
            if text == label:
                adb("shell", "input", "tap", str(x), str(y))
                time.sleep(wait)
                return
        # weiter unten auf der Seite
        adb("shell", "input", "swipe", "540", "1500", "540", "900", "300")
        time.sleep(1)
    shot("fehler")
    sys.exit(f"SMOKE: '{label}' nicht gefunden")


def shot(name):
    from PIL import Image
    image = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")
    image.thumbnail((360, 800))
    out = io.BytesIO()
    image.save(out, "JPEG", quality=60)
    print(f"SHOT {name} {base64.b64encode(out.getvalue()).decode()}", flush=True)


def type_text(text):
    adb("shell", "input", "text", text)
    time.sleep(0.5)


adb("install", "app/build/outputs/apk/release/app-release.apk")
adb("shell", "am", "start", "-W", "-n", "de.nico.mail/.MainActivity")
time.sleep(5)
shot("willkommen")
tap("Los geht’s")
shot("einrichten")
# Anmeldung mit falschem Passwort: prüft TLS, JavaMail nach R8 und die Fehleranzeige
tap("E-Mail-Adresse"); type_text("smoke.test@gmail.com")
adb("shell", "input", "keyevent", "4")
time.sleep(1)
tap("Passwort"); type_text("falschespasswort")
adb("shell", "input", "keyevent", "4")
time.sleep(1)
tap("Verbinden", wait=15)
shot("anmeldefehler")
for text, _, _ in nodes():
    if text:
        print("UI:", text)
log = adb("logcat", "-d")
crash = [l for l in log.splitlines() if "FATAL EXCEPTION" in l or "AndroidRuntime: " in l and "de.nico" in l]
if crash or "de.nico.mail" not in adb("shell", "pidof", "de.nico.mail") + adb("shell", "dumpsys", "activity", "activities"):
    print("\n".join(l for l in log.splitlines() if "AndroidRuntime" in l))
    sys.exit("SMOKE: Absturz")
print("SMOKE OK")

# Ansichten mit Beispieldaten fotografieren (Debug-Build)
adb("uninstall", "de.nico.mail")
adb("install", "app/build/outputs/apk/debug/app-debug.apk")
adb("shell", "am", "start", "-W", "-n", "de.nico.mail/.DemoActivity")
time.sleep(10)
tap("OK")
time.sleep(2)
shot("posteingang")
tap("Ordner-Liste")
shot("ticker")
tap("Ordner-Liste")
tap("Sonstige")
shot("sonstige")
tap("Konten öffnen")
shot("menue")
tap("Einstellungen")
shot("einstellungen")
adb("shell", "am", "start", "-W", "-n", "de.nico.mail/.DemoMailActivity")
time.sleep(6)
shot("mail")
