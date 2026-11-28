# ≈ Der Fischteich ≈

Alles für unseren Minecraft-Server **„Der Fischteich“**: das Datapack mit Statistiken, Hilfe, Handbuch und Events, die Liste der Server-Mods und die Anleitungen.

**Minecraft 26.3 · Fabric-Server · Spieler brauchen keine Mods**

## Was der Server kann

| Bereich | Was es gibt |
|---|---|
| 📖 Handbuch | Minecraft-Buch auf Deutsch & Englisch, neue Spieler bekommen es automatisch |
| ❓ Hilfe | `/trigger hilfe` (`help`) – alle Befehle zum Anklicken |
| 📊 Statistik | Spielzeit in der Tab-Liste, wechselnde Rangliste rechts, Meilensteine im Chat |
| 🎣 Events | Bau-Events mit Treffpunkt, Angel-Wettbewerb |
| 🧭 Reisen | `/spawn`, `/home`, `/tpa`, `/back` |
| 🌾 Komfort | Rechtsklick-Ernte, Gräber, Grundstücke, Läden, AFK-Anzeige |

Alle eigenen Befehle gibt es auf Deutsch und Englisch:

| Deutsch | Englisch | |
|---|---|---|
| `/trigger hilfe` | `/trigger help` | Hilfe-Menü |
| `/trigger buch` | `/trigger book` | Handbuch |
| `/trigger buchversion set 1` | `/trigger bookversion set 1` | älteres Handbuch |
| `/trigger sprache` | `/trigger language` | Sprache wechseln |
| `/trigger statistik` | `/trigger stats` | Rangliste ein/aus |
| `/trigger angeln` | `/trigger fishing` | Angel-Wettbewerb |
| `/trigger event` | `/trigger event` | zum Event |

## Ordner

| Ordner | Inhalt |
|---|---|
| [`handbuch/`](handbuch/) | **Texte des Handbuchs** – hier kann jeder mitschreiben ([Anleitung](handbuch/LIESMICH.md)) |
| [`datapack/`](datapack/) | Erzeugt das Datapack `Fischteich.zip` |
| [`server/`](server/) | Mod-Liste (`mods.json`), Mod-Einstellungen, Server-Icon, Begrüßungstext |
| [`mods/`](mods/) | Eigene Fabric-Mods: [`creeper-heilung`](mods/creeper-heilung/), [`fischteich-schutz`](mods/fischteich-schutz/) (Spam), [`fischteich-statistik`](mods/fischteich-statistik/) (`/stats`, `/top`, kurze Zahlen in der Seitenleiste), [`fischteich-spass`](mods/fischteich-spass/) (`/streich`, `/spuk` für Admins) |
| [`tools/`](tools/) | Mods laden, alte Statistiken importieren, Server-Icon zeichnen |
| [`docs/`](docs/) | Gesamtanleitung für Admins ([HTML](docs/ANLEITUNG.html)) |

## Selbst bauen

Nur Python 3 wird gebraucht, keine weiteren Pakete:

```bash
python datapack/build.py        # -> build/Fischteich.zip
python tools/mods_laden.py      # -> build/server/mods/ (alle Server-Mods von Modrinth)
```

Fertige Versionen gibt es unter **[Releases](../../releases)**.

## Versionen

Die aktuelle Version steht in [`VERSION`](VERSION), alle Änderungen in [`CHANGELOG.md`](CHANGELOG.md).

- **x.0** (z. B. 2.0) – neues Handbuch
- **x.y** (z. B. 1.1) – gleiches Handbuch, hinten kommen Seiten „Neu in 1.1“ dazu
- Wer beitritt und ein älteres Handbuch hat, bekommt das neue automatisch.

## Mitmachen

Ideen, Fehler, neue Buchseiten: gerne! Wie das geht, steht in [`CONTRIBUTING.md`](CONTRIBUTING.md).
