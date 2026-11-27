# Mitmachen

Schön, dass du helfen willst! Du brauchst nur einen GitHub-Account.

## Einfach etwas vorschlagen

Öffne ein **[Issue](../../issues/new)** – zum Beispiel:

- „Mir ist ein Fehler aufgefallen …“ (bitte mit Screenshot oder der Zeile aus `logs/latest.log`)
- „Idee für ein Event / eine Statistik / einen Meilenstein …“
- „Im Handbuch fehlt …“

## Selbst ändern (Pull Request)

1. Oben rechts auf **Fork** klicken – du bekommst deine eigene Kopie.
2. Datei ändern. Für kleine Text-Änderungen geht das direkt im Browser (Stift-Symbol).
3. **Pull Request** stellen und kurz beschreiben, was du geändert hast und warum.
4. Der Admin baut und prüft das Datapack vor dem Übernehmen auf seinem PC
   (`python datapack/build.py --streng` meldet zu lange Handbuch-Seiten).

### Am einfachsten: das Handbuch

Die Buchtexte sind normale Textdateien in [`handbuch/`](handbuch/).
Wie die Schreibweise funktioniert, steht in [`handbuch/LIESMICH.md`](handbuch/LIESMICH.md).
Bitte **immer Deutsch und Englisch** ändern (`de.txt` und `en.txt`).

### Datapack

Alles im Spiel (Befehle, Statistiken, Events …) entsteht in [`datapack/build.py`](datapack/build.py).
Bitte vorher testen:

```bash
python datapack/build.py --streng
```

und `build/Fischteich.zip` in einer Testwelt ausprobieren (Ordner `datapacks` der Welt, dann `/reload`).

## Versionen

Die Version erhöht der Server-Admin beim Veröffentlichen – du musst dich darum nicht kümmern.
Wenn deine Änderung etwas für Spieler Sichtbares ist, schreib bitte einen Satz dazu
in [`CHANGELOG.md`](CHANGELOG.md) unter **„Unveröffentlicht“**.

| Art der Änderung | Version | Handbuch |
|---|---|---|
| Kleinigkeiten, neue Befehle, neue Statistiken | 1.0 → **1.1** | Seiten „Neu in 1.1“ in `handbuch/aenderungen/1.1.de.txt` und `1.1.en.txt` |
| Großer Umbau, komplett neues Handbuch | 1.x → **2.0** | neuer Ordner `handbuch/2/` mit `de.txt` und `en.txt` |

### Veröffentlichen (nur Admin)

1. `VERSION` anpassen (z. B. `1.1`).
2. In `CHANGELOG.md` „Unveröffentlicht“ in `[1.1] – Datum` umbenennen.
3. Ggf. Änderungsseiten in `handbuch/aenderungen/` anlegen.
4. Lokal bauen: `python datapack/build.py --streng` und in `mods/creeper-heilung` `./gradlew build`.
5. Commit, Tag setzen (`git tag v1.1`, `git push --tags`) und das Release von Hand anlegen:
   `gh release create v1.1 build/Fischteich.zip server/mods.json mods/creeper-heilung/build/libs/fischteich-heilung-1.0.0.jar`

## Bitte nicht ins Repo

- Mod-Dateien (`.jar`) – die stehen nur in `server/mods.json` (eigene Mods als Quellcode in `mods/`)
- Spielerdaten (`stats/`, `usercache.json`), Weltdaten, Passwörter, `server.properties`

## Umgang

Wir sind Freunde, die zusammen Minecraft spielen. Freundlich bleiben, Ideen anderer ernst nehmen. 🐟
