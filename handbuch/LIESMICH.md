# Handbuch schreiben

Das Handbuch ist ein echtes Minecraft-Buch. Hier liegen seine Texte als einfache Textdateien.

## Ordner

```
handbuch/
├── 1/                  Handbuch für Version 1.x
│   ├── de.txt          Deutsch
│   └── en.txt          Englisch
├── 2/                  (später) neues Handbuch für Version 2.x
└── aenderungen/
    ├── 1.1.de.txt      Seiten "Neu in 1.1" – werden hinten an Buch 1 angehängt
    └── 1.1.en.txt
```

- **Version 1.0** → Buch aus `1/`
- **Version 1.1** → Buch aus `1/` + Seiten aus `aenderungen/1.1.*.txt`
- **Version 1.2** → Buch aus `1/` + Seiten aus 1.1 und 1.2
- **Version 2.0** → neues Buch aus `2/`

**Texte geändert, aber keine neue Version?** In `datapack/build.py` die Zahl `BUCH_AUSGABE` um 1 erhöhen.
Dann bekommt jeder beim nächsten Beitreten die ergänzte Ausgabe (genau einmal). Bei einer neuen Version wieder auf 1 setzen.

Ältere Bücher bekommt man im Spiel mit `/trigger buchversion set 1` (englisch `bookversion`).

## Schreibweise

```
titel: Fischteich-Handbuch
---
# Überschrift
Normaler Text. *Hervorgehoben in Gold*.
[/trigger hilfe]
[/home set <Name>|/home set Name]
---
# Nächste Seite
```

| Schreibweise | Ergebnis |
|---|---|
| `titel: …` | Titel des Buchs (nur in der ersten Zeile, max. 32 Zeichen) |
| `---` | neue Seite |
| `# Text` | Überschrift (türkis, fett) |
| `*Text*` | hervorgehoben (gold) |
| `[/befehl]` | anklickbarer Befehl – wird beim Klick ausgeführt |
| `[/befehl <Name>\|Anzeige]` | Befehl mit Platzhalter: Klick schreibt ihn nur in den Chat, angezeigt wird „Anzeige“ |
| `{version}` | wird durch die Version ersetzt, z. B. 1.1 |

In Änderungsdateien (`aenderungen/1.1.de.txt`) gibt es keinen Titel – die erste Seite
bekommt automatisch die Überschrift „Neu in 1.1“ / „New in 1.1“.

## Passt das auf die Seite?

Eine Buchseite hat **14 Zeilen** mit je ca. **19 Buchstaben**. Längere Zeilen werden umgebrochen.
Beim Bauen wird das nachgerechnet:

```bash
python datapack/build.py --streng
```

Ist eine Seite zu lang, steht dort zum Beispiel
`handbuch/1/en.txt, Seite 5 (Titelseite = 1): 15 Zeilen, passen nur 14`.
Dann einfach kürzen oder auf zwei Seiten aufteilen.
