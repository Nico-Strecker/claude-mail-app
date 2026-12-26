# ADR 0004: Posteingang, Liste und Gesten

Status: Angenommen

## Kontext
Der Posteingang ist der Hauptbildschirm und muss schnell und ruhig sein.

## Entscheidung
- Reiter Relevant und Sonstige; in Sonstige Filter unter der Ordner-Leiste.
- Wischen mit wählbarer Aktion, mit Rückgängig; Verschieben wird gemerkt und nachgeholt.
- Gedrückt halten und ziehen wählt mehrere aus.
- Sortieren nach Datum, Größe, Absender; bei Absender Buchstabenleiste rechts, nach links ziehen wählt den zweiten Buchstaben.
- Ungelesene mit grünem Punkt vor dem Datum.
- Verschlüsselter Zwischenspeicher: beim Start sind die Mails sofort da.
- Das ganze Postfach wird nach und nach geladen.

## Wünsche dahinter
- Schnelles Scrollen darf nichts als gelesen markieren; erneutes Antippen des Reiters scrollt nach oben.
- Gelöschtes darf nicht zurückkommen; nach dem Löschen darf nichts springen.
- Haus-Knopf zeigt das Konto-Logo; Statistik und Debug im ⋮-Menü.
- Beim App-Start keine leere Liste.

## Folgen
Offen: Datenbank mit seitenweisem Laden, wenn das Postfach größer als der Speicher wird.
