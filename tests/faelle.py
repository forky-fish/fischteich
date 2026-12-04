# -*- coding: utf-8 -*-
"""Testfaelle fuer tests/testlauf.py.

Jeder Fall: Name, Befehle (Konsole; "SLEEPx" wartet x s), Muster die im Log vorkommen MUESSEN (ja) bzw. NICHT (nein),
optional eine Pruef-Funktion fuer Vergleiche. Gesucht wird nur im Log-Abschnitt dieses Falls.
Testspieler: Testi (Deutsch), FtTestEn (Englisch) - beide Operator; Spammi (Deutsch, kein Operator).
"SONDE system an <Name>: <Text>" im Log = das hat der Spieler im Chat bekommen.

Neue Funktion gebaut? Hier einen Fall dazuschreiben - fuer Deutsch UND Englisch.
"""
import re


class Fall:
    def __init__(self, name, befehle, ja=(), nein=(), warten=1.5, pruef=None, sprache_egal=False, mit_lp=False):
        self.name, self.befehle, self.ja, self.nein, self.warten = name, befehle, list(ja), list(nein), warten
        self.mit_lp = mit_lp  # True = laeuft im zweiten Durchgang MIT LuckPerms (testlauf-lp.log)
        self.pruef = pruef
        self.sprache_egal = sprache_egal


def an(spieler, muster):
    return rf"SONDE system an {spieler}: .*{muster}"


START = [
    "player Testi spawn", "player FtTestEn spawn", "player Spammi spawn", "SLEEP8",
    "difficulty peaceful", "gamerule keep_inventory true", "kill @e[type=!player]",
    "op Testi", "op FtTestEn",
    "gamemode survival Testi", "gamemode survival FtTestEn", "gamemode survival Spammi",
    "scoreboard players set Testi ft_lang 0", "scoreboard players set FtTestEn ft_lang 1",
    "scoreboard players set Spammi ft_lang 0", "SLEEP2",
]


def zahl(text, muster):
    m = re.search(muster, text)
    return int(m.group(1)) if m else None


def amboss_pruef(text):
    fehler = []
    rep = zahl(text, r"reparieren: Kosten (\d+), genommen=true")
    nur = zahl(text, r"nurreparieren: Kosten (\d+), genommen=true")
    if rep is None or nur is None:
        fehler.append("Reparieren nicht ausgewertet")
    elif rep != nur:
        fehler.append(f"Reparieren+Umbenennen kostet {rep}, nur Reparieren {nur} - das Umbenennen darf nichts kosten")
    return fehler


KURZ = [  # Wert -> erwartete Anzeige in der Seitenleiste (3 Stellen, deutsches Komma)
    (999, "(normal)"), (1000, "1,00 K"), (1234, "1,23 K"), (9994, "9,99 K"), (9995, "10,0 K"), (99949, "99,9 K"),
    (99950, "100 K"), (999499, "999 K"), (999500, "1,00 M"), (1234567, "1,23 M"), (65600, "65,6 K"),
    (2147483647, "2,15 G"), (0, "(normal)"),
]

FAELLE = [
    # ---------------- Hilfe in beiden Sprachen, alle Seiten
    Fall("hilfe_seite1", ["execute as Testi run trigger hilfe", "execute as FtTestEn run trigger help"],
         ja=[an("Testi", "Der Fischteich · Hilfe"), an("FtTestEn", "The Fishpond · Help"),
             an("Testi", "/trigger notizbuch"), an("FtTestEn", "/trigger notebook"), an("Testi", "/trigger icons")]),
    Fall("hilfe_seite2", ["execute as Testi run trigger hilfe set 2", "execute as FtTestEn run trigger help set 2"],
         ja=[an("Testi", "Tipps"), an("FtTestEn", "Tips"), an("Testi", "20 % der Spieler"), an("FtTestEn", "20 % of players")]),
    Fall("hilfe_seite3", ["execute as Testi run trigger hilfe set 3", "execute as FtTestEn run trigger help set 3"],
         ja=[an("Testi", "Neu in"), an("FtTestEn", "New in")]),
    Fall("hilfe_seite4", ["execute as Testi run trigger hilfe set 4", "execute as FtTestEn run trigger help set 4"],
         ja=[an("Testi", "Regeln"), an("FtTestEn", "Rules")]),
    Fall("hilfe_englisches_wort_deutscher_spieler", ["execute as Testi run trigger help"],
         ja=[an("Testi", "Der Fischteich · Hilfe")]),

    # ---------------- Icons
    Fall("icons", ["execute as Testi run trigger icons", "execute as FtTestEn run trigger icons"],
         ja=[an("Testi", "Chat-Icons"), an("FtTestEn", "Chat icons"), an("Testi", ":herz:"), an("FtTestEn", ":heart:"), an("FtTestEn", ":crown:"), an("Testi", ":krone:"),
             an("Testi", "Englische Namen gehen auch \\(wie in Discord"), an("FtTestEn", "Same names as in Discord")],
         nein=[an("FtTestEn", ":herz:   "), an("FtTestEn", ":krone:   "), an("Testi", ":heart:   "), an("Testi", ":crown:   ")]),
    # Englische Namen (= Discord-Namen) ergeben dasselbe Zeichen wie die deutschen
    Fall("icons_englische_namen", ["schutztest vollchat FtTestEn E1 :heart: :crown: :skull_crossbones: :thumbsup: :trident:",
                                   "schutztest vollchat Testi D1 :herz: :krone: :totenkopf: :daumen:", "SLEEP1"],
         ja=[r"SONDE chat an Testi: .*CopyToClipboard\[value=E1 ❤ 👑 ☠ 👍 🔱\]", r"SONDE chat an FtTestEn: .*CopyToClipboard\[value=D1 ❤ 👑 ☠ 👍\]"]),

    # ---------------- Handbuch
    Fall("buch", ["clear Testi", "clear FtTestEn", "execute as Testi run trigger buch", "execute as FtTestEn run trigger book", "SLEEP1",
                  "execute if items entity Testi container.* minecraft:written_book run say BUCH_DE_DA",
                  "execute if items entity FtTestEn container.* minecraft:written_book run say BUCH_EN_DA",
                  "data get entity Testi Inventory[0].components.\"minecraft:written_book_content\".pages[5]",
                  "data get entity FtTestEn Inventory[0].components.\"minecraft:written_book_content\".pages[5]"],
         ja=[r"BUCH_DE_DA", r"BUCH_EN_DA", r"20 % müssen schlafen", r"20 % must sleep"]),
    Fall("buch_alt", ["clear FtTestEn", "execute as FtTestEn run trigger bookversion set 1", "SLEEP1",
                      "execute if items entity FtTestEn container.* minecraft:written_book run say BUCH_ALT_DA"],
         ja=[r"BUCH_ALT_DA"]),

    # ---------------- Seitenleiste ein/aus, Statistik
    Fall("statistik_umschalten", ["execute as Testi run trigger statistik", "execute as FtTestEn run trigger stats", "SLEEP1",
                                  "execute as Testi run trigger statistik", "execute as FtTestEn run trigger stats"],
         ja=[an("Testi", "Statistik ausgeblendet"), an("Testi", "Statistik eingeblendet"), an("FtTestEn", "[Ss]tatistics|[Ss]idebar")]),
    Fall("stats_befehl", ["execute as Testi run stats", "execute as FtTestEn run stats", "execute as FtTestEn run stats Testi",
                          "execute as Testi run top"],
         ja=[an("Testi", "."), an("FtTestEn", ".")]),
    Fall("seitenleiste_kurz", [f"scoreboard players set Offline{i} st_fische {w}" for i, (w, _) in enumerate(KURZ)]
         + ["SLEEP1", "seitentest st_fische"],
         ja=[rf"(?m)seitentest st_fische Offline{i} {w} -> {re.escape(t)}$" for i, (w, t) in enumerate(KURZ)]),
    Fall("seitenleiste_zeit", ["scoreboard players set Offline1 zeit 4500", "SLEEP1", "seitentest zeit"],
         ja=[r"seitentest zeit Offline1 4500 -> "]),

    # ---------------- Unter dem Namen, Projekte, Event, Angeln, Spawn, Sprache
    Fall("unterm_namen", ["execute as Testi run trigger unterm_namen", "execute as FtTestEn run trigger belowname"],
         ja=[an("Testi", "."), an("FtTestEn", ".")]),
    Fall("projekte_spieler", ["execute as Testi run trigger projekte", "execute as FtTestEn run trigger projects"],
         ja=[an("Testi", "."), an("FtTestEn", ".")]),
    Fall("angeln", ["execute as Testi run trigger angeln", "execute as FtTestEn run trigger fishing"],
         ja=[an("Testi", "."), an("FtTestEn", ".")]),
    Fall("event_ohne_event", ["execute as Testi run trigger event", "execute as FtTestEn run trigger event"],
         ja=[an("Testi", "."), an("FtTestEn", ".")]),
    Fall("spawn", ["execute as Testi run trigger spawn", "execute as FtTestEn run trigger spawn"],
         nein=[r"Unknown"]),
    Fall("sprache_wechseln", ["execute as Spammi run trigger language", "SLEEP1", "scoreboard players get Spammi ft_lang",
                              "execute as Spammi run trigger sprache", "SLEEP1", "scoreboard players get Spammi ft_lang"],
         ja=[r"Spammi has 1 \[ft_lang\]", r"Spammi has 0 \[ft_lang\]"], sprache_egal=True),

    # ---------------- Admin-Funktionen (Projekte) in beiden Sprachen, auch Fehlerfaelle
    Fall("admin_projekt_fehler", ["execute as Testi run function fischteich:admin/projekt_neu {nr:9,name:X}",
                                  "execute as FtTestEn run function fischteich:admin/projekt_neu {nr:9,name:X}",
                                  "execute as FtTestEn run function fischteich:admin/projekt_bau {nr:2}"],
         ja=[an("Testi", "Projekt-Nummer muss 1 bis 8"), an("FtTestEn", "Project number must be 1 to 8"),
             an("FtTestEn", "There is no project in this slot")],
         nein=[an("FtTestEn", "Projekt-Nummer"), an("Testi", "Project number")]),
    Fall("admin_projekt_anlegen", ["execute as FtTestEn at FtTestEn run function fischteich:admin/projekt_ecke1",
                                   "execute as FtTestEn at FtTestEn run tp FtTestEn ~10 ~ ~10",
                                   "execute as FtTestEn at FtTestEn run function fischteich:admin/projekt_ecke2",
                                   "execute as FtTestEn at FtTestEn run function fischteich:admin/projekt_neu {nr:3,name:Testbau}",
                                   "execute as Testi run function fischteich:admin/projekt_neu {nr:3,name:Nochmal}",
                                   "execute as FtTestEn run function fischteich:admin/projekt_bau {nr:3}",
                                   "execute as Testi run function fischteich:admin/projekte_hilfe",
                                   "execute as FtTestEn run function fischteich:admin/projekte_hilfe",
                                   "execute as FtTestEn run function fischteich:admin/projekt_loeschen {nr:3}"],
         ja=[an("FtTestEn", "Corner 1 set"), an("FtTestEn", "Corner 2 set"), an("FtTestEn", "Project created"),
             an("Testi", "ist schon belegt"), an("FtTestEn", "Status: Under construction"),
             an("Testi", "Server-Projekte \\(Admin\\)"), an("FtTestEn", "Server projects \\(admin\\)"), an("FtTestEn", "Project deleted")]),
    Fall("admin_seitenleiste", ["execute as FtTestEn run function fischteich:admin/seitenleiste_stopp",
                                "execute as Testi run function fischteich:admin/seitenleiste_start"],
         ja=[an("FtTestEn", "Sidebar paused"), an("Testi", "Seitenleiste wechselt wieder")]),

    # ---------------- Notizbuch
    Fall("notizbuch_geben", ["clear Testi", "clear FtTestEn", "execute as Testi run trigger notizbuch",
                             "execute as FtTestEn run trigger notebook", "SLEEP1",
                             "execute as FtTestEn run trigger notebook"],
         ja=[an("Testi", "Das Notizbuch des Fischteichs"), an("FtTestEn", "The Fishpond notebook"),
             an("FtTestEn", "You already have the notebook")]),
    Fall("notizbuch_schreiben_und_abgleichen", ["schutztest notizbuch Testi 0 Einkaufsliste|Holz und Eisen", "SLEEP2.5",
                                                "data get entity FtTestEn Inventory[0].components",
                                                "schutztest notizbuchstand"],
         ja=[r"Notizbuch: Testi hat geschrieben \(2 Seiten", r"FtTestEn has the following entity data: .*Einkaufsliste",
             r"notizbuchstand: Fassung \d+, 2 Seiten, zuletzt Testi"]),
    Fall("notizbuch_endertruhe", ["item replace entity FtTestEn enderchest.3 with minecraft:writable_book[custom_data={fischteich_notizbuch:1b}]",
                                  "SLEEP2.5", "data get entity FtTestEn EnderItems"],
         ja=[r"FtTestEn has the following entity data: .*Einkaufsliste"]),
    Fall("notizbuch_gleichzeitig", ["schutztest notizbuch Testi 0 Von Testi", "schutztest notizbuch FtTestEn 0 Von FtTestEn", "SLEEP2"],
         ja=[an("FtTestEn", "also wrote in the notebook just now"), an("Testi", "hat das Notizbuch gleich nach dir"), r"Notizbuch: FtTestEn hat geschrieben"]),
    Fall("notizbuch_signieren", ["schutztest notizbuch FtTestEn 0 signieren Weg damit", "SLEEP1.5",
                                 "data get entity FtTestEn Inventory[0].id"],
         ja=[an("FtTestEn", "can't be signed"), r"FtTestEn has the following entity data: \"minecraft:writable_book\""]),
    Fall("notizbuch_leer_und_zurueck", ["schutztest notizbuch Testi 0 |", "SLEEP1", "notizbuch verlauf",
                                        "notizbuch zurueck 1", "schutztest notizbuchstand",
                                        "execute as FtTestEn run notebook history", "execute as Testi run notizbuch"],
         ja=[r"notizbuchstand: Fassung \d+, [1-9]", r"Alte Fassungen \(Nr", r"Old versions \(no", r"Notizbuch: \d+ Seiten, Fassung"]),
    Fall("notizbuch_normales_buch_bleibt", ["clear Testi", "give Testi minecraft:writable_book", "SLEEP0.5",
                                            "schutztest notizbuch Testi 0 Nur mein Buch", "SLEEP1.5",
                                            "schutztest notizbuchstand"],
         ja=[r"notizbuchstand: "], nein=[r"Notizbuch: Testi hat geschrieben", r"Seite1=Nur mein Buch"]),

    # ---------------- Chat: Kopieren, Icons, fett, Spam
    Fall("chat_kopieren", ["schutztest vollchat Testi Hallo :herz: **fett** da", "SLEEP1"],
         ja=[r"SONDE chat an FtTestEn: .*CopyToClipboard\[value=Hallo ❤ fett da\]", r"SONDE chat an Testi: .*color=red"]),
    Fall("chat_kopieren_leer_und_link", ["schutztest vollchat Testi https://example.org", "SLEEP1"],
         ja=[r"SONDE chat an FtTestEn: .*CopyToClipboard"]),
    Fall("spam_chat", ["schutztest chat Spammi 10 Hallo #"], ja=[r"schutztest chat: 5 von 10 durchgelassen"]),
    Fall("spam_gleiche_nachricht", ["schutztest chat Spammi 3 immer gleich"], ja=[r"schutztest chat: [01] von 3 durchgelassen"],
         warten=12),
    Fall("spam_befehle", ["schutztest befehl Spammi 15 trigger hilfe"], ja=[r"gebremst|stumm"], warten=12),

    # ---------------- Amboss
    Fall("amboss", ["schutztest amboss Testi umbenennen", "schutztest amboss Testi umbenennen0",
                    "schutztest amboss Testi reparieren", "schutztest amboss Testi nurreparieren"],
         ja=[r"umbenennen: Kosten 0, genommen=true \(Fischmesser\), Level 30 -> 30",
             r"umbenennen0: Kosten 0, genommen=true \(Fischmesser\), Level 0 -> 0",
             r"reparieren: Kosten \d+, genommen=true \(Fischmesser\)"], pruef=amboss_pruef),

    # ---------------- Team-Hilfe, Schutz-Stand
    Fall("teamhilfe", ["execute as Testi run teamhilfe", "execute as FtTestEn run teamhelp",
                       "execute as Testi run teamhilfe mod", "execute as FtTestEn run teamhelp mod",
                       "execute as Testi run teamhilfe admin", "execute as FtTestEn run teamhelp admin",
                       "execute as FtTestEn run schutz", "execute as Testi run schutz"],
         ja=[an("Testi", "/notizbuch verlauf"), an("FtTestEn", "/notebook history"), an("Testi", "/streich"),
             an("FtTestEn", "Who may do what"), r"Fishpond protection on", r"Fischteich-Schutz an"]),

    # ---------------- Streiche (alle, deutsch + englisch), Spuk
    Fall("streich_hilfe", ["execute as Testi run streich", "execute as FtTestEn run prank"],
         ja=[r"/streich <Spieler> <Effekt>", r"/prank <player> <effect>", r"▸ backwards", r"▸ rueckwaerts",
             r"Übelkeit", r"nausea"]),
    Fall("streich_alle_deutsch", [f"execute as Testi run streich Testi {e} 3" for e in
                                  ["rueckwaerts", "kamera", "hotbar", "haende", "mond", "winzig", "betrunken"]]
         + ["SLEEP4", "execute as Testi run streich Testi stopp", "attribute Testi minecraft:scale get",
            "attribute Testi minecraft:gravity get", "attribute Testi minecraft:movement_speed get"],
         ja=[r"(?i)scale.* is 1(\.0)?\b", r"(?i)gravity.* is 0\.08", r"(?i)speed.* is 0\.1"]),
    Fall("streich_alle_englisch", [f"execute as FtTestEn run prank FtTestEn {e} 3" for e in
                                   ["backwards", "camera", "hotbar", "hands", "moon", "tiny", "drunk"]]
         + ["SLEEP4", "execute as FtTestEn run prank FtTestEn stop", "attribute FtTestEn minecraft:scale get"],
         ja=[r"Prank \"tiny\" for FtTestEn", r"All pranks stopped for FtTestEn", r"(?i)scale.* is 1(\.0)?\b"]),
    Fall("streich_unbekannt", ["execute as Testi run streich Testi quatsch", "execute as FtTestEn run prank FtTestEn nonsense"],
         ja=[r"Unbekannter Streich: quatsch", r"Unknown prank: nonsense"]),
    Fall("spuk_alle", ["execute as Testi run spuk Testi herobrine 10", "execute as FtTestEn run haunt FtTestEn eyes 10",
                       "execute as Testi run spuk Testi schritte 8", "execute as FtTestEn run haunt FtTestEn whisper 8",
                       "execute as Testi run spuk Testi nacht 10", "SLEEP8",
                       "execute as Testi run spuk Testi stopp", "execute as FtTestEn run haunt FtTestEn stop",
                       "execute as FtTestEn run haunt"],
         ja=[r"spuktest: Ton", r"Haunting stopped for FtTestEn", r"Spuk beendet für Testi",
             r"/haunt <player>", r"Haunting \"eyes\" for FtTestEn"]),
]

# Grenzfaelle und ungewoehnliche Eingaben stehen in faelle_sonder.py
import faelle_sonder  # noqa: E402

FAELLE += faelle_sonder.FAELLE

# TP-Limit und TP-Sperre stehen in faelle_teleport.py
import faelle_teleport  # noqa: E402

FAELLE += faelle_teleport.FAELLE

# Chat-Verlauf steht in faelle_chatverlauf.py
import faelle_chatverlauf  # noqa: E402

FAELLE += faelle_chatverlauf.FAELLE

# Shop Shift-Klick (Universal Shops) steht in faelle_shop.py
import faelle_shop  # noqa: E402

FAELLE += faelle_shop.FAELLE

# Discord-Bruecke (Mc2Discord) steht in faelle_discord.py
import faelle_discord  # noqa: E402

FAELLE += faelle_discord.FAELLE

# Shop-Kiste sperren (Universal Shops) steht in faelle_shopkiste.py
import faelle_shopkiste  # noqa: E402

FAELLE += faelle_shopkiste.FAELLE

# Kistentum gegen J-Hopper (N2) steht in faelle_glaube.py
import faelle_glaube  # noqa: E402

FAELLE += faelle_glaube.FAELLE

# Umfragen (N1) stehen in faelle_umfrage.py (ganz am Ende: der Fall "beitreten" laesst Spieler neu beitreten)
import faelle_umfrage  # noqa: E402

FAELLE += faelle_umfrage.FAELLE

# Glaubenskrieg steht in faelle_krieg.py (Faelle bauen aufeinander auf)
import faelle_krieg  # noqa: E402

FAELLE += faelle_krieg.FAELLE

# Rollen-Umschalter (N5) steht in faelle_rolle.py - zweiter Durchgang MIT LuckPerms
import faelle_rolle  # noqa: E402

FAELLE += faelle_rolle.FAELLE
