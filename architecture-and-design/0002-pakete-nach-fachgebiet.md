# ADR 0002: Pakete nach Fachgebiet (Domain-Driven)

Status: Angenommen, teilweise offen

## Kontext
Fast die ganze Logik lag in einer Datei `Logic.kt`. Gewünscht ist eine Struktur wie in einem gepflegten Spring-Boot-Projekt.

## Entscheidung
Unter `de.nico.mail` liegt je Fachgebiet ein Paket, darin nach Schicht:

| Paket | Inhalt |
|---|---|
| `email` | Mail, Suche, Sortierung, Export, IMAP/SMTP, Benachrichtigung |
| `folder` | virtuelle Ordner, Regeln, Ticker |
| `security` | Spam-Bewertung, Schutzprüfungen, Sperrliste, Schlüsselablage |
| `sender` | Logos, eigene Bilder, Kontaktfotos |
| `calendar` | Termine, Karten |
| `settings` | Einstellungen, Speicherung, Drive-Sync |
| `shared` | kleine Helfer ohne Fachgebiet |
| `ui/...` | Oberfläche, nach Bereich |

- `domain`: reines Kotlin, ohne Android, mit Unit-Tests testbar.
- `infrastructure`: Android, Netz, Dateien.
- `application`: Dienste, die Abläufe steuern (`SearchService`, `UnsubscribeService` …).

## Wünsche dahinter
- "Ich stehe auf Domain Driven Design", Dienste je Aufgabe in einem Ordner je Domäne.

## Folgen
`SearchService`, `UnsubscribeService` und `ExportService` liegen unter `email/application`.
Offen: Laden/Synchronisieren und Verschieben mit Rückgängig sind noch in `ui/AppModel.kt`.
