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
import sprachpruefung  # noqa: E402  (Deutsch + Englisch pruefen)

FORMAT = 121
NS = "fischteich"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "build", "Fischteich.zip")

# Version aus der Datei VERSION (z. B. "1.0"); Buecher aus dem Ordner handbuch/
VERSION_MAJOR, VERSION_MINOR = handbuch.version_lesen()
VERSION = f"{VERSION_MAJOR}.{VERSION_MINOR}"
# Ausgabe des Handbuchs innerhalb einer Version: hochzaehlen, wenn sich Handbuch-Texte aendern,
# ohne dass es eine neue Version gibt. Wer eine aeltere Ausgabe hat, bekommt beim Beitreten die neue.
# Bei einer neuen Version wieder auf 1 setzen.
BUCH_AUSGABE = 1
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
    # Kistentum gegen J-Hopper: Werte + Titel setzt die Statistik-Mod (Titel pro Spieler in seiner Sprache)
    ("st_glaube", ["Kistentum ⚔ J-Hopper"], "gold"),
]

# Seitenleiste: "EVENT" zeigt waehrend eines Angel-Wettbewerbs dessen Rangliste, sonst die Fische
SEITEN = ["kills", "tode", "zeit", "st_abgebaut", "st_diamanten", "EVENT", "PROJEKT", "st_km",
          "st_flugkm", "st_creeper", "st_spielerkills", "st_handel", "st_spruenge", "st_zuechten",
          "st_schaden", "st_debris", "EVENT", "st_verzaubert", "st_schlafen", "st_kuchen", "st_glaube"]

# Alle abbaubaren Bloecke (aus dem offiziellen 26.3-Register) fuer "Bloecke abgebaut"
BLOECKE = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "bloecke_26.3.json")))["bloecke"]

TRIGGER = ["hilfe", "help", "spawn", "statistik", "stats", "sprache", "language", "angeln", "fishing",
           "event", "buch", "book", "buchversion", "bookversion", "projekte", "projects",
           "unterm_namen", "belowname", "icons", "notizbuch", "notebook"]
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

DUMMIES = ["ft_lang", "ft_konst", "ft_cd", "ft_afk", "ft_msv", "ft_buchv", "ft_buchausg",
           "ft_px", "ft_pz", "ft_ry", "ft_px0", "ft_pz0", "ft_ry0", "ft_tx", "ft_ty", "ft_tz", "ft_rev", "ft_unter", "ft_unterwahl",
           "ft_tpsperre", "ft_tprest"]  # setzt die Schutz-Mod: ft_tpsperre 1 = gesperrt fuer alle, 2 = nur dieser Spieler; ft_tprest = seine Restminuten

# Server-Projekte (Hauptplatz, Bruecke ...): feste Plaetze 1..8
PROJEKTE = range(1, 9)
MITBAUER_MIN = 10            # ab so vielen gesetzten Bloecken zaehlt man als Mitbauer
EINWEIHUNG_SEKUNDEN = 60     # Countdown bis zur Einweihung

# Leiter: nach oben schauen = hochsteigen (Schwebe-Effekt, funktioniert ohne Client-Mod)
LEITER_BLICK = -45           # ab diesem Blickwinkel nach oben (-90 = senkrecht hoch)
LEITER_STAERKE = 4           # Schwebe-Stufe 4 = ca. 5 Bloecke pro Sekunde (normal klettern: 4)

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
        f"scoreboard players set #ausgabe ft_konst {BUCH_AUSGABE}",
        "scoreboard players set #km ft_konst 100000",
        "scoreboard players set #herz ft_konst 20",
        "scoreboard players set #stunde ft_konst 72000",
        "scoreboard players set #3600 ft_konst 3600",
        "scoreboard players set #100 ft_konst 100",
        "execute unless score #msv ft_konst matches 1.. run scoreboard players set #msv ft_konst 1",
        "execute unless score #angeln ft_konst matches 0.. run scoreboard players set #angeln ft_konst 0",
        "execute unless score #event ft_konst matches 0.. run scoreboard players set #event ft_konst 0",
        f"execute if score #event ft_konst matches 1 run schedule function {NS}:event_erinnerung {EVENT_ERINNERUNG_TICKS}t replace",
        "# Anzeigeplaetze",
        "scoreboard players set #7200 ft_konst 7200",
        "scoreboard players set #10 ft_konst 10",
        "scoreboard objectives setdisplay list zeit",
        "# Unter dem Namen: jeder sucht sich selbst aus, was dort steht (/trigger unterm_namen)",
        'scoreboard objectives modify ft_unter displayname ""',
        "scoreboard objectives setdisplay below_name ft_unter",
        "# Team fuer ausgeblendete Seitenleiste",
        "team add st_aus",
        "team modify st_aus color white",
        "scoreboard objectives setdisplay sidebar.team.white st_leer",
        "# Team fuer AFK-Spieler (grauer Name mit [AFK])",
        "team add ft_afk",
        "team modify ft_afk color gray",
        'team modify ft_afk suffix {"text":" [AFK]","color":"gray"}',
        "scoreboard objectives setdisplay sidebar.team.gray st_leer",
        "execute unless score #pj_seite ft_konst matches 0.. run scoreboard players set #pj_seite ft_konst 0",
    ]
    for n in PROJEKTE:
        z += [f"scoreboard objectives add pj{n} dummy", f"scoreboard objectives add pjd{n} dummy",
              f'bossbar add {NS}:p{n} ""', f"bossbar set {NS}:p{n} max 100",
              f"execute unless score #p{n} ft_konst matches 0.. run scoreboard players set #p{n} ft_konst 0",
              f"data modify storage {NS}:konst slots.n{n} set value 1b"]
    z += [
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
         f"execute as @a[scores={{help=1..}}] run scoreboard players operation @s hilfe = @s help",
         f"execute as @a[scores={{hilfe=1..}}] run function {NS}:hilfe",
         f"execute as @a[scores={{spawn=1..}}] run function {NS}:spawn",
         f"execute as @a[scores={{statistik=1..}}] run function {NS}:statistik_umschalten",
         f"execute as @a[scores={{sprache=1..}}] run function {NS}:sprache",
         f"execute as @a[scores={{language=1..}}] run function {NS}:sprache",
         f"execute as @a[scores={{stats=1..}}] run function {NS}:statistik_umschalten",
         f"execute as @a[scores={{angeln=1..}}] run function {NS}:angeln_stand",
         f"execute as @a[scores={{fishing=1..}}] run function {NS}:angeln_stand",
         f"execute as @a[scores={{icons=1..}}] run function {NS}:icons",
         f"execute as @a[scores={{notizbuch=1..}}] run function {NS}:notizbuch",
         f"execute as @a[scores={{notebook=1..}}] run function {NS}:notizbuch",
         f"execute as @a[scores={{event=1..}}] run function {NS}:event_tp",
         f"execute as @a[scores={{buch=1..}}] run function {NS}:buch_geben",
         f"execute as @a[scores={{book=1..}}] run function {NS}:buch_geben",
         f"execute as @a[scores={{buchversion=1..}}] run function {NS}:buch_alt",
         f"execute as @a[scores={{bookversion=1..}}] run function {NS}:buch_alt_en",
         f"execute as @a[scores={{projects=1..}}] run scoreboard players operation @s projekte = @s projects",
         f"execute as @a[scores={{projekte=1..}}] run function {NS}:projekte_trigger",
         f"function {NS}:projekte_takt",
         f"execute as @a[scores={{belowname=1..}}] run scoreboard players operation @s unterm_namen = @s belowname",
         f"execute as @a[scores={{unterm_namen=1..}}] run function {NS}:unter_wahl"]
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
          "# Server-Projekte: Schilder aktualisieren, Mitbauern danken",
          f"function {NS}:projekte_update",
          f"execute as @a run function {NS}:unter_setzen",
          "# Seitenleiste: grosse Zahlen kurz (K, M, G)",
          f"execute as @a run function {NS}:kurz_alle",
          f"schedule function {NS}:update 100t replace"]
    fn("update", z)

    # ---------------- Seitenleiste wechseln
    n = len(SEITEN)
    z = ["# Glaubenskrieg (Statistik-Mod setzt #krieg = 1): Seitenleiste zeigt den Kriegsstand, nicht wechseln",
         f"execute if score #krieg ft_konst matches 1 run return run schedule function {NS}:wechsel {WECHSEL_TICKS}t replace",
         "scoreboard players add #seite ft_konst 1",
         f"execute if score #seite ft_konst matches {n}.. run scoreboard players set #seite ft_konst 0"]
    for i, obj in enumerate(SEITEN):
        if obj == "PROJEKT":
            z.append(f"execute if score #seite ft_konst matches {i} if score #pj_seite ft_konst matches 1.. run function {NS}:p_seite")
            z.append(f"execute if score #seite ft_konst matches {i} unless score #pj_seite ft_konst matches 1.. run scoreboard objectives setdisplay sidebar st_platziert")
        elif obj == "EVENT":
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
    # Was ist neu in dieser Version? (Ueberschriften der Handbuch-Seiten "Neu in x.y")
    def neu_kurz(sp):
        datei = os.path.join(ROOT, "handbuch", "aenderungen", f"{VERSION}.{sp}.txt")
        if not os.path.exists(datei):
            return ""
        titel = [z[2:].strip() for z in open(datei, encoding="utf-8").read().splitlines() if z.startswith("# ")]
        return " · ".join(titel)

    ev, ps = f"{NS}:event", f"{NS}:projekt"
    rahmen = {"text": "━━━━━━━━━━━━━━━━━━━━━━━━━━", "color": "dark_aqua"}
    z = ["# Neu auf dem Server? (weniger als 30 Sekunden Spielzeit) -> alle begruessen"]
    z += [f"execute if entity @s[tag=!ft_da] unless score @s spielzeit matches 600.. run {l}" for l in alle(
        ["", {"text": "✦ ", "color": "gold"}, NAME, {"text": " ist zum ersten Mal am Fischteich - herzlich willkommen!", "color": "gold"}],
        ["", {"text": "✦ ", "color": "gold"}, NAME, {"text": " joined the Fishpond for the first time - welcome!", "color": "gold"}])]
    z.append("# Wer das Buch schon vor der Versionierung bekommen hat, hat Version 1.0")
    z.append("execute if entity @s[tag=ft_buch] unless score @s ft_buchv matches 1.. run scoreboard players set @s ft_buchv 100")
    z.append("# Neue Version fuer diesen Spieler? (merken, bevor das Buch die Nummer hochsetzt)")
    z.append("tag @s remove ft_neuversion")
    z.append("execute if score @s ft_buchv matches 1.. unless score @s ft_buchv = #version ft_konst run tag @s add ft_neuversion")
    z += say(rahmen, rahmen)
    z += say(willkommen_de, willkommen_en)
    # neue Version: was ist neu (nur beim ersten Beitreten nach dem Update)
    kurz_de, kurz_en = neu_kurz("de"), neu_kurz("en")
    z += [f"execute if entity @s[tag=ft_neuversion] run {l}" for l in say(
        ["", {"text": f" ★ Neu in {VERSION}: ", "color": "gold", "bold": True}, {"text": kurz_de, "color": "yellow"},
         {"text": " – steht hinten im Handbuch", "color": "gray"}],
        ["", {"text": f" ★ New in {VERSION}: ", "color": "gold", "bold": True}, {"text": kurz_en, "color": "yellow"},
         {"text": " – see the back of your handbook", "color": "gray"}])]
    # laufendes Event
    z += [f"execute if score #event ft_konst matches 1 run {l}" for l in say(
        ["", {"text": " ★ Event: ", "color": "gold"}, {"storage": ev, "nbt": "titel_de", "interpret": True, "color": "gold", "bold": True},
         {"text": "  ", "color": "gray"}, cmd("[hinbringen]", "/trigger event", "green")],
        ["", {"text": " ★ Event: ", "color": "gold"}, {"storage": ev, "nbt": "titel_en", "interpret": True, "color": "gold", "bold": True},
         {"text": "  ", "color": "gray"}, cmd("[take me there]", "/trigger event", "green")])]
    # Angel-Wettbewerb
    z += ["execute if score #angeln ft_konst matches 1 run scoreboard players operation #h ft_konst = #angeln_rest ft_konst",
          "execute if score #angeln ft_konst matches 1 run scoreboard players operation #h ft_konst /= #3600 ft_konst",
          "scoreboard players add @s ft_event 0"]
    rest = {"score": {"name": "#h", "objective": "ft_konst"}, "color": "yellow"}
    z += [f"execute if score #angeln ft_konst matches 1 run {l}" for l in say(
        ["", {"text": " ≈ Angel-Wettbewerb läuft: ", "color": "aqua"}, {"text": "du hast ", "color": "gray"}, score("ft_event", "yellow"),
         {"text": " Fische · noch ca. ", "color": "gray"}, rest, {"text": " Std.  ", "color": "gray"}, cmd("[Stand]", "/trigger angeln", "green")],
        ["", {"text": " ≈ Fishing contest running: ", "color": "aqua"}, {"text": "you have ", "color": "gray"}, score("ft_event", "yellow"),
         {"text": " fish · about ", "color": "gray"}, rest, {"text": " h left  ", "color": "gray"}, cmd("[status]", "/trigger fishing", "green")])]
    # Server-Projekte, die geplant oder im Bau sind
    for n in PROJEKTE:
        z += [f"execute if score #p{n} ft_konst matches 1..2 run {l}" for l in say(
            ["", {"text": " ⚒ Projekt: ", "color": "gold"}, {"storage": ps, "nbt": f"p{n}.name", "interpret": True, "color": "yellow", "bold": True},
             {"text": " · ", "color": "gray"}, {"score": {"name": f"#p{n}_proz", "objective": "ft_konst"}, "color": "white"},
             {"text": " % · Mitbauen zählt!  ", "color": "gray"}, cmd("[ansehen]", "/trigger projekte", "green")],
            ["", {"text": " ⚒ Project: ", "color": "gold"}, {"storage": ps, "nbt": f"p{n}.name", "interpret": True, "color": "yellow", "bold": True},
             {"text": " · ", "color": "gray"}, {"score": {"name": f"#p{n}_proz", "objective": "ft_konst"}, "color": "white"},
             {"text": " % · every block counts!  ", "color": "gray"}, cmd("[view]", "/trigger projects", "green")])]
    # Handbuch nur ergaenzt (gleiche Version): KEIN neues Buch, nur ein Hinweis
    z += [f"execute if entity @s[tag=!ft_neuversion] if score @s ft_buchv = #version ft_konst unless score @s ft_buchausg = #ausgabe ft_konst run {l}"
          for l in say(["", {"text": " ✎ Das Handbuch wurde ergänzt – neues Exemplar: ", "color": "gray"}, cmd("/trigger buch", "/trigger buch", "green")],
                       ["", {"text": " ✎ The handbook was extended – new copy: ", "color": "gray"}, cmd("/trigger book", "/trigger book", "green")])]
    z.append("execute if score @s ft_buchv = #version ft_konst run scoreboard players operation @s ft_buchausg = #ausgabe ft_konst")
    z += say(hinweis_de, hinweis_en)
    z += say(rahmen, rahmen)
    z.append("# Buch NUR fuer neue Spieler und bei einer neuen Version (1.1 -> 1.2), nie bei jedem Beitreten")
    z.append(f"execute unless score @s ft_buchv matches 1.. run function {NS}:buch_geben")
    z.append(f"execute if entity @s[tag=ft_neuversion] run function {NS}:buch_neu")
    z += ["tag @s remove ft_neuversion", "tag @s add ft_da", "scoreboard players set @s ft_join 0"]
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
        zeile("/trigger projekte", "Server-Projekte & Bauplätze (hinbringen, Bauliste)",
              "server projects & build sites (teleport, builder list)", befehl_en="/trigger projects"),
        zeile("/polydex search <Item>", "Rezepte suchen", "look up recipes", befehl_en="/polydex search <item>"),
        zeile("/polydex hover style polydex:bossbar", "Anzeige einschalten, was du anschaust (aus: polydex:disabled)",
              "show what you are looking at (off: polydex:disabled)"),
        zeile("/stats", "deine ganze Statistik mit Platz · /stats <Spieler>", "all your stats with rank · /stats <player>"),
        zeile("/top", "Ranglisten, mit ◀ ▶ durchblättern", "rankings, flip through with ◀ ▶"),
        zeile("/trigger unterm_namen", "aussuchen, was unter deinem Namen steht", "choose what is shown below your name",
              befehl_en="/trigger belowname"),
        zeile("/trigger statistik", "Seitenleiste ein-/ausblenden", "show/hide the sidebar", befehl_en="/trigger stats"),
        zeile("/trigger angeln", "Stand im Angel-Wettbewerb", "fishing contest status", befehl_en="/trigger fishing"),
        zeile("/trigger icons", "alle Chat-Icons wie :herz: zum Anklicken", "all chat icons like :heart: to click"),
        zeile("/umfrage", "Umfrage starten oder abstimmen · /umfrage hilfe", "start a poll or vote · /poll help", befehl_en="/poll"),
        zeile("/chatverlauf", "nachlesen, was im Chat stand (Seite 1 = das Neueste) · suche <Text> · datum <TT.MM.>",
              "read what was in the chat (page 1 = newest) · search <text> · date <DD.MM.>", befehl_en="/chathistory"),
        zeile("/glaubenskrieg", "Stand im Glaubenskrieg (Kistentum gegen J-Hopper) · ehrentafel",
              "holy war status (Chestianity vs J-Hopper) · honours", befehl_en="/holywar"),
        zeile("/trigger notizbuch", "das gemeinsame Notizbuch: alle schreiben in dasselbe Buch",
              "the shared notebook: everyone writes in the same book", befehl_en="/trigger notebook"),
        zeile("/trigger language", "Sprache auf Englisch stellen", "switch to German", befehl_en="/trigger sprache"),
    ]
    tipps = [
        zeile("Hinsetzen", "mit leerer Hand Rechtsklick auf Treppe, Stufe oder Teppich · aufstehen: ducken",
              "right-click stairs, slabs or carpet with an empty hand · stand up: sneak", False, befehl_en="Sit"),
        zeile("Leiter", "nach oben schauen = hochsteigen (auch Ranken), ducken = anhalten",
              "look up = climb (vines too), sneak = stop", False, befehl_en="Ladder"),
        zeile("Rechtsklick", "auf reife Pflanzen: ernten & nachpflanzen", "on ripe crops: harvest & replant", False,
              befehl_en="Right-click"),
        zeile("Tod", "Items liegen im Grab, Koordinaten kommen im Chat · /back bringt dich hin",
              "items stay in a grave, coordinates in chat · /back takes you there", False, befehl_en="Death"),
        zeile("Goldene Hacke", "Grundstück: 2 Ecken rechtsklicken · /flan help", "claim land: right-click 2 corners · /flan help", False,
              befehl_en="Golden hoe"),
        zeile("Laden", "4 Bretter + 1 Wolle + 1 Eisen → an eine Kiste setzen", "4 planks + 1 wool + 1 iron → place on a chest", False,
              befehl_en="Shop"),
        zeile("Bäume", "Laub fällt nach dem Fällen schnell von selbst ab", "leaves fall off quickly after chopping", False,
              befehl_en="Trees"),
        zeile("Bett", "20 % der Spieler müssen schlafen, dann ist die Nacht vorbei", "20 % of players must sleep to skip the night", False,
              befehl_en="Bed"),
        zeile("AFK", "nach 3 Min. ohne Bewegung wird dein Name grau [AFK] (nur Anzeige, kein Schutz!)",
              "after 3 min without moving your name turns gray [AFK] (display only, no protection!)", False),
        zeile("Chat", "**fett** schreiben · :herz: wird ❤ (alle: /trigger icons) · Kopf + ☠ in Todesnachrichten",
              "write **bold** · :heart: becomes ❤ (all: /trigger icons) · head + ☠ in death messages", False),
        zeile("", "Alle Befehle gehen auch auf Englisch: help, stats, fishing, book, projects, belowname, language, notebook",
              "All commands also work in German: hilfe, statistik, angeln, buch, projekte, unterm_namen, sprache, notizbuch", False),
    ]
    neu = [
        zeile("/trigger notizbuch", "das gemeinsame Notizbuch: was du hineinschreibst, sehen alle (nach ca. 1 s, auch in der "
              "Endertruhe). Signieren geht nicht.", "the shared notebook: whatever you write, everyone sees it (after about 1 s, "
              "in the ender chest too). It can't be signed.", befehl_en="/trigger notebook"),
        zeile("/trigger icons", "alle Chat-Icons: :herz: wird ❤, :stern: ★, :fisch: 🐟 – irgendwo im Satz",
              "all chat icons: :heart: becomes ❤, :star: ★, :fish: 🐟 – anywhere in a message, same names as in Discord"),
        zeile("Chat kopieren", "Klick auf eine Nachricht kopiert ihren Text, z. B. Koordinaten (einfügen mit STRG+V)",
              "click a message to copy its text, e.g. coordinates (paste with CTRL+V)", False, befehl_en="Copy chat"),
        zeile("Amboss", "Umbenennen kostet keine Level mehr – beim Reparieren zahlst du nur das Reparieren",
              "renaming costs no levels any more – when repairing you only pay for the repair", False, befehl_en="Anvil"),
        zeile("Bett", "die Nacht ist vorbei, wenn 20 % der Spieler schlafen", "the night ends when 20 % of the players sleep",
              False, befehl_en="Bed"),
        zeile("/chatverlauf", "alles nachlesen, was im Chat stand (Seite 1 = das Neueste, Knöpfe zum Blättern) – der Chat wird "
              "gespeichert, private Nachrichten (/msg) sehen nur Absender und Empfänger",
              "read everything that was in the chat (page 1 = newest, buttons to scroll) – the chat is saved, "
              "private messages (/msg) are only shown to sender and receiver", befehl_en="/chathistory"),
        zeile("/chatverlauf suche", "im ganzen Chat suchen · /chatverlauf datum 03.12. springt zu einem Tag",
              "search the whole chat · /chathistory date 03.12. jumps to a day", befehl_en="/chathistory search"),
        zeile("/glaubenskrieg", "Glaubenskrieg: Kistentum gegen J-Hopper – nur das andere Lager kann man angreifen, Kills geben Punkte; "
              "danach wird die Welt zurückgesetzt (Kriegs-Statistik, Chat und Notizbuch bleiben) · /glaubenskrieg ehrentafel",
              "holy war: Chestianity vs J-Hopper – you can only attack the other camp, kills give points; afterwards the world "
              "is reset (war stats, chat and notebook stay) · /holywar honours", befehl_en="/holywar"),
        zeile("Teleport", "/tpa, /tpahere, /home und /back zusammen 2× in 10 Minuten (Mod 5×, Admin 10×) – /spawn geht immer. "
              "Bei Events kann der Owner Teleports eine Zeit lang sperren (Enderperlen gehen)",
              "/tpa, /tpahere, /home and /back together 2× in 10 minutes (mod 5×, admin 10×) – /spawn always works. "
              "During events the owner can block teleports for a while (ender pearls work)", False),
        zeile("/umfrage", "Umfragen für alle: /umfrage neu Frage? | A | B – abstimmen per Klick, Stimme ändern geht, "
              "läuft 30 Min. (bis 72 Std., z. B. 20:30 oder 2h), auch anonym oder mit mehreren Antworten",
              "polls for everyone: /poll new Question? | A | B – vote by clicking, you can change your vote, runs 30 min "
              "(up to 72 h, e.g. 20:30 or 2h), also anonymous or with several answers", befehl_en="/poll"),
        zeile("Kistentum", "Kisten setzen = Kistentum, Trichter setzen = Zeugen J-Hoppers: dein Titel (vom Ablasszahler bis "
              "zum Papst) steht in /stats, /top glaube und der Seitenleiste",
              "placing chests = Chestianity, placing hoppers = Jehopper's Witnesses: your title (from Indulgence Payer "
              "to Pope) is shown in /stats, /top glaube and the sidebar", False, befehl_en="Chestianity"),
        zeile("Seitenleiste", "große Zahlen kurz (65,6 K · 1,25 M), auch für Spieler, die gerade offline sind",
              "big numbers short (65,6 K · 1,25 M), also for players who are offline", False, befehl_en="Sidebar"),
        zeile("", "Was in 1.1 neu war (Projekte, /stats, /top, Unterm Namen, Creeper-Heilung …) steht im Handbuch: /trigger buch",
              "What was new in 1.1 (projects, /stats, /top, below name, creeper healing …) is in the handbook: /trigger book", False),
    ]
    regeln = [
        zeile("Chat", "höchstens 5 Nachrichten in 10 Sekunden, dieselbe Nachricht erst nach 30 s wieder",
              "at most 5 messages in 10 seconds, the same message again only after 30 s", False),
        zeile("Befehle", "höchstens 10 in 10 Sekunden (auch angeklickte), /tpa nur alle 20 s · /stats und /top sind frei",
              "at most 10 in 10 seconds (clicked ones too), /tpa only every 20 s · /stats and /top are free", False,
              befehl_en="Commands"),
        zeile("Stumm", "wer trotzdem weiter spammt (5× gebremst in 1 Minute), ist 60 Sekunden stumm",
              "keep spamming (slowed down 5× in 1 minute) and you are muted for 60 seconds", False, befehl_en="Muted"),
        zeile("Teleport", "/tpa, /tpahere, /home, /back zusammen höchstens 2× in 10 Minuten (Mod 5×, Admin 10×), "
              "gezählt wird nur ein echter Teleport · /spawn ist frei · bei einer TP-Sperre (Event) geht gar kein Teleport",
              "/tpa, /tpahere, /home, /back together at most 2× in 10 minutes (mod 5×, admin 10×), only real teleports "
              "count · /spawn is free · during a TP block (event) no teleport works", False),
        zeile("Fair bleiben", "nichts von anderen abbauen oder aus fremden Kisten nehmen – der Server merkt sich, "
              "wer welchen Block verändert hat", "don't break other people's builds or take from their chests – the server "
              "remembers who changed which block", False, befehl_en="Be fair"),
    ]
    team = [
        (["", {"text": " [Mod] ", "color": "green", "bold": True}, {"text": "Moderator: hilft bei Fragen und Streit, "
          "kann stumm schalten und rauswerfen, leitet Events und Projekte, sieht nach, wer einen Block verändert hat",
          "color": "gray"}],
         ["", {"text": " [Mod] ", "color": "green", "bold": True}, {"text": "Moderator: helps with questions and quarrels, "
          "can mute and kick, runs events and projects, looks up who changed a block", "color": "gray"}]),
        (["", {"text": " [Admin] ", "color": "red", "bold": True}, {"text": "dazu: Freunde freischalten, sperren, "
          "Schäden zurückdrehen, Durchsagen, Tag/Wetter", "color": "gray"}],
         ["", {"text": " [Admin] ", "color": "red", "bold": True}, {"text": "also: add friends to the whitelist, ban, "
          "undo damage, announcements, day/weather", "color": "gray"}]),
        (["", {"text": " [Owner] ", "color": "gold", "bold": True}, {"text": "Besitzer des Servers: darf alles und vergibt die Rollen",
          "color": "gray"}],
         ["", {"text": " [Owner] ", "color": "gold", "bold": True}, {"text": "owner of the server: may do everything and gives out the roles",
          "color": "gray"}]),
        ({"text": " Etwas kaputt oder weg? Schreib jemandem aus dem Team – Schäden lassen sich meistens zurückdrehen.",
          "color": "yellow"},
         {"text": " Something broken or missing? Message someone from the team – damage can usually be undone.",
          "color": "yellow"}),
    ]

    seiten_de = ["Befehle", "Tipps", f"Neu in {VERSION}", "Regeln & Team"]
    seiten_en = ["Commands", "Tips", f"New in {VERSION}", "Rules & team"]

    def navi(aktiv):
        """Fusszeile mit allen Seiten, die aktuelle ist nicht anklickbar."""
        de, en = ["", {"text": "Seite: ", "color": "dark_gray"}], ["", {"text": "Page: ", "color": "dark_gray"}]
        for i, (sd, se) in enumerate(zip(seiten_de, seiten_en), start=1):
            if i == aktiv:
                de.append({"text": f"[{i} {sd}]", "color": "white", "bold": True})
                en.append({"text": f"[{i} {se}]", "color": "white", "bold": True})
            else:
                de.append(cmd(f"[{i} {sd}]", "/trigger hilfe" if i == 1 else f"/trigger hilfe set {i}", "green"))
                en.append(cmd(f"[{i} {se}]", "/trigger help" if i == 1 else f"/trigger help set {i}", "green"))
            de.append(" ")
            en.append(" ")
        return say(de, en)

    def titel(de, en):
        return say({"text": de, "color": "aqua", "bold": True}, {"text": en, "color": "aqua", "bold": True})

    z = say(["", {"text": "━━━━━ ", "color": "dark_aqua"}, {"text": f"Der Fischteich · Hilfe · {VERSION}", "color": "aqua", "bold": True},
             {"text": " ━━━━━", "color": "dark_aqua"}],
            ["", {"text": "━━━━━ ", "color": "dark_aqua"}, {"text": f"The Fishpond · Help · {VERSION}", "color": "aqua", "bold": True},
             {"text": " ━━━━━", "color": "dark_aqua"}])
    kopf = z
    z = kopf + [f"execute if score @s hilfe matches 2 run return run function {NS}:hilfe_tipps",
                f"execute if score @s hilfe matches 3 run return run function {NS}:hilfe_neu",
                f"execute if score @s hilfe matches 4.. run return run function {NS}:hilfe_regeln"]
    for de, en in eintraege:
        z += say(de, en)
    z += say({"text": "(Befehle anklicken)", "color": "dark_gray", "italic": True},
             {"text": "(click a command)", "color": "dark_gray", "italic": True})
    z += navi(1)
    fn("hilfe", z)

    z = titel("Tipps – ganz ohne Befehl", "Tips – no command needed")
    for de, en in tipps:
        z += say(de, en)
    z += navi(2)
    fn("hilfe_tipps", z)

    z = titel(f"Neu in {VERSION}", f"New in {VERSION}")
    for de, en in neu:
        z += say(de, en)
    z += navi(3)
    fn("hilfe_neu", z)

    z = titel("Regeln: Spam-Schutz und Teleport", "Rules: spam protection and teleport")
    for de, en in regeln:
        z += say(de, en)
    z += titel("Das Team (Titel im Chat und in der Tab-Liste)", "The team (title in chat and tab list)")
    for de, en in team:
        z += say(de, en)
    z += navi(4)
    fn("hilfe_regeln", z)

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
    # /trigger stats schaltet nur die Rangliste rechts um; viele meinen eigentlich /stats -> Hinweis zum Anklicken
    statistik_hinweis = say(["", {"text": "Deine ganze Statistik mit Platz: ", "color": "dark_gray"}, cmd("/stats", "/stats")],
                            ["", {"text": "All your stats with rank: ", "color": "dark_gray"}, cmd("/stats", "/stats")])
    # Wer gerade AFK ist (Team ft_afk), bleibt im AFK-Team; gemerkt wird die Wahl im Tag ft_afk_aus
    # (afk_aus setzt danach das richtige Team). Sonst gaebe es kurz danach ein zweites "ist jetzt AFK".
    z = ["execute if entity @s[team=ft_afk] run return run function fischteich:statistik_umschalten_afk",
         "execute if entity @s[team=st_aus] run tag @s add st_war_aus",
         "execute if entity @s[tag=st_war_aus] run team leave @s",
         "execute unless entity @s[tag=st_war_aus] run team join st_aus @s"]
    z += [f"execute if entity @s[tag=st_war_aus] run {l}" for l in say(
        {"text": "Statistik eingeblendet", "color": "green"}, {"text": "Sidebar shown", "color": "green"})]
    z += [f"execute unless entity @s[tag=st_war_aus] run {l}" for l in say(
        {"text": "Statistik ausgeblendet - mit /trigger statistik wieder an", "color": "gray"},
        {"text": "Sidebar hidden - /trigger stats to show it again", "color": "gray"})]
    z.append("tag @s remove st_war_aus")
    z += statistik_hinweis
    fn("statistik_umschalten", z)
    z = ["execute if entity @s[tag=ft_afk_aus] run tag @s add st_war_aus",
         "execute if entity @s[tag=st_war_aus] run tag @s remove ft_afk_aus",
         "execute unless entity @s[tag=st_war_aus] run tag @s add ft_afk_aus"]
    z += [f"execute if entity @s[tag=st_war_aus] run {l}" for l in say(
        {"text": "Statistik eingeblendet (sobald du dich bewegst)", "color": "green"},
        {"text": "Sidebar shown (as soon as you move)", "color": "green"})]
    z += [f"execute unless entity @s[tag=st_war_aus] run {l}" for l in say(
        {"text": "Statistik ausgeblendet - mit /trigger statistik wieder an", "color": "gray"},
        {"text": "Sidebar hidden - /trigger stats to show it again", "color": "gray"})]
    z.append("tag @s remove st_war_aus")
    z += statistik_hinweis
    fn("statistik_umschalten_afk", z)

    # ---------------- TP-Sperre (Schutz-Mod setzt ft_tpsperre, nur der Owner ist ausgenommen)
    rest = score("ft_tprest", "yellow")
    fn("tpsperre_meldung", [f"execute if score @s ft_tpsperre matches 1 run {l}" for l in say(
        ["", {"text": "Teleportieren ist gerade gesperrt (Event) – noch ", "color": "red"}, rest,
         {"text": " Min. Enderperlen gehen.", "color": "red"}],
        ["", {"text": "Teleporting is blocked right now (event) – ", "color": "red"}, rest,
         {"text": " min left. Ender pearls still work.", "color": "red"}])] +
       [f"execute if score @s ft_tpsperre matches 2 run {l}" for l in say(
        ["", {"text": "Teleportieren ist für dich gesperrt – noch ", "color": "red"}, rest,
         {"text": " Min. Enderperlen gehen.", "color": "red"}],
        ["", {"text": "Teleporting is blocked for you – ", "color": "red"}, rest,
         {"text": " min left. Ender pearls still work.", "color": "red"}])])
    tp_sperre = f"execute if score @s ft_tpsperre matches 1.. run return run function {NS}:tpsperre_meldung"

    # ---------------- Spawn
    z = [tp_sperre] + [f"execute if score @s ft_cd matches 1.. run {l}" for l in say(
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
    icons_bauen()
    notizbuch_bauen()

    # ---------------- Spieler-Handbuch als Minecraft-Buch
    # Hauptversion = eigenes Buch, Minor-Versionen haengen Seiten "Neu in x.y" an (siehe handbuch.py)
    def buch(b, sp):
        daten = {"title": b[sp]["titel"], "author": f"Der Fischteich {b['version']}", "pages": b[sp]["seiten"]}
        return f"minecraft:written_book[minecraft:written_book_content={j(daten)}]"

    aktuell = BUECHER[VERSION_MAJOR]
    z = [f"give {DE} {buch(aktuell, 'de')}", f"give {EN} {buch(aktuell, 'en')}",
         "scoreboard players operation @s ft_buchv = #version ft_konst",
         "scoreboard players operation @s ft_buchausg = #ausgabe ft_konst"]
    z += say(["", {"text": f"Du hast das Spieler-Handbuch {VERSION} bekommen. ✔", "color": "green"}],
             ["", {"text": f"You received the player handbook {VERSION}. ✔", "color": "green"}])
    fn("buch_geben", z)

    # Neues Buch beim Beitreten, wenn sich die Version geaendert hat (was neu ist, sagt die Begruessung)
    fn("buch_neu", [f"function {NS}:buch_geben"])

    # Gleiche Version, aber das Handbuch wurde ergaenzt (BUCH_AUSGABE)
    z = say(["", {"text": "★ Dein Handbuch wurde ergänzt! ", "color": "gold"},
             {"text": "Hier ist die neue Ausgabe.", "color": "yellow"}],
            ["", {"text": "★ Your handbook was extended! ", "color": "gold"},
             {"text": "Here is the new edition.", "color": "yellow"}])
    z.append(f"function {NS}:buch_geben")
    fn("buch_ergaenzt", z)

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
        return dict({"storage": ev, "nbt": feld, "interpret": True}, **stil)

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
    z.append(tp_sperre)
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

    projekte_bauen()
    unter_bauen()

    # ---------------- Leiter: nach oben schauen = hochsteigen (jeden Tick)
    sneak = '{type:"minecraft:entity_properties",entity:"this",predicate:{flags:{is_sneaking:true}}}'
    # wer schon schwebt (z. B. Shulker), bekommt nichts und verliert nichts
    schwebt = '{type:"minecraft:entity_properties",entity:"this",predicate:{effects:{"minecraft:levitation":{}}}}'
    # Effekt nur 1 Sekunde und jeden Tick erneuert: bleibt nie haengen, auch wenn etwas schiefgeht
    bed = f"x_rotation=-90..{LEITER_BLICK},gamemode=!spectator"
    fn("leiter", [
        f"execute as @a[tag=ft_leiter] at @s run function {NS}:leiter_pruefen",
        f"execute as @a[tag=!ft_leiter,{bed}] at @s if block ~ ~ ~ #{NS}:leiter "
        f"unless predicate {sneak} unless predicate {schwebt} run function {NS}:leiter_an"])
    fn("leiter_an", ["tag @s add ft_leiter",
                     f"effect give @s minecraft:levitation 1 {LEITER_STAERKE - 1} true"])
    fn("leiter_pruefen", [
        f"execute if entity @s[{bed}] if block ~ ~ ~ #{NS}:leiter unless predicate {sneak} "
        f"run return run effect give @s minecraft:levitation 1 {LEITER_STAERKE - 1} true",
        "effect clear @s minecraft:levitation",
        "tag @s remove ft_leiter"])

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

    # ---------------- Seitenleiste: grosse Zahlen kurz (950 · 8,21 K · 65,6 K · 187 K · 1,25 M · 2,1 G)
    # Wie /stats: 3 Stellen, gerundet. Feste Anzeige pro Spieler und Wert; bleibt gespeichert, auch offline.
    k = f"{NS}:kurz"
    kurz_objs = [o for o in SEITEN if o not in ("EVENT", "PROJEKT", "zeit", "st_glaube")]
    kurz_objs += ["st_fische", "st_platziert", "ft_event"] + [f"pj{n}" for n in PROJEKTE]
    kurz_objs = list(dict.fromkeys(kurz_objs))
    z = []
    for o in kurz_objs:
        z.append(f'execute if score @s {o} matches 1000.. run function {NS}:kurz {{o:"{o}"}}')
        z.append(f"execute if score @s {o} matches ..999 run scoreboard players display numberformat @s {o}")
    fn("kurz_alle", z)
    # Admin: alle kurzen Anzahlen entfernen (vor dem Zuruecksetzen auf ein altes Datapack ausfuehren)
    fn("admin/kurz_aus", [f"scoreboard players display numberformat * {o}" for o in kurz_objs] +
       ['tellraw @s {"text":"Kurze Zahlen in der Seitenleiste entfernt (bis zum naechsten Update in 5 s).","color":"gray"}'])
    F["kurz"] = "\n".join([
        "$scoreboard players operation #v ft_konst = @s $(o)",
        f'$data modify storage {k} o set value "$(o)"',
        f'data modify storage {k} sep set value ","', f'data modify storage {k} n set value ""',
        "# 999,5 K -> 1,00 M (statt 1000 K), 999,5 M -> 1,00 G",
        "execute if score #v ft_konst matches 999500..999999 run scoreboard players set #v ft_konst 1000000",
        "execute if score #v ft_konst matches 999500000..999999999 run scoreboard players set #v ft_konst 1000000000",
        "execute if score #v ft_konst matches ..999999 run scoreboard players set #q ft_konst 10",
        "execute if score #v ft_konst matches 1000000..999999999 run scoreboard players set #q ft_konst 10000",
        "execute if score #v ft_konst matches 1000000000.. run scoreboard players set #q ft_konst 10000000",
        f'execute if score #v ft_konst matches ..999999 run data modify storage {k} suf set value " K"',
        f'execute if score #v ft_konst matches 1000000..999999999 run data modify storage {k} suf set value " M"',
        f'execute if score #v ft_konst matches 1000000000.. run data modify storage {k} suf set value " G"',
        "# #n = Hundertstel der Einheit, gerundet",
        "scoreboard players operation #n ft_konst = #v ft_konst",
        "scoreboard players operation #n ft_konst /= #q ft_konst",
        "scoreboard players operation #r ft_konst = #v ft_konst",
        "scoreboard players operation #r ft_konst %= #q ft_konst",
        "scoreboard players operation #r ft_konst += #r ft_konst",
        "execute if score #r ft_konst >= #q ft_konst run scoreboard players add #n ft_konst 1",
        "# ab 100: ohne Komma, direkt aus #v gerundet: (#v + 50q) / 100q",
        "scoreboard players set #50 ft_konst 50", "scoreboard players set #5 ft_konst 5",
        f"execute if score #n ft_konst matches 10000.. run function {NS}:kurz_0",
        f"execute if score #n ft_konst matches 10000.. run return run function {NS}:kurz_zeigen with storage {k}",
        "# 10 bis 99,9: eine Stelle, direkt aus #v gerundet: (#v + 5q) / 10q",
        f"execute if score #n ft_konst matches 1000.. run function {NS}:kurz_1",
        f"execute if score #n ft_konst matches 1000.. run return run function {NS}:kurz_zeigen with storage {k}",
        "# 1 bis 9,99: zwei Stellen",
        "scoreboard players operation #a ft_konst = #n ft_konst",
        "scoreboard players operation #a ft_konst /= #100 ft_konst",
        "scoreboard players operation #b ft_konst = #n ft_konst",
        "scoreboard players operation #b ft_konst %= #100 ft_konst",
        f'execute if score #b ft_konst matches ..9 run data modify storage {k} n set value "0"',
        f"execute store result storage {k} a int 1 run scoreboard players get #a ft_konst",
        f"execute store result storage {k} b int 1 run scoreboard players get #b ft_konst",
        f"function {NS}:kurz_zeigen with storage {k}"]) + "\n"
    fn("kurz_0", ["scoreboard players operation #h ft_konst = #q ft_konst",
                  "scoreboard players operation #h ft_konst *= #50 ft_konst",
                  "scoreboard players operation #a ft_konst = #v ft_konst",
                  "scoreboard players operation #a ft_konst += #h ft_konst",
                  "scoreboard players operation #h ft_konst = #q ft_konst",
                  "scoreboard players operation #h ft_konst *= #100 ft_konst",
                  "scoreboard players operation #a ft_konst /= #h ft_konst",
                  f'data modify storage {k} sep set value ""', f'data modify storage {k} b set value ""',
                  f"execute store result storage {k} a int 1 run scoreboard players get #a ft_konst"])
    fn("kurz_1", ["scoreboard players operation #h ft_konst = #q ft_konst",
                  "scoreboard players operation #h ft_konst *= #5 ft_konst",
                  "scoreboard players operation #t ft_konst = #v ft_konst",
                  "scoreboard players operation #t ft_konst += #h ft_konst",
                  "scoreboard players operation #h ft_konst = #q ft_konst",
                  "scoreboard players operation #h ft_konst *= #10 ft_konst",
                  "scoreboard players operation #t ft_konst /= #h ft_konst",
                  "# 99,95 rundet auf 100 -> ohne Komma",
                  f"execute if score #t ft_konst matches 1000.. run return run function {NS}:kurz_0",
                  "scoreboard players operation #a ft_konst = #t ft_konst",
                  "scoreboard players operation #a ft_konst /= #10 ft_konst",
                  "scoreboard players operation #b ft_konst = #t ft_konst",
                  "scoreboard players operation #b ft_konst %= #10 ft_konst",
                  f"execute store result storage {k} a int 1 run scoreboard players get #a ft_konst",
                  f"execute store result storage {k} b int 1 run scoreboard players get #b ft_konst"])
    F["kurz_zeigen"] = ('$scoreboard players display numberformat @s $(o) fixed '
                        '{"text":"$(a)$(sep)$(n)$(b)$(suf)","color":"red"}\n')

    # ---------------- Bloecke abgebaut: alle 30 s ueber alle Blocksorten summieren
    fn("abbau", [f"execute as @a run function {NS}:abbau_summe",
                 f"schedule function {NS}:abbau 600t replace"])
    fn("abbau_summe", ["scoreboard players set @s st_abgebaut 0"] +
       [f"scoreboard players operation @s st_abgebaut += @s bm.{b}" for b in BLOECKE])

    # ---------------- Bloecke platziert: Fortschritt "placed_block" zaehlt jeden Block
    fn("platziert", ["scoreboard players add @s st_platziert 1"] +
       [f"execute if entity @s[tag=ft_p{n}] if score #p{n} ft_konst matches 1..2 run scoreboard players add @s pj{n} 1"
        for n in PROJEKTE] +
       [f"advancement revoke @s only {NS}:platziert"])

    # ---------------- Admin: Seitenleiste anhalten/starten
    fn("admin/seitenleiste_stopp", [f"schedule clear {NS}:wechsel", 'tellraw @s {"text":"Seitenleiste angehalten.","color":"gray"}'])
    fn("admin/seitenleiste_start", [f"function {NS}:wechsel", 'tellraw @s {"text":"Seitenleiste wechselt wieder.","color":"green"}'])


# ------------------------------------------------------------------ Server-Projekte
# Gemeinsame Bauplaetze (Hauptplatz, Bruecke ...). 8 feste Plaetze, Daten in storage fischteich:projekt p1..p8,
# Status in #p<n> ft_konst: 0 = frei, 1 = geplant, 2 = im Bau, 3 = fertig. Fortschritt in #p<n>_proz (0-100).

PS = f"{NS}:projekt"
# Status -> (Deutsch, Englisch, Textfarbe, Bossbar-Farbe)
P_STATUS = {1: ("Geplant", "Planned", "aqua", "blue"),
            2: ("Im Bau", "Under construction", "yellow", "yellow"),
            3: ("Fertig ✔", "Finished ✔", "green", "green")}


def makro(zeilen):
    """Zeilen mit $(...) werden zu Makro-Zeilen."""
    return [("$" + z) if "$(" in z and not z.startswith("$") else z for z in zeilen]


# ------------------------------------------------------------------ Wert unter dem Namen (pro Spieler waehlbar)
# Nummer fuer /trigger unterm_namen set N -> (Objective, Beschriftung als Text-Komponente, Farbe)
UNTER = {
    11: ("tode", {"translate": "stat.minecraft.deaths"}, "red"),
    12: ("kills", {"translate": "stat.minecraft.mob_kills"}, "gold"),
    13: ("zeit", {"translate": "stat.minecraft.play_time"}, "yellow"),
    14: ("st_abgebaut", {"translate": "stat_type.minecraft.mined"}, "gold"),
    15: ("st_platziert", {"translate": "subtitles.block.generic.place"}, "gold"),
    16: ("st_diamanten", {"translate": "item.minecraft.diamond"}, "aqua"),
    17: ("st_km", {"text": "km"}, "green"),
    18: ("st_fische", {"translate": "stat.minecraft.fish_caught"}, "aqua"),
    19: ("st_spielerkills", {"translate": "stat.minecraft.player_kills"}, "dark_purple"),
    20: (None, None, None),
}


# ---------------- /trigger icons: Chat-Icons aus der Styled-Chat-Config (server/config/styled-chat.json)
ICON_BESCHREIBUNG = {"item": ("[Item in der Hand]", "[item in your hand]"),
                     "pos": ("deine Koordinaten", "your coordinates")}
ICON_PRO_ZEILE = 6


def icon_text(wert):
    """'<red>❤</red>' -> Textteil mit Farbe; einfache Zeichen bleiben weiss."""
    import re
    m = re.fullmatch(r"<(\w+)>(.*)</\w+>", wert)
    return {"text": m.group(2), "color": m.group(1)} if m else {"text": wert, "color": "white"}


def icons_bauen():
    pfad = os.path.join(ROOT, "server", "config", "styled-chat.json")
    emo = json.load(open(pfad, encoding="utf-8"))["default"]["emoticons"]
    # deutscher Name -> englischer Name (= Name des Discord-Emojis), siehe datapack/icons_en.json
    namen = json.load(open(os.path.join(ROOT, "datapack", "icons_en.json"), encoding="utf-8"))
    de_en = namen["namen"]
    besonders = ["shrug", "table", "item", "pos"]
    for k in list(de_en) + list(de_en.values()) + besonders + namen["nur_englisch"]:
        if k not in emo:
            raise SystemExit(f"Abbruch: Icon :{k}: steht in icons_en.json, aber nicht in styled-chat.json")
    liste_de = [(k, emo[k]) for k in besonders + list(de_en)]
    liste_en = [(k, emo[k]) for k in besonders + list(de_en.values()) + namen["nur_englisch"]]

    def teil(k, v, sprache):
        name = f":{k}:"
        if k in ICON_BESCHREIBUNG:
            zeichen = {"text": ICON_BESCHREIBUNG[k][sprache], "color": "gray", "italic": True}
        else:
            zeichen = icon_text(v)
        hover = ("Klicken: in den Chat schreiben · Shift+Klick: anhängen" if sprache == 0
                 else "Click: write into chat · Shift+click: append")
        if sprache == 0 and k in de_en:
            hover += f"\nEnglisch und in Discord: :{de_en[k]}:"
        elif sprache == 1 and k not in besonders:
            hover += "\nSame name in Discord"
        return {"text": "", "extra": [zeichen, {"text": f" {name}", "color": "gray"}, {"text": "   "}],
                "insertion": name + " ",
                "click_event": {"action": "suggest_command", "command": name + " "},
                "hover_event": {"action": "show_text", "value": {"text": hover, "color": "gray"}}}

    z = say(["", {"text": "━━━━━ ", "color": "dark_aqua"}, {"text": "Chat-Icons", "color": "aqua", "bold": True},
             {"text": " ━━━━━", "color": "dark_aqua"}],
            ["", {"text": "━━━━━ ", "color": "dark_aqua"}, {"text": "Chat icons", "color": "aqua", "bold": True},
             {"text": " ━━━━━", "color": "dark_aqua"}])
    z += say({"text": "Irgendwo in die Nachricht schreiben, mit Doppelpunkten:", "color": "yellow"},
             {"text": "Write anywhere in your message, with colons:", "color": "yellow"})
    # Deutsche sehen die deutschen Namen, Englische die englischen (= Discord-Namen); :item:, :pos: usw. vorne
    for i in range(0, max(len(liste_de), len(liste_en)), ICON_PRO_ZEILE):
        z += say(["", *[teil(k, v, 0) for k, v in liste_de[i:i + ICON_PRO_ZEILE]]],
                 ["", *[teil(k, v, 1) for k, v in liste_en[i:i + ICON_PRO_ZEILE]]])
    z += say({"text": "Englische Namen gehen auch (wie in Discord: :heart: :star: :fire: …) · Maus drauf zeigt sie · "
                      "\":\" tippen + TAB zeigt Vorschläge", "color": "dark_gray", "italic": True},
             {"text": "Same names as in Discord · plus all other emoji names (:smile: :rocket: …) · "
                      "type \":\" + TAB for suggestions", "color": "dark_gray", "italic": True})
    z += ["scoreboard players set @s icons 0"]
    fn("icons", z)


# ---------------- /trigger notizbuch: gemeinsames Buch (Inhalt haelt die Mod fischteich-schutz gleich)
NOTIZBUCH_ITEM = ("minecraft:writable_book[custom_data={fischteich_notizbuch:1b},enchantment_glint_override=true,"
                  "item_name={text:\"Notizbuch des Fischteichs\",color:\"aqua\"},"
                  "lore=[{text:\"Alle schreiben in dasselbe Buch\",color:\"gray\",italic:false},"
                  "{text:\"Everyone writes in the same book\",color:\"dark_gray\",italic:false}]]")


def notizbuch_bauen():
    hat = "items entity @s container.* minecraft:writable_book[custom_data~{fischteich_notizbuch:1b}]"
    z = [f"execute if {hat} run return run function {NS}:notizbuch_schon",
         f"give @s {NOTIZBUCH_ITEM}"]
    z += say(["", {"text": "📖 ", "color": "aqua"}, {"text": "Das Notizbuch des Fischteichs! ", "color": "aqua"},
              {"text": "Was du hineinschreibst, sehen alle (nach dem Schließen, in ca. 1 s). Signieren geht nicht.",
               "color": "gray"}],
             ["", {"text": "📖 ", "color": "aqua"}, {"text": "The Fishpond notebook! ", "color": "aqua"},
              {"text": "Whatever you write, everyone sees it (after closing, in about 1 s). It can't be signed.",
               "color": "gray"}])
    z.append("scoreboard players set @s notizbuch 0")
    z.append("scoreboard players set @s notebook 0")
    fn("notizbuch", z)
    z = say({"text": "Du hast das Notizbuch schon im Inventar.", "color": "gray"},
            {"text": "You already have the notebook in your inventory.", "color": "gray"})
    z.append("scoreboard players set @s notizbuch 0")
    z.append("scoreboard players set @s notebook 0")
    fn("notizbuch_schon", z)


def unter_bauen():
    t = f"{NS}:unter"
    # Auswahl-Menue (/trigger unterm_namen) und Wahl (/trigger unterm_namen set 11..20)
    z = [f"execute if score @s unterm_namen matches {n} run scoreboard players set @s ft_unterwahl {n}" for n in UNTER]
    z += [f"execute if score @s unterm_namen matches 11.. run {l}" for l in say(
        {"text": "✔ Unter deinem Namen steht jetzt deine Auswahl (alle sehen es).", "color": "green"},
        {"text": "✔ Your choice is now shown below your name (everyone sees it).", "color": "green"})]
    z += [f"execute if score @s unterm_namen matches 11.. run function {NS}:unter_setzen",
          "execute if score @s unterm_namen matches 11.. run return 0"]
    z += say(["", {"text": "━━━ Was steht unter deinem Namen? ━━━", "color": "aqua", "bold": True}],
             ["", {"text": "━━━ What is shown below your name? ━━━", "color": "aqua", "bold": True}])
    knoepfe_de, knoepfe_en = [""], [""]
    for n, (obj, label, farbe) in UNTER.items():
        for liste, txt, befehl in [(knoepfe_de, label or {"text": "nichts"}, f"/trigger unterm_namen set {n}"),
                                   (knoepfe_en, label or {"text": "nothing"}, f"/trigger belowname set {n}")]:
            liste.append({"text": "", "color": farbe or "gray",
                          "click_event": {"action": "run_command", "command": befehl},
                          "hover_event": {"action": "show_text", "value": befehl},
                          "extra": ["[", txt, "]"]})
            liste.append(" ")
    z += say(knoepfe_de, knoepfe_en)
    fn("unter_wahl", z)

    # alle 5 s: Wert ausrechnen und als feste Anzeige an die eigene Zeile haengen
    z = ["scoreboard players set @s ft_unter 0",
         "execute unless score @s ft_unterwahl matches 11.. run scoreboard players set @s ft_unterwahl 11",
         f'data modify storage {t} sep set value ""', f'data modify storage {t} n set value ""',
         f'data modify storage {t} b set value ""', f'data modify storage {t} suf set value ""']
    for n, (obj, label, farbe) in UNTER.items():
        wenn = f"execute if score @s ft_unterwahl matches {n} run "
        if obj is None:
            z.append(wenn + 'return run scoreboard players display numberformat @s ft_unter fixed ""')
            continue
        z += [wenn + f"scoreboard players operation #v ft_konst = @s {obj}",
              wenn + f'data modify storage {t} farbe set value "{farbe}"',
              wenn + f"data modify storage {t} label set value {json.dumps(json.dumps(label))}"]
        if obj == "zeit":
            z.append(wenn + f"return run function {NS}:unter_stunden")
    z.append(f"function {NS}:unter_zahl")
    fn("unter_setzen", z)

    # Zeit in Zehntelstunden -> "12,3 h"
    fn("unter_stunden", ["scoreboard players operation #a ft_konst = #v ft_konst",
                         "scoreboard players operation #a ft_konst /= #10 ft_konst",
                         "scoreboard players operation #b ft_konst = #v ft_konst",
                         "scoreboard players operation #b ft_konst %= #10 ft_konst",
                         f'data modify storage {t} sep set value ","', f'data modify storage {t} suf set value " h"',
                         f"execute store result storage {t} a int 1 run scoreboard players get #a ft_konst",
                         f"execute store result storage {t} b int 1 run scoreboard players get #b ft_konst",
                         f"function {NS}:unter_anzeige with storage {t}"])
    # Zahl -> 950 · 8,21 K · 1,25 M
    fn("unter_zahl", [
        f"execute store result storage {t} a int 1 run scoreboard players get #v ft_konst",
        f"execute if score #v ft_konst matches ..999 run return run function {NS}:unter_anzeige with storage {t}",
        "execute if score #v ft_konst matches 1000000.. run scoreboard players set #teiler ft_konst 1000000",
        "execute if score #v ft_konst matches ..999999 run scoreboard players set #teiler ft_konst 1000",
        "scoreboard players operation #a ft_konst = #v ft_konst",
        "scoreboard players operation #a ft_konst /= #teiler ft_konst",
        "scoreboard players operation #b ft_konst = #v ft_konst",
        "scoreboard players operation #b ft_konst %= #teiler ft_konst",
        "scoreboard players operation #teiler ft_konst /= #100 ft_konst",
        "scoreboard players operation #b ft_konst /= #teiler ft_konst",
        f'data modify storage {t} sep set value ","',
        f'execute if score #v ft_konst matches 1000000.. run data modify storage {t} suf set value " M"',
        f'execute if score #v ft_konst matches ..999999 run data modify storage {t} suf set value " K"',
        f'execute if score #b ft_konst matches ..9 run data modify storage {t} n set value "0"',
        f"execute store result storage {t} a int 1 run scoreboard players get #a ft_konst",
        f"execute store result storage {t} b int 1 run scoreboard players get #b ft_konst",
        f"function {NS}:unter_anzeige with storage {t}"])
    F["unter_anzeige"] = ('$scoreboard players display numberformat @s ft_unter fixed '
                          '["",{"text":"$(a)$(sep)$(n)$(b)$(suf) ","color":"$(farbe)"},'
                          '{"text":"","color":"gray","extra":[$(label)]}]\n')


def projekte_bauen():
    pname = lambda feld, **stil: dict({"storage": PS, "nbt": feld, "interpret": True}, **stil)  # noqa: E731
    rot = lambda de: {"text": de, "color": "red"}  # noqa: E731
    chk = [f'$execute unless data storage {NS}:konst slots.n$(nr) run return run tellraw @s '
           + j(rot("Projekt-Nummer muss 1 bis 8 sein, z. B. {nr:1}"))]
    gibts = [f'$execute unless score #p$(nr) ft_konst matches 1.. run return run tellraw @s '
             + j(rot("Auf diesem Platz gibt es kein Projekt. Übersicht: /trigger projekte"))]
    ecken = [f"execute unless score #e1x ft_konst matches -2147483648.. run return run tellraw @s "
             + j(rot("Erst Ecke 1 setzen: /function fischteich:admin/projekt_ecke1")),
             f"execute unless score #e2x ft_konst matches -2147483648.. run return run tellraw @s "
             + j(rot("Erst Ecke 2 setzen: /function fischteich:admin/projekt_ecke2"))]

    # ---- Ecken der Baufläche
    for e in (1, 2):
        weiter = ("Jetzt zur gegenüberliegenden Ecke gehen: ", "/function fischteich:admin/projekt_ecke2") if e == 1 else \
                 ("Jetzt Projekt anlegen: ", '/function fischteich:admin/projekt_neu {nr:1,name:"Der Hauptplatz"}')
        fn(f"admin/projekt_ecke{e}", [
            f"execute store result score #e{e}x ft_konst run data get entity @s Pos[0]",
            f"execute store result score #e{e}z ft_konst run data get entity @s Pos[2]",
            f"data modify storage {NS}:tmp ecke_dim set from entity @s Dimension",
            "tellraw @s " + j(["", {"text": f"Ecke {e} gesetzt: ", "color": "green"},
                               {"score": {"name": f"#e{e}x", "objective": "ft_konst"}, "color": "yellow"}, " ",
                               {"score": {"name": f"#e{e}z", "objective": "ft_konst"}, "color": "yellow"}]),
            "tellraw @s " + j(["", {"text": weiter[0], "color": "gray"},
                               {"text": weiter[1], "color": "gold",
                                "click_event": {"action": "suggest_command", "command": weiter[1]}}])])

    F["p_flaeche_setzen"] = "\n".join(makro([
        "scoreboard players operation #x1 ft_konst = #e1x ft_konst",
        "scoreboard players operation #x1 ft_konst < #e2x ft_konst",
        "scoreboard players operation #dx ft_konst = #e1x ft_konst",
        "scoreboard players operation #dx ft_konst > #e2x ft_konst",
        "scoreboard players operation #dx ft_konst -= #x1 ft_konst",
        "scoreboard players operation #z1 ft_konst = #e1z ft_konst",
        "scoreboard players operation #z1 ft_konst < #e2z ft_konst",
        "scoreboard players operation #dz ft_konst = #e1z ft_konst",
        "scoreboard players operation #dz ft_konst > #e2z ft_konst",
        "scoreboard players operation #dz ft_konst -= #z1 ft_konst",
        f"execute store result storage {PS} p$(nr).x1 int 1 run scoreboard players get #x1 ft_konst",
        f"execute store result storage {PS} p$(nr).z1 int 1 run scoreboard players get #z1 ft_konst",
        f"execute store result storage {PS} p$(nr).dx int 1 run scoreboard players get #dx ft_konst",
        f"execute store result storage {PS} p$(nr).dz int 1 run scoreboard players get #dz ft_konst",
        f"data modify storage {PS} p$(nr).dim set from storage {NS}:tmp ecke_dim",
        "scoreboard players reset #e1x ft_konst", "scoreboard players reset #e1z ft_konst",
        "scoreboard players reset #e2x ft_konst", "scoreboard players reset #e2z ft_konst"])) + "\n"

    treff = [f"execute store result storage {PS} p$(nr).x int 1 run data get entity @s Pos[0]",
             f"execute store result storage {PS} p$(nr).y int 1 run data get entity @s Pos[1]",
             f"execute store result storage {PS} p$(nr).z int 1 run data get entity @s Pos[2]",
             f"data modify storage {PS} p$(nr).tdim set from entity @s Dimension"]

    # ---- Projekt anlegen
    z = chk + [f'$execute if score #p$(nr) ft_konst matches 1.. run return run tellraw @s '
               + j(rot("Platz $(nr) ist schon belegt. Fläche ändern: admin/projekt_flaeche · "
                       "Löschen: admin/projekt_loeschen · Übersicht: /trigger projekte"))]
    z += ecken
    z += makro([f'data modify storage {PS} p$(nr) set value {{nr:$(nr),name:"$(name)",proz:0}}',
                f"function {NS}:p_flaeche_setzen {{nr:$(nr)}}"] + treff + [
        "scoreboard players reset * pj$(nr)", "scoreboard players reset * pjd$(nr)",
        'scoreboard objectives modify pj$(nr) displayname {"text":"⚒ $(name)","color":"gold","bold":true}',
        "scoreboard players set #p$(nr) ft_konst 2", "scoreboard players set #p$(nr)_proz ft_konst 0",
        "scoreboard players set #pj_seite ft_konst $(nr)",
        f"function {NS}:p_anzeige$(nr)"])
    z += makro(alle(["", {"text": "⚒ Neues Server-Projekt: ", "color": "gold"}, pname("p$(nr).name", color="yellow", bold=True),
                     {"text": "! Jeder kann mitbauen – ", "color": "gold"}, cmd("/trigger projekte", "/trigger projekte")],
                    ["", {"text": "⚒ New server project: ", "color": "gold"}, pname("p$(nr).name", color="yellow", bold=True),
                     {"text": "! Everyone can help build – ", "color": "gold"}, cmd("/trigger projects", "/trigger projects")]))
    z += ["execute as @a at @s run playsound minecraft:block.note_block.bell master @s ~ ~ ~ 0.6",
          "tellraw @s " + j(["", {"text": "Projekt angelegt. Dein Standort ist der Treffpunkt. Schild aufstellen: ", "color": "green"},
                             {"text": "admin/projekt_schild", "color": "gold", "click_event": {
                                 "action": "suggest_command", "command": "/function fischteich:admin/projekt_schild {nr:"}}])]
    F["admin/projekt_neu"] = "\n".join(z) + "\n"

    F["admin/projekt_flaeche"] = "\n".join(chk + gibts + ecken + makro([
        f"function {NS}:p_flaeche_setzen {{nr:$(nr)}}",
        'tellraw @s {"text":"Baufläche geändert (Bauliste bleibt erhalten).","color":"green"}'])) + "\n"
    F["admin/projekt_treffpunkt"] = "\n".join(chk + gibts + makro(treff) + [
        'tellraw @s {"text":"Treffpunkt gesetzt - /trigger projekte bringt Spieler hierher.","color":"green"}']) + "\n"

    # ---- Status und Fortschritt
    for st, name in [(1, "geplant"), (2, "bau")]:
        F[f"admin/projekt_{name}"] = "\n".join(chk + gibts + makro([
            f"scoreboard players set #p$(nr) ft_konst {st}", f"function {NS}:p_anzeige$(nr)",
            f'tellraw @s {{"text":"Status: {P_STATUS[st][0]}","color":"green"}}'])) + "\n"
    F["admin/projekt_fertig"] = "\n".join(chk + gibts + makro([f"function {NS}:p_fertig {{nr:$(nr)}}"])) + "\n"
    z = chk + gibts + makro(["scoreboard players set #p$(nr)_proz ft_konst $(prozent)",
                             f"execute if score #p$(nr)_proz ft_konst matches 101.. run scoreboard players set #p$(nr)_proz ft_konst 100",
                             f"function {NS}:p_anzeige$(nr)"])
    proz = {"score": {"name": "#p$(nr)_proz", "objective": "ft_konst"}, "color": "yellow", "bold": True}
    z += makro(alle(["", {"text": "⚒ ", "color": "gold"}, pname("p$(nr).name", color="gold", bold=True),
                     {"text": " ist zu ", "color": "gold"}, proz, {"text": " % fertig!", "color": "gold"}],
                    ["", {"text": "⚒ ", "color": "gold"}, pname("p$(nr).name", color="gold", bold=True),
                     {"text": " is ", "color": "gold"}, proz, {"text": " % finished!", "color": "gold"}]))
    F["admin/projekt_fortschritt"] = "\n".join(z) + "\n"

    F["admin/projekt_loeschen"] = "\n".join(chk + gibts + makro([
        "scoreboard players set #p$(nr) ft_konst 0", f"bossbar set {NS}:p$(nr) players",
        f"data remove storage {PS} p$(nr)",
        "execute if score #pj_seite ft_konst matches $(nr) run scoreboard players set #pj_seite ft_konst 0",
        "kill @e[type=text_display,tag=ft_pschild$(nr)]",
        'tellraw @s {"text":"Projekt gelöscht (weit entfernte Schilder verschwinden, sobald jemand vorbeikommt).","color":"gray"}'])) + "\n"
    F["admin/projekt_rangliste"] = "\n".join(makro([
        "scoreboard players set #pj_seite ft_konst $(nr)",
        'tellraw @s {"text":"Bauliste in der Seitenleiste: Projekt $(nr) (0 = aus).","color":"green"}'])) + "\n"

    # ---- schwebendes Schild
    F["admin/projekt_schild"] = "\n".join(chk + gibts + makro([
        "kill @e[type=text_display,tag=ft_pschild$(nr),distance=..300]",
        'summon text_display ~ ~1.5 ~ {Tags:["ft_pschild","ft_pschild$(nr)"],billboard:"vertical",alignment:"center",'
        'shadow:1b,background:1073741824,line_width:300,transformation:{scale:[2f,2f,2f],translation:[0f,0f,0f],'
        'left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]},text:"..."}',
        f"execute as @e[type=text_display,tag=ft_pschild$(nr),distance=..3] run function {NS}:p_schildtext with storage {PS} p$(nr)",
        'tellraw @s {"text":"Schild aufgestellt. Alte Schilder dieses Projekts im Umkreis von 300 Blöcken wurden entfernt.","color":"green"}'])) + "\n"
    F["p_schildtext"] = "\n".join(makro([
        'data modify entity @s text set value {text:"",extra:[{text:"⚒ $(name)\\n",color:"gold",bold:true},'
        '{text:"$(st)",color:"$(farbe)"},{text:" · $(proz) %\\n",color:"white"},'
        '{text:"/trigger projekte",color:"gray",italic:true}]}',
        "scoreboard players operation @s ft_rev = #p$(nr)_rev ft_konst"])) + "\n"

    # ---- je Projektplatz: Anzeige, Betreten, Dank, Zeile, Teleport
    for n in PROJEKTE:
        z = [f"execute store result storage {PS} p{n}.proz int 1 run scoreboard players get #p{n}_proz ft_konst"]
        for st, (de, en, farbe, bfarbe) in P_STATUS.items():
            wenn = f"execute if score #p{n} ft_konst matches {st} run "
            z += [wenn + f'data modify storage {PS} p{n}.st set value "{de} · {en}"',
                  wenn + f'data modify storage {PS} p{n}.farbe set value "{farbe}"',
                  wenn + f"bossbar set {NS}:p{n} color {bfarbe}",
                  wenn + f"bossbar set {NS}:p{n} name " + j(
                      ["", {"text": "⚒ ", "color": "gold"}, pname(f"p{n}.name", color="gold", bold=True),
                       {"text": f"  {de} · {en}  ", "color": farbe},
                       {"score": {"name": f"#p{n}_proz", "objective": "ft_konst"}, "color": "white"},
                       {"text": " %", "color": "white"}])]
        z += [f"execute store result bossbar {NS}:p{n} value run scoreboard players get #p{n}_proz ft_konst",
              f"scoreboard players add #p{n}_rev ft_konst 1"]
        fn(f"p_anzeige{n}", z)

        z = [f"tag @s add ft_p{n}",
             "playsound minecraft:block.note_block.chime master @s ~ ~ ~ 0.4"]
        z += [f"title {DE} actionbar " + j(["", {"text": "⚒ Server-Projekt: ", "color": "gold"},
                                            pname(f"p{n}.name", color="yellow", bold=True),
                                            {"text": " · hier mitbauen zählt!", "color": "gold"}]),
              f"title {EN} actionbar " + j(["", {"text": "⚒ Server project: ", "color": "gold"},
                                            pname(f"p{n}.name", color="yellow", bold=True),
                                            {"text": " · building here counts!", "color": "gold"}])]
        fn(f"p_betreten{n}", z)

        z = [f"scoreboard players set @s pjd{n} 1",
             "playsound minecraft:ui.toast.challenge_complete master @s ~ ~ ~ 0.5"]
        z += say(["", {"text": "★ ", "color": "gold"}, pname(f"p{n}.name", color="yellow", bold=True),
                  {"text": " ist fertig! Du hast ", "color": "gold"}, score(f"pj{n}", "yellow"),
                  {"text": " Blöcke beigetragen – danke, Baumeister! ♥", "color": "gold"}],
                 ["", {"text": "★ ", "color": "gold"}, pname(f"p{n}.name", color="yellow", bold=True),
                  {"text": " is finished! You placed ", "color": "gold"}, score(f"pj{n}", "yellow"),
                  {"text": " blocks – thank you, master builder! ♥", "color": "gold"}])
        fn(f"p_dank{n}", z)

        z = [f"scoreboard players add @s pj{n} 0"]
        proz_n = {"score": {"name": f"#p{n}_proz", "objective": "ft_konst"}, "color": "white"}
        for st, (de, en, farbe, _) in P_STATUS.items():
            wenn = f"execute if score #p{n} ft_konst matches {st} run "
            z += [wenn + l for l in say(
                ["", {"text": " ⚒ ", "color": "gold"}, pname(f"p{n}.name", color="yellow", bold=True),
                 {"text": f" – {de} ", "color": farbe}, proz_n, {"text": " % · du: ", "color": "gray"}, score(f"pj{n}", "white"),
                 {"text": " Blöcke  ", "color": "gray"}, cmd("[hinbringen]", f"/trigger projekte set {10 + n}", "green")],
                ["", {"text": " ⚒ ", "color": "gold"}, pname(f"p{n}.name", color="yellow", bold=True),
                 {"text": f" – {en} ", "color": farbe}, proz_n, {"text": " % · you: ", "color": "gray"}, score(f"pj{n}", "white"),
                 {"text": " blocks  ", "color": "gray"}, cmd("[take me there]", f"/trigger projects set {10 + n}", "green")])]
        fn(f"p_zeile{n}", z)

        z = [f"execute if score @s ft_tpsperre matches 1.. run return run function {NS}:tpsperre_meldung",
             f"function {NS}:p_tp_ziel with storage {PS} p{n}",
             f"scoreboard players set @s ft_cd {SPAWN_ABKLINGZEIT}",
             "execute at @s run playsound minecraft:entity.enderman.teleport player @s ~ ~ ~ 0.6"]
        z += say(["", {"text": "⚒ Willkommen beim Projekt ", "color": "gold"}, pname(f"p{n}.name", color="yellow", bold=True)],
                 ["", {"text": "⚒ Welcome to the project ", "color": "gold"}, pname(f"p{n}.name", color="yellow", bold=True)])
        fn(f"p_tp{n}", z)
    F["p_tp_ziel"] = "$execute in $(tdim) run tp @s $(x) $(y) $(z)\n"
    F["p_flaeche"] = ("$execute in $(dim) as @a[x=$(x1),y=-64,z=$(z1),dx=$(dx),dy=384,dz=$(dz)] "
                      "run tag @s add ft_pin$(nr)\n")

    # ---- alle 0,5 s: wer steht auf welcher Baufläche?
    z = [f"tag @a remove ft_pin{n}" for n in PROJEKTE]
    z += [f"execute if score #p{n} ft_konst matches 1.. run function {NS}:p_flaeche with storage {PS} p{n}" for n in PROJEKTE]
    for n in PROJEKTE:
        z += [f"execute as @a[tag=ft_pin{n},tag=!ft_p{n}] run function {NS}:p_betreten{n}",
              f"tag @a[tag=ft_p{n},tag=!ft_pin{n}] remove ft_p{n}",
              f"execute if score #p{n} ft_konst matches 1.. run bossbar set {NS}:p{n} players @a[tag=ft_p{n}]"]
    fn("projekte_takt", z)

    # ---- alle 5 s: Schilder aktualisieren, Mitbauern nach Fertigstellung danken
    z = []
    for n in PROJEKTE:
        z += [f"execute unless score #p{n} ft_konst matches 1.. run kill @e[type=text_display,tag=ft_pschild{n}]",
              f"execute if score #p{n} ft_konst matches 1.. as @e[type=text_display,tag=ft_pschild{n}] "
              f"unless score @s ft_rev = #p{n}_rev ft_konst run function {NS}:p_schildtext with storage {PS} p{n}",
              f"execute if score #p{n} ft_konst matches 3 as @a[scores={{pj{n}={MITBAUER_MIN}..}}] "
              f"unless score @s pjd{n} matches 1.. run function {NS}:p_dank{n}"]
    fn("projekte_update", z)

    fn("p_seite", [f"execute if score #pj_seite ft_konst matches {n} run scoreboard objectives setdisplay sidebar pj{n}"
                   for n in PROJEKTE])

    # ---- /trigger projekte: Liste; /trigger projekte set 11..18: hinbringen
    z = [f"execute if score @s projekte matches 11..18 run return run function {NS}:projekt_tp",
         "scoreboard players set #anz ft_konst 0"]
    z += [f"execute if score #p{n} ft_konst matches 1.. run scoreboard players add #anz ft_konst 1" for n in PROJEKTE]
    z += say(["", {"text": "━━━━━ ", "color": "gold"}, {"text": "Server-Projekte", "color": "yellow", "bold": True},
              {"text": " ━━━━━", "color": "gold"}],
             ["", {"text": "━━━━━ ", "color": "gold"}, {"text": "Server projects", "color": "yellow", "bold": True},
              {"text": " ━━━━━", "color": "gold"}])
    z += [f"execute if score #anz ft_konst matches 0 run {l}" for l in say(
        {"text": "Gerade gibt es keine Server-Projekte.", "color": "gray"},
        {"text": "There are no server projects right now.", "color": "gray"})]
    z += [f"execute if score #p{n} ft_konst matches 1.. run function {NS}:p_zeile{n}" for n in PROJEKTE]
    z += [f"execute if score #anz ft_konst matches 1.. run {l}" for l in say(
        {"text": "Gemeinsam bauen: Jeder Block auf der Baufläche kommt in die Bauliste.", "color": "dark_gray", "italic": True},
        {"text": "Build together: every block on the build site counts for the builder list.", "color": "dark_gray", "italic": True})]
    fn("projekte_trigger", z)

    z = [f"execute if score @s ft_cd matches 1.. run {l}" for l in say(
        ["", {"text": "Bitte warte noch ", "color": "red"}, score("ft_cd", "yellow"), {"text": " Sekunden.", "color": "red"}],
        ["", {"text": "Please wait ", "color": "red"}, score("ft_cd", "yellow"), {"text": " more seconds.", "color": "red"}])]
    z.append("execute if score @s ft_cd matches 1.. run return 0")
    z += [f"execute if score @s projekte matches {10 + n} if score #p{n} ft_konst matches 1.. run return run function {NS}:p_tp{n}"
          for n in PROJEKTE]
    z += say({"text": "Dieses Projekt gibt es nicht (mehr).", "color": "gray"}, {"text": "This project does not exist.", "color": "gray"})
    fn("projekt_tp", z)

    # ---- Fertig: Titel, Dank, Bauliste in der Seitenleiste
    z = makro(["scoreboard players set #p$(nr) ft_konst 3", "scoreboard players set #p$(nr)_proz ft_konst 100",
               f"function {NS}:p_anzeige$(nr)", "title @a times 10 100 30",
               "title @a title " + j(["", {"text": "★ ", "color": "gold"}, pname("p$(nr).name", color="gold", bold=True),
                                     {"text": " ★", "color": "gold"}]),
               f'title {ALLE_DE} subtitle {{"text":"ist fertig!","color":"yellow"}}',
               f'title {ALLE_EN} subtitle {{"text":"is finished!","color":"yellow"}}',
               "execute as @a at @s run playsound minecraft:ui.toast.challenge_complete master @s ~ ~ ~ 0.8"])
    z += makro(alle(["", {"text": "★ Das Server-Projekt ", "color": "gold"}, pname("p$(nr).name", color="yellow", bold=True),
                     {"text": " ist fertig! Danke an alle Baumeister:", "color": "gold"}],
                    ["", {"text": "★ The server project ", "color": "gold"}, pname("p$(nr).name", color="yellow", bold=True),
                     {"text": " is finished! Thanks to all master builders:", "color": "gold"}]))
    z += makro([f"execute as @a[scores={{pj$(nr)={MITBAUER_MIN}..}}] run tellraw @a " + j(
        ["", {"text": "   ▸ ", "color": "dark_aqua"}, NAME, {"text": " – ", "color": "gray"},
         {"score": {"name": "@s", "objective": "pj$(nr)"}, "color": "white"}, {"text": " Blöcke / blocks", "color": "gray"}])])
    z += alle({"text": "Die ganze Bauliste steht 5 Minuten lang rechts in der Seitenleiste.", "color": "gray"},
              {"text": "The full builder list is shown in the sidebar for 5 minutes.", "color": "gray"})
    z += makro([f"schedule clear {NS}:wechsel", "scoreboard objectives setdisplay sidebar pj$(nr)",
                f"schedule function {NS}:wechsel 6000t replace", "scoreboard players set #pj_seite ft_konst $(nr)"])
    F["p_fertig"] = "\n".join(z) + "\n"

    # ---- Einweihung: Countdown, dann fertig + Feuerwerk am Treffpunkt
    z = chk + gibts + makro([f"data modify storage {NS}:tmp ew set from storage {PS} p$(nr)",
                             f"scoreboard players set #ew ft_konst {EINWEIHUNG_SEKUNDEN + 1}",
                             "title @a times 0 25 5"])
    z += makro(alle(["", {"text": "★ In 1 Minute wird ", "color": "gold"}, pname("p$(nr).name", color="yellow", bold=True),
                     {"text": " eingeweiht! Kommt alle her: ", "color": "gold"}, cmd("[hinbringen]", "/trigger projekte set 1$(nr)", "green")],
                    ["", {"text": "★ In 1 minute we open ", "color": "gold"}, pname("p$(nr).name", color="yellow", bold=True),
                     {"text": "! Come over: ", "color": "gold"}, cmd("[take me there]", "/trigger projects set 1$(nr)", "green")]))
    z += ["execute as @a at @s run playsound minecraft:event.raid.horn master @s ~ ~ ~ 0.5", f"function {NS}:ew_tick"]
    F["admin/projekt_einweihung"] = "\n".join(z) + "\n"

    ew_name = {"storage": f"{NS}:tmp", "nbt": "ew.name", "interpret": True, "color": "yellow", "bold": True}
    rest = {"score": {"name": "#ew", "objective": "ft_konst"}, "color": "white"}
    z = ["scoreboard players remove #ew ft_konst 1",
         f"execute if score #ew ft_konst matches ..0 run return run function {NS}:ew_los",
         f"title {ALLE_DE} actionbar " + j(["", {"text": "★ Einweihung: ", "color": "gold"}, ew_name, {"text": " in ", "color": "gold"},
                                            rest, {"text": " s", "color": "gold"}]),
         f"title {ALLE_EN} actionbar " + j(["", {"text": "★ Opening: ", "color": "gold"}, ew_name, {"text": " in ", "color": "gold"},
                                            rest, {"text": " s", "color": "gold"}]),
         "execute if score #ew ft_konst matches 1..10 run title @a title " + j({"score": {"name": "#ew", "objective": "ft_konst"},
                                                                               "color": "gold", "bold": True}),
         "execute if score #ew ft_konst matches 1..10 as @a at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 0.8",
         f"schedule function {NS}:ew_tick 20t replace"]
    fn("ew_tick", z)
    fn("ew_los", [f"function {NS}:p_fertig with storage {NS}:tmp ew", f"function {NS}:ew_welle",
                  f"schedule function {NS}:ew_welle 30t append", f"schedule function {NS}:ew_welle 60t append",
                  f"schedule function {NS}:ew_welle 100t append"])
    fn("ew_welle", [f"function {NS}:p_feuerwerk with storage {NS}:tmp ew"])
    F["p_feuerwerk"] = f"$execute in $(tdim) positioned $(x) $(y) $(z) run function {NS}:feuerwerk\n"
    farben = [("large_ball", "16766720,16711680"), ("star", "65535,16777215"), ("burst", "65280,16776960"),
              ("large_ball", "16711935,255"), ("star", "16753920,16777215"), ("burst", "16711680,16777215")]
    z = []
    for i, (form, fb) in enumerate(farben):
        dx, dz = [(4, 0), (-4, 0), (0, 4), (0, -4), (3, 3), (-3, -3)][i]
        z.append(f"summon firework_rocket ~{dx} ~1 ~{dz} {{LifeTime:{25 + 4 * i},FireworksItem:{{id:\"minecraft:firework_rocket\",count:1,"
                 f"components:{{\"minecraft:fireworks\":{{flight_duration:2b,explosions:[{{shape:\"{form}\",colors:[I;{fb}],"
                 f"fade_colors:[I;16777215],has_twinkle:true,has_trail:true}}]}}}}}}}}")
    fn("feuerwerk", z)

    # ---- Admin-Hilfe zum Anklicken
    def ah(befehl, text):
        return "tellraw @s " + j(["", {"text": " ▸ ", "color": "dark_aqua"},
                                  {"text": befehl.replace("/function fischteich:admin/", ""), "color": "gold",
                                   "click_event": {"action": "suggest_command", "command": befehl},
                                   "hover_event": {"action": "show_text", "value": befehl}},
                                  {"text": "  " + text, "color": "gray"}])
    a = "/function fischteich:admin/"
    fn("admin/projekte_hilfe", [
        "tellraw @s " + j(["", {"text": "━━━ Server-Projekte (Admin) ━━━", "color": "gold", "bold": True}]),
        ah(a + "projekt_ecke1", "1. an eine Ecke der Baufläche stellen"),
        ah(a + "projekt_ecke2", "2. an die gegenüberliegende Ecke stellen"),
        ah(a + 'projekt_neu {nr:1,name:"Der Hauptplatz"}', "3. am Treffpunkt anlegen (Nummer 1-8)"),
        ah(a + "projekt_schild {nr:1}", "schwebendes Schild hier aufstellen"),
        ah(a + "projekt_fortschritt {nr:1,prozent:50}", "Fortschritt in % (wird angesagt)"),
        ah(a + "projekt_geplant {nr:1}", "Status: geplant"),
        ah(a + "projekt_bau {nr:1}", "Status: im Bau"),
        ah(a + "projekt_einweihung {nr:1}", "1 Min. Countdown, Feuerwerk, fertig, Dank an alle"),
        ah(a + "projekt_fertig {nr:1}", "sofort fertig (ohne Countdown)"),
        ah(a + "projekt_rangliste {nr:1}", "diese Bauliste in der Seitenleiste (0 = aus)"),
        ah(a + "projekt_treffpunkt {nr:1}", "Treffpunkt hierher verlegen"),
        ah(a + "projekt_flaeche {nr:1}", "Baufläche neu (vorher Ecke 1 + 2)"),
        ah(a + "projekt_loeschen {nr:1}", "Projekt entfernen"),
        'tellraw @s {"text":"Namen ohne Anführungszeichen schreiben. Spieler: /trigger projekte","color":"dark_gray","italic":true}'])


def main():
    build_functions()
    files = {
        "pack.mcmeta": json.dumps({"pack": {
            "description": f"Der Fischteich {VERSION}: Statistiken, Hilfe, Handbuch, Events, Meilensteine",
            "pack_format": FORMAT, "min_format": FORMAT, "max_format": FORMAT}}, indent=2, ensure_ascii=False),
        "data/minecraft/tags/function/load.json": json.dumps({"values": [f"{NS}:load"]}, indent=2),
        "data/minecraft/tags/function/tick.json": json.dumps({"values": [f"{NS}:leiter"]}, indent=2),
        f"data/{NS}/tags/block/leiter.json": json.dumps({"values": [
            "minecraft:ladder", "minecraft:vine", "minecraft:twisting_vines", "minecraft:twisting_vines_plant",
            "minecraft:weeping_vines", "minecraft:weeping_vines_plant", "minecraft:cave_vines", "minecraft:cave_vines_plant"]}, indent=2),
        f"data/{NS}/advancement/platziert.json": json.dumps({
            "criteria": {"block": {"trigger": "minecraft:placed_block"}},
            "rewards": {"function": f"{NS}:platziert"}}, indent=2),
    }
    for name in F:
        F[name] = sprachpruefung.uebersetzen(F[name])
    sprachfehler = sprachpruefung.pruefen(F)
    for name, text in F.items():
        files[f"data/{NS}/function/{name}.mcfunction"] = text
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED) as z:
        for path, text in files.items():
            z.writestr(path, text.encode("utf-8"))
    for w in BUCH_WARNUNGEN:
        print("WARNUNG Handbuch:", w)
    for name, nr, zeile in sprachfehler:
        print(f"WARNUNG Sprache: {name}.mcfunction Zeile {nr} nur in einer Sprache: {zeile}")
    if BUCH_WARNUNGEN and "--streng" in sys.argv:
        raise SystemExit("Abbruch: Handbuch-Seiten zu lang (siehe Warnungen oben)")
    if sprachfehler and "--streng" in sys.argv:
        raise SystemExit("Abbruch: Texte nur in einer Sprache (siehe Warnungen oben) - Englisch in say() oder "
                         "datapack/sprachpruefung.py UEBERSETZUNG eintragen")
    print(f"fertig: {OUT} (Version {VERSION}, {len(F)} Funktionen, Buecher: {sorted(BUECHER)})")


if __name__ == "__main__":
    main()
