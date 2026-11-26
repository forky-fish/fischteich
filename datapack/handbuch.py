# -*- coding: utf-8 -*-
"""Liest die Handbuch-Textdateien und macht daraus Minecraft-Buecher.

Aufbau (siehe handbuch/LIESMICH.md):
  handbuch/<Hauptversion>/<sprache>.txt        das Buch einer Hauptversion (1, 2, ...)
  handbuch/aenderungen/<x.y>.<sprache>.txt     Seiten "Neu in x.y", hinten angehaengt

Version 1.0 = Buch 1. Version 1.1 = Buch 1 + Seiten "Neu in 1.1". Version 2.0 = Buch 2.
"""
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
HANDBUCH = os.path.join(ROOT, "handbuch")
SPRACHEN = ("de", "en")
NEU_IN = {"de": "Neu in {v}", "en": "New in {v}"}

# Platz auf einer Buchseite (ungefaehr)
ZEILEN_PRO_SEITE = 14


_INLINE = re.compile(r"\[(/[^\]|]+)(?:\|([^\]]+))?\]|\*([^*]+)\*")


def version_lesen():
    with open(os.path.join(ROOT, "VERSION"), encoding="utf-8") as f:
        v = f.read().strip()
    major, minor = (int(x) for x in v.split("."))
    return major, minor


def _befehl(befehl, anzeige):
    if "<" in befehl:   # Platzhalter wie <Name>: nur in den Chat schreiben
        klick = {"action": "suggest_command", "command": befehl.split("<")[0]}
    else:
        klick = {"action": "run_command", "command": befehl}
    return {"text": anzeige or befehl, "color": "dark_purple", "click_event": klick,
            "hover_event": {"action": "show_text", "value": {"text": befehl, "color": "gray"}}}


def _zeile(text):
    """Eine Textzeile in Text-Komponenten zerlegen."""
    if text.startswith("# "):
        return [{"text": text[2:], "color": "dark_aqua", "bold": True}]
    teile, pos = [], 0
    for m in _INLINE.finditer(text):
        if m.start() > pos:
            teile.append({"text": text[pos:m.start()], "color": "dark_gray"})
        if m.group(1):
            teile.append(_befehl(m.group(1).strip(), (m.group(2) or "").strip() or None))
        else:
            teile.append({"text": m.group(3), "color": "gold"})
        pos = m.end()
    if pos < len(text):
        teile.append({"text": text[pos:], "color": "dark_gray"})
    return teile


_META = re.compile(r"^\s*(titel)\s*:\s*(.+?)\s*$")


def _seiten_lesen(pfad, version_text):
    """Datei -> (Metadaten, Liste von Seiten; jede Seite = Liste von Zeilen).

    Metadaten (z. B. "titel: ...") stehen nur im ersten Block VOR dem ersten "---".
    """
    with open(pfad, encoding="utf-8") as f:
        bloecke = re.split(r"^---\s*$", f.read().replace("{version}", version_text), flags=re.M)
    meta = {}
    kopf = [z for z in bloecke[0].splitlines() if z.strip()] if len(bloecke) > 1 else []
    if kopf and all(_META.match(z) for z in kopf):
        for z in kopf:
            m = _META.match(z)
            meta[m.group(1)] = m.group(2)
        bloecke.pop(0)
    seiten = []
    for b in bloecke:
        zeilen = b.strip("\n").splitlines()
        while zeilen and not zeilen[0].strip():
            zeilen.pop(0)
        while zeilen and not zeilen[-1].strip():
            zeilen.pop()
        if zeilen:
            seiten.append(zeilen)
    return meta, seiten


# Breiten der Minecraft-Schrift in Pixeln (inkl. Abstand); eine Buchzeile ist 114 Pixel breit
_BREITE = {" ": 4, "i": 2, "l": 3, "!": 2, ".": 2, ",": 2, ":": 2, ";": 2, "'": 2, "|": 2,
           "t": 4, "I": 4, "[": 4, "]": 4, "(": 4, ")": 4, "f": 5, "k": 5, "<": 5, ">": 5, "\"": 4}
ZEILEN_BREITE = 114


def _breite(text, fett=False):
    return sum(_BREITE.get(c, 6) + (1 if fett else 0) for c in text)


def _umbruch_zeilen(text, fett=False):
    """Wie viele Buchzeilen braucht diese Textzeile (Wortumbruch wie im Spiel)?"""
    if not text.strip():
        return 1
    zeilen, aktuell = 1, 0
    for i, wort in enumerate(text.split(" ")):
        w = _breite(wort, fett)
        luecke = _breite(" ", fett) if aktuell else 0
        if aktuell + luecke + w <= ZEILEN_BREITE:
            aktuell += luecke + w
        else:
            zeilen += 1
            aktuell = w
            while aktuell > ZEILEN_BREITE:   # sehr langes Wort wird hart umgebrochen
                zeilen += 1
                aktuell -= ZEILEN_BREITE
    return zeilen


def _seite_pruefen(datei, nr, zeilen, warnungen):
    belegt = 0
    for z in zeilen:
        fett = z.startswith("# ")
        sichtbar = re.sub(r"\[(/[^\]|]+)\|([^\]]+)\]", r"\2", z)
        sichtbar = re.sub(r"\[(/[^\]|]+)\]", r"\1", sichtbar)
        sichtbar = re.sub(r"^# |\*", "", sichtbar)
        belegt += _umbruch_zeilen(sichtbar, fett)
    if belegt > ZEILEN_PRO_SEITE:
        warnungen.append(f"{datei}, Seite {nr} (Titelseite = 1): {belegt} Zeilen, passen nur {ZEILEN_PRO_SEITE} (Text bitte kuerzen)")


def _komponente(zeilen):
    extra = []
    for i, z in enumerate(zeilen):
        extra += _zeile(z)
        if i < len(zeilen) - 1:
            extra.append({"text": "\n"})
    return {"text": "", "color": "black", "extra": extra}


def aenderungen(major):
    """Alle vorhandenen Minor-Versionen einer Hauptversion mit Aenderungsseiten."""
    ordner = os.path.join(HANDBUCH, "aenderungen")
    minors = set()
    if os.path.isdir(ordner):
        for name in os.listdir(ordner):
            m = re.fullmatch(rf"{major}\.(\d+)\.({'|'.join(SPRACHEN)})\.txt", name)
            if m:
                minors.add(int(m.group(1)))
    return sorted(minors)


def buecher(warnungen=None):
    """Alle Buecher bis zur aktuellen Version: {major: {"version": "1.1", sprache: {titel, seiten}}}."""
    warnungen = [] if warnungen is None else warnungen
    cur_major, cur_minor = version_lesen()
    ergebnis = {}
    for major in range(1, cur_major + 1):
        if not os.path.isdir(os.path.join(HANDBUCH, str(major))):
            raise SystemExit(f"Ordner handbuch/{major} fehlt (Hauptversion {major})")
        minors = [m for m in aenderungen(major) if major < cur_major or m <= cur_minor]
        letzte = max([0] + minors) if major < cur_major else cur_minor
        vtext = f"{major}.{letzte}"
        buch = {"version": vtext}
        for sp in SPRACHEN:
            datei = os.path.join(HANDBUCH, str(major), f"{sp}.txt")
            meta, seiten = _seiten_lesen(datei, vtext)
            for i, s in enumerate(seiten, 1):
                _seite_pruefen(f"handbuch/{major}/{sp}.txt", i, s, warnungen)
            for mi in minors:
                adatei = os.path.join(HANDBUCH, "aenderungen", f"{major}.{mi}.{sp}.txt")
                if not os.path.exists(adatei):
                    warnungen.append(f"handbuch/aenderungen/{major}.{mi}.{sp}.txt fehlt")
                    continue
                _, aseiten = _seiten_lesen(adatei, vtext)
                if aseiten:
                    aseiten[0].insert(0, "# " + NEU_IN[sp].format(v=f"{major}.{mi}"))
                for i, s in enumerate(aseiten, 1):
                    _seite_pruefen(f"handbuch/aenderungen/{major}.{mi}.{sp}.txt", i, s, warnungen)
                seiten += aseiten
            titel = meta.get("titel", "Handbuch")
            if len(titel) > 32:
                raise SystemExit(f"handbuch/{major}/{sp}.txt: Titel ist laenger als 32 Zeichen")
            buch[sp] = {"titel": titel, "seiten": [_komponente(s) for s in seiten]}
        ergebnis[major] = buch
    return ergebnis
