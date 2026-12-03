# -*- coding: utf-8 -*-
"""Shop Shift-Klick (Universal Shops, Menue Shop-Einstellungen) - wird an faelle.FAELLE angehaengt.

Menue 9x3: Slots 0-26 = Shop-Menue, 27-53 = Inventar oben, 54-62 = Schnellleiste (hotbar.0 = 54).
schutztest shopklick <Spieler> <Slot> <Knopf> = Shift-Klick wie im Spiel (Knopf 0 = links, 1 = rechts).
Der Shop wird jedes Mal frisch gesetzt (Art noch nicht gewaehlt = Invalid).
"""
from faelle import Fall, an

SHOP_T = ["clear Testi", "execute at Testi run setblock ~3 ~ ~ minecraft:chest", "execute at Testi run setblock ~3 ~1 ~ air",
          "execute at Testi run setblock ~3 ~1 ~ universal_shops:trade_block", "SLEEP0.5"]
SHOP_E = ["clear FtTestEn", "execute at FtTestEn run setblock ~-3 ~1 ~ air",
          "execute at FtTestEn run setblock ~-3 ~1 ~ universal_shops:trade_block", "SLEEP0.5"]
WEG_T = ["schutztest shopzu Testi", "execute at Testi run setblock ~3 ~1 ~ air", "execute at Testi run setblock ~3 ~ ~ air", "clear Testi"]
WEG_E = ["schutztest shopzu FtTestEn", "execute at FtTestEn run setblock ~-3 ~1 ~ air", "clear FtTestEn"]

FAELLE = [
    Fall("shop_shift_ware_und_preis", SHOP_T + [
        "item replace entity Testi hotbar.0 with minecraft:cod[minecraft:custom_name=\"Glücksfisch\"] 3",
        "item replace entity Testi hotbar.1 with minecraft:diamond 5",
        "execute at Testi run schutztest shopstand ~3 ~1 ~",
        "execute at Testi run schutztest shopoeffnen Testi ~3 ~1 ~",
        "schutztest shopklick Testi 54 0", "schutztest shopklick Testi 55 1",
        "execute at Testi run schutztest shopstand ~3 ~1 ~"] + WEG_T,
        ja=[r"shopstand: Ware=Invalid Preis=Invalid",
            r"shopoeffnen: offen: SlotBasedWrapperMenu, slots 63",
            r"shopklick: Slot 54 danach 3x", r"shopklick: Slot 55 danach 5x",
            r"shopstand: Ware=SingleItem:3x minecraft:cod 'Glücksfisch' Preis=SingleItem:5x minecraft:diamond",
            an("Testi", r"Ware pro Kauf: 3× Glücksfisch \(nur genau dieses Item mit diesem Namen\) · Shift\+Rechtsklick = Preis"),
            an("Testi", r"Preis pro Kauf: 5× .* · Shift\+Linksklick = Ware"),
            r"Shop Shift-Klick: Testi setzt Ware = 3x Glücksfisch"],
        nein=[r"Shop Shift-Klick geht nicht"]),

    Fall("shop_shift_englisch_ersetzen", SHOP_E + [
        "item replace entity FtTestEn hotbar.0 with minecraft:cod 1",
        "item replace entity FtTestEn inventory.0 with minecraft:salmon[minecraft:custom_name=\"Lucky\"] 2",
        "execute at FtTestEn run schutztest shopoeffnen FtTestEn ~-3 ~1 ~",
        "schutztest shopklick FtTestEn 54 0", "schutztest shopklick FtTestEn 27 0", "schutztest shopklick FtTestEn 27 1",
        "execute at FtTestEn run schutztest shopstand ~-3 ~1 ~"] + WEG_E,
        ja=[an("FtTestEn", r"Item per purchase: 1× .* · Shift\+right-click = price"),
            an("FtTestEn", r"Item per purchase: 2× Lucky \(only exactly this item with this name\)"),
            an("FtTestEn", r"Price per purchase: 2× Lucky .*Shift\+left-click = item"),
            r"shopstand: Ware=SingleItem:2x minecraft:salmon 'Lucky' Preis=SingleItem:2x minecraft:salmon 'Lucky'"]),

    # Leerer Inventar-Platz und Klick ins Shop-Menue selbst: nichts wird gesetzt, kein Fehler
    Fall("shop_shift_leer_und_menue", SHOP_T + [
        "execute at Testi run schutztest shopoeffnen Testi ~3 ~1 ~",
        "schutztest shopklick Testi 60 0", "schutztest shopklick Testi 5 0", "schutztest shopklick Testi 14 1",
        "execute at Testi run schutztest shopstand ~3 ~1 ~"] + WEG_T,
        ja=[r"shopstand: Ware=Invalid Preis=Invalid"],
        nein=[r"Shop Shift-Klick", an("Testi", "pro Kauf")]),

    # Ohne Shop-Menue: normaler Shift-Klick im Inventar bleibt wie immer (Schnellleiste -> Inventar)
    Fall("shop_shift_sonst_normal", ["clear Testi", "schutztest shopzu Testi",
                                     "item replace entity Testi hotbar.0 with minecraft:cod 4",
                                     "schutztest shopklick Testi 36 0", "execute if items entity Testi inventory.* minecraft:cod run say ShopNormalOk",
                                     "clear Testi"],
         ja=[r"shopklick: Slot 36 danach 0x", r"\[Server\] ShopNormalOk"],
         nein=[r"Shop Shift-Klick", an("Testi", "pro Kauf")]),
]
