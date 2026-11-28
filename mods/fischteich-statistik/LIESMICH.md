# Fischteich-Statistik

Eigene Fabric-Mod (Minecraft 26.3), **nur auf dem Server nötig**. Liest die Scoreboards des Fischteich-Datapacks –
auch von Spielern, die gerade offline sind. Für alle Spieler, kein Recht nötig. Der Spam-Schutz bremst diese Befehle nie.

| Befehl | |
|---|---|
| `/stats` · `/statistik` | deine ganze Statistik, mit Platz in jeder Kategorie (Wert anklicken = Rangliste) |
| `/stats <Spieler>` | die Statistik von jemand anderem |
| `/top` · `/rangliste` · `/ranking` | alle Ranglisten zum Anklicken |
| `/top <Statistik>` | Top 10, dein eigener Platz, ◀ ▶ zum Durchblättern |

## Anzeige
- Zahlen werden gekürzt: 950 · 8,21 K (= 8.210) · 1,25 M (= 1,25 Millionen) · 2,00 G (= 2 Milliarden).
  Die genaue Zahl steht im Hover-Text (Maus drauf).
- Farben: Bester **dunkelgrün**, Zweitbester **hellgrün**, Schlechtester **rot**, Zweitschlechtester **orange**.
  Bei Toden ist weniger besser, die Farben drehen sich dort um.
- Texte auf Englisch, wenn jemand `/trigger language` gewählt hat.

Statistiken: spielzeit, tode, kills, abgebaut, platziert, diamanten, km, elytra, fische, creeper, pvp, handel,
spruenge, tiere, schaden, schrott, verzaubert, schlafen, kuchen.

## Wichtig: `/top` und Essential Commands
Essential Commands hat ein eigenes `/top` (auf den höchsten Block teleportieren), das unseres überdeckt.
Darum in `config/EssentialCommands.properties`:
```
excluded_top_level_commands=[top]
```
(Danach Neustart.)

## Bauen
Java 25 (JDK): `./gradlew build` → `build/libs/fischteich-statistik-1.0.0.jar`
