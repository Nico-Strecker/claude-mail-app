# ADR 0005: Suche

Status: Angenommen

## Kontext
Suchen soll sofort etwas zeigen und beim Tippen ruhig bleiben.

## Entscheidung
- Ohne Eingabe erscheint alles; erst Geladenes, dann Treffer vom Server.
- Treffer werden in Sortierrichtung unten angehängt, die Liste bleibt oben.
- Höchstens 1000 Treffer, dann Knopf "Mehr". Filter-Chips; Absender-Vorschläge.
- Die Suche nutzt einen lokalen Index und berücksichtigt auch gespeicherte Offline-Texte.
- Betreff, Absender und Inhalt werden gemeinsam durchsucht; eine gestufte Anzeige mit mehreren Ladebalken wurde verworfen.

## Wünsche dahinter
- Zwei Seiten vorausladen, beim Weitertippen nicht neu laden, kein Springen.

## Folgen
Die Suche in Stufen mit zweifarbigem Ladebalken wurde auf Wunsch wieder entfernt.
