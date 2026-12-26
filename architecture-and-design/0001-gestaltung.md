# ADR 0001: Gestaltung: Schwarz mit gedecktem Grün

Status: Angenommen

## Kontext
Die bisherige Mail-App nervt. Die eigene App soll fertig und poliert wirken, kein Prototyp.

## Entscheidung
- Dunkler Modus: Schwarz als Grund, gedecktes DATEV-Grün (#94B872), nicht knallig.
- Karten mit sichtbaren, abgerundeten Rändern; auch Umschalter und Leisten haben denselben Rand.
- Keine harten Kanten: Verläufe unter dem Kopf in Grün, beim Wischen läuft die Farbe weich aus.
- Bündige, gleiche Abstände; Abstand zwischen Mails eng.
- Bewegungen flüssig, nichts darf springen.

## Wünsche dahinter
- "Bisschen zu knallig", Grenzen der Mail-Kästen klarer, Kopfzeile beim Scrollen weg.
- Ladebalken statt Kreis, unter "Posteingang", auch beim Herunterziehen.
- Ausgeschaltete Schalter müssen sichtbar sein.
- Grüner Auslauf unter Relevant/Sonstige, das Datum fügt sich dort ein.

## Folgen
Neue Ansichten nutzen die Farben und Bausteine aus `ui/Theme.kt` und `ui/components`.
