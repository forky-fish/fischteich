# -*- coding: utf-8 -*-
"""Inventar eines Spielers aus einer Backup-Spielerdatei zurueckholen (z. B. nach einem versehentlichen /clear).

Aufruf:  python tools/inventar_zurueck.py <Backup>/Der Fischteich/players/data/<uuid>.dat <Spielername>
Ergebnis: build/Fischteich_Inventar.zip  (Datapack)
Im Spiel (Spieler online, Inventar am besten leer):
    /reload
    /function fischteich_inventar:zurueck
Danach die Zip wieder loeschen und /reload.
Legt jedes Item genau in sein altes Fach (Inventar, Ruestung, Zweithand) - mit Verzauberungen, Namen, Shulker-Inhalten.
Endertruhe, Standort und XP bleiben, wie sie jetzt sind.
"""
import gzip
import json
import os
import struct
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "build", "Fischteich_Inventar.zip")


# ------------------------------------------------------------ NBT lesen
class Typ:
    def __init__(self, art, wert):
        self.art, self.wert = art, wert


def lies_nbt(daten):
    pos = 0

    def nimm(n):
        nonlocal pos
        b = daten[pos:pos + n]
        pos += n
        return b

    def text():
        n = struct.unpack(">H", nimm(2))[0]
        return nimm(n).decode("utf-8", "replace")

    def wert(t):
        if t == 1: return Typ("b", struct.unpack(">b", nimm(1))[0])
        if t == 2: return Typ("s", struct.unpack(">h", nimm(2))[0])
        if t == 3: return Typ("i", struct.unpack(">i", nimm(4))[0])
        if t == 4: return Typ("L", struct.unpack(">q", nimm(8))[0])
        if t == 5: return Typ("f", struct.unpack(">f", nimm(4))[0])
        if t == 6: return Typ("d", struct.unpack(">d", nimm(8))[0])
        if t == 7:
            n = struct.unpack(">i", nimm(4))[0]
            return Typ("B[]", list(struct.unpack(f">{n}b", nimm(n))))
        if t == 8: return Typ("str", text())
        if t == 9:
            et = nimm(1)[0]
            n = struct.unpack(">i", nimm(4))[0]
            return Typ("list", [wert(et) for _ in range(n)])
        if t == 10:
            d = {}
            while True:
                tt = nimm(1)[0]
                if tt == 0: break
                k = text()
                d[k] = wert(tt)
            return Typ("comp", d)
        if t == 11:
            n = struct.unpack(">i", nimm(4))[0]
            return Typ("I[]", list(struct.unpack(f">{n}i", nimm(4 * n))))
        if t == 12:
            n = struct.unpack(">i", nimm(4))[0]
            return Typ("L[]", list(struct.unpack(f">{n}q", nimm(8 * n))))
        raise ValueError(f"unbekannter NBT-Typ {t}")

    t = nimm(1)[0]
    text()
    return wert(t)


# ------------------------------------------------------------ als SNBT schreiben
def snbt(v):
    a, w = v.art, v.wert
    if a == "b": return f"{w}b"
    if a == "s": return f"{w}s"
    if a == "i": return str(w)
    if a == "L": return f"{w}L"
    if a == "f": return f"{w!r}f"
    if a == "d": return f"{w!r}d"
    if a == "str": return json.dumps(w, ensure_ascii=False)
    if a == "B[]": return "[B;" + ",".join(f"{x}b" for x in w) + "]"
    if a == "I[]": return "[I;" + ",".join(str(x) for x in w) + "]"
    if a == "L[]": return "[L;" + ",".join(f"{x}L" for x in w) + "]"
    if a == "list": return "[" + ",".join(snbt(x) for x in w) + "]"
    if a == "comp": return "{" + ",".join(f"{json.dumps(k)}:{snbt(x)}" for k, x in w.items()) + "}"
    raise ValueError(a)


def item_text(item):
    d = item.wert
    iid = d["id"].wert
    anzahl = d["count"].wert if "count" in d else 1
    teile = []
    if "components" in d:
        for k, x in d["components"].wert.items():
            teile.append(k if k.startswith("!") else f"{k}={snbt(x)}")
    return iid + ("[" + ",".join(teile) + "]" if teile else ""), anzahl


AUSRUESTUNG = {"head": "armor.head", "chest": "armor.chest", "legs": "armor.legs", "feet": "armor.feet",
               "offhand": "weapon.offhand", "body": "armor.body"}


def fach(slot):
    if 0 <= slot <= 8: return f"hotbar.{slot}"
    if 9 <= slot <= 35: return f"inventory.{slot - 9}"
    if slot == 100: return "armor.feet"
    if slot == 101: return "armor.legs"
    if slot == 102: return "armor.chest"
    if slot == 103: return "armor.head"
    if slot == -106: return "weapon.offhand"
    return None


def main(datei, spieler):
    roh = open(datei, "rb").read()
    if roh[:2] == b"\x1f\x8b":
        roh = gzip.decompress(roh)
    wurzel = lies_nbt(roh).wert
    befehle, gesamt = [], 0
    for item in wurzel.get("Inventory", Typ("list", [])).wert:
        f = fach(item.wert["Slot"].wert)
        if not f: continue
        t, n = item_text(item)
        befehle.append(f"item replace entity {spieler} {f} with {t} {n}")
        gesamt += n
    for k, item in wurzel.get("equipment", Typ("comp", {})).wert.items():
        if k in AUSRUESTUNG:
            t, n = item_text(item)
            befehle.append(f"item replace entity {spieler} {AUSRUESTUNG[k]} with {t} {n}")
            gesamt += n
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("pack.mcmeta", json.dumps({"pack": {"description": f"Einmalig: Inventar von {spieler} zurueck",
                                                       "pack_format": 121, "min_format": 121, "max_format": 121}}))
        z.writestr("data/fischteich_inventar/function/zurueck.mcfunction",
                   f"# Inventar von {spieler} aus dem Backup\n" + "\n".join(befehle)
                   + f'\ntellraw @a {{"text":"Inventar von {spieler} wiederhergestellt ({len(befehle)} Fächer).","color":"green"}}\n')
    print(f"{len(befehle)} Fächer, {gesamt} Items (oberste Ebene) -> {OUT}")
    for b in befehle:
        print("  " + b[:150])


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
