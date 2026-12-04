# Änderungen

Hier steht, was sich für die Spieler geändert hat. Neue Einträge kommen unter **Unveröffentlicht**.

## Unveröffentlicht

## [1.2] – unveröffentlicht

### Für Spieler
- **Gemeinsames Notizbuch**: `/trigger notizbuch` / `notebook` – ein Buch für alle, was einer hineinschreibt, haben nach ca. 1 s alle
  (auch in der Endertruhe); nicht signierbar; schreiben zwei gleichzeitig, bekommen beide einen Hinweis
- **Chat kopieren**: Klick auf eine Chat-Nachricht kopiert ihren Text (z. B. Koordinaten)
- **Chat-Icons**: `:herz:` ❤, `:stern:` ★, `:fisch:` 🐟, `:krone:` 👑, `:ja:` ✔ … überall im Satz; `/trigger icons` zeigt alle zum Anklicken
- **Seitenleiste**: kurze Zahlen jetzt auch für Spieler, die gerade offline sind
- Handbuch 1.2 mit Seiten „Neu in 1.2“ (Notizbuch, Icons, Kopieren, Amboss, Bett, Seitenleiste) – kommt beim nächsten Beitreten automatisch
- **Willkommensnachricht** zeigt alles, was gerade läuft: Event (mit [hinbringen]), Angel-Wettbewerb (deine Fische, Restzeit), Server-Projekte im Bau – und nach einem Update einmal, was neu ist
- **Handbuch nur noch bei einer neuen Version** (und für neue Spieler) – nicht mehr bei Ergänzungen; dann kommt nur ein Hinweis auf `/trigger buch`
- Hilfe-Seite 3 heißt jetzt „Neu in 1.2“
- **Teleport-Limit**: `/tpa`, `/tpahere`, `/home` und `/back` zusammen höchstens **2× in 10 Minuten** (Mod 5×, Admin 10×, Owner
  unbegrenzt); gezählt wird nur ein echter Teleport (abgelehnte Anfragen nicht), `/spawn` ist frei, `/home set`/`list` gehen immer
- **TP-Sperre für Events**: der Owner kann Teleports für eine Zeit sperren (`/tpsperre <Minuten>`, höchstens 24 Std., oder
  `/tpsperre` als Schalter für 1 Stunde) – dann geht für alle außer dem Owner kein `/tpa`, `/home`, `/back`, `/spawn`, `/warp`,
  `/tp` und kein `/trigger spawn`/`event`/Projekt-Teleport; Enderperlen gehen weiter. Meldung mit Restzeit, auch beim Beitreten
- Hilfe-Seite 4 „Regeln: Spam-Schutz und Teleport“, Handbuch 1.2 mit Seiten „Teleport“ und „TP-Sperre“
- **Chat-Verlauf**: `/chatverlauf [Seite] [Zeilen]` (`/chathistory`) zeigt alles, was im Chat stand – Seite 1 = das Neueste,
  Knöpfe zum Blättern, bis 100 Zeilen pro Seite. Gespeichert werden Chat, Durchsagen (`/durchsage`, `/say`, `/me`) und private
  Nachrichten (`/msg`, `/tell`, `/w` – die sieht nur, wer sie geschrieben oder bekommen hat). Der Chat wird für immer aufgehoben
  (steht in Hilfe und Handbuch)
- **Shop einrichten per Shift-Klick**: im Menü „Shop-Einstellungen“ (Universal Shops) setzt Shift+Linksklick auf ein Item im
  eigenen Inventar die Ware, Shift+Rechtsklick den Preis – mit Name, Verzauberungen und Anzahl; das Item bleibt im Inventar.
  Benannte Items gelten nur genau so (ein „Glücksfisch“ ist kein normaler Kabeljau). Handbuch 1.2 mit Seite „Shop einrichten“
- **Shop-Kiste gesperrt**: die Kiste am Shop (Warenlager) können nur der Besitzer und Admins öffnen und abbauen; darunter
  bauen (Trichter, Schienen), eine Kiste daneben, die sich verbinden würde, und ein fremder Shop-Kopf an derselben Kiste
  gehen nicht – gilt auch außerhalb von Claims. Schalter `shopKisteSperren`
- **Mehrere Tränke pro Kauf**: Ware, die nicht auf ein Feld passt (z.B. 3 Tränke für 1 Diamant), geht beim Klick auf
  „Kaufen“ direkt ins Inventar – vorher scheiterte der Kauf, weil nur 1 Trank auf den Mauszeiger passt. Schalter
  `shopMehrereKaufen`. Handbuch 1.2 mit Seite „Shop-Kiste“
- **Discord-Brücke** (Mod Mc2Discord 4.4.0, Config `server/config/mc2discord.toml`): Chat in beide Richtungen, im Kanal
  mit Spielerkopf; dazu Server online/offline, Beitreten/Verlassen und Tode. Keine Erfolge, keine Datapack-Meldungen
  (`tellraw` wird nicht gespiegelt), aus dem Spiel keine Rollen- oder @everyone-Erwähnungen. Zweiter, privater
  Kanal als Konsole: Server-Log (stumm) und Befehle per `/mc` – nur für die eine eingetragene Discord-ID des Owners.
  Token und Kanal-ID stehen nur auf dem Server, nicht im Repo
- **Umfragen**: `/umfrage neu Frage? | A | B` (`/poll new`) für alle – Glocke, abstimmen per Klick (`/abstimmen`, `/vote`),
  Stimme ändern/zurücknehmen, Dauer 30 Min. bis 72 Std. (`20:30`, `05.12. 18:00`, `45`, `90m`, `2h`, `1h30`, `3d`), `anonym`,
  `mehrfach`, Ergebnis an alle, beenden/abbrechen durch Ersteller oder Team, höchstens 2 offene pro Spieler, Hinweis beim Beitreten
- **Kistentum gegen J-Hopper**: Kisten setzen = Kistentum, Trichter setzen = Zeugen J-Hoppers (Abbauen halb für die andere Seite,
  Trichter-Faktor = Median), alte Werte zählen mit; Titel Ablasszahler/Priester/Bischof/Papst bzw. Sünder/Ketzer/Missionar/
  Großer Trichterprophet (EN Chestianity, Pope … / Jehopper's Witnesses, Great Hopper Prophet …) – Seitenleiste (in der
  eigenen Sprache), `/stats` („Glaube“), `/top glaube`
- **Chat-Icons**: jedes Icon hat einen englischen Namen = Name des Discord-Emojis (`:heart:`, `:crown:`, `:skull_crossbones:` …);
  `/trigger icons` zeigt Englischen nur die englischen Namen
- **Glaubenskrieg** (`/glaubenskrieg`, `/holywar`): der Owner startet ihn (vorher Nitrado-Backup, Klick bestätigt), mit Zeit
  oder bis `ende`; Schaden nur gegen das andere Lager, Kills = Punkte, Keep Inventory an, Claims aus (beides schaltbar),
  Stand in Seitenleiste und Leiste oben (je Sprache), Warnung 5/1 Min. vor Schluss, Ehrentafel; danach wird die Welt mit dem
  Backup zurückgesetzt – Kriegs-Statistik, Chat-Verlauf und Notizbuch bleiben (Ordner `fischteich-behalten/`)
- **TP-Sperre für einzelne Spieler**: `/tpsperre <Spieler> [Minuten|aus]` (gilt auch fürs Team)
- **Chat-Verlauf**: `/chatverlauf suche <Text>` und `/chatverlauf datum <TT.MM.> [HH:mm]`; im Speicher nur die neuesten 5000,
  ältere aus der Datei; Datei (und Notizbuch) jetzt in `fischteich-behalten/` statt in der Welt
- Shop: Hinweis „mehrere pro Kauf“ für alles, was nicht 64 stapelt (z. B. Enderperlen)
- Handbuch 1.2 mit Seiten „Umfragen“ und „Kistentum“
- Behoben: Buch und Hilfe sagten „ein Spieler im Bett reicht“ – richtig sind 20 % der Spieler
- Alles auf Deutsch und Englisch, auch die Admin-Meldungen (Projekte, Spawn, Seitenleiste, Spam-Schutz-Stand)

### Server
- **`/streich`** (`/prank`) und **`/spuk`** (`/haunt`) für Admin und Owner (eigene Mod fischteich-spass, Recht `fischteich.spass`):
  Steuerung vertauscht, Kamera, Hotbar, Hände, Mond, winzig, betrunken · Herobrine, Augen, Schritte, Flüstern – nur für den Betroffenen, ohne Schaden
- **`/rolle`** (`/role`) für Owner und Admins: vorübergehend Admin/Moderator/Spieler mit echten Rechten (LuckPerms-Gruppen
  getauscht, Operator kurz weg), nach 1 Std. von selbst zurück (`/rolle verlaengern`), `/rolle` nochmal = sofort zurück;
  Datei `fischteich-rollen.json`; Schalter `rollenUmschalter`, `rolleMinuten`
- Umfragen: Datei `fischteich-umfragen.json`, Recht `fischteich.umfrage.team`, Schalter `umfragen`, `umfrageMaxProSpieler`
- Testlauf: zweiter Durchgang MIT LuckPerms für Fälle mit `mit_lp=True`
- `/notizbuch verlauf` / `zurueck <Nr>` (Team ab Mod, Recht `fischteich.notizbuch`): die letzten 30 Fassungen des Notizbuchs
- `/teamhilfe` zeigt `/streich`, `/spuk` und `/notizbuch`
- `/tpsperre` (`/tpblock`) nur Owner (Recht `fischteich.tpsperre`); Rechte `fischteich.tplimit.mod` / `.admin` / `.unbegrenzt`,
  `fischteich.tpsperre.ausgenommen`; Zahlen und Befehlslisten in `config/fischteich-schutz.json` (`tpLimit…`, `tpSperre…`);
  die Sperre steht in `fischteich-tpsperre.json` in der Welt und überlebt einen Neustart
- Chat-Verlauf in `fischteich-chat.jsonl` in der Welt (eine Zeile pro Nachricht); abschalten mit `"chatVerlauf": false`
- **Automatischer Testlauf** `tests/testlauf.py` (Deutsch + Englisch, Grenzfälle) – vor jedem Upload
- `datapack/build.py --streng` bricht ab, wenn ein Text nur in einer Sprache da ist

## [1.1] – 2026-11-27 (Nachträge bis 28.11.)

### Für Spieler
- **Seitenleiste**: große Zahlen kurz wie bei `/stats` (65,6 K · 1,25 M)
- **Amboss**: Umbenennen kostet keine Level mehr – auch nicht, wenn man dabei repariert (dann zahlt man nur das Reparieren)
- **Sprache automatisch**: wer Minecraft nicht auf Deutsch spielt, bekommt beim ersten Beitreten einmal Englisch (danach zählt nur `/trigger sprache`)
- `/trigger stats` zeigt zusätzlich „Deine ganze Statistik: /stats“; kein doppeltes „ist jetzt AFK“ mehr beim Umschalten im AFK
- **Server-Projekte** (z. B. Hauptplatz, Brücke): Leiste oben auf der Baufläche mit Status und Fortschritt,
  schwebendes Schild, `/trigger projekte` / `projects` (Stand, eigene Blöcke, hinbringen), Bauliste in der Seitenleiste,
  Einweihung mit Countdown, Feuerwerk und Dank an alle Mitbauer
- Handbuch 1.1 mit 10 Seiten „Neu in 1.1“ (Projekte, Statistik, Farben, Unterm Namen, Sitzen & Leiter, Creeper-Heilung, Chat-Regeln, Team);
  wer das Buch schon hat, bekommt die ergänzte Ausgabe beim nächsten Beitreten automatisch
- Alle Meldungen der eigenen Mods auf Deutsch oder Englisch (folgt `/trigger language`), englische Befehlsnamen: `/broadcast`, `/announce`, `/antispam mute|unmute`, `/creeperheal now`, `/ranking`, `/teamhelp`
- Behoben: `/top` ging für normale Spieler nicht (Konflikt mit dem `/top` von Essential Commands, das jetzt abgeschaltet ist)
- Behoben: Rang-Titel in der Tab-Liste (Styled Player List)
- **Unter dem Namen** sucht sich jeder selbst aus, was steht (Tode, Kills, Spielzeit, Abgebaut, Diamanten, km …): `/trigger unterm_namen` / `belowname`
- Todesnachrichten zeigen den Kopf des Spielers und einen ☠ davor
- Hilfe-Menü mit 4 Seiten: Befehle, Tipps, Neu in 1.1, Regeln & Team (Spam-Grenzen, wer im Team was darf) – unten Knöpfe zu allen Seiten
- `/stats` und `/top`: Zahlen gekürzt (8,21 K · 1,25 M · 2,00 G), Platzfarben (Bester dunkelgrün, Zweitbester hellgrün, Schlechtester rot, Zweitschlechtester orange), genaue Zahl beim Draufzeigen
- **`/teamhilfe`** (auch `/modhilfe`, `/adminhilfe`, `/teamhelp`): Übersicht „Wer darf was?“, Seiten `moderator`, `admin`, `owner`
  mit allen Befehlen zum Anklicken (nur die, die man mit seiner Rolle darf) und `rollen` (Rollen erklärt, wie man sie vergibt)
- **`/stats`**: die ganze eigene Statistik mit Platz in jeder Kategorie (auch `/stats <Spieler>`), **`/top`**: Ranglisten (Top 10) mit ◀ ▶ zum Durchblättern
- **Spam-Schutz**: höchstens 5 Nachrichten / 10 Befehle in 10 Sekunden, keine Wiederholungen, `/tpa` alle 20 s, bei Dauer-Spam 60 s stumm
- **Creeper-Löcher heilen sich**: nach 1 Minute wächst alles Block für Block wieder zu, Kisten mit Inhalt (eigene Mod)
- Leitern und Ranken: nach oben schauen = von allein hochsteigen (ducken = anhalten), ohne Client-Mod
- Hinsetzen: mit leerer Hand Rechtsklick auf Treppe, Stufe oder Teppich (Sit!)
- Laub fällt nach dem Baumfällen schnell ab (Leaves Be Gone)
- Chat-Formatierung, z. B. `**fett**` (Styled Chat)

### Server
- Team-Hilfe zeigt `/tp` (sofort, ohne Annahme) deutlicher
- Anleitung als eine teilbare Seite: `docs/seite/` (Inhalt in `inhalt.html`, gebaut mit Purple UI)
- Admin-Anleitung `docs/ANLEITUNG.html` und LIESMICH der Mods auf Stand 1.1 (Rollen, Neustart oder reload, Werkzeuge)
- Handbuch-Ausgaben: `BUCH_AUSGABE` in `datapack/build.py` hochzählen, wenn sich die Texte ohne neue Version ändern
- Keine automatischen GitHub-Builds mehr, gebaut wird lokal
- Admin-Befehle für Projekte: `/function fischteich:admin/projekte_hilfe` (alles zum Anklicken)
- Behoben: Event-Titel wurden in Anführungszeichen angezeigt
- Ledger: protokolliert, wer welchen Block abgebaut, gesetzt oder aus Kisten genommen hat;
  Admins können Schäden zurückdrehen (`/lg inspect`, `/lg search`, `/lg rollback`). Einträge werden nach 90 Tagen gelöscht.
- Erste eigene Mod: **Fischteich Creeper-Heilung** (`mods/creeper-heilung`, Befehl `/heilung`), liegt jedem Release bei
- **`/durchsage <Text>`** (auch `/ansage`, nur Admins): Server-Nachricht an alle mit Glocke, `/durchsage titel <Text>` zusätzlich groß auf dem Bildschirm, Farben mit `&`-Codes
- **Rollen** mit LuckPerms + Vanilla Permissions: Owner, Admin, Moderator (Titel in Chat und Tab-Liste), Einrichtung per `server/rollen-einrichten.txt`; eigene Mods nutzen Rechte-Knoten (`fischteich.durchsage`, `fischteich.schutz`, `fischteich.schutz.ausgenommen`, `fischteich.heilung`)
- `/schutz stumm <Spieler> [Sekunden]` für Moderatoren
- Eigene Mods **Fischteich-Schutz** (`/schutz`, `/durchsage`) und **Fischteich-Statistik** (`/stats`, `/top`)
- RecipeCooldown gegen Lag durch Rezeptbuch-Spam
- 32 Server-Mods (14 neu: 11 von Modrinth inkl. Bibliotheken, 3 eigene)

## [1.0] – 2026-11-27

Der erste Stand des Fischteich-Servers.

### Für Spieler
- Spieler-Handbuch als Minecraft-Buch (Deutsch & Englisch), neue Spieler bekommen es automatisch
- Hilfe-Menü mit anklickbaren Befehlen (`/trigger hilfe` / `help`)
- Alle eigenen Befehle auf Deutsch und Englisch, Chat-Sprache mit `/trigger sprache` / `language`
- Statistiken: Spielzeit mit Kommastelle in der Tab-Liste, Tode unter dem Namen, wechselnde Rangliste rechts
  (Kills, Abgebaut, Platziert, Diamanten, km, PvP, Fische und mehr), für sich ausblendbar
- Meilensteine werden allen im Chat angesagt
- Todeskoordinaten im Chat, Gräber, `/back` zum Grab
- AFK-Anzeige nach 3 Minuten
- `/spawn`, `/home` (3 Stück), `/tpa`, `/workbench`
- Rechtsklick-Ernte, Grundstücke (goldene Hacke), Läden
- Events mit Treffpunkt (`/trigger event`), Angel-Wettbewerb (`/trigger angeln` / `fishing`)
- Polydex-Anzeige „Was schaue ich an?“ zum Einschalten

### Server
- Fabric 26.3 mit 18 Server-Mods (siehe `server/mods.json`), darunter Performance-Mods
- Server-Icon und Begrüßungstext
