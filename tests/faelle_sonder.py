# -*- coding: utf-8 -*-
"""Ungewoehnliche Eingaben und Grenzfaelle (wird an faelle.FAELLE angehaengt)."""
from faelle import Fall, an

LANG = "x" * 1024  # eine volle Buchseite

FAELLE = [
    # ---------------- falsche Zahlen bei Triggern
    Fall("trigger_falsche_werte", ["execute as Testi run trigger hilfe set 99", "execute as FtTestEn run trigger help set -5",
                                   "execute as Testi run trigger buchversion set 99", "execute as FtTestEn run trigger bookversion set 0",
                                   "execute as Testi run trigger unterm_namen set 999", "execute as FtTestEn run trigger belowname set 999",
                                   "execute as Testi run trigger angeln set 7", "execute as FtTestEn run trigger icons set 3",
                                   "execute as Testi run trigger notizbuch set 42", "SLEEP1",
                                   "scoreboard players get Testi hilfe", "scoreboard players get Testi notizbuch",
                                   "scoreboard players get FtTestEn icons"],
         ja=[r"Testi has 0 \[hilfe\]|Can't get value of hilfe", r"Testi has 0 \[notizbuch\]|Can't get value of notizbuch",
             r"FtTestEn has 0 \[icons\]|Can't get value of icons"]),
    Fall("trigger_schnell_hintereinander", ["execute as Testi run trigger icons", "execute as Testi run trigger icons",
                                            "execute as Testi run trigger hilfe", "execute as Testi run trigger hilfe set 2"],
         ja=[an("Testi", "Chat-Icons"), an("Testi", "Der Fischteich · Hilfe")]),

    # ---------------- Rechte: Spammi ist kein Operator
    # schutztest befehl = echter Befehl vom Spieler (mit SEINEN Rechten); "execute as" haette die Rechte der Konsole
    Fall("rechte_ohne_op", ["schutz frei Spammi", "SLEEP11",
                            "schutztest befehl Spammi 1 streich Spammi winzig 5", "schutztest befehl Spammi 1 spuk Spammi augen 5",
                            "schutztest befehl Spammi 1 notizbuch verlauf", "schutztest befehl Spammi 1 teamhilfe admin",
                            "schutztest befehl Spammi 1 function fischteich:admin/spawn_hier", "SLEEP1",
                            "attribute Spammi minecraft:scale get"],
         ja=[r"(?i)scale for entity Spammi is 1(\.0)?\b", r"\[Selbsttest\] Befehl von Spammi: streich"],
         nein=[r"Streich „winzig“ für Spammi", r"Spuk „augen“ für Spammi", r"Alte Fassungen", r"Team-Hilfe · Admin",
               r"Spawn für /trigger spawn gesetzt"]),

    # ---------------- Streiche/Spuk: mehrere Ziele, Grenzen, doppelt
    Fall("streich_mehrere_und_doppelt", ["execute as Testi run streich @a[name=!Spammi] winzig 5",
                                         "execute as Testi run streich Testi winzig 5", "SLEEP1",
                                         "attribute Testi minecraft:scale get", "attribute FtTestEn minecraft:scale get",
                                         "execute as Testi run streich @a stopp", "SLEEP0.5",
                                         "attribute Testi minecraft:scale get", "attribute FtTestEn minecraft:scale get"],
         ja=[r"Streich „winzig“ für (Testi, FtTestEn|FtTestEn, Testi)", r"(?i)scale for entity Testi is 0\.25",
             r"(?i)scale for entity FtTestEn is 0\.25", r"(?i)scale for entity Testi is 1\.0",
             r"(?i)scale for entity FtTestEn is 1\.0"]),
    Fall("streich_grenzen", ["execute as Testi run streich Testi mond 2", "execute as Testi run streich Testi mond 301",
                             "execute as FtTestEn run prank FtTestEn moon 3", "SLEEP4.5", "attribute FtTestEn minecraft:gravity get"],
         ja=[r"(?i)gravity for entity FtTestEn is 0\.08"], nein=[r"Streich „mond“ für Testi, (2|301) s"]),
    Fall("spuk_beide_und_ende_von_selbst", ["execute as Testi run spuk @a[name=!Spammi] herobrine 5", "SLEEP7"],
         ja=[r"spuktest: .*fuer Testi", r"spuktest: .*fuer FtTestEn|Spuk „herobrine“ für"]),
    Fall("streich_abmelden_setzt_zurueck", ["execute as Testi run streich Spammi winzig 60", "SLEEP1",
                                            "player Spammi kill", "SLEEP2", "player Spammi spawn", "SLEEP4",
                                            "gamemode survival Spammi", "scoreboard players set Spammi ft_lang 0",
                                            "attribute Spammi minecraft:scale get"],
         ja=[r"(?i)scale for entity Spammi is 1\.0"], sprache_egal=True),

    # ---------------- Notizbuch: Grenzen
    Fall("notizbuch_volle_seiten", ["clear Testi", "execute as Testi run trigger notizbuch", "SLEEP1.5",
                                    "schutztest notizbuch Testi 0 " + "|".join([LANG] * 20), "SLEEP2",
                                    "schutztest notizbuchstand"],
         ja=[r"Notizbuch: Testi hat geschrieben \(20 Seiten", r"notizbuchstand: Fassung \d+, 20 Seiten"]),
    Fall("notizbuch_sonderzeichen", ["schutztest notizbuch Testi 0 Ümlaute äöü ß – \"Zitat\" {json} § ❤ \\n", "SLEEP2",
                                     "schutztest notizbuchstand", "data get entity FtTestEn Inventory[0].components"],
         ja=[r"Seite1=Ümlaute äöü ß – \"Zitat\" \{json\} § ❤", r"FtTestEn has the following entity data: .*Ümlaute"]),
    Fall("notizbuch_zurueck_falsche_nummer", ["notizbuch zurueck 999", "execute as FtTestEn run notebook restore 999"],
         ja=[r"Diese Nummer gibt es nicht", r"No such number"]),
    Fall("notizbuch_im_beutel_der_maus", ["clear FtTestEn", "give FtTestEn minecraft:writable_book[custom_data={fischteich_notizbuch:1b}] 1",
                                          "SLEEP2", "data get entity FtTestEn Inventory[0].components"],
         ja=[r"FtTestEn has the following entity data: .*Ümlaute"]),

    # ---------------- Chat: Grenzfaelle
    Fall("chat_nur_icons", ["schutztest vollchat Testi :herz::stern::fisch:", "SLEEP1"],
         ja=[r"SONDE chat an FtTestEn: .*CopyToClipboard\[value=❤★🐟\]"]),
    Fall("chat_item_und_pos", ["give Testi minecraft:diamond_sword", "item replace entity Testi weapon.mainhand with minecraft:diamond_sword",
                               "schutztest vollchat Testi schau :item: hier :pos:", "SLEEP1"],
         ja=[r"SONDE chat an FtTestEn: .*CopyToClipboard\[value=schau .*hier"]),
    Fall("chat_langer_text", ["schutztest vollchat Testi " + "lang " * 50, "SLEEP1"],
         ja=[r"SONDE chat an FtTestEn: .*CopyToClipboard\[value=lang lang"]),

    # ---------------- Amboss mit 0 Level beim Reparieren
    Fall("amboss_reparieren_ohne_level", ["xp set Testi 0 levels", "schutztest amboss Testi nurreparieren"],
         ja=[r"nurreparieren: Kosten \d+, genommen=true"]),

    # ---------------- Datapack neu laden waehrend alle online sind
    Fall("reload_im_betrieb", ["reload", "SLEEP6", "execute as FtTestEn run trigger help", "execute as Testi run trigger hilfe"],
         ja=[an("FtTestEn", "The Fishpond · Help"), an("Testi", "Der Fischteich · Hilfe")], warten=2),
]

# ---------------- Versionswechsel 1.1 -> 1.2 (Spieler hatte das Buch 1.1)
FAELLE += [
    Fall("version_update_buch", ["clear Testi", "clear FtTestEn",
                                 "scoreboard players set Testi ft_buchv 101", "scoreboard players set FtTestEn ft_buchv 101",
                                 "scoreboard players set Testi ft_join 1", "scoreboard players set FtTestEn ft_join 1", "SLEEP2",
                                 "data get entity Testi Inventory[0].components.\"minecraft:written_book_content\".pages",
                                 "data get entity FtTestEn Inventory[0].components.\"minecraft:written_book_content\".pages",
                                 "scoreboard players get Testi ft_buchv"],
         ja=[an("Testi", r"Neue Server-Version 1\.2"), an("FtTestEn", r"New server version 1\.2"),
             r"Testi has the following entity data: .*Neu in 1\.1.*Neu in 1\.2.*Notizbuch",
             r"FtTestEn has the following entity data: .*New in 1\.1.*New in 1\.2.*Notebook",
             r"Testi has 102 \[ft_buchv\]"]),
    Fall("version_kein_zweites_buch", ["clear Testi", "scoreboard players set Testi ft_join 1", "SLEEP2",
                                       "execute if items entity Testi container.* minecraft:written_book run say ZWEITES_BUCH"],
         nein=[r"ZWEITES_BUCH", an("Testi", "Neue Server-Version")]),
    Fall("hilfe_neu_in_12", ["execute as Testi run trigger hilfe set 3", "execute as FtTestEn run trigger help set 3"],
         ja=[an("Testi", r"Neu in 1\.2"), an("FtTestEn", r"New in 1\.2"), an("Testi", "/trigger notizbuch"),
             an("FtTestEn", "Copy chat"), an("Testi", r"Was in 1\.1 neu war")]),
]
