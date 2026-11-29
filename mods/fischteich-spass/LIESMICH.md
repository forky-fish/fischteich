# Fischteich-Spaß

Eigene Fabric-Mod (Minecraft 26.3), **nur auf dem Server nötig** – Spieler laden nichts herunter.
Streiche und Grusel für **Admin und Owner** (Recht `fischteich.spass`, ohne LuckPerms: Operator-Stufe 3).
Geht auch auf sich selbst (`@s`). Nichts davon verändert die Welt oder macht Schaden.
Alle Meldungen auf Deutsch und Englisch (englisch bei `/prank`/`/haunt` oder wenn der Spieler Englisch gewählt hat).
Englische Namen: backwards, camera, hotbar, hands, moon, tiny, drunk · herobrine, eyes, steps, whisper, night · stop.

## `/streich <Spieler> <Effekt> [Sekunden]` · englisch `/prank <player> <effect> [seconds]`
Standard 20 s, höchstens 300 s. `/streich <Spieler> stopp` beendet alles sofort.

| Effekt | Was passiert | Wie (ohne Client-Mod) |
|---|---|---|
| `rueckwaerts` | W/S und A/D vertauscht | eigene Laufgeschwindigkeit 0, der Server liest die Tasten und schiebt in die Gegenrichtung |
| `kamera` | Blick dreht und wackelt | Blickrichtung vom Server |
| `hotbar` | Hotbar-Slot springt wild | Slot vom Server |
| `haende` | nichts abbauen, benutzen, anklicken | Reichweite 0 |
| `mond` | hohe, langsame Sprünge, kein Fallschaden | Schwerkraft 17 %, danach kurz Sanfter Fall |
| `winzig` | Spieler ¼ so groß | Größe |
| `betrunken` | Übelkeit und Torkeln | Übelkeit + kleine Stöße |

Linke/rechte Maustaste vertauschen geht serverseitig nicht (dafür bräuchte es eine Client-Mod).
Alle Werte sind „vorübergehend“ (nicht gespeichert): Abmelden oder Neustart setzt alles zurück.

## `/spuk <Spieler> <Art> [Sekunden]` · englisch `/haunt <player> <kind> [seconds]`
Standard 60 s, höchstens 30 min. Nur der Spieler selbst sieht und hört es – die Figuren werden **nur an ihn
geschickt**, stehen nicht in der Welt, haben keine Hitbox. `/spuk <Spieler> stopp` beendet.

| Art | |
|---|---|
| `herobrine` | steht 18–30 Blöcke entfernt seitlich am Rand des Blickfelds; schaut man hin oder kommt näher als 12 Blöcke, ist er weg |
| `augen` | zwei leuchtende Augen 7–13 Blöcke entfernt; starrt man sie 1,5 s an oder kommt näher, sind sie weg |
| `schritte` | Schritte hinter dem Spieler, die näher kommen (Klang passend zum Boden) |
| `fluestern` | Höhlengeräusch und 3 s Dunkelheit |
| `nacht` | alles gemischt, in Abständen |

## Einstellungen `config/fischteich-spass.json`
- `herobrineSkin`: Minecraft-Name, dessen Skin Herobrine trägt (der Client lädt ihn selbst von Mojang). Standard `Herobrine`.
- `herobrineMin` / `herobrineMax` / `herobrineVerschwindet`: Abstände in Blöcken.

## Testen ohne Client
Java-Option `-Dfischteich.spass.selbsttest=true`: schreibt ins Log, wann eine Figur erscheint/verschwindet und welche Töne kommen.

## Bauen
```
JAVA_HOME=C:\Users\Andi\.jdks\jdk-25.0.5.1+2
./gradlew.bat build      ->  build/libs/fischteich-spass-1.0.0.jar
```
