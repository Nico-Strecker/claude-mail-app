"""Installiert die alte App, legt Daten an, spielt die neue darüber und prüft, dass nichts verloren geht."""
import base64, io, re, sqlite3, subprocess, sys, tempfile, time

APP = "de.nico.mail"


def adb(*args, binary=False):
    out = subprocess.run(["adb", *args], capture_output=True, check=False).stdout
    return out if binary else out.decode(errors="replace")


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    for m in re.finditer(r'text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)]\[(\d+),(\d+)]"', xml):
        t, d, a, b, c, e = m.groups()
        yield t or d, (int(a) + int(c)) // 2, (int(b) + int(e)) // 2


def visible(label):
    return any(text == label for text, _, _ in nodes())


def shot(name):
    from PIL import Image
    image = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")
    image.thumbnail((360, 800))
    out = io.BytesIO()
    image.save(out, "JPEG", quality=60)
    print(f"SHOT {name} {base64.b64encode(out.getvalue()).decode()}", flush=True)


def dismiss():
    for text, x, y in nodes():
        # "Wait": der Emulator meldet manchmal eine hängende Systemoberfläche
        if text in ("OK", "Wait"):
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(1)


def check(ok, what):
    print("UPGRADE", "OK  " if ok else "FEHLT", what, flush=True)
    if not ok:
        shot("fehler")
        failed.append(what)


def prefs():
    xml = adb("shell", "run-as", APP, "cat", "shared_prefs/mail.xml")
    return {
        m.group(1): m.group(2) or m.group(3) or ""
        for m in re.finditer(r'name="([^"]+)"(?: value="([^"]*)" />|>([^<]*)<)', xml)
    }


def jobs():
    """Wartende Hintergrundaufgaben aus der WorkManager-Datenbank."""
    folder = tempfile.mkdtemp()
    for suffix in ("", "-wal", "-shm"):
        data = adb("exec-out", "run-as", APP, "cat", "no_backup/androidx.work.workdb" + suffix, binary=True)
        with open(f"{folder}/work.db{suffix}", "wb") as f:
            f.write(data)
    with sqlite3.connect(f"{folder}/work.db") as db:
        return [name for name, state in db.execute("select worker_class_name, state from WorkSpec") if state in (0, 1)]


def start(activity, wait):
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.{activity}")
    time.sleep(wait)


failed = []
for scale in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    adb("shell", "settings", "put", "global", scale, "0")
adb("install", "old/app/build/outputs/apk/debug/app-debug.apk")
for permission in ("POST_NOTIFICATIONS", "READ_CALENDAR"):
    adb("shell", "pm", "grant", APP, "android.permission." + permission)
start("DemoActivity", 15)
dismiss()
# Ein vorgemerktes Verschieben: der Server ist nicht erreichbar, es muss das Update überstehen
for text, x, y in nodes():
    if text == "Lena Muster":
        adb("shell", "input", "swipe", "950", str(y), "100", str(y), "250")
        break
time.sleep(10)
dismiss()
check(visible("Beispielbank"), "alt: Mails da")
check(not visible("Lena Muster"), "alt: Mail verschoben")
shot("alt")
before, old_jobs = prefs(), jobs()
print("alt Schlüssel:", sorted(before))
print("alt Aufgaben:", old_jobs)
check("accounts" in before and bool(old_jobs), "alt: Konto und Aufgaben angelegt")

adb("logcat", "-c")
run = subprocess.run(["adb", "install", "-r", "app/build/outputs/apk/debug/app-debug.apk"], capture_output=True, check=False)
result = (run.stdout + run.stderr).decode(errors="replace")
print("Installation:", result.strip())
check("Success" in result, "Update installiert")
start("MainActivity", 20)
dismiss()
shot("neu")
after, new_jobs = prefs(), jobs()
print("neu Schlüssel:", sorted(after))
print("neu Aufgaben:", new_jobs)
check(not visible("Los geht’s"), "neu: keine Neueinrichtung")
check(visible("Beispielbank"), "neu: Mails da")
check(not visible("Lena Muster"), "neu: Verschieben bleibt vorgemerkt")
for key in before:
    check(key in after, f"neu: Speicher '{key}' vorhanden")
check(after.get("accounts") == before.get("accounts"), "neu: Konto unverändert")
check("Testfuss" in str(after), "neu: Einstellungen erhalten")
back = "--zurueck" in sys.argv
check(bool(new_jobs) and all((".infrastructure." in j) == back for j in new_jobs), "neu: Hintergrundprüfung neu eingeplant")

adb("shell", "am", "force-stop", APP)
start("MainActivity", 10)
dismiss()
check(visible("Beispielbank"), "neu: zweiter Start")
log = adb("logcat", "-d")
crash = [l for l in log.splitlines() if "FATAL EXCEPTION" in l]
check(not crash, "neu: kein Absturz")
for line in log.splitlines():
    if "ClassNotFound" in line or "WM-" in line and " E " in line or "AndroidRuntime" in line and APP in line:
        print("LOG", line)
if failed:
    sys.exit(f"UPGRADE: {failed}")
print("UPGRADE OK")
