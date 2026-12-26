# ADR 0003: Sicherheit und Datenschutz

Status: Angenommen

## Kontext
Die App verarbeitet fremde, möglicherweise bösartige Inhalte. Es sollen keine Lücken offen bleiben.

## Entscheidung
- Passwörter und Token nur im Android Keystore, nie in Sync oder Repo.
- TLS mit Zertifikats- und Hostnamenprüfung.
- HTML-Mails ohne JavaScript; externe Bilder und Zählpixel standardmäßig gesperrt.
- Gefährliche Mails und Spam: keine Links, keine Bilder.
- Bilder aus dem Netz nur über https, nur an öffentliche Adressen, mit Größenlimit. SVG wird nur
  zu einem Bild gerechnet; Dateien mit Entitäten oder eingebetteten Bildern werden abgelehnt.
- Exportiertes HTML verbietet Skripte, Formulare und jedes Nachladen.
- Keine fremden Dienste, die Kosten verursachen oder Daten sammeln.

## Wünsche dahinter
- "Keine Sicherheitslücken offen lassen", nichts hinter `.ico`-Links verstecken können.
- Keine externen Abhängigkeiten mit Kosten; kein DuckDuckGo für Logos.

## Folgen
Ein Logo, das eine Webseite der App nicht gibt, bleibt ein Anfangsbuchstabe oder wird selbst gewählt.
