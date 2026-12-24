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

## Google-Sync (optional)
Google-Cloud-Projekt anlegen, **Drive API** aktivieren, OAuth-Client vom Typ *Android* mit Paketname `de.nico.mail`
und dem SHA-1 deines Schlüssels (`keytool -list -v -keystore mail.keystore`), dich als Testnutzer eintragen.
Genutzt wird nur `drive.appdata`.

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
