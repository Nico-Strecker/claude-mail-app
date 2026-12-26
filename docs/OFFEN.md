# Wunschliste

Haken = umgesetzt. Was offen ist, kommt beim nächsten "weitermachen".

## Dieser Durchlauf
- [x] Mailkopf springt beim Scrollen
- [x] Sortier-Einblick ruckelt
- [x] Animation nach dem Löschen springt
- [x] Schnelles Scrollen löst versehentlich "gelesen" aus
- [x] Gedrückt halten und ziehen wählt mehrere; Auswahl-Haken passend zum Design
- [x] Mail: Bilder/Vertrauen/Hell untereinander mit Text; in den Einstellungen wählbar, was dort und was im ⋮ steht
- [x] Mail: ⋮ mit Ordner, Spam, Blockieren, Trennlinie, Debug ganz unten
- [x] Mail: Zusatzaktionen hinter den Anhängen, Klammer mit Fade wenn sie rausscrollen; "Alle speichern" erst ab zwei
- [x] Mail: Absenderadresse antippen zeigt sie ganz und markierbar
- [x] Als "vermutlich Spam" kennzeichnen
- [x] Jeder Absender lässt sich als vertraut markieren
- [x] Laufender Betreff abschaltbar (Einstellungen > UI › E-Mail)
- [x] Logos: keine Anbieter-Logos für private Adressen; Hauptdomain prüfen; Downloads absichern; eigene Logos je Absender; Debug zeigt die Quelle
- [x] Ungelesen-Punkt standardmäßig aus, optional vor dem Datum
- [x] Ordner-Editor schlägt Adressen vor
- [x] Ordner-Leiste unter Relevant/Sonstige, verschwindet beim Scrollen
- [x] Haus wird zum Konto-Logo; Such-Knopf dezenter; Sortieren nach Datum/Größe
- [x] Statistik im ⋮ des Posteingangs (Speicherplatz, Absender nach Anzahl und Größe)
- [x] Ganzes Postfach laden, mit Hinweis
- [x] Suche lädt beim Weitertippen nicht neu; höchstens 1000 Treffer mit "Mehr"-Knopf
- [x] Einheitliche Ladebalken statt Kreis
- [x] Regeln als Baukasten (Wenn → Dann) mit "älter als"
- [x] Kalender: doppelte Termine zusammenfassen

## Durchlauf 25.12.
- [x] Fehler nicht mehr als Dialog: Punkt am ⋮, "Meldungen", kurzer Hinweis nur nach eigenen Aktionen
- [x] Kopfbereich bündig, Ladebalken unter "Posteingang", Ordner-Liste hängt genau unter der Leiste
- [x] Relevant/Sonstige/E-Mail erneut antippen scrollt nach oben
- [x] Gelöschte Mails kommen nicht wieder (Verschieben wird gespeichert und nachgeholt)
- [x] Suche bleibt oben, Treffer werden in Sortierrichtung angehängt
- [x] "Bilder laden" unten direkt an der Mail
- [x] Kontaktfotos (bei Einrichtung wählbar, in den Einstellungen umschaltbar)
- [x] "Route"-Button bei Adressen (Mail und Kalender)

- [x] Rahmen um Relevant/Sonstige und E-Mail/Kalender
- [x] Herunterziehen zeigt den Fortschritt an der Stelle des Ladebalkens
- [x] Ausgeschaltete Schalter sind sichtbar
- [x] 3-Punkt-Menü der Mail gruppiert, Spam farbig
- [x] Ungelesen-Punkt vor dem Datum (Standard an)
- [x] Debug je Mail als Fragen und Antworten
- [x] Hinweis-Boxen: Zahlarten sind keine Rechnung; Begründung per langem Drücken, ausblendbar
- [x] "Bilder laden" neben dem Absender statt in eigener Zeile
- [x] Ordner anlegen bleibt in der Ordner-Liste erreichbar
- [x] Logos: Abruf wie ein Browser, Serverantworten im Debug sichtbar (playstation.com am Handy prüfen)
- [x] Gleiche Abstände oben, Mails enger (2/3)
- [x] Einstellungen neu: gruppierte Übersicht mit Unterseiten
- [x] Filter in Sonstige unter der Ordner-Leiste
- [ ] Update ohne Deinstallieren: Signatur-Secrets in GitHub anlegen

## Durchlauf 26.12.
- [x] Zwischenspeicher wird geschrieben: beim Start sind die Mails sofort da
- [x] Wischfläche weich, grüner Auslauf unter Relevant/Sonstige mit mitlaufendem Datum
- [x] Buchstabenleiste bei Sortierung nach Absender
- [x] SVG-Logos
- [x] Heutige Termine im Ticker, mit Überschrift und kurzem Aufleuchten
- [x] Absender-Ansicht aus der Statistik
- [x] Export als .eml, PDF, HTML
- [x] "Kein Spam" / "Ist Spam" im Hinweis
- [x] Pakete nach Fachgebiet
- [x] ADRs unter architecture-and-design/
- [x] SearchService, UnsubscribeService, ExportService aus AppModel herausgelöst
- [ ] Auch Laden/Sync und Verschieben als Dienste
- [ ] "Warum ändert sich die Größe?" klären (Bild oder Video fehlt)
- [ ] Lizenz entscheiden

## Später
- [ ] Mails in einer Datenbank mit Suchindex, seitenweise geladen (auch wenn mehr kommt als in den RAM passt)
- [ ] Suche in Stufen (Betreff, Absender, Inhalt) mit zweifarbigem Ladebalken
- [ ] Regeln: weitere Aktionen (Ordner, Archiv, Papierkorb)
- [ ] Sync der Einstellungen über eine Datei in Google Drive ohne Cloud-Projekt
