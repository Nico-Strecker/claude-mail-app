# ADR 0012: Fehlermeldungen und Debug

Status: Angenommen

## Kontext
Fehler dürfen die Bedienung nicht blockieren, Entscheidungen der App sollen nachvollziehbar sein.

## Entscheidung
- Kein Fehlerdialog: roter Punkt am ⋮, Seite "Meldungen", kurzer Hinweis nur nach eigenen Aktionen.
- Debug je Mail als Fragen und Antworten ("Warum so?"); Hinweis-Boxen erklären sich per langem Drücken.
- Der Mail-Assistent arbeitet in getrennten Schritten: Werkzeugwahl, lokale und zeitbegrenzte IMAP-Suche, Relevanzsortierung, selektives Laden der Mailtexte und Antwort. Er kann zählen, Absenderhäufigkeiten vergleichen, ungelesene Mails und Anhänge auflisten sowie Themen durchsuchen.
- Bei Rückfragen bleiben Quellen der vorherigen Antwort als Mail-Referenzen erhalten. Wird die Modellantwort abgelehnt, zeigt der Assistent die gefundenen Mailauszüge statt einer bloßen Ablehnung.
- IMAP-Ergebnisse durchlaufen dieselben Spam- und Absenderfilter wie lokal geladene Mails; die Suche verändert keine Nachrichten.

## Wünsche dahinter
- Debug funktional top, aber verständlicher; falsche "Rechnung" durch Werbung vermeiden.

## Folgen
Neue Heuristiken liefern immer eine Begründung mit.
