# -*- coding: utf-8 -*-
"""Shop-Kiste sperren (Universal Shops, Warenlager am Shop-Kopf) - wird an faelle.FAELLE angehaengt.

Aufbau (relativ zu Testi): Kiste (Blick Sueden) bei ~3 ~1 ~, darunter Luft, Shop-Kopf darauf bei ~3 ~2 ~, Besitzer Testi.
Stein bei ~4 ~ ~ als Unterlage fuer eine Kiste daneben.
schutztest benutze <Spieler> <Pos> <Seite> [schleichen] = Rechtsklick mit dem Item in der Hand (echter Weg).
schutztest abbauen <Spieler> <Pos> = Abbauen (echter Weg). Spammi = Deutsch, kein Operator.
"""
from faelle import Fall, an

AUFBAU = ["clear Testi", "clear Spammi",
          "execute at Testi run fill ~2 ~ ~-1 ~5 ~3 ~1 air",
          "execute at Testi run setblock ~4 ~ ~ minecraft:stone",
          "execute at Testi run setblock ~3 ~1 ~ minecraft:chest[facing=south]",
          "execute at Testi run setblock ~3 ~2 ~ universal_shops:trade_block", "SLEEP0.5",
          "execute at Testi run schutztest shopbesitzer Testi ~3 ~2 ~",
          "execute as Spammi at @s run tp @s ~ ~ ~ 180 0", "execute as Testi at @s run tp @s ~ ~ ~ 180 0"]
ABBAU = ["schutztest shopzu Spammi", "schutztest shopzu Testi",
         "execute at Testi run fill ~2 ~ ~-1 ~5 ~3 ~1 air", "clear Testi", "clear Spammi"]

FAELLE = [
    Fall("shopkiste_fremd_gesperrt", AUFBAU + [
        "execute at Testi run schutztest benutze Spammi ~3 ~1 ~ north",
        "execute at Testi run schutztest benutze Testi ~3 ~1 ~ north",
        "execute at Testi run schutztest benutze FtTestEn ~3 ~1 ~ north",
        "execute at Testi run schutztest abbauen Spammi ~3 ~1 ~"] + ABBAU,
        ja=[an("Spammi", r"🔒 Diese Kiste gehört zum Shop von Testi\. Kaufen: Rechtsklick auf den Shop-Kopf\."),
            r"benutze: .* menue=InventoryMenu",   # Spammi: nichts geoeffnet
            r"benutze: .* menue=ChestMenu",       # Testi (Besitzer) und FtTestEn (Operator)
            an("Spammi", r"🔒 Nur Testi darf die Shop-Kiste abbauen\."),
            r"abbauen: nicht abgebaut, dort jetzt chest",
            r"Shop-Kiste gesperrt: Spammi wollte oeffnen \(Shop von Testi\)"],
        nein=[an("Testi", "🔒"), an("FtTestEn", "🔒"), r"Shop-Kiste: Pruefung geht nicht"],
        pruef=lambda t: [] if t.count("menue=ChestMenu") == 2 and t.count("menue=InventoryMenu") == 1
        else ["erwartet: 2x ChestMenu (Besitzer, Operator), 1x InventoryMenu (Fremder)"]),

    Fall("shopkiste_trichter_kiste_fremdshop", AUFBAU + [
        # Trichter unter die Shop-Kiste (Klick oben auf den Boden darunter)
        "item replace entity Spammi weapon.mainhand with minecraft:hopper",
        "execute at Testi run schutztest benutze Spammi ~3 ~-1 ~ up",
        # Kiste daneben, die sich verbinden wuerde (gleiche Blickrichtung, nicht schleichen)
        "item replace entity Spammi weapon.mainhand with minecraft:chest",
        "execute at Testi run schutztest benutze Spammi ~4 ~ ~ up",
        # eigener Shop-Kopf seitlich an die fremde Shop-Kiste (schleichen, sonst wuerde die Kiste geoeffnet)
        "item replace entity Spammi weapon.mainhand with universal_shops:trade_block",
        "execute at Testi run schutztest benutze Spammi ~3 ~1 ~ east schleichen",
        # geschlichen gesetzte Kiste verbindet sich nicht -> erlaubt
        "item replace entity Spammi weapon.mainhand with minecraft:chest",
        "execute at Testi run schutztest benutze Spammi ~4 ~ ~ up schleichen",
        "execute at Testi run schutztest shopstand ~3 ~2 ~"] + ABBAU,
        ja=[an("Spammi", r"🔒 Unter der Shop-Kiste von Testi darf nur der Besitzer bauen\."),
            an("Spammi", r"🔒 Deine Kiste würde sich mit der Shop-Kiste von Testi verbinden\. Stell sie woanders hin\."),
            an("Spammi", r"🔒 Diese Kiste gehört schon zum Shop von Testi\."),
            r"benutze: .* daneben=chest"],
        nein=[r"Shop-Kiste: Pruefung geht nicht"],
        pruef=lambda t: [] if t.count("daneben=air") == 3 else ["erwartet: 3x daneben=air (Trichter, Kiste, Shop-Kopf nicht gesetzt)"]),

    Fall("shopkiste_doppelkiste_besitzer", AUFBAU + [
        # Besitzer setzt eine zweite Kiste daneben -> Doppelkiste (erlaubt); Fremder oeffnet die andere Haelfte -> gesperrt
        "item replace entity Testi weapon.mainhand with minecraft:chest",
        "execute at Testi run schutztest benutze Testi ~4 ~ ~ up",
        "execute at Testi run schutztest benutze Spammi ~4 ~1 ~ north",
        "execute at Testi run schutztest abbauen Spammi ~4 ~1 ~",
        "item replace entity Testi weapon.mainhand with minecraft:hopper",
        "execute at Testi run schutztest benutze Testi ~3 ~-1 ~ up"] + ABBAU,
        ja=[r"benutze: .* daneben=chest", an("Spammi", r"🔒 Diese Kiste gehört zum Shop von Testi"),
            an("Spammi", r"🔒 Nur Testi darf"), r"abbauen: nicht abgebaut, dort jetzt chest", r"benutze: .* daneben=hopper"],
        nein=[an("Testi", "🔒"), r"Shop-Kiste: Pruefung geht nicht"]),

    Fall("shopkiste_englisch_und_normale_kiste", AUFBAU + [
        "deop FtTestEn",
        "execute at Testi run schutztest benutze FtTestEn ~3 ~1 ~ north",
        "execute at Testi run schutztest abbauen FtTestEn ~3 ~1 ~",
        "item replace entity FtTestEn weapon.mainhand with minecraft:hopper",
        "execute at Testi run schutztest benutze FtTestEn ~3 ~-1 ~ up",
        "item replace entity FtTestEn weapon.mainhand with minecraft:chest",
        "execute as FtTestEn at @s run tp @s ~ ~ ~ 180 0",
        "execute at Testi run schutztest benutze FtTestEn ~4 ~ ~ up",
        "clear FtTestEn", "op FtTestEn",
        # eine Kiste ohne Shop bleibt fuer alle offen
        "execute at Testi run setblock ~-3 ~1 ~ minecraft:chest",
        "execute at Testi run schutztest benutze Spammi ~-3 ~1 ~ north",
        "execute at Testi run setblock ~-3 ~1 ~ air", "schutztest shopzu FtTestEn"] + ABBAU,
        ja=[an("FtTestEn", r"🔒 This chest belongs to Testi's shop\. To buy, right-click the shop head\."),
            an("FtTestEn", r"🔒 Only Testi can break this shop chest\."),
            an("FtTestEn", r"🔒 Only the owner may build below Testi's shop chest\."),
            an("FtTestEn", r"🔒 Your chest would join Testi's shop chest\. Place it somewhere else\."),
            r"benutze: .* menue=ChestMenu"],
        nein=[an("Spammi", "🔒"), r"Shop-Kiste: Pruefung geht nicht"]),
]

# ---- Mehrere nicht stapelbare Stueck pro Kauf (3 Traenke fuer 1 Diamant) ----
TRANK = 'minecraft:potion[minecraft:potion_contents={potion:"minecraft:healing"}]'
TRANK_NBT = ",".join('{Slot:%db,id:"minecraft:potion",count:1,components:{"minecraft:potion_contents":{potion:"minecraft:healing"}}}' % i
                     for i in range(4))


def shop_mit(ware_item, kiste_nbt, anzahl):
    return ["clear Testi", "clear Spammi", "clear FtTestEn",
            "execute at Testi run fill ~2 ~ ~-1 ~5 ~3 ~1 air",
            "execute at Testi run setblock ~3 ~1 ~ minecraft:chest[facing=south]{Items:[" + kiste_nbt + "]}",
            "execute at Testi run setblock ~3 ~2 ~ universal_shops:trade_block", "SLEEP0.5",
            f"item replace entity Testi hotbar.0 with {ware_item}",
            "item replace entity Testi hotbar.1 with minecraft:diamond 1",
            "execute at Testi run schutztest shopoeffnen Testi ~3 ~2 ~",
            "schutztest shopklick Testi 54 0", "schutztest shopklick Testi 55 1", "schutztest shopzu Testi",
            f"execute at Testi run schutztest shopanzahl ~3 ~2 ~ {anzahl}", "clear Testi",
            "execute at Testi run schutztest shopstand ~3 ~2 ~"]


FAELLE += [
    Fall("shop_traenke_klick_kauft_drei", shop_mit(TRANK, TRANK_NBT, 3) + [
        "item replace entity Spammi inventory.0 with minecraft:diamond 2",
        "execute at Testi run schutztest shopkaufen Spammi ~3 ~2 ~ links",
        "execute at Testi run schutztest shopkaufen Spammi ~3 ~2 ~ links"] + ABBAU,
        ja=[r"shopstand: Ware=SingleItem:3x minecraft:potion",
            an("Testi", r"Ware pro Kauf: 1× .* · Mehrere pro Kauf: das Item im Menü anklicken, dann \+"),
            r"shopkaufen: SlotBasedWrapperMenu Zeiger=0x Inventar: Traenke=3 Kabeljau=0 Diamanten=1",
            r"Shop-Kauf: Spammi kauft 3x .* -> direkt ins Inventar"],
        nein=[r"Traenke=[1-24-9]", r"Shop-Kauf mehrere Stueck geht nicht"]),

    Fall("shop_traenke_englisch_und_shift", shop_mit(TRANK, TRANK_NBT, 2) + [
        "item replace entity FtTestEn inventory.0 with minecraft:diamond 1",
        "execute at Testi run schutztest shopkaufen FtTestEn ~3 ~2 ~ links",
        "item replace entity Spammi inventory.0 with minecraft:diamond 1",
        "execute at Testi run schutztest shopkaufen Spammi ~3 ~2 ~ shift"] + ABBAU,
        ja=[r"shopkaufen: SlotBasedWrapperMenu Zeiger=0x Inventar: Traenke=2 Kabeljau=0 Diamanten=0",
            r"Shop-Kauf: FtTestEn kauft 2x"],
        # (Einrichten macht hier Testi - die englische Meldung prueft shop_trank_hinweis_englisch)
        nein=[r"Shop-Kauf: Spammi", r"Shop-Kauf mehrere Stueck geht nicht"],
        pruef=lambda t: [] if t.count("Traenke=2 Kabeljau=0 Diamanten=0") == 2 else ["erwartet: FtTestEn (Klick) und Spammi (Shift) je 2 Traenke"]),

    # stapelbare Ware: normaler Klick bleibt wie im Mod vorgesehen (Ware auf den Mauszeiger)
    Fall("shop_stapelbar_bleibt_zeiger", shop_mit("minecraft:cod 3", '{Slot:0b,id:"minecraft:cod",count:10}', 3) + [
        "item replace entity Spammi inventory.0 with minecraft:diamond 1",
        "execute at Testi run schutztest shopkaufen Spammi ~3 ~2 ~ links"] + ABBAU,
        ja=[r"shopkaufen: SlotBasedWrapperMenu Zeiger=3x Inventar: Traenke=0 Kabeljau=3 Diamanten=0"],
        nein=[r"Shop-Kauf: ", r"Shop-Kauf mehrere Stueck geht nicht"]),
]

FAELLE += [
    Fall("shop_trank_hinweis_englisch", ["clear FtTestEn", "execute at FtTestEn run setblock ~-3 ~1 ~ air",
                                         "execute at FtTestEn run setblock ~-3 ~1 ~ universal_shops:trade_block", "SLEEP0.5",
                                         f"item replace entity FtTestEn hotbar.0 with {TRANK}",
                                         "execute at FtTestEn run schutztest shopoeffnen FtTestEn ~-3 ~1 ~",
                                         "schutztest shopklick FtTestEn 54 0", "schutztest shopzu FtTestEn",
                                         "execute at FtTestEn run setblock ~-3 ~1 ~ air", "clear FtTestEn"],
         ja=[an("FtTestEn", r"Item per purchase: 1× .* · Several per purchase: click the item in the menu, then \+")]),
]

# Hinweis "mehrere pro Kauf" auch fuer Stapelgroesse unter 64 (Enderperlen 16), nicht fuer 64er-Stapel (Kabeljau)
FAELLE += [
    Fall("shop_hinweis_enderperlen_16", shop_mit("minecraft:ender_pearl 1", '{Slot:0b,id:"minecraft:ender_pearl",count:16}', 1) + ABBAU,
         ja=[an("Testi", r"Ware pro Kauf: 1× .* · Mehrere pro Kauf: das Item im Menü anklicken, dann \+")]),
    Fall("shop_kein_hinweis_bei_64er_stapel", shop_mit("minecraft:cod 1", '{Slot:0b,id:"minecraft:cod",count:10}', 1) + ABBAU,
         ja=[an("Testi", r"Ware pro Kauf: 1× ")],
         nein=[an("Testi", r"Mehrere pro Kauf")]),
]
