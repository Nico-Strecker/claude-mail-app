# ADR 0013: Auslieferung, Signatur und Lizenz

Status: Signatur und Lizenz offen

## Kontext
Die APK entsteht in GitHub Actions; das Repo ist öffentlich.

## Entscheidung
- Jeder Push baut und testet; ein Emulator-Lauf klickt durch die App.
- Fester Signaturschlüssel kommt aus GitHub-Secrets, nie aus dem Repo (Einrichtung im README).
- Lizenz: noch keine festgelegt.

## Wünsche dahinter
- Updates ohne Deinstallieren; Repo bleibt öffentlich.
- Jeder darf nutzen und bearbeiten, später soll sich das ändern lassen.

## Folgen
Ohne Secrets muss vor jedem Update deinstalliert werden.
