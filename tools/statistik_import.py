# -*- coding: utf-8 -*-
"""Baut aus den Server-Statistiken (stats/*.json + usercache.json) ein einmaliges Import-Datapack.

Aufruf: python statistik_import.py "<Welt>/players/stats" <usercache.json>
Ergebnis: build/Fischteich_Import.zip
Im Spiel einmal ausfuehren:  /function fischteich_import:los
Danach die Zip wieder loeschen.
"""
import json
import os
import sys
import zipfile

FORMAT = 121
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "build", "Fischteich_Import.zip")

# Objective -> (Kategorie, Statistik)
DIREKT = {
    "kills": ("minecraft:custom", "minecraft:mob_kills"),
    "tode": ("minecraft:custom", "minecraft:deaths"),
    "spielzeit": ("minecraft:custom", "minecraft:play_time"),
    "st_spielerkills": ("minecraft:custom", "minecraft:player_kills"),
    "st_fische": ("minecraft:custom", "minecraft:fish_caught"),
    "st_creeper": ("minecraft:killed", "minecraft:creeper"),
    "st_handel": ("minecraft:custom", "minecraft:traded_with_villager"),
    "st_spruenge": ("minecraft:custom", "minecraft:jump"),
    "st_zuechten": ("minecraft:custom", "minecraft:animals_bred"),
    "st_schlafen": ("minecraft:custom", "minecraft:sleep_in_bed"),
    "st_kuchen": ("minecraft:custom", "minecraft:eat_cake_slice"),
    "st_debris": ("minecraft:mined", "minecraft:ancient_debris"),
    "st_verzaubert": ("minecraft:custom", "minecraft:enchant_item"),
    "st_h_dia1": ("minecraft:mined", "minecraft:diamond_ore"),
    "st_h_dia2": ("minecraft:mined", "minecraft:deepslate_diamond_ore"),
    "st_h_lauf": ("minecraft:custom", "minecraft:walk_one_cm"),
    "st_h_sprint": ("minecraft:custom", "minecraft:sprint_one_cm"),
    "st_h_schwimm": ("minecraft:custom", "minecraft:swim_one_cm"),
    "st_h_boot": ("minecraft:custom", "minecraft:boat_one_cm"),
    "st_h_pferd": ("minecraft:custom", "minecraft:horse_one_cm"),
    "st_h_flug": ("minecraft:custom", "minecraft:aviate_one_cm"),
    "st_h_schaden": ("minecraft:custom", "minecraft:damage_dealt"),
}


_LISTE = json.load(open(os.path.join(ROOT, "datapack", "bloecke_26.3.json")))
BLOECKE, BLOCK_ITEMS = _LISTE["bloecke"], _LISTE["block_items"]


def main(stats_dir, usercache):
    namen = {e["uuid"]: e["name"] for e in json.load(open(usercache, encoding="utf-8"))}
    zeilen = ["# Einmaliger Import der bisherigen Statistiken"]
    uebersicht = []
    for datei in sorted(os.listdir(stats_dir)):
        if not datei.endswith(".json"):
            continue
        uuid = datei[:-5]
        name = namen.get(uuid)
        if not name:
            print("unbekannte UUID, uebersprungen:", uuid)
            continue
        s = json.load(open(os.path.join(stats_dir, datei), encoding="utf-8")).get("stats", {})
        w = {obj: int(s.get(kat, {}).get(key, 0)) for obj, (kat, key) in DIREKT.items()}
        if w["spielzeit"] < 1200:   # unter 1 Minute: nur kurz reingeschaut
            print("unter 1 Minute Spielzeit, uebersprungen:", name)
            continue
        # berechnete Werte direkt mitsetzen (auch fuer Spieler, die gerade offline sind)
        w["stunden"] = w["spielzeit"] // 72000
        w["st_diamanten"] = w["st_h_dia1"] + w["st_h_dia2"]
        km_cm = sum(w[k] for k in ["st_h_lauf", "st_h_sprint", "st_h_schwimm", "st_h_boot", "st_h_pferd", "st_h_flug"])
        w["st_km"] = km_cm // 100000
        w["st_flugkm"] = w["st_h_flug"] // 100000
        w["st_schaden"] = w["st_h_schaden"] // 20
        # Bloecke: jede Blocksorte einzeln (die Summe wird im Spiel laufend daraus berechnet)
        abgebaut = s.get("minecraft:mined", {})
        for b in BLOECKE:
            n = int(abgebaut.get("minecraft:" + b, 0))
            if n:
                w["bm." + b] = n
        w["st_abgebaut"] = sum(int(abgebaut.get("minecraft:" + b, 0)) for b in BLOECKE)
        benutzt = s.get("minecraft:used", {})
        w["st_platziert"] = sum(int(benutzt.get("minecraft:" + b, 0)) for b in BLOCK_ITEMS)
        # Spielzeit in Zehntelstunden + Anzeige "12,3 h"
        w["zeit"] = w["spielzeit"] // 7200
        for obj, val in w.items():
            zeilen.append(f"scoreboard players set {name} {obj} {min(val, 2147483647)}")
        h, z = divmod(w["zeit"], 10)
        zeilen.append(f'scoreboard players display numberformat {name} zeit fixed {{"text":"{h},{z} h","color":"yellow"}}')
        uebersicht.append((name, w["stunden"], w["tode"], w["kills"], w["st_diamanten"], w["st_fische"], w["st_km"],
                           w["st_abgebaut"], w["st_platziert"]))
    zeilen += ["# Meilensteine still nachtragen lassen, damit keine Flut an Meldungen kommt",
               "scoreboard players add #msv ft_konst 1",
               'tellraw @s {"text":"Statistiken importiert. Diese Zip jetzt wieder loeschen.","color":"green"}']
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("pack.mcmeta", json.dumps({"pack": {"description": "Einmaliger Statistik-Import",
                                                       "pack_format": FORMAT, "min_format": FORMAT, "max_format": FORMAT}}))
        z.writestr("data/fischteich_import/function/los.mcfunction", "\n".join(zeilen) + "\n")
    print(f"{'Spieler':16} {'Std':>5} {'Tode':>5} {'Kills':>6} {'Dia':>5} {'Fisch':>5} {'km':>5} {'Abgeb.':>7} {'Platz.':>7}")
    for u in uebersicht:
        print(f"{u[0]:16} {u[1]:>5} {u[2]:>5} {u[3]:>6} {u[4]:>5} {u[5]:>5} {u[6]:>5} {u[7]:>7} {u[8]:>7}")
    print("fertig:", OUT)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
