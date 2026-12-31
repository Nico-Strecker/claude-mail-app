"""Startet die Release-APK im Emulator, klickt sich durch und prüft auf Abstürze."""
# Lauf für den Umbau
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
for scale in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    adb("shell", "settings", "put", "global", scale, "0")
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
adb("shell", "pm", "grant", "de.nico.mail", "android.permission.READ_CALENDAR")
# Erfundene Termine in einem lokalen Kalender
account = "content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=demo&account_type=LOCAL"
adb("shell", f"content insert --uri '{account}' --bind account_name:s:demo --bind account_type:s:LOCAL --bind name:s:Demo "
    "--bind calendar_displayName:s:Privat --bind calendar_color:i:-8409162 --bind calendar_access_level:i:700 "
    "--bind ownerAccount:s:demo --bind visible:i:1 --bind sync_events:i:1")
found = re.search(r"_id=(\d+)", adb("shell", "content query --uri content://com.android.calendar/calendars --projection _id"))
now_ms = int(adb("shell", "date", "+%s").strip()) * 1000
for minutes, length, title, place in [
    (25, 60, "Zahnarzt Kontrolle", "Musterweg 3, 12345 Beispielstadt"),
    (90, 120, "Spieleabend mit allen Nachbarn und langer Nachbesprechung im Hof", ""),
    (26 * 60, 45, "Videocall Planung", "https://example.org/call"),
    (4 * 24 * 60, 180, "Werkstatt Reifenwechsel", "Beispielplatz 1"),
]:
    begin = now_ms + minutes * 60_000
    adb("shell", "content insert --uri content://com.android.calendar/events "
        f"--bind calendar_id:i:{found.group(1) if found else 1} --bind 'title:s:{title}' --bind 'eventLocation:s:{place.replace(':', chr(92) + ':')}' "
        f"--bind dtstart:l:{begin} --bind dtend:l:{begin + length * 60_000} --bind eventTimezone:s:Europe/Berlin")
adb("shell", "am", "start", "-W", "-n", "de.nico.mail/.DemoActivity")
time.sleep(20)
shot("posteingang")
tap("KI-Überblick", wait=3)
shot("ki")
adb("shell", "input", "swipe", "540", "1600", "540", "600", "500")
time.sleep(2)
shot("ki_unten")
adb("shell", "input", "keyevent", "4")
time.sleep(2)
# Der Ticker läuft durch Termine und Ordner
for n in (1, 2, 3):
    time.sleep(3)
    shot(f"ticker{n}")
# Gescrollt: unter Relevant/Sonstige darf keine harte Kante entstehen
adb("shell", "input", "swipe", "540", "1500", "540", "1150", "600")
time.sleep(2)
shot("gescrollt")
# Datums-Übergang in mehreren Stellungen: je Datum genau einmal, weich
for step in range(1, 5):
    adb("shell", "input", "swipe", "540", "1500", "540", "1340", "700")
    time.sleep(2)
    shot(f"datum{step}")
for _ in range(2):
    adb("shell", "input", "swipe", "540", "900", "540", "1800", "150")
time.sleep(2)
tap("Relevant")
time.sleep(1)
tap("Ordner-Liste")
shot("ticker")
tap("Ordner-Liste")
tap("Sonstige")
shot("sonstige")
x, y = next((x, y) for text, x, y in nodes() if text == "Modekontor")
for action, px in (("DOWN", x), ("MOVE", x + 100), ("MOVE", x + 200), ("MOVE", x + 260)):
    adb("shell", "input", "motionevent", action, str(px), str(y))
time.sleep(1)
shot("wischen")
adb("shell", "input", "motionevent", "MOVE", str(x), str(y))
adb("shell", "input", "motionevent", "UP", str(x), str(y))
time.sleep(1)


def dismiss():
    """Der Demo-Server existiert nicht: Fehlerdialog wegklicken."""
    for text, x, y in nodes():
        if text == "OK":
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(1)


def back(wait=2):
    adb("shell", "input", "keyevent", "4")
    time.sleep(wait)


def pull():
    adb("shell", "input", "swipe", "540", "900", "540", "1700", "400")
    time.sleep(5)
    dismiss()
    time.sleep(1)


def point(label):
    return next((x, y) for text, x, y in nodes() if text == label)


def motion(action, x, y):
    adb("shell", "input", "motionevent", action, str(x), str(y))


# Gedrückt halten und nach unten ziehen wählt mehrere aus
dismiss()
x, y = point("Modekontor")
_, y2 = point("Netzwerk")
motion("DOWN", x, y)
time.sleep(1.2)
for step in range(1, 9):
    motion("MOVE", x, y + (y2 - y) * step // 8)
motion("UP", x, y2)
time.sleep(1.5)
shot("auswahl")
tap("Auswahl aufheben")

# Mail öffnen, zurück, herunterziehen: die Liste muss stehen bleiben
dismiss()
tap("Modekontor", wait=4)
dismiss()
shot("lesen")
tap("Mehr")
shot("lesen_menue")
back(1)
adb("shell", "input", "swipe", "540", "1500", "540", "700", "400")
time.sleep(2)
shot("lesen_gescrollt")
back()
pull()
shot("nach_ziehen")

# Laufleiste bei Sortierung nach Absender, dabei gezogen
tap("Sortieren und filtern")
tap("Nach Absender", wait=3)
shot("leiste")
letters = [(x, y) for text, x, y in nodes() if len(text) == 1 and text.isalpha() and x > 900]
if letters:
    x, y = letters[len(letters) // 2]
    motion("DOWN", x, y)
    time.sleep(1.5)
    shot("leiste_gezogen")
    motion("UP", x, y)
    time.sleep(1.5)
    shot("leiste_danach")
    # Gerollt und halb zurück: die Leiste muss dem Kopf in beide Richtungen folgen
    adb("shell", "input", "swipe", "540", "1500", "540", "700", "600")
    time.sleep(2)
    shot("leiste_gerollt")
    adb("shell", "input", "swipe", "540", "900", "540", "1500", "900")
    time.sleep(2)
    shot("leiste_halb")
    adb("shell", "input", "swipe", "540", "700", "540", "1900", "200")
    time.sleep(2)
    shot("leiste_oben")
tap("Sortieren und filtern")
tap("Größte zuerst", wait=2)
tap("Relevant", wait=2)
shot("groesste")
tap("Sortieren und filtern")
tap("Neueste zuerst", wait=2)
tap("▦  Kalender", wait=3)
shot("kalender")
adb("shell", "input", "swipe", "540", "1500", "540", "1000", "600")
time.sleep(2)
shot("kalender_gerollt")
# Datumswahl: Tage, Monate, Jahre
def tap_desc(start, wait=2):
    for text, x, y in nodes():
        if text.startswith(start):
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(wait)
            return True
    print("SMOKE FEHLT", start)
    return False
import datetime
today = datetime.datetime.fromtimestamp(now_ms / 1000)
full = ["Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember"]
tap_desc(full[today.month - 1])  # Monat und Jahr sind zwei Texte
shot("datumswahl")
tap_desc("Weiterblättern")
shot("datumswahl_weiter")
if tap_desc(full[today.month % 12]):
    shot("monatswahl")
    tap_desc(str(today.year + today.month // 12))
    shot("jahreswahl")
adb("shell", "input", "keyevent", "4")
time.sleep(2)
# Kleines Fenster wie im geteilten Bildschirm
for name, size in (("klein", "1080x1300"), ("winzig", "1080x1000")):
    adb("shell", "wm", "size", size)
    time.sleep(5)
    shot(f"{name}_kalender")
    if tap_desc(full[today.month - 1]):
        shot(f"{name}_datum")
        adb("shell", "input", "keyevent", "4")
    time.sleep(2)
    tap_desc("✉  E-Mail")
    shot(f"{name}_posteingang")
    adb("shell", "input", "swipe", "540", "700", "540", "300", "400")
    time.sleep(2)
    shot(f"{name}_gerollt")
    adb("shell", "input", "swipe", "540", "300", "540", "900", "200")
    time.sleep(2)
    tap_desc("▦  Kalender")
adb("shell", "wm", "size", "reset")
time.sleep(5)
# Pille unten mit dem Finger hinüberziehen
for text, x, y in nodes():
    if text == "✉  E-Mail":
        adb("shell", "input", "swipe", str(x), str(y), str(x + 540), str(y), "600")
        time.sleep(3)
        shot("pille_gezogen")
        adb("shell", "input", "swipe", str(x + 540), str(y), str(x), str(y), "600")
        time.sleep(3)
        shot("pille_zurueck")
        break
tap("✉  E-Mail", wait=2)
tap("Mehr")
shot("mehr")
for text, x, y in nodes():
    if text.startswith("Meldungen"):
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(2)
        shot("meldungen")
        back()
        break
else:
    back(1)
tap("Mehr")
tap("Statistik", wait=3)
shot("statistik")
back()
tap("Mehr")
tap("Debug", wait=3)
shot("einblick")
tap("Werbung")
tap("Nur heute: 20 %")
shot("einblick_mail")
back()
back()
back()
tap("Suchen", wait=2)
time.sleep(3)
tap("Ungelesen", wait=4)
back(1)
shot("suche")
tap("Zurück")
tap("Konten öffnen")
tap("Regeln")
tap("+ Neue Regel")
shot("regel")
back()
back()
tap("Konten öffnen")
tap("Neuer Ordner")
shot("ordner")
back()
tap("Neue Mail", wait=2)
shot("schreiben")
tap("Nachricht", wait=2)
shot("schreiben_fokus")
# Viele Zeilen, Tastatur zu und wieder auf: die Zeile mit dem Cursor muss sichtbar bleiben
for i in range(1, 26):
    adb("shell", "input", "text", f"Zeile{i}")
    adb("shell", "input", "keyevent", "66")
adb("shell", "input", "text", "Ende")
time.sleep(2)
shot("schreiben_lang")
back()  # Tastatur zu
time.sleep(2)
shot("schreiben_ohne_tastatur")
for text, x, y in nodes():
    if "Ende" in text:
        adb("shell", "input", "tap", "540", "1700")
        time.sleep(3)
        break
shot("schreiben_wieder")
back()  # Tastatur zu, danach die Mail verlassen
back()
tap("Konten öffnen")
shot("menue")
tap("Einstellungen")
shot("einstellungen")
for page, name in (("Offline", "offline"), ("Verwendete Bibliotheken", "lizenzen")):
    tap(page, wait=2)
    shot(name)
    if name == "lizenzen":
        tap("Lizenztext", wait=2)
        shot("lizenztext")
        adb("shell", "input", "keyevent", "4")
        time.sleep(1)
    adb("shell", "input", "keyevent", "4")
    time.sleep(2)
adb("shell", "input", "swipe", "540", "1800", "540", "300", "300")
adb("shell", "input", "swipe", "540", "1800", "540", "300", "300")
time.sleep(2)
shot("einstellungen_unten")
for _ in range(3):
    adb("shell", "input", "swipe", "540", "600", "540", "1900", "200")
time.sleep(2)
# Dauerverbindung einschalten: der Dienst muss starten, ohne abzustürzen
adb("shell", "pm", "grant", "de.nico.mail", "android.permission.POST_NOTIFICATIONS")
tap("Benachrichtigungen")
tap("Sofort benachrichtigen", wait=4)
shot("sofort")
print("SMOKE PUSH", "läuft" if "PushService" in adb("shell", "dumpsys", "activity", "services", "de.nico.mail") else "FEHLT")
tap("Sofort benachrichtigen")
tap("Benachrichtigungen")
adb("shell", "input", "swipe", "540", "1800", "540", "500", "300")
time.sleep(2)
shot("einstellungen_unten")
adb("shell", "input", "swipe", "540", "500", "540", "2000", "200")
time.sleep(2)
tap("Mail-Ansicht")
shot("einstellungen_mail")
back()
tap("Aussehen")
shot("aussehen")
tap("Eigene Farbe mischen")
shot("farbmischer")
back()
tap("Verwendete Bibliotheken")
shot("lizenzen")
adb("shell", "am", "start", "-W", "-n", "de.nico.mail/.DemoMailActivity")
time.sleep(6)
shot("mail")
adb("shell", "am", "force-stop", "de.nico.mail")
adb("shell", "am", "start", "-W", "-n", "de.nico.mail/.DemoMailActivity", "--ez", "wide", "true")
time.sleep(6)
shot("mail_breit")
# Lange Mail scrollen: der Kopf muss ohne Springen nach oben wandern
adb("shell", "am", "force-stop", "de.nico.mail")
adb("shell", "am", "start", "-W", "-n", "de.nico.mail/.DemoMailActivity", "--ez", "read", "true")
time.sleep(6)
shot("kopf_offen")
tap("2 Anhänge")
time.sleep(2)
shot("anhaenge_offen")
tap("Einklappen")
time.sleep(1)
adb("shell", "input", "swipe", "540", "1700", "540", "1500", "600")
time.sleep(1.5)
shot("kopf_etwas")
adb("shell", "input", "swipe", "540", "1700", "540", "700", "600")
time.sleep(2)
shot("kopf_zu")
adb("shell", "input", "swipe", "540", "700", "540", "760", "600")
time.sleep(1.5)
shot("kopf_bleibt_zu")
for _ in range(4):
    adb("shell", "input", "swipe", "540", "700", "540", "1900", "200")
    time.sleep(1.5)
shot("kopf_wieder_da")


# Verhalten, das beim Umbau gleich bleiben muss: Cache, Verschieben mit Rückgängig, Suche
def visible(label):
    return any(text == label for text, _, _ in nodes())


def expect(label, present=True):
    for _ in range(5):
        if visible(label) == present:
            return
        time.sleep(1)
    shot("fehler")
    sys.exit(f"SMOKE: '{label}' sollte {'sichtbar' if present else 'weg'} sein")


def restart():
    adb("shell", "am", "force-stop", "de.nico.mail")
    adb("shell", "am", "start", "-W", "-n", "de.nico.mail/.MainActivity")
    time.sleep(6)
    dismiss()


def swipe_away(label):
    _, y = point(label)
    adb("shell", "input", "swipe", "950", str(y), "100", str(y), "250")


adb("shell", "am", "force-stop", "de.nico.mail")
adb("shell", "am", "start", "-W", "-n", "de.nico.mail/.DemoActivity")
time.sleep(12)
restart()
expect("Lena Muster")  # aus dem Cache, der Server ist nicht erreichbar

swipe_away("Lena Muster")
tap("Rückgängig", wait=2)
expect("Lena Muster")

swipe_away("Lena Muster")
time.sleep(8)  # Rückgängig-Zeit verstrichen
expect("Lena Muster", present=False)
restart()
expect("Beispielbank")
expect("Lena Muster", present=False)  # vorgemerktes Verschieben übersteht den Neustart

tap("Suchen", wait=2)
type_text("Stadtwerke")
time.sleep(4)
dismiss()
expect("Deine Rechnung ist da")
expect("Dein Bestätigungscode", present=False)
print("VERHALTEN OK")
log = adb("logcat", "-d")
if "FATAL EXCEPTION" in log:
    print("\n".join(l for l in log.splitlines() if "AndroidRuntime" in l)[-4000:])
    sys.exit("SMOKE: Absturz in den Ansichten")
