# Fischteich-Statistik

Eigene Fabric-Mod (Minecraft 26.3), **nur auf dem Server nötig**. Liest die Scoreboards des Fischteich-Datapacks –
auch von Spielern, die gerade offline sind.

| Befehl | |
|---|---|
| `/stats` · `/statistik` | deine ganze Statistik, mit Platz in jeder Kategorie (Wert anklicken = Rangliste) |
| `/stats <Spieler>` | die Statistik von jemand anderem |
| `/top` · `/rangliste` · `/ranking` | alle Ranglisten zum Anklicken |
| `/top <Statistik>` | Top 10, dein eigener Platz, ◀ ▶ zum Durchblättern |

Zahlen werden gekürzt (950 · 8,21 K · 1,25 M · 2,00 G), die genaue Zahl steht im Hover-Text.
Farben: Bester dunkelgrün, Zweitbester hellgrün, Schlechtester rot, Zweitschlechtester orange (bei Toden ist weniger besser).

Statistiken: spielzeit, tode, kills, abgebaut, platziert, diamanten, km, elytra, fische, creeper, pvp, handel,
spruenge, tiere, schaden, schrott, verzaubert, schlafen, kuchen. Texte auf Englisch, wenn jemand `/trigger language` gewählt hat.

Bauen: `./gradlew build` (Java 25) → `build/libs/fischteich-statistik-1.0.0.jar`
