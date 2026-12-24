# Mail

Eigene Android-Mail-App (Kotlin, Jetpack Compose), IMAP/SMTP ohne eigene Server und ohne Kosten.

## APK holen
GitHub > **Actions** > neuester Lauf von „APK bauen“ > Artefakt `mail-app-apk` herunterladen, entpacken, installieren.

Builds ohne Signatur-Secret werden bei jedem Lauf neu signiert: vor einem Update die alte App deinstallieren.

## Sicherheit
- Passwörter AES-GCM-verschlüsselt mit Schlüssel im Android-Keystore, kein App-Backup
- Nur TLS mit Prüfung des Servernamens
- HTML-Mails ohne JavaScript, externe Bilder blockiert, Links erst nach Rückfrage

**Dieses Repo ist öffentlich: niemals Passwörter, Tokens oder Keystores einchecken.**

## Noch offen
Google-Anmeldung, Sync über Google Drive, Kalender, Anhänge öffnen/senden, Mehrfachauswahl, Suche, Aufräum-Zentrale
