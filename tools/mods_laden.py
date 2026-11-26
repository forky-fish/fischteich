# -*- coding: utf-8 -*-
"""Laedt alle Server-Mods aus server/mods.json von Modrinth und prueft die Pruefsummen.

Aufruf:  python tools/mods_laden.py            -> build/server/mods/
Die .jar-Dateien liegen nicht im Repo (die Rechte liegen bei den Mod-Autoren).
"""
import hashlib
import json
import os
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ZIEL = os.path.join(ROOT, "build", "server", "mods")


def main():
    liste = json.load(open(os.path.join(ROOT, "server", "mods.json"), encoding="utf-8"))
    os.makedirs(ZIEL, exist_ok=True)
    for m in liste["mods"]:
        pfad = os.path.join(ZIEL, m["datei"])
        if os.path.exists(pfad) and hashlib.sha512(open(pfad, "rb").read()).hexdigest() == m["sha512"]:
            print(f"schon da   {m['name']} {m['version']}")
            continue
        req = urllib.request.Request(m["url"], headers={"User-Agent": "fischteich-build/1.0"})
        daten = urllib.request.urlopen(req).read()
        if hashlib.sha512(daten).hexdigest() != m["sha512"]:
            raise SystemExit(f"Pruefsumme falsch: {m['datei']} - Datei NICHT verwenden!")
        with open(pfad, "wb") as f:
            f.write(daten)
        print(f"geladen    {m['name']} {m['version']}")
    print(f"\n{len(liste['mods'])} Mods fuer Minecraft {liste['minecraft']} ({liste['loader']}) in {ZIEL}")


if __name__ == "__main__":
    main()
