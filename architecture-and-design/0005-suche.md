# ADR 0005: Suche

Status: Angenommen, teilweise offen

## Kontext
Suchen soll sofort etwas zeigen und beim Tippen ruhig bleiben.

## Entscheidung
- Ohne Eingabe erscheint alles; erst Geladenes, dann Treffer vom Server.
- Treffer werden in Sortierrichtung unten angehängt, die Liste bleibt oben.
- Höchstens 1000 Treffer, dann Knopf "Mehr". Filter-Chips; Absender-Vorschläge.

## Wünsche dahinter
- Zwei Seiten vorausladen, beim Weitertippen nicht neu laden, kein Springen.

## Folgen
Offen: Suche in Stufen (Betreff, Absender, Inhalt) mit zweifarbigem Ladebalken und eigenem Index.
