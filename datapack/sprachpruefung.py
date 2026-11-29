# -*- coding: utf-8 -*-
"""Zweisprachigkeit im Datapack sicherstellen.

1. uebersetzen(): Zeilen "tellraw @s <Text>" ohne Sprachwahl, deren Text in UEBERSETZUNG steht, werden in zwei
   Zeilen geteilt (Deutsch fuer ft_lang=0, Englisch fuer ft_lang=1). Bei "return run tellraw" kommt die englische
   Zeile zuerst (ohne return), die deutsche danach (mit return) - so endet die Funktion fuer beide gleich.
2. pruefen(): findet jede Textausgabe (tellraw, title, bossbar-Name), die nur in einer Sprache da ist.
   build.py --streng bricht dann ab.
"""
import re

UEBERSETZUNG = {
    "Spawn für /trigger spawn gesetzt (und Weltspawn).": "Spawn for /trigger spawn set (and the world spawn).",
    "Event-Treffpunkt gesetzt. Spieler kommen mit /trigger event hierher.":
        "Event meeting point set. Players get here with /trigger event.",
    "Kurze Zahlen in der Seitenleiste entfernt (bis zum naechsten Update in 5 s).":
        "Short numbers removed from the sidebar (until the next update in 5 s).",
    "Seitenleiste angehalten.": "Sidebar paused.",
    "Seitenleiste wechselt wieder.": "Sidebar rotates again.",
    "Projekt-Nummer muss 1 bis 8 sein, z. B. {nr:1}": "Project number must be 1 to 8, e.g. {nr:1}",
    "Auf diesem Platz gibt es kein Projekt. Übersicht: /trigger projekte":
        "There is no project in this slot. Overview: /trigger projects",
    "Erst Ecke 1 setzen: /function fischteich:admin/projekt_ecke1": "Set corner 1 first: /function fischteich:admin/projekt_ecke1",
    "Erst Ecke 2 setzen: /function fischteich:admin/projekt_ecke2": "Set corner 2 first: /function fischteich:admin/projekt_ecke2",
    "Platz $(nr) ist schon belegt. Fläche ändern: admin/projekt_flaeche · Löschen: admin/projekt_loeschen · Übersicht: /trigger projekte":
        "Slot $(nr) is already taken. Change area: admin/projekt_flaeche · Delete: admin/projekt_loeschen · Overview: /trigger projects",
    "Ecke 1 gesetzt: ": "Corner 1 set: ",
    "Ecke 2 gesetzt: ": "Corner 2 set: ",
    "Jetzt zur gegenüberliegenden Ecke gehen: ": "Now go to the opposite corner: ",
    "Jetzt Projekt anlegen: ": "Now create the project: ",
    "Projekt angelegt. Dein Standort ist der Treffpunkt. Schild aufstellen: ":
        "Project created. Your position is the meeting point. Put up the sign: ",
    "Baufläche geändert (Bauliste bleibt erhalten).": "Build area changed (the builder list is kept).",
    "Treffpunkt gesetzt - /trigger projekte bringt Spieler hierher.": "Meeting point set – /trigger projects brings players here.",
    "Status: Geplant": "Status: Planned",
    "Status: Im Bau": "Status: Under construction",
    "Status: Fertig ✔": "Status: Finished ✔",
    "Projekt gelöscht (weit entfernte Schilder verschwinden, sobald jemand vorbeikommt).":
        "Project deleted (signs far away disappear as soon as someone passes by).",
    "Bauliste in der Seitenleiste: Projekt $(nr) (0 = aus).": "Builder list in the sidebar: project $(nr) (0 = off).",
    "Schild aufgestellt. Alte Schilder dieses Projekts im Umkreis von 300 Blöcken wurden entfernt.":
        "Sign placed. Old signs of this project within 300 blocks were removed.",
    "━━━ Server-Projekte (Admin) ━━━": "━━━ Server projects (admin) ━━━",
    "  1. an eine Ecke der Baufläche stellen": "  1. stand at one corner of the build area",
    "  2. an die gegenüberliegende Ecke stellen": "  2. stand at the opposite corner",
    "  3. am Treffpunkt anlegen (Nummer 1-8)": "  3. create it at the meeting point (number 1-8)",
    "  schwebendes Schild hier aufstellen": "  put up a floating sign here",
    "  Fortschritt in % (wird angesagt)": "  progress in % (gets announced)",
    "  Status: geplant": "  status: planned",
    "  Status: im Bau": "  status: under construction",
    "  1 Min. Countdown, Feuerwerk, fertig, Dank an alle": "  1 min countdown, fireworks, finished, thanks to everyone",
    "  sofort fertig (ohne Countdown)": "  finished right away (no countdown)",
    "  diese Bauliste in der Seitenleiste (0 = aus)": "  this builder list in the sidebar (0 = off)",
    "  Treffpunkt hierher verlegen": "  move the meeting point here",
    "  Baufläche neu (vorher Ecke 1 + 2)": "  new build area (set corner 1 + 2 first)",
    "  Projekt entfernen": "  remove the project",
    "Namen ohne Anführungszeichen schreiben. Spieler: /trigger projekte": "Write names without quotes. Players: /trigger projects",
}

# "text": "..." (mit oder ohne Leerzeichen nach dem Doppelpunkt, mit \" im Text)
TEXT = re.compile(r'("text"\s*:\s*")((?:[^"\\]|\\.)*)(")')
AUSGABE = re.compile(r'\b(tellraw|title)\s+(@[a-z](?:\[[^\]]*\])?)|\bbossbar set \S+ name\b')


def _englisch(zeile):
    gefunden = [False]

    def ersetzen(m):
        t = m.group(2).replace('\\"', '"')
        if t in UEBERSETZUNG:
            gefunden[0] = True
            return m.group(1) + UEBERSETZUNG[t].replace('"', '\\"') + m.group(3)
        return m.group(0)
    neu = TEXT.sub(ersetzen, zeile)
    return neu if gefunden[0] else None


def uebersetzen(text):
    raus = []
    for zeile in text.split("\n"):
        if "tellraw @s " not in zeile:
            raus.append(zeile)
            continue
        en = _englisch(zeile)
        if en is None:
            raus.append(zeile)
            continue
        de = zeile.replace("tellraw @s ", "tellraw @s[scores={ft_lang=0}] ", 1)
        en = en.replace("tellraw @s ", "tellraw @s[scores={ft_lang=1}] ", 1)
        if "return run tellraw" in zeile:
            raus.append(en.replace("return run tellraw", "tellraw", 1))
            raus.append(de)
        else:
            raus.append(de)
            raus.append(en)
    return "\n".join(raus)


def _nur_zeichen(t):
    """Kein Wort mit 3+ Buchstaben ausserhalb von Befehlen -> sprachneutral."""
    t = re.sub(r"/\S+|\bprojekt_\w+|\$\([a-z]+\)", " ", t)
    return not re.search(r"[A-Za-zÄÖÜäöüß]{3,}", t)


def pruefen(dateien):
    """Liste (Datei, Zeile, Ausschnitt) aller Ausgaben ohne Sprachwahl, die echten Text enthalten.
    Erlaubt: Text mit beiden Sprachen in einem (" · " oder " / " dazwischen)."""
    fehler = []
    for name, text in dateien.items():
        for nr, zeile in enumerate(text.split("\n"), 1):
            m = AUSGABE.search(zeile)
            if not m:
                continue
            if m.group(2) and "ft_lang=" in m.group(2):
                continue
            teile = [t.group(2) for t in TEXT.finditer(zeile[m.start():])]
            woerter = [t for t in teile if not _nur_zeichen(t)]
            if not woerter:
                continue
            if all(" · " in t or " / " in t for t in woerter):
                continue
            fehler.append((name, nr, zeile[:150]))
    return fehler
