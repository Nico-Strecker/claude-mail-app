# ADR 0007: Virtuelle Ordner, Regeln und Ticker

Status: Angenommen

## Kontext
Mails sollen sich ordnen lassen, ohne auf dem Server etwas zu verschieben.

## Entscheidung
- Virtuelle Ordner mit Bedingungen, optional aus dem Posteingang ausgeblendet; Zuordnen von Hand.
- Regeln als Baukasten (Wenn → Dann) mit UND/ODER und "älter als".
- Regelaktionen: als gelesen markieren, archivieren, in den Papierkorb oder Spam verschieben, immer Relevant und nicht benachrichtigen.
- Ticker-Leiste unter den Reitern: läuft durch die Ordner und die heutigen, noch offenen Termine.
- Aufgeklappt höchstens fünf Zeilen mit Scrollen: erst Ordner, dann "Termine"; lief gerade ein Termin,
  wird dorthin gescrollt und er leuchtet kurz auf.

## Wünsche dahinter
- Liste darf die Reiter nicht überlappen; "Anlegen" bleibt immer erreichbar.

## Folgen
Regelaktionen und virtuelle Ordner sind umgesetzt.
