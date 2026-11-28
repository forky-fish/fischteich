# Fischteich Creeper-Heilung

Eigene Fabric-Mod für den Fischteich (Minecraft 26.3). **Nur auf dem Server nötig**, Spieler brauchen nichts.

## Was sie macht
- Explodiert ein **Creeper**, fliegen keine Blöcke als Items herum. Das Loch bleibt **1 Minute** offen
  und wächst dann **Block für Block** wieder zu (feste Blöcke von unten nach oben, danach Fackeln, Türen usw.).
- **Kisten, Fässer, Öfen** usw. kommen **mit Inhalt** zurück.
- Hat inzwischen jemand ins Loch gebaut, bleibt sein Block stehen; der alte Block (und ein Kisteninhalt)
  fällt als Item heraus – es geht nichts verloren.
- Steht jemand im Loch, wartet der Block, bis er weg ist.
- Server-Neustart mitten im Heilen: offene Löcher werden gespeichert (`<Welt>/data/fischteich_heilung.dat`)
  und danach weiter geheilt.
- TNT, Betten, Endkristalle usw. verhalten sich ganz normal.

## Befehle
Recht `fischteich.heilung` – haben alle Rollen ab **Moderator** (ohne LuckPerms: Operator-Stufe 2).
Meldungen auf Deutsch oder Englisch, je nach `/trigger sprache` / `language`.

| Deutsch | Englisch | |
|---|---|---|
| `/heilung` | `/creeperheal` | Stand: wie viele Löcher und Blöcke warten |
| `/heilung jetzt` | `/creeperheal now` | alle offenen Löcher sofort heilen |
| `/heilung neu_laden` | `/creeperheal reload` | Einstellungen neu einlesen (kein Neustart nötig) |

(`/heal` gehört Essential Commands, daher der englische Name `/creeperheal`.)

## Einstellungen: `config/fischteich-heilung.json`
```json
{
  "aktiv": true,
  "verzoegerungSekunden": 60,
  "ticksProBlock": 2,
  "quellen": ["minecraft:creeper"]
}
```
`quellen` kann z. B. auch `"minecraft:fireball"` (Ghast-Feuerbälle) enthalten. 20 Ticks = 1 Sekunde.

## Bauen
Braucht Java 25 (JDK):
```
./gradlew build        ->  build/libs/fischteich-heilung-1.0.0.jar
```
Der wichtigste Code: `Heiler.java` (merken, entfernen, wieder aufbauen) und
`mixin/ServerExplosionMixin.java` (fängt die Creeper-Explosion ab).
Gegen die Permissions-API **0.7.0** bauen (steckt in LuckPerms 5.5.85).
