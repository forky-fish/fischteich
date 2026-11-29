# Automatischer Testlauf

Vor **jedem** Upload-Paket laufen lassen. Startet den lokalen Testserver ohne Fenster mit frischer Welt,
spielt alle Fälle mit drei Testspielern durch und meldet, was nicht stimmt.

```
python datapack/build.py --streng          # bricht ab, wenn ein Text nur in einer Sprache da ist
cd mods/<mod> && ./gradlew.bat build        # (JAVA_HOME = JDK 25) für jede geänderte Mod
python -I tests/testlauf.py                 # alle Fälle (~6 Minuten)
python -I tests/testlauf.py notiz amboss    # nur Fälle, deren Name das enthält
```

Ergebnis: eine Zeile `ok` / `FEHLER` pro Fall, danach Log-Fehler und **Sprachfehler**, Fehlercode 1 bei Problemen.
Das ganze Log liegt danach in `minecraft-server/testserver/logs/testlauf.log`.

## Testspieler
| Name | Sprache | Operator |
|---|---|---|
| `Testi` | Deutsch | ja |
| `FtTestEn` | Englisch | ja |
| `Spammi` | Deutsch | nein (für Spam- und Rechte-Tests) |

Namen von echten Minecraft-Konten (z. B. „Tess“) gehen nicht, Carpet übernimmt deren Schreibweise.

## Was geprüft wird
- `tests/faelle.py`: Hilfe (alle Seiten), Icons, Handbuch, Statistik, Seitenleiste (kurze Zahlen an allen Grenzen),
  alle Trigger, Admin-Projekte, Notizbuch (Abgleich, Endertruhe, gleichzeitig, Signieren, Verlauf), Chat-Kopieren,
  Spam-Schutz, Amboss, Team-Hilfe, alle Streiche und Spuk-Arten – jeweils Deutsch **und** Englisch.
- `tests/faelle_sonder.py`: Grenzfälle – falsche Zahlen bei Triggern, Spieler ohne Rechte, mehrere Ziele,
  Zeitgrenzen, Abmelden mitten im Streich, volle Buchseiten, Sonderzeichen, nur Icons, `/reload` im Betrieb.
- **Jede** Nachricht an `Testi`/`Spammi` muss deutsch, jede an `FtTestEn` englisch sein (Texte mit beiden Sprachen
  wie „Geplant · Planned“ sind erlaubt; Vanilla-Texte übersetzt der Client selbst).
- Keine Fehler unserer Mods oder des Datapacks im Log.

## Wie
- Was ein Spieler im Chat bekommt, schreibt die Schutz-Mod im Selbsttest als `SONDE system an <Name>: <Text>` ins Log.
- LuckPerms wird für den Lauf herausgenommen (sonst hätten die Testspieler keine Rechte) und danach zurückgelegt.
- Antworten auf Befehle, die mit `execute as <Spieler>` laufen, gehen an die Konsole, nicht an den Spieler.
  Einen echten Spieler-Befehl mit seinen Rechten schickt `schutztest befehl <Spieler> 1 <Befehl>`.

## Neue Funktion?
Einen Fall in `faelle.py` dazuschreiben – mit einem deutschen und einem englischen Testspieler.
