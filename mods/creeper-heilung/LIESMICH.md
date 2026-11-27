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

## Befehle (Operatoren)
| Befehl | |
|---|---|
| `/heilung` · `/creeperheal` | Stand: wie viele Löcher und Blöcke warten |
| `/heilung jetzt` | alle offenen Löcher sofort heilen |
| `/heilung neu_laden` | Einstellungen neu einlesen |

## Einstellungen: `config/fischteich-heilung.json`
```json
{
  "aktiv": true,
  "verzoegerungSekunden": 60,
  "ticksProBlock": 2,
  "quellen": ["minecraft:creeper"]
}
```
`quellen` kann z. B. auch `"minecraft:fireball"` (Ghast-Feuerbälle) enthalten.

## Bauen
Braucht Java 25 (JDK):
```
./gradlew build        ->  build/libs/fischteich-heilung-1.0.0.jar
```
Der wichtigste Code: `Heiler.java` (merken, entfernen, wieder aufbauen) und
`mixin/ServerExplosionMixin.java` (fängt die Creeper-Explosion ab).
