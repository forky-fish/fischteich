# Fischteich-Schutz

Eigene Fabric-Mod gegen Chat- und Befehls-Spam (Minecraft 26.3). **Nur auf dem Server nötig.**

Vanilla wirft nur bei extremem Spam raus. Diese Mod bremst schon vorher:
- höchstens **5 Chat-Nachrichten in 10 s**, dieselbe Nachricht erst nach **30 s** wieder
- höchstens **10 Befehle in 10 s** (auch angeklickte), `/tpa` & Co. nur alle **20 s**
- `/top`, `/stats` usw. sind frei (betreffen nur einen selbst)
- **5 gebremste Versuche in 1 Minute → 60 s stumm** (Chat und Befehle); Operatoren bekommen eine Meldung
- **Operatoren** werden nie gebremst

Befehle (Operatoren): `/schutz` (Stand), `/schutz frei <Spieler>`, `/schutz neu_laden`.

## Durchsage
`/durchsage <Text>` (oder `/ansage`) schickt eine Server-Nachricht an alle, mit Glocke.
`/durchsage titel <Text>` zeigt sie zusätzlich groß auf dem Bildschirm.
Farben mit `&`-Codes: `&a` grün, `&6` gold, `&c` rot, `&b` hellblau, `&l` fett, `&r` normal. Nur für Admins (Operator-Stufe 2+).
Einstellungen: `config/fischteich-schutz.json`.

Testen ohne Client: Server mit `-Dfischteich.schutz.selbsttest=true` starten, dann
`/schutztest befehl <Spieler> <Anzahl> <Befehl>` bzw. `/schutztest chat <Spieler> <Anzahl> <Text>`
(der Befehl existiert nur mit dieser Option).

Bauen: `./gradlew build` (Java 25) → `build/libs/fischteich-schutz-1.0.0.jar`
