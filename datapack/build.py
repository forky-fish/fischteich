# -*- coding: utf-8 -*-
"""Baut das Datapack 'Fischteich.zip' fuer den Server "Der Fischteich" (Minecraft 26.3).

Ersetzt Spielzeit_Stunden.zip und Fischteich_Statistik.zip (bestehende Werte bleiben erhalten).
Enthaelt: Statistiken (DE/EN), wechselnde Seitenleiste, Hilfe-Menue, Begruessung,
/trigger spawn, Todeskoordinaten, AFK-Anzeige, Meilensteine, Angel-Wettbewerb.

Aufruf: python datapack/build.py [--streng]   ->  build/Fischteich.zip
        --streng bricht ab, wenn Handbuch-Seiten zu lang sind (so laeuft es auf GitHub).
"""
import json
import os
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import handbuch  # noqa: E402  (liest den Ordner handbuch/)

FORMAT = 121
NS = "fischteich"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "build", "Fischteich.zip")

# Version aus der Datei VERSION (z. B. "1.0"); Buecher aus dem Ordner handbuch/
VERSION_MAJOR, VERSION_MINOR = handbuch.version_lesen()
VERSION = f"{VERSION_MAJOR}.{VERSION_MINOR}"
BUCH_WARNUNGEN = []
BUECHER = handbuch.buecher(BUCH_WARNUNGEN)

AFK_SEKUNDEN = 180          # nach 3 Minuten ohne Bewegung AFK
SPAWN_ABKLINGZEIT = 60      # Sekunden zwischen zwei /trigger spawn
ANGELN_DAUER = 7 * 24 * 3600  # Angel-Wettbewerb: 7 Tage Server-Laufzeit
WECHSEL_TICKS = 200         # Seitenleiste: 10 Sekunden pro Statistik

DE = "@s[scores={ft_lang=0}]"
EN = "@s[scores={ft_lang=1}]"
ALLE_DE = "@a[scores={ft_lang=0}]"
ALLE_EN = "@a[scores={ft_lang=1}]"


def j(x):
    return json.dumps(x, ensure_ascii=False)


def tr(key):
    return {"translate": key}


def say(de, en, ziel_de=DE, ziel_en=EN):
    """Zwei tellraw-Zeilen: deutsch und englisch, je nach gewaehlter Sprache."""
    return [f"tellraw {ziel_de} {j(de)}", f"tellraw {ziel_en} {j(en)}"]


def alle(de, en):
    return say(de, en, ALLE_DE, ALLE_EN)


def cmd(text, befehl, farbe="gold"):
    # Befehle mit Platzhalter (z. B. "/home set <Name>") nur in den Chat schreiben, sonst direkt ausfuehren
    if "<" in befehl:
        klick = {"action": "suggest_command", "command": befehl.split("<")[0]}
    else:
        klick = {"action": "run_command", "command": befehl}
    return {"text": text, "color": farbe,
            "click_event": klick,
            "hover_event": {"action": "show_text", "value": {"text": befehl, "color": "gray"}}}


NAME = {"selector": "@s", "color": "yellow"}


def score(obj, farbe="white"):
    return {"score": {"name": "@s", "objective": obj}, "color": farbe}


# ------------------------------------------------------------------ Statistiken

# (Objective, Kriterium, Titel als Text-Komponente) - Titel nutzt Minecrafts eigene Uebersetzungen
ZAEHLER = [
    ("kills", "minecraft.custom:minecraft.mob_kills", [tr("stat.minecraft.mob_kills")], "red"),
    ("tode", "deathCount", [tr("stat.minecraft.deaths")], "dark_red"),
    ("spielzeit", "minecraft.custom:minecraft.play_time", [tr("stat.minecraft.play_time")], "white"),
    ("st_spielerkills", "minecraft.custom:minecraft.player_kills", [tr("stat.minecraft.player_kills"), " ⚔"], "dark_purple"),
    ("st_fische", "minecraft.custom:minecraft.fish_caught", [tr("stat.minecraft.fish_caught")], "aqua"),
    ("st_creeper", "minecraft.killed:minecraft.creeper", [tr("entity.minecraft.creeper"), " ⚔"], "green"),
    ("st_handel", "minecraft.custom:minecraft.traded_with_villager", [tr("stat.minecraft.traded_with_villager")], "gold"),
    ("st_spruenge", "minecraft.custom:minecraft.jump", [tr("stat.minecraft.jump")], "yellow"),
    ("st_zuechten", "minecraft.custom:minecraft.animals_bred", [tr("stat.minecraft.animals_bred")], "light_purple"),
    ("st_schlafen", "minecraft.custom:minecraft.sleep_in_bed", [tr("stat.minecraft.sleep_in_bed")], "blue"),
    ("st_kuchen", "minecraft.custom:minecraft.eat_cake_slice", [tr("stat.minecraft.eat_cake_slice")], "light_purple"),
    ("st_debris", "minecraft.mined:minecraft.ancient_debris", [tr("block.minecraft.ancient_debris"), " ⛏"], "dark_gray"),
    ("st_verzaubert", "minecraft.custom:minecraft.enchant_item", [tr("stat.minecraft.enchant_item")], "dark_aqua"),
    ("ft_event", "minecraft.custom:minecraft.fish_caught", ["★ ", tr("stat.minecraft.fish_caught"), " ★"], "gold"),
]

HILFS = [
    ("st_h_dia1", "minecraft.mined:minecraft.diamond_ore"),
    ("st_h_dia2", "minecraft.mined:minecraft.deepslate_diamond_ore"),
    ("st_h_lauf", "minecraft.custom:minecraft.walk_one_cm"),
    ("st_h_sprint", "minecraft.custom:minecraft.sprint_one_cm"),
    ("st_h_schwimm", "minecraft.custom:minecraft.swim_one_cm"),
    ("st_h_boot", "minecraft.custom:minecraft.boat_one_cm"),
    ("st_h_pferd", "minecraft.custom:minecraft.horse_one_cm"),
    ("st_h_flug", "minecraft.custom:minecraft.aviate_one_cm"),
    ("st_h_schaden", "minecraft.custom:minecraft.damage_dealt"),
    ("ft_tod", "deathCount"),
    ("ft_join", "minecraft.custom:minecraft.leave_game"),
]

BERECHNET = [
    ("stunden", [tr("stat.minecraft.play_time"), " (h)"], "white"),
    ("zeit", [tr("stat.minecraft.play_time")], "white"),
    ("st_abgebaut", [tr("stat_type.minecraft.mined"), " ⛏"], "gold"),
    ("st_platziert", [tr("subtitles.block.generic.place")], "gold"),
    ("st_diamanten", [tr("item.minecraft.diamond"), " ⛏"], "aqua"),
    ("st_km", ["Kilometer"], "green"),
    ("st_flugkm", [tr("item.minecraft.elytra"), " (km)"], "white"),
    ("st_schaden", [tr("stat.minecraft.damage_dealt"), " (❤)"], "red"),
]

# Seitenleiste: "EVENT" zeigt waehrend eines Angel-Wettbewerbs dessen Rangliste, sonst die Fische
SEITEN = ["kills", "tode", "zeit", "st_abgebaut", "st_diamanten", "EVENT", "st_platziert", "st_km",
          "st_flugkm", "st_creeper", "st_spielerkills", "st_handel", "st_spruenge", "st_zuechten",
          "st_schaden", "st_debris", "EVENT", "st_verzaubert", "st_schlafen", "st_kuchen"]

# Alle abbaubaren Bloecke (aus dem offiziellen 26.3-Register) fuer "Bloecke abgebaut"
BLOECKE = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "bloecke_26.3.json")))["bloecke"]

TRIGGER = ["hilfe", "help", "spawn", "statistik", "stats", "sprache", "language", "angeln", "fishing",
           "event", "buch", "book", "buchversion", "bookversion"]
EVENT_ERINNERUNG_TICKS = 36000  # alle 30 Minuten an das laufende Event erinnern

# Fertiges Event: Hauptplatz-Bau am Wochenende
HAUPTPLATZ = {
    "titel_de": "Bau-Event: Der Hauptplatz",
    "text_de": "Dieses Wochenende (Fr bis So) bauen wir gemeinsam den Hauptplatz! Jeder kann mithelfen: "
               "Ideen, Material, Deko. Der fertige Platz wird unser neuer Weltspawn.",
    "unter_de": "Fr bis So · /trigger event",
    "titel_en": "Build event: The main square",
    "text_en": "This weekend (Fri to Sun) we build the main square together! Everyone can help: "
               "ideas, materials, decoration. The finished square becomes our new world spawn.",
    "unter_en": "Fri to Sun · /trigger event",
}

DUMMIES = ["ft_lang", "ft_konst", "ft_cd", "ft_afk", "ft_msv", "ft_buchv",
           "ft_px", "ft_pz", "ft_ry", "ft_px0", "ft_pz0", "ft_ry0", "ft_tx", "ft_ty", "ft_tz"]

# ------------------------------------------------------------------ Meilensteine
# (Objective, Schwellen, DE vor/nach Zahl, EN vor/nach Zahl)
MEILENSTEINE = [
    ("st_diamanten", [10, 50, 100, 250, 500, 1000], (" hat ", " Diamanten abgebaut!"), (" has mined ", " diamonds!")),
    ("stunden", [1, 10, 24, 50, 100, 250, 500], (" hat schon ", " Stunden gespielt!"), (" has played for ", " hours!")),
    ("st_fische", [10, 50, 100, 250, 500, 1000], (" hat ", " Fische gefangen!"), (" has caught ", " fish!")),
    ("kills", [100, 500, 1000, 5000], (" hat ", " Monster besiegt!"), (" has defeated ", " mobs!")),
    ("tode", [10, 50, 100], (" ist schon ", " mal gestorben! ☠"), (" has died ", " times! ☠")),
    ("st_km", [10, 100, 500, 1000], (" ist ", " km unterwegs gewesen!"), (" has travelled ", " km!")),
    ("st_flugkm", [10, 100, 1000], (" ist ", " km mit der Elytra geflogen!"), (" has flown ", " km with an elytra!")),
    ("st_handel", [50, 100, 500], (" hat ", " mal mit Dorfbewohnern gehandelt!"), (" has traded ", " times with villagers!")),
    ("st_zuechten", [50, 100, 500], (" hat ", " Tiere gezüchtet!"), (" has bred ", " animals!")),
    ("st_debris", [4, 16, 64], (" hat ", " Antike Schrotte gefunden!"), (" has found ", " ancient debris!")),
    ("st_abgebaut", [1000, 10000, 50000, 100000, 500000], (" hat ", " Blöcke abgebaut!"), (" has mined ", " blocks!")),
    ("st_platziert", [1000, 10000, 50000, 100000, 500000], (" hat ", " Blöcke platziert!"), (" has placed ", " blocks!")),
    ("st_spielerkills", [10, 50, 100], (" hat ", " Spieler besiegt! ⚔"), (" has defeated ", " players! ⚔")),
    ("st_kuchen", [10, 100],(" hat ", " Kuchenstücke gegessen! ♥"), (" has eaten ", " slices of cake!")),
]


def ms_tag(obj, t):
    return f"ms_{obj}_{t}"


# ------------------------------------------------------------------ Funktionen

F = {}


def fn(name, zeilen):
    F[name] = "\n".join(zeilen) + "\n"


def build_functions():
    # ---------------- load
    z = ["# Der Fischteich - Datapack laden. Bestehende Werte bleiben erhalten."]
    for obj, krit, titel, farbe in ZAEHLER:
        z.append(f"scoreboard objectives add {obj} {krit}")
        z.append(f"scoreboard objectives modify {obj} displayname {j({'text': '', 'color': farbe, 'bold': True, 'extra': titel})}")
    for obj, krit in HILFS:
        z.append(f"scoreboard objectives add {obj} {krit}")
    for obj, titel, farbe in BERECHNET:
        z.append(f"scoreboard objectives add {obj} dummy")
        z.append(f"scoreboard objectives modify {obj} displayname {j({'text': '', 'color': farbe, 'bold': True, 'extra': titel})}")
    for t in TRIGGER:
        z.append(f"scoreboard objectives add {t} trigger")
    for b in BLOECKE:
        z.append(f"scoreboard objectives add bm.{b} minecraft.mined:minecraft.{b}")
    for d in DUMMIES:
        z.append(f"scoreboard objectives add {d} dummy")
    z += [
        'scoreboard objectives add st_leer dummy',
        '# Ausgeblendete Seitenleiste: Minecraft zeigt immer einen kleinen Rahmen, daher ein dezentes Zeichen',
        'scoreboard objectives modify st_leer displayname {"text":"≈","color":"dark_aqua"}',
        f"scoreboard players set #version ft_konst {VERSION_MAJOR * 100 + VERSION_MINOR}",
        "scoreboard players set #km ft_konst 100000",
        "scoreboard players set #herz ft_konst 20",
        "scoreboard players set #stunde ft_konst 72000",
        "scoreboard players set #3600 ft_konst 3600",
        "execute unless score #msv ft_konst matches 1.. run scoreboard players set #msv ft_konst 1",
        "execute unless score #angeln ft_konst matches 0.. run scoreboard players set #angeln ft_konst 0",
        "execute unless score #event ft_konst matches 0.. run scoreboard players set #event ft_konst 0",
        f"execute if score #event ft_konst matches 1 run schedule function {NS}:event_erinnerung {EVENT_ERINNERUNG_TICKS}t replace",
        "# Anzeigeplaetze",
        "scoreboard players set #7200 ft_konst 7200",
        "scoreboard players set #10 ft_konst 10",
        "scoreboard objectives setdisplay list zeit",
        "scoreboard objectives setdisplay below_name tode",
        "# Team fuer ausgeblendete Seitenleiste",
        "team add st_aus",
        "team modify st_aus color white",
        "scoreboard objectives setdisplay sidebar.team.white st_leer",
        "# Team fuer AFK-Spieler (grauer Name mit [AFK])",
        "team add ft_afk",
        "team modify ft_afk color gray",
        'team modify ft_afk suffix {"text":" [AFK]","color":"gray"}',
        "scoreboard objectives setdisplay sidebar.team.gray st_leer",
        f"function {NS}:takt",
        f"function {NS}:update",
        f"function {NS}:wechsel",
        f"function {NS}:abbau",
    ]
    fn("load", z)

    # ---------------- takt (alle 0,5 s): Trigger, Begruessung, Todeskoordinaten
    z = ["scoreboard players add @a ft_lang 0",
         f"execute as @a[tag=!ft_da] run function {NS}:begruessung",
         f"execute as @a[scores={{ft_join=1..}}] run function {NS}:begruessung",
         f"execute as @a[scores={{ft_tod=1..}}] run function {NS}:tod",
         f"execute as @a[scores={{hilfe=1..}}] run function {NS}:hilfe",
         f"execute as @a[scores={{help=1..}}] run function {NS}:hilfe",
         f"execute as @a[scores={{spawn=1..}}] run function {NS}:spawn",
         f"execute as @a[scores={{statistik=1..}}] run function {NS}:statistik_umschalten",
         f"execute as @a[scores={{sprache=1..}}] run function {NS}:sprache",
         f"execute as @a[scores={{language=1..}}] run function {NS}:sprache",
         f"execute as @a[scores={{stats=1..}}] run function {NS}:statistik_umschalten",
         f"execute as @a[scores={{angeln=1..}}] run function {NS}:angeln_stand",
         f"execute as @a[scores={{fishing=1..}}] run function {NS}:angeln_stand",
         f"execute as @a[scores={{event=1..}}] run function {NS}:event_tp",
         f"execute as @a[scores={{buch=1..}}] run function {NS}:buch_geben",
         f"execute as @a[scores={{book=1..}}] run function {NS}:buch_geben",
         f"execute as @a[scores={{buchversion=1..}}] run function {NS}:buch_alt",
         f"execute as @a[scores={{bookversion=1..}}] run function {NS}:buch_alt_en"]
    for t in TRIGGER:
        z.append(f"scoreboard players set @a {t} 0")
        z.append(f"scoreboard players enable @a {t}")
    z.append(f"schedule function {NS}:takt 10t replace")
    fn("takt", z)

    # ---------------- update (alle 5 s): Werte berechnen, AFK, Abklingzeit, Meilensteine, Wettbewerb
    z = ["# Stunden, Diamanten, Kilometer, Schaden berechnen",
         "execute as @a run scoreboard players operation @s stunden = @s spielzeit",
         "execute as @a run scoreboard players operation @s stunden /= #stunde ft_konst",
         f"execute as @a run function {NS}:zeit",
         "execute as @a run scoreboard players operation @s st_diamanten = @s st_h_dia1",
         "execute as @a run scoreboard players operation @s st_diamanten += @s st_h_dia2"]
    z.append("execute as @a run scoreboard players operation @s st_km = @s st_h_lauf")
    for h in ["st_h_sprint", "st_h_schwimm", "st_h_boot", "st_h_pferd", "st_h_flug"]:
        z.append(f"execute as @a run scoreboard players operation @s st_km += @s {h}")
    z += ["execute as @a run scoreboard players operation @s st_km /= #km ft_konst",
          "execute as @a run scoreboard players operation @s st_flugkm = @s st_h_flug",
          "execute as @a run scoreboard players operation @s st_flugkm /= #km ft_konst",
          "execute as @a run scoreboard players operation @s st_schaden = @s st_h_schaden",
          "execute as @a run scoreboard players operation @s st_schaden /= #herz ft_konst",
          "# Abklingzeit fuer /trigger spawn",
          "scoreboard players remove @a[scores={ft_cd=1..}] ft_cd 5",
          "scoreboard players set @a[scores={ft_cd=..-1}] ft_cd 0",
          "# AFK",
          f"execute as @a run function {NS}:afk_pruefen",
          "# Meilensteine (erst still nachtragen, damit alte Erfolge nicht alle auf einmal kommen)",
          f"execute as @a unless score @s ft_msv = #msv ft_konst run function {NS}:ms_init",
          f"function {NS}:ms_pruefen",
          "# Angel-Wettbewerb",
          f"execute if score #angeln ft_konst matches 1 run function {NS}:angeln_uhr",
          f"schedule function {NS}:update 100t replace"]
    fn("update", z)

    # ---------------- Seitenleiste wechseln
    n = len(SEITEN)
    z = ["scoreboard players add #seite ft_konst 1",
         f"execute if score #seite ft_konst matches {n}.. run scoreboard players set #seite ft_konst 0"]
    for i, obj in enumerate(SEITEN):
        if obj == "EVENT":
            z.append(f"execute if score #seite ft_konst matches {i} if score #angeln ft_konst matches 1 run scoreboard objectives setdisplay sidebar ft_event")
            z.append(f"execute if score #seite ft_konst matches {i} unless score #angeln ft_konst matches 1 run scoreboard objectives setdisplay sidebar st_fische")
        else:
            z.append(f"execute if score #seite ft_konst matches {i} run scoreboard objectives setdisplay sidebar {obj}")
    z.append(f"schedule function {NS}:wechsel {WECHSEL_TICKS}t replace")
    fn("wechsel", z)

    # ---------------- Begruessung
    willkommen_de = ["", {"text": "≈≈≈ ", "color": "aqua"}, {"text": "Willkommen am Fischteich, ", "color": "aqua", "bold": True},
                     NAME, {"text": "!", "color": "aqua", "bold": True}, {"text": " ≈≈≈", "color": "aqua"}]
    willkommen_en = ["", {"text": "≈≈≈ ", "color": "aqua"}, {"text": "Welcome to the Fishpond, ", "color": "aqua", "bold": True},
                     NAME, {"text": "!", "color": "aqua", "bold": True}, {"text": " ≈≈≈", "color": "aqua"}]
    hinweis_de = ["", {"text": "Alle Befehle & Tipps: ", "color": "gray"}, cmd("/trigger hilfe", "/trigger hilfe"),
                  {"text": "  ·  English: ", "color": "gray"}, cmd("/trigger language", "/trigger language", "green")]
    hinweis_en = ["", {"text": "All commands & tips: ", "color": "gray"}, cmd("/trigger help", "/trigger help"),
                  {"text": "  ·  Deutsch: ", "color": "gray"}, cmd("/trigger sprache", "/trigger sprache", "green")]
    z = ["# Neu auf dem Server? (weniger als 30 Sekunden Spielzeit)"]
    z += [f"execute if entity @s[tag=!ft_da] unless score @s spielzeit matches 600.. run {l}" for l in alle(
        ["", {"text": "✦ ", "color": "gold"}, NAME, {"text": " ist zum ersten Mal am Fischteich - herzlich willkommen!", "color": "gold"}],
        ["", {"text": "✦ ", "color": "gold"}, NAME, {"text": " joined the Fishpond for the first time - welcome!", "color": "gold"}])]
    z += say(willkommen_de, willkommen_en)
    z += say(hinweis_de, hinweis_en)
    z.append(f"execute if score #event ft_konst matches 1 run function {NS}:event_info")
    z.append("# Wer das Buch schon vor der Versionierung bekommen hat, hat Version 1.0")
    z.append("execute if entity @s[tag=ft_buch] unless score @s ft_buchv matches 1.. run scoreboard players set @s ft_buchv 100")
    z.append(f"execute unless score @s ft_buchv matches 1.. run function {NS}:buch_geben")
    z.append(f"execute if score @s ft_buchv matches 1.. unless score @s ft_buchv = #version ft_konst run function {NS}:buch_neu")
    z += ["tag @s add ft_da", "scoreboard players set @s ft_join 0"]
    fn("begruessung", z)

    # ---------------- Hilfe
    def zeile(befehl, de, en, klick=True, befehl_en=None):
        """Eine Hilfe-Zeile. befehl_en: englischer Befehl/Begriff, falls anders als der deutsche."""
        be = befehl_en or befehl
        teil_de = cmd(befehl, befehl) if klick else {"text": befehl, "color": "gold"}
        teil_en = cmd(be, be) if klick else {"text": be, "color": "gold"}
        return (["", {"text": " ▸ ", "color": "dark_aqua"}, teil_de, {"text": "  " + de, "color": "gray"}],
                ["", {"text": " ▸ ", "color": "dark_aqua"}, teil_en, {"text": "  " + en, "color": "gray"}])

    eintraege = [
        zeile("/spawn", "zum Spawn", "teleport to spawn"),
        zeile("/home set <Name>", "Home setzen (bis zu 3) · /home tp <Name> · /home list",
              "set a home (up to 3) · /home tp <name> · /home list", befehl_en="/home set <name>"),
        zeile("/tpa <Spieler>", "Teleport-Anfrage · annehmen mit /tpaccept",
              "teleport request · accept with /tpaccept", befehl_en="/tpa <player>"),
        zeile("/back", "zurück zum letzten Ort (auch zum Grab nach dem Tod)",
              "back to your last location (also your grave after death)"),
        zeile("/workbench", "Werkbank überall öffnen", "open a crafting table anywhere"),
        zeile("/trigger buch", "Spieler-Handbuch als Buch holen", "get the player handbook", befehl_en="/trigger book"),
        zeile("/trigger buchversion set <Nr>", "älteres Handbuch, z. B. set 1", "older handbook, e.g. set 1",
              befehl_en="/trigger bookversion set <no>"),
        zeile("/trigger event", "zum aktuellen Event / Treffpunkt", "go to the current event / meeting point"),
        zeile("/polydex search <Item>", "Rezepte suchen", "look up recipes", befehl_en="/polydex search <item>"),
        zeile("/polydex hover style polydex:bossbar", "Anzeige einschalten, was du anschaust (aus: polydex:disabled)",
              "show what you are looking at (off: polydex:disabled)"),
        zeile("/trigger statistik", "Seitenleiste ein-/ausblenden", "show/hide the sidebar", befehl_en="/trigger stats"),
        zeile("/trigger angeln", "Stand im Angel-Wettbewerb", "fishing contest status", befehl_en="/trigger fishing"),
        zeile("/trigger language", "Sprache auf Englisch stellen", "switch to German", befehl_en="/trigger sprache"),
        zeile("Rechtsklick", "auf reife Pflanzen: ernten & nachpflanzen", "on ripe crops: harvest & replant", False,
              befehl_en="Right-click"),
        zeile("Tod", "Items liegen im Grab, Koordinaten kommen im Chat", "items stay in a grave, coordinates in chat", False,
              befehl_en="Death"),
        zeile("Goldene Hacke", "Grundstück: 2 Ecken rechtsklicken · /flan help", "claim land: right-click 2 corners · /flan help", False,
              befehl_en="Golden hoe"),
        zeile("Laden", "4 Bretter + 1 Wolle + 1 Eisen → an eine Kiste setzen", "4 planks + 1 wool + 1 iron → place on a chest", False,
              befehl_en="Shop"),
        zeile("AFK", "nach 3 Min. ohne Bewegung wird dein Name grau", "after 3 min without moving your name turns gray", False),
        zeile("", "Alle Befehle gehen auch auf Englisch: help, stats, fishing, book, language",
              "All commands also work in German: hilfe, statistik, angeln, buch, sprache", False),
    ]
    z = say(["", {"text": "━━━━━ ", "color": "dark_aqua"}, {"text": f"Der Fischteich · Hilfe · {VERSION}", "color": "aqua", "bold": True},
             {"text": " ━━━━━", "color": "dark_aqua"}],
            ["", {"text": "━━━━━ ", "color": "dark_aqua"}, {"text": f"The Fishpond · Help · {VERSION}", "color": "aqua", "bold": True},
             {"text": " ━━━━━", "color": "dark_aqua"}])
    for de, en in eintraege:
        z += say(de, en)
    z += say({"text": "(Befehle anklicken zum Ausführen)", "color": "dark_gray", "italic": True},
             {"text": "(click a command to run it)", "color": "dark_gray", "italic": True})
    fn("hilfe", z)

    # ---------------- Sprache
    z = ["execute if score @s ft_lang matches 1 run tag @s add ft_war_en",
         "execute if entity @s[tag=ft_war_en] run scoreboard players set @s ft_lang 0",
         "execute if entity @s[tag=!ft_war_en] run scoreboard players set @s ft_lang 1",
         "tag @s remove ft_war_en"]
    z += say({"text": "Sprache: Deutsch ✔", "color": "green"}, {"text": "Language: English ✔", "color": "green"})
    z += say({"text": "(Statistik-Titel folgen der Spielsprache aus den Minecraft-Optionen)", "color": "dark_gray"},
             {"text": "(statistic titles follow your Minecraft language setting)", "color": "dark_gray"})
    fn("sprache", z)

    # ---------------- Seitenleiste pro Spieler
    z = ["execute if entity @s[team=st_aus] run tag @s add st_war_aus",
         "execute if entity @s[tag=st_war_aus] run team leave @s",
         "execute unless entity @s[tag=st_war_aus] run team join st_aus @s"]
    z += [f"execute if entity @s[tag=st_war_aus] run {l}" for l in say(
        {"text": "Statistik eingeblendet", "color": "green"}, {"text": "Sidebar shown", "color": "green"})]
    z += [f"execute unless entity @s[tag=st_war_aus] run {l}" for l in say(
        {"text": "Statistik ausgeblendet - mit /trigger statistik wieder an", "color": "gray"},
        {"text": "Sidebar hidden - /trigger stats to show it again", "color": "gray"})]
    z.append("tag @s remove st_war_aus")
    fn("statistik_umschalten", z)

    # ---------------- Spawn
    z = [f"execute if score @s ft_cd matches 1.. run {l}" for l in say(
        ["", {"text": "Bitte warte noch ", "color": "red"}, score("ft_cd", "yellow"), {"text": " Sekunden.", "color": "red"}],
        ["", {"text": "Please wait ", "color": "red"}, score("ft_cd", "yellow"), {"text": " more seconds.", "color": "red"}])]
    z += [f"execute unless score @s ft_cd matches 1.. unless data storage {NS}:spawn x run {l}" for l in say(
        {"text": "Der Spawn ist noch nicht eingerichtet. Ein Admin muss /function fischteich:admin/spawn_hier ausführen.", "color": "red"},
        {"text": "Spawn is not set yet. An admin has to run /function fischteich:admin/spawn_hier.", "color": "red"})]
    z += [f"execute unless score @s ft_cd matches 1.. if data storage {NS}:spawn x run function {NS}:spawn_los"]
    fn("spawn", z)
    z = [f"function {NS}:spawn_tp with storage {NS}:spawn",
         f"scoreboard players set @s ft_cd {SPAWN_ABKLINGZEIT}",
         "execute at @s run playsound minecraft:entity.enderman.teleport player @s ~ ~ ~ 0.6"]
    z += say({"text": "Willkommen am Spawn! ≈", "color": "aqua"}, {"text": "Welcome to spawn! ≈", "color": "aqua"})
    fn("spawn_los", z)
    F["spawn_tp"] = "$execute in $(dim) run tp @s $(x) $(y) $(z)\n"

    z = [f"execute store result storage {NS}:spawn x int 1 run data get entity @s Pos[0]",
         f"execute store result storage {NS}:spawn y int 1 run data get entity @s Pos[1]",
         f"execute store result storage {NS}:spawn z int 1 run data get entity @s Pos[2]",
         f"data modify storage {NS}:spawn dim set from entity @s Dimension",
         "setworldspawn ~ ~ ~",
         'tellraw @s {"text":"Spawn für /trigger spawn gesetzt (und Weltspawn).","color":"green"}']
    fn("admin/spawn_hier", z)

    # ---------------- Todeskoordinaten
    z = ["execute store result score @s ft_tx run data get entity @s LastDeathLocation.pos[0]",
         "execute store result score @s ft_ty run data get entity @s LastDeathLocation.pos[1]",
         "execute store result score @s ft_tz run data get entity @s LastDeathLocation.pos[2]",
         "tag @s remove ft_t_nether",
         "tag @s remove ft_t_end",
         'execute if data entity @s LastDeathLocation{dimension:"minecraft:the_nether"} run tag @s add ft_t_nether',
         'execute if data entity @s LastDeathLocation{dimension:"minecraft:the_end"} run tag @s add ft_t_end']
    koord = [score("ft_tx", "yellow"), {"text": " ", "color": "gray"}, score("ft_ty", "yellow"),
             {"text": " ", "color": "gray"}, score("ft_tz", "yellow")]
    for tag, de_dim, en_dim in [("tag=!ft_t_nether,tag=!ft_t_end", "Oberwelt", "Overworld"),
                                ("tag=ft_t_nether", "Nether", "Nether"), ("tag=ft_t_end", "End", "End")]:
        de = ["", {"text": "☠ Gestorben bei ", "color": "red"}] + koord + [{"text": f" ({de_dim})", "color": "gray"},
                                                                       {"text": " - dein Grab wartet dort.", "color": "red"}]
        en = ["", {"text": "☠ You died at ", "color": "red"}] + koord + [{"text": f" ({en_dim})", "color": "gray"},
                                                                     {"text": " - your grave is waiting there.", "color": "red"}]
        z += [f"execute if entity @s[{tag}] run {l}" for l in say(de, en)]
    z.append("scoreboard players set @s ft_tod 0")
    fn("tod", z)

    # ---------------- AFK
    z = ["execute store result score @s ft_px run data get entity @s Pos[0] 10",
         "execute store result score @s ft_pz run data get entity @s Pos[2] 10",
         "execute store result score @s ft_ry run data get entity @s Rotation[0] 10",
         "tag @s remove ft_still",
         "execute if score @s ft_px = @s ft_px0 if score @s ft_pz = @s ft_pz0 if score @s ft_ry = @s ft_ry0 run tag @s add ft_still",
         "execute if entity @s[tag=ft_still] run scoreboard players add @s ft_afk 5",
         "execute if entity @s[tag=!ft_still] run scoreboard players set @s ft_afk 0",
         "scoreboard players operation @s ft_px0 = @s ft_px",
         "scoreboard players operation @s ft_pz0 = @s ft_pz",
         "scoreboard players operation @s ft_ry0 = @s ft_ry",
         f"execute if score @s ft_afk matches {AFK_SEKUNDEN}.. unless entity @s[team=ft_afk] run function {NS}:afk_an",
         f"execute if score @s ft_afk matches ..{AFK_SEKUNDEN - 1} if entity @s[team=ft_afk] run function {NS}:afk_aus"]
    fn("afk_pruefen", z)
    z = ["execute if entity @s[team=st_aus] run tag @s add ft_afk_aus",
         "team join ft_afk @s"]
    z += alle(["", NAME, {"text": " ist jetzt AFK", "color": "gray"}], ["", NAME, {"text": " is now AFK", "color": "gray"}])
    fn("afk_an", z)
    z = ["team leave @s",
         "execute if entity @s[tag=ft_afk_aus] run team join st_aus @s",
         "tag @s remove ft_afk_aus"]
    z += alle(["", NAME, {"text": " ist wieder da", "color": "gray"}], ["", NAME, {"text": " is back", "color": "gray"}])
    fn("afk_aus", z)

    # ---------------- Meilensteine
    z = ["# Bereits erreichte Meilensteine still abhaken (z. B. nach dem Statistik-Import)"]
    for obj, stufen, _, _ in MEILENSTEINE:
        for t in stufen:
            z.append(f"execute if score @s {obj} matches {t}.. run tag @s add {ms_tag(obj, t)}")
    z.append("scoreboard players operation @s ft_msv = #msv ft_konst")
    fn("ms_init", z)
    z = []
    for obj, stufen, (dv, dn), (ev, en_) in MEILENSTEINE:
        for t in stufen:
            tag = ms_tag(obj, t)
            z.append(f"execute as @a[tag=!{tag},scores={{{obj}={t}..}}] run function {NS}:ms/{obj}_{t}")
            g = [f"tag @s add {tag}"]
            g += alle(["", {"text": "★ ", "color": "gold"}, NAME, {"text": f"{dv}{t}{dn}", "color": "gold"}],
                      ["", {"text": "★ ", "color": "gold"}, NAME, {"text": f"{ev}{t}{en_}", "color": "gold"}])
            g.append("execute as @a at @s run playsound minecraft:ui.toast.challenge_complete master @s ~ ~ ~ 0.4")
            fn(f"ms/{obj}_{t}", g)
    fn("ms_pruefen", z)

    # ---------------- Angel-Wettbewerb
    z = ["scoreboard players reset * ft_event",
         "scoreboard players set #angeln ft_konst 1",
         f"scoreboard players set #angeln_rest ft_konst {ANGELN_DAUER}",
         "scoreboard objectives setdisplay sidebar ft_event"]
    z += alle(["", {"text": "≈ ", "color": "aqua"}, {"text": "Der Angel-Wettbewerb hat begonnen!", "color": "aqua", "bold": True},
               {"text": " Wer in 7 Tagen die meisten Fische fängt, gewinnt. Stand: ", "color": "aqua"}, cmd("/trigger angeln", "/trigger angeln")],
              ["", {"text": "≈ ", "color": "aqua"}, {"text": "The fishing contest has started!", "color": "aqua", "bold": True},
               {"text": " Catch the most fish within 7 days to win. Status: ", "color": "aqua"}, cmd("/trigger fishing", "/trigger fishing")])
    z.append("execute as @a at @s run playsound minecraft:block.note_block.bell master @s ~ ~ ~ 0.6")
    fn("admin/angeln_start", z)

    fn("angeln_uhr", ["scoreboard players remove #angeln_rest ft_konst 5",
                      f"execute if score #angeln_rest ft_konst matches ..0 run function {NS}:admin/angeln_ende"])

    z = ["execute unless score #angeln ft_konst matches 1 run return 0",
         "scoreboard players set #angeln ft_konst 0",
         "scoreboard players set #max ft_konst 0",
         "scoreboard players operation #max ft_konst > * ft_event"]
    z += alle(["", {"text": "≈ ", "color": "aqua"}, {"text": "Der Angel-Wettbewerb ist vorbei!", "color": "aqua", "bold": True}],
              ["", {"text": "≈ ", "color": "aqua"}, {"text": "The fishing contest is over!", "color": "aqua", "bold": True}])
    sieger = "execute as @a if score #max ft_konst matches 1.. if score @s ft_event = #max ft_konst run "
    z += [sieger + l for l in alle(
        ["", {"text": "♛ ", "color": "gold"}, NAME, {"text": " gewinnt mit ", "color": "gold"}, score("ft_event", "yellow"),
         {"text": " Fischen!", "color": "gold"}],
        ["", {"text": "♛ ", "color": "gold"}, NAME, {"text": " wins with ", "color": "gold"}, score("ft_event", "yellow"),
         {"text": " fish!", "color": "gold"}])]
    z += alle({"text": "Die Endrangliste steht 2 Minuten lang rechts in der Seitenleiste.", "color": "gray"},
              {"text": "The final ranking stays in the sidebar for 2 minutes.", "color": "gray"})
    z += [f"schedule clear {NS}:wechsel",
          "scoreboard objectives setdisplay sidebar ft_event",
          f"schedule function {NS}:wechsel 2400t replace",
          "execute as @a at @s run playsound minecraft:ui.toast.challenge_complete master @s ~ ~ ~ 0.6"]
    fn("admin/angeln_ende", z)

    z = ["scoreboard players operation #h ft_konst = #angeln_rest ft_konst",
         "scoreboard players operation #h ft_konst /= #3600 ft_konst",
         "scoreboard players set #max ft_konst 0",
         "scoreboard players operation #max ft_konst > * ft_event",
         "scoreboard players add @s ft_event 0"]
    rest = {"score": {"name": "#h", "objective": "ft_konst"}, "color": "yellow"}
    best = {"score": {"name": "#max", "objective": "ft_konst"}, "color": "yellow"}
    z += [f"execute if score #angeln ft_konst matches 1 run {l}" for l in say(
        ["", {"text": "≈ Du: ", "color": "aqua"}, score("ft_event", "yellow"), {"text": " Fische · Bester: ", "color": "aqua"}, best,
         {"text": " · noch ca. ", "color": "aqua"}, rest, {"text": " Std.", "color": "aqua"}],
        ["", {"text": "≈ You: ", "color": "aqua"}, score("ft_event", "yellow"), {"text": " fish · Best: ", "color": "aqua"}, best,
         {"text": " · about ", "color": "aqua"}, rest, {"text": " h left", "color": "aqua"}])]
    z += [f"execute unless score #angeln ft_konst matches 1 run {l}" for l in say(
        {"text": "≈ Gerade läuft kein Angel-Wettbewerb.", "color": "gray"},
        {"text": "≈ There is no fishing contest running right now.", "color": "gray"})]
    fn("angeln_stand", z)

    # ---------------- Spieler-Handbuch als Minecraft-Buch
    # Hauptversion = eigenes Buch, Minor-Versionen haengen Seiten "Neu in x.y" an (siehe handbuch.py)
    def buch(b, sp):
        daten = {"title": b[sp]["titel"], "author": f"Der Fischteich {b['version']}", "pages": b[sp]["seiten"]}
        return f"minecraft:written_book[minecraft:written_book_content={j(daten)}]"

    aktuell = BUECHER[VERSION_MAJOR]
    z = [f"give {DE} {buch(aktuell, 'de')}", f"give {EN} {buch(aktuell, 'en')}",
         "scoreboard players operation @s ft_buchv = #version ft_konst"]
    z += say(["", {"text": f"Du hast das Spieler-Handbuch {VERSION} bekommen. ✔", "color": "green"}],
             ["", {"text": f"You received the player handbook {VERSION}. ✔", "color": "green"}])
    fn("buch_geben", z)

    # Neues Buch beim Beitreten, wenn sich die Version geaendert hat
    z = say(["", {"text": f"★ Neue Server-Version {VERSION}! ", "color": "gold"},
             {"text": "Dein Handbuch wurde aktualisiert – die Neuerungen stehen auf den letzten Seiten.", "color": "yellow"}],
            ["", {"text": f"★ New server version {VERSION}! ", "color": "gold"},
             {"text": "Your handbook was updated – the news are on the last pages.", "color": "yellow"}])
    z.append(f"function {NS}:buch_geben")
    fn("buch_neu", z)

    # Alte Buecher: /trigger buchversion set <Hauptversion>
    z = []
    for major, b in sorted(BUECHER.items()):
        z += [f"execute if score @s buchversion matches {major} run give {DE} {buch(b, 'de')}",
              f"execute if score @s buchversion matches {major} run give {EN} {buch(b, 'en')}"]
        z += [f"execute if score @s buchversion matches {major} run {l}" for l in say(
            {"text": f"Handbuch {b['version']} ✔", "color": "green"}, {"text": f"Handbook {b['version']} ✔", "color": "green"})]
        z.append(f"execute if score @s buchversion matches {major} run return 0")
    verf = ", ".join(str(m) for m in sorted(BUECHER))
    z += say({"text": f"Diese Buchversion gibt es nicht. Verfügbar: {verf} (z. B. /trigger buchversion set 1)", "color": "red"},
             {"text": f"This book version does not exist. Available: {verf} (e.g. /trigger bookversion set 1)", "color": "red"})
    fn("buch_alt", z)
    fn("buch_alt_en", ["scoreboard players operation @s buchversion = @s bookversion", f"function {NS}:buch_alt"])

    # ---------------- Events (z. B. Hauptplatz-Bau)
    ev = f"{NS}:event"
    pos = f"{NS}:event_pos"

    def evtext(feld, **stil):
        return dict({"storage": ev, "nbt": feld}, **stil)

    # fertiges Hauptplatz-Event
    fn("admin/event_hauptplatz", [f"data modify storage {ev} {k} set value {j(v)}" for k, v in HAUPTPLATZ.items()]
       + [f"function {NS}:event_start_intern"])
    # eigenes Event: /function fischteich:admin/event_start {titel:"...",text:"..."}
    F["admin/event_start"] = "\n".join([
        f'$data modify storage {ev} titel_de set value "$(titel)"',
        f'$data modify storage {ev} titel_en set value "$(titel)"',
        f'$data modify storage {ev} text_de set value "$(text)"',
        f'$data modify storage {ev} text_en set value "$(text)"',
        f'data modify storage {ev} unter_de set value "/trigger event"',
        f'data modify storage {ev} unter_en set value "/trigger event"',
        f"function {NS}:event_start_intern"]) + "\n"

    z = ["scoreboard players set #event ft_konst 1",
         "title @a times 10 80 20",
         f"title {ALLE_DE} title {j(evtext('titel_de', color='gold', bold=True))}",
         f"title {ALLE_EN} title {j(evtext('titel_en', color='gold', bold=True))}",
         f"title {ALLE_DE} subtitle {j(evtext('unter_de', color='yellow'))}",
         f"title {ALLE_EN} subtitle {j(evtext('unter_en', color='yellow'))}",
         "execute as @a at @s run playsound minecraft:event.raid.horn master @s ~ ~ ~ 0.5",
         f"execute as @a run function {NS}:event_info",
         f"schedule function {NS}:event_erinnerung {EVENT_ERINNERUNG_TICKS}t replace"]
    fn("event_start_intern", z)

    rahmen = {"text": "━━━━━━━━━━━━━━━━━━━━", "color": "gold"}
    treff_de = ["", {"text": " Treffpunkt: ", "color": "gray"}, evtext("x", color="yellow"), " ",
                evtext("y", color="yellow"), " ", evtext("z", color="yellow"), {"text": "  ", "color": "gray"},
                cmd("[hinbringen]", "/trigger event", "green")]
    treff_en = ["", {"text": " Meeting point: ", "color": "gray"}, evtext("x", color="yellow"), " ",
                evtext("y", color="yellow"), " ", evtext("z", color="yellow"), {"text": "  ", "color": "gray"},
                cmd("[take me there]", "/trigger event", "green")]
    for k in ["x", "y", "z"]:
        treff_de[treff_de.index(evtext(k, color="yellow"))] = {"storage": pos, "nbt": k, "color": "yellow"}
        treff_en[treff_en.index(evtext(k, color="yellow"))] = {"storage": pos, "nbt": k, "color": "yellow"}
    z = say(rahmen, rahmen)
    z += say(["", {"text": " ★ ", "color": "gold"}, evtext("titel_de", color="gold", bold=True)],
             ["", {"text": " ★ ", "color": "gold"}, evtext("titel_en", color="gold", bold=True)])
    z += say(["", " ", evtext("text_de", color="white")], ["", " ", evtext("text_en", color="white")])
    z += [f"execute if data storage {pos} x run {l}" for l in say(treff_de, treff_en)]
    z += say(rahmen, rahmen)
    fn("event_info", z)

    fn("event_erinnerung", [f"execute unless score #event ft_konst matches 1 run return 0",
                            f"execute as @a run function {NS}:event_info",
                            f"schedule function {NS}:event_erinnerung {EVENT_ERINNERUNG_TICKS}t replace"])

    fn("admin/event_hier", [
        f"execute store result storage {pos} x int 1 run data get entity @s Pos[0]",
        f"execute store result storage {pos} y int 1 run data get entity @s Pos[1]",
        f"execute store result storage {pos} z int 1 run data get entity @s Pos[2]",
        f"data modify storage {pos} dim set from entity @s Dimension",
        'tellraw @s {"text":"Event-Treffpunkt gesetzt. Spieler kommen mit /trigger event hierher.","color":"green"}'])

    z = [f"execute unless score #event ft_konst matches 1 run {l}" for l in say(
        {"text": "Gerade läuft kein Event.", "color": "gray"}, {"text": "There is no event right now.", "color": "gray"})]
    z.append(f"execute unless score #event ft_konst matches 1 run return 0")
    z += [f"execute unless data storage {pos} x run {l}" for l in say(
        {"text": "Der Treffpunkt ist noch nicht festgelegt.", "color": "gray"},
        {"text": "The meeting point has not been set yet.", "color": "gray"})]
    z.append(f"execute unless data storage {pos} x run return 0")
    z += [f"execute if score @s ft_cd matches 1.. run {l}" for l in say(
        ["", {"text": "Bitte warte noch ", "color": "red"}, score("ft_cd", "yellow"), {"text": " Sekunden.", "color": "red"}],
        ["", {"text": "Please wait ", "color": "red"}, score("ft_cd", "yellow"), {"text": " more seconds.", "color": "red"}])]
    z.append("execute if score @s ft_cd matches 1.. run return 0")
    z += [f"function {NS}:spawn_tp with storage {pos}",
          f"scoreboard players set @s ft_cd {SPAWN_ABKLINGZEIT}",
          "execute at @s run playsound minecraft:entity.enderman.teleport player @s ~ ~ ~ 0.6"]
    z += say(["", {"text": "★ Willkommen beim Event: ", "color": "gold"}, evtext("titel_de", color="yellow")],
             ["", {"text": "★ Welcome to the event: ", "color": "gold"}, evtext("titel_en", color="yellow")])
    fn("event_tp", z)

    z = ["execute unless score #event ft_konst matches 1 run return 0",
         "scoreboard players set #event ft_konst 0",
         f"schedule clear {NS}:event_erinnerung",
         "title @a times 10 80 20",
         f'title {ALLE_DE} title {{"text":"Danke!","color":"gold","bold":true}}',
         f'title {ALLE_EN} title {{"text":"Thank you!","color":"gold","bold":true}}',
         f"title {ALLE_DE} subtitle {j(evtext('titel_de', color='yellow'))}",
         f"title {ALLE_EN} subtitle {j(evtext('titel_en', color='yellow'))}",
         "execute as @a at @s run playsound minecraft:ui.toast.challenge_complete master @s ~ ~ ~ 0.6"]
    z += alle(["", {"text": "★ ", "color": "gold"}, evtext("titel_de", color="gold", bold=True),
               {"text": " ist vorbei. Danke an alle, die mitgemacht haben! ♥", "color": "gold"}],
              ["", {"text": "★ ", "color": "gold"}, evtext("titel_en", color="gold", bold=True),
               {"text": " is over. Thanks to everyone who joined in! ♥", "color": "gold"}])
    fn("admin/event_ende", z)

    # ---------------- Spielzeit mit Kommastelle (Tab-Liste und Seitenleiste)
    fn("zeit", ["scoreboard players operation @s zeit = @s spielzeit",
                "scoreboard players operation @s zeit /= #7200 ft_konst",
                "scoreboard players operation #h ft_konst = @s zeit",
                "scoreboard players operation #h ft_konst /= #10 ft_konst",
                "scoreboard players operation #z ft_konst = @s zeit",
                "scoreboard players operation #z ft_konst %= #10 ft_konst",
                f"execute store result storage {NS}:tmp h int 1 run scoreboard players get #h ft_konst",
                f"execute store result storage {NS}:tmp z int 1 run scoreboard players get #z ft_konst",
                f"function {NS}:zeit_anzeige with storage {NS}:tmp"])
    F["zeit_anzeige"] = ('$scoreboard players display numberformat @s zeit fixed '
                         '{"text":"$(h),$(z) h","color":"yellow"}\n')

    # ---------------- Bloecke abgebaut: alle 30 s ueber alle Blocksorten summieren
    fn("abbau", [f"execute as @a run function {NS}:abbau_summe",
                 f"schedule function {NS}:abbau 600t replace"])
    fn("abbau_summe", ["scoreboard players set @s st_abgebaut 0"] +
       [f"scoreboard players operation @s st_abgebaut += @s bm.{b}" for b in BLOECKE])

    # ---------------- Bloecke platziert: Fortschritt "placed_block" zaehlt jeden Block
    fn("platziert", ["scoreboard players add @s st_platziert 1",
                     f"advancement revoke @s only {NS}:platziert"])

    # ---------------- Admin: Seitenleiste anhalten/starten
    fn("admin/seitenleiste_stopp", [f"schedule clear {NS}:wechsel", 'tellraw @s {"text":"Seitenleiste angehalten.","color":"gray"}'])
    fn("admin/seitenleiste_start", [f"function {NS}:wechsel", 'tellraw @s {"text":"Seitenleiste wechselt wieder.","color":"green"}'])


def main():
    build_functions()
    files = {
        "pack.mcmeta": json.dumps({"pack": {
            "description": f"Der Fischteich {VERSION}: Statistiken, Hilfe, Handbuch, Events, Meilensteine",
            "pack_format": FORMAT, "min_format": FORMAT, "max_format": FORMAT}}, indent=2, ensure_ascii=False),
        "data/minecraft/tags/function/load.json": json.dumps({"values": [f"{NS}:load"]}, indent=2),
        f"data/{NS}/advancement/platziert.json": json.dumps({
            "criteria": {"block": {"trigger": "minecraft:placed_block"}},
            "rewards": {"function": f"{NS}:platziert"}}, indent=2),
    }
    for name, text in F.items():
        files[f"data/{NS}/function/{name}.mcfunction"] = text
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED) as z:
        for path, text in files.items():
            z.writestr(path, text.encode("utf-8"))
    for w in BUCH_WARNUNGEN:
        print("WARNUNG Handbuch:", w)
    if BUCH_WARNUNGEN and "--streng" in sys.argv:
        raise SystemExit("Abbruch: Handbuch-Seiten zu lang (siehe Warnungen oben)")
    print(f"fertig: {OUT} (Version {VERSION}, {len(F)} Funktionen, Buecher: {sorted(BUECHER)})")


if __name__ == "__main__":
    main()
