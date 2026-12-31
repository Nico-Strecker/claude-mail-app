# Mail

Eigene Android-Mail-App (Kotlin, Jetpack Compose) über IMAP/SMTP, ohne eigene Server und ohne laufende Kosten.

## Installieren
GitHub > **Actions** > neuester Lauf von „APK bauen“ > Artefakt `mail-app-apk` herunterladen, entpacken, installieren.

## Fester Signaturschlüssel (einmalig, damit Updates ohne Deinstallieren gehen)
In PowerShell (Java nötig), außerhalb des Repos:

    keytool -genkeypair -keystore mail.keystore -storetype PKCS12 -alias mail -keyalg RSA -keysize 3072 -validity 10000
    [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\mail.keystore")) | Set-Clipboard

Dann unter GitHub > Settings > Secrets and variables > Actions anlegen:
`SIGNING_KEYSTORE` (Zwischenablage) und `SIGNING_PASSWORD` (dein Keystore-Passwort). Die Datei sicher aufheben.

Mit hinterlegtem Schlüssel veröffentlicht jeder Build auf `main` die APK als Release; der Knopf
„Nach Update suchen“ in den Einstellungen lädt und installiert sie.

## Sync (optional)
In den Einstellungen eine Sync-Datei anlegen und dabei Google Drive wählen; auf dem zweiten Gerät dieselbe Datei
übernehmen. Kein Cloud-Projekt nötig. Die Datei enthält Ordner, Regeln und Einstellungen, nie Passwörter.

## Aufbau
- `domain/` Datenmodell und Regeln (ohne Android, getestet)
- `data/` IMAP/SMTP mit wiederverwendeten Verbindungen, verschlüsselter Speicher, Kalender, Sync
- `ui/` Compose-Oberfläche und `AppModel`

Tests: Unit-Tests inkl. echter IMAP/SMTP-Abläufe gegen GreenMail; „Emulator-Test“ startet die Release-APK.

## Sicherheit
- Passwörter und Mail-Cache AES-GCM-verschlüsselt (Android-Keystore), kein App-Backup
- Nur TLS mit Prüfung des Servernamens
- HTML-Mails ohne JavaScript, externe Bilder erst auf Wunsch, Links erst nach Rückfrage

**Öffentliches Repo: niemals Passwörter, Tokens oder Keystores einchecken.**
