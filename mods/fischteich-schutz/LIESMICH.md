# Fischteich-Schutz

Eigene Fabric-Mod für den Fischteich (Minecraft 26.3). **Nur auf dem Server nötig**, Spieler brauchen nichts.
Sie enthält vier Dinge: den **Spam-Schutz**, die **Durchsage**, die **Team-Hilfe** und die **automatische Sprachwahl**.
Alle Meldungen gibt es auf Deutsch und Englisch – sie folgen der Sprache aus `/trigger sprache` / `language`.

## Spam-Schutz
Vanilla wirft nur bei extremem Spam raus. Diese Mod bremst schon vorher:
- höchstens **5 Chat-Nachrichten in 10 s**, dieselbe Nachricht erst nach **30 s** wieder
- höchstens **10 Befehle in 10 s** (auch angeklickte), `/tpa` & Co. nur alle **20 s**
- `/top`, `/stats` usw. sind frei (betreffen nur einen selbst)
- **5 gebremste Versuche in 1 Minute → 60 s stumm** (Chat und Befehle); das Team bekommt eine Meldung
- Wer das Recht `fischteich.schutz.ausgenommen` hat (alle Rollen ab Moderator) oder Operator ist, wird nie gebremst

## Befehle

| Deutsch | Englisch | Was | Recht (Rolle) |
|---|---|---|---|
| `/schutz` | `/antispam` | Stand und Grenzen | `fischteich.schutz` (Moderator) |
| `/schutz stumm <Spieler> [Sekunden]` | `/antispam mute …` | stumm schalten | `fischteich.schutz` (Moderator) |
| `/schutz frei <Spieler>` | `/antispam unmute …` | Stummschaltung aufheben | `fischteich.schutz` (Moderator) |
| `/schutz neu_laden` | `/antispam reload` | Einstellungen neu einlesen | `fischteich.schutz` (Moderator) |
| `/durchsage <Text>` · `/ansage` | `/broadcast` · `/announce` | Server-Nachricht an alle, mit Glocke | `fischteich.durchsage` (Admin) |
| `/durchsage titel <Text>` | `/broadcast title …` | zusätzlich groß auf dem Bildschirm | `fischteich.durchsage` (Admin) |
| `/teamhilfe` · `/modhilfe` · `/adminhilfe` | `/teamhelp` · `/modhelp` · `/adminhelp` | Team-Hilfe (siehe unten) | `fischteich.schutz` (Moderator) |

Ohne LuckPerms gilt statt des Rechts die Operator-Stufe 2.

## Team-Hilfe
- `/teamhilfe` – Übersicht: deine Rolle, **wer darf was** (Mod / Admin / Owner), Knöpfe zu den Seiten
- `/teamhilfe moderator` · `admin` · `owner` – die Befehle dieser Rolle zum Anklicken (Klick schreibt den Befehl in den Chat),
  mit Hinweisen am Ende. Gezeigt werden nur Befehle, die man selbst wirklich benutzen darf.
- `/teamhilfe rollen` (`/teamhelp roles`) – alle Rollen genau erklärt und wie man sie vergibt

Die Texte stehen in `Teamhilfe.java` (eine `Zeile` = Recht, Operator-Stufe, Befehl + Erklärung auf Deutsch und Englisch).

## Automatische Sprachwahl
Beim ersten Beitreten liest die Mod die Sprache aus dem Minecraft des Spielers. Ist sie nicht Deutsch, setzt sie die
Datapack-Sprache (`ft_lang`) einmal auf Englisch und zeigt einen `[Deutsch]`-Knopf. Merker: Tag `ft_lang_auto`.
Danach entscheidet nur noch `/trigger sprache` / `language`. Von Englisch auf Deutsch wird nie automatisch umgestellt.

## Durchsage
Farben mit `&`-Codes: `&a` grün, `&6` gold, `&c` rot, `&b` hellblau, `&e` gelb, `&l` fett, `&o` kursiv, `&r` normal.

## Einstellungen: `config/fischteich-schutz.json`
Wird beim ersten Start angelegt. Danach `/schutz neu_laden` – kein Neustart nötig.
```json
{
  "aktiv": true,
  "opsAusgenommen": true,
  "chatMax": 5, "chatSekunden": 10, "gleicheNachrichtSekunden": 30,
  "befehleMax": 10, "befehleSekunden": 10,
  "langsameBefehle": { "tpa": 20, "tpahere": 20, "tpask": 20, "tpaskhere": 20 },
  "freieBefehle": ["top", "rangliste", "stats", "statistik"],
  "verstoesseBisStumm": 5, "stummSekunden": 60
}
```

## Chat kopieren
Klick auf eine Chat-Nachricht kopiert ihren Text (ohne Namen, Icons schon ersetzt) in die Zwischenablage.
Läuft als letzter Chat-Dekorierer (nach Styled Chat). Aus: `"chatKopieren": false`.

## Geteiltes Notizbuch
`/trigger notizbuch` (Datapack) gibt ein Buch mit Feder mit `custom_data {fischteich_notizbuch:1b}`.
Was jemand hineinschreibt, übernimmt die Mod (`updateBookContents`) und gibt es jede Sekunde allen Exemplaren
in Inventar, Endertruhe und Maus. Signieren wird abgelehnt. Speicher: `<Welt>/fischteich-notizbuch.json`,
die letzten `notizbuchVerlauf` (30) Fassungen bleiben. Team (Recht `fischteich.notizbuch`, sonst Stufe 2):
`/notizbuch` · `/notizbuch verlauf` · `/notizbuch zurueck <Nr>` (englisch `/notebook history|restore`).
Aus: `"notizbuch": false`.

## Testen ohne Client
Server mit `-Dfischteich.schutz.selbsttest=true` starten, dann
`/schutztest befehl <Spieler> <Anzahl> <Befehl>` bzw. `/schutztest chat <Spieler> <Anzahl> <Text>`
`/schutztest vollchat <Spieler> <Text>` (echtes Chat-Paket; im Log zeigt `SONDE`, was ankommt),
`/schutztest notizbuch <Spieler> <Slot> <Seite1|Seite2>` (echtes Buch-Paket, `signieren ...` = mit Titel), `/schutztest notizbuchstand`
(der Befehl existiert nur mit dieser Option).

## Bauen
Java 25 (JDK): `./gradlew build` → `build/libs/fischteich-schutz-1.0.0.jar`

Wichtig: gegen die Permissions-API **0.7.0** bauen – das ist die Version in LuckPerms 5.5.85.
Neuere Methoden fehlen dort zur Laufzeit und lassen den Server abstürzen. Keine eigene permissions-api-Jar dazulegen.
