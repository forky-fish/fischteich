# -*- coding: utf-8 -*-
"""TP-Limit (N6) und TP-Sperre (N4) - wird an faelle.FAELLE angehaengt.

Spammi = normaler Spieler (Limit 2). Testi/FtTestEn sind Operator Stufe 4 = wie der Owner (unbegrenzt, von der Sperre frei);
fuer englische Meldungen eines normalen Spielers wird FtTestEn kurz zum Nicht-Operator gemacht.
Essential Commands teleportiert nach 3 s Wartezeit, darum SLEEP4 nach jedem Teleport-Befehl.
"Spieler-Befehl" = schutztest befehl <Name> 1 <Befehl> (laeuft mit den Rechten des Spielers wie aus dem Chat).
"""
from faelle import Fall, an


def sp(name, befehl):
    return f"schutztest befehl {name} 1 {befehl}"


FREI = ["schutz frei Spammi", "schutz frei FtTestEn", "SLEEP11"]  # Spam-Zaehler leeren

FAELLE = [
    # ---------------- TP-Limit
    Fall("tplimit_spieler_deutsch", FREI + [
        "schutztest tpreset Spammi", sp("Spammi", "home set a"), "SLEEP1",
        "tp Spammi ~ ~ ~40", sp("Spammi", "home tp a"), "SLEEP4.5",
        "tp Spammi ~ ~ ~40", sp("Spammi", "home tp a"), "SLEEP4.5",
        "tp Spammi ~ ~ ~40", sp("Spammi", "home tp a"), "SLEEP4.5",
        "schutztest tpzaehler Spammi"],
        ja=[an("Spammi", "Teleport 1 von 2 in 10 Minuten\\."), an("Spammi", "Teleport 2 von 2 in 10 Minuten – das war der letzte"),
            an("Spammi", "Du hast deine 2 Teleports für 10 Minuten verbraucht – der nächste geht in \\d+ Min\\. \\(/spawn geht immer\\)"),
            r"tpzaehler: Spammi = 2, limit 2",
            r"\[Selbsttest\] Teleport von Spammi \(Essential Commands, letzter Befehl /home\)"],
        nein=[an("Spammi", "Teleport 3 von")]),

    Fall("tplimit_spieler_englisch", FREI + [
        "deop FtTestEn", "SLEEP0.5", "schutztest tpreset FtTestEn", sp("FtTestEn", "home set b"), "SLEEP1",
        "tp FtTestEn ~ ~ ~40", sp("FtTestEn", "home tp b"), "SLEEP4.5",
        "tp FtTestEn ~ ~ ~40", sp("FtTestEn", "home tp b"), "SLEEP4.5",
        sp("FtTestEn", "home tp b"), "SLEEP1", "schutztest tpzaehler FtTestEn", "op FtTestEn"],
        ja=[an("FtTestEn", "Teleport 1 of 2 in 10 minutes\\."), an("FtTestEn", "Teleport 2 of 2 in 10 minutes – that was the last one"),
            an("FtTestEn", "You have used your 2 teleports for 10 minutes – the next one is possible in \\d+ min"),
            r"tpzaehler: FtTestEn = 2, limit 2"]),

    Fall("tplimit_home_set_und_list_zaehlen_nicht", FREI + [
        # Limit ist verbraucht (Fall davor) - /home set und /home list muessen trotzdem gehen
        sp("Spammi", "home set c"), sp("Spammi", "home list"), "SLEEP1", "schutztest tpzaehler Spammi"],
        ja=[r"tpzaehler: Spammi = 2, limit 2"],
        nein=[an("Spammi", "Teleports für 10 Minuten verbraucht")]),

    Fall("tplimit_spawn_ist_frei", FREI + [
        "execute as Testi at @s run spawn set", "SLEEP0.5",
        "tp Spammi ~ ~ ~40", sp("Spammi", "spawn"), "SLEEP4.5", "schutztest tpzaehler Spammi"],
        ja=[r"\[Selbsttest\] Teleport von Spammi \(Essential Commands, letzter Befehl /spawn\)",
            r"tpzaehler: Spammi = 2, limit 2"],
        nein=[an("Spammi", "verbraucht"), an("Spammi", "Teleport 3 von")]),

    Fall("tplimit_owner_unbegrenzt", FREI + [
        "schutztest tpreset Testi", sp("Testi", "home set t"), "SLEEP1"]
        + [x for _ in range(3) for x in ("tp Testi ~ ~ ~40", sp("Testi", "home tp t"), "SLEEP4.5")]
        + ["schutztest tpzaehler Testi"],
        ja=[r"tpzaehler: Testi = 0, limit -1", r"\[Selbsttest\] Teleport von Testi \(Essential Commands"],
        nein=[an("Testi", "Teleport \\d von"), an("Testi", "verbraucht")]),

    Fall("tplimit_tp_und_trigger_zaehlen_nicht", FREI + [
        "schutztest tpreset Spammi", "tp Spammi 0 -60 0", "tp Spammi 30 -60 0", "tp Spammi 0 -60 30",
        "execute as Testi run function fischteich:admin/spawn_hier", "scoreboard players set Spammi ft_cd 0",
        sp("Spammi", "trigger spawn"), "SLEEP1", "schutztest tpzaehler Spammi"],
        ja=[r"tpzaehler: Spammi = 0, limit 2", an("Spammi", "Willkommen am Spawn")],
        nein=[r"\[Selbsttest\] Teleport von Spammi"]),

    Fall("tplimit_tpa_abgelehnt_kostet_nichts", FREI + [
        "schutztest tpreset Spammi", "tp Spammi 50 -60 50",
        sp("Spammi", "tpa Testi"), "SLEEP1", sp("Testi", "tpdeny Spammi"), "SLEEP1", "schutztest tpzaehler Spammi",
        "SLEEP20", sp("Spammi", "tpa Testi"), "SLEEP1", sp("Testi", "tpaccept Spammi"), "SLEEP4.5",
        "schutztest tpzaehler Spammi"],
        ja=[r"tpzaehler: Spammi = 0, limit 2", r"tpzaehler: Spammi = 1, limit 2", an("Spammi", "Teleport 1 von 2")]),

    Fall("tplimit_tpahere_zaehlt_beim_geholten", FREI + [
        "schutztest tpreset Spammi", "tp Spammi 80 -60 80",
        sp("Testi", "tpahere Spammi"), "SLEEP1", sp("Spammi", "tpaccept Testi"), "SLEEP4.5",
        "schutztest tpzaehler Spammi"],
        ja=[r"tpzaehler: Spammi = 1, limit 2", an("Spammi", "Teleport 1 von 2")]),

    # ---------------- TP-Sperre
    Fall("tpsperre_an_und_aus", FREI + [
        "deop FtTestEn", "SLEEP0.5", "schutztest tpreset Spammi", "schutztest tpreset FtTestEn",
        "execute as Testi run tpsperre 5", "SLEEP1.5",
        "scoreboard players get Spammi ft_tpsperre", "scoreboard players get Testi ft_tpsperre",
        sp("Spammi", "home tp a"), sp("FtTestEn", "home tp b"), sp("Spammi", "tpa Testi"),
        sp("Spammi", "trigger spawn"), sp("FtTestEn", "trigger spawn"), "SLEEP1",
        "tp Testi ~ ~ ~40", sp("Testi", "home tp t"), "SLEEP4.5",
        "execute as Testi run tpsperre stand", "execute as FtTestEn run tpblock status",
        "execute as Testi run tpsperre aus", "SLEEP1.5", "scoreboard players get Spammi ft_tpsperre", "op FtTestEn"],
        ja=[an("Testi", "⚠ Teleportieren ist für 5 Min\\. gesperrt \\(Event\\)"),
            an("FtTestEn", "⚠ Teleporting is blocked for 5 min \\(event\\)"),
            an("Spammi", "⚠ Teleportieren ist für 5 Min\\. gesperrt"),
            r"Spammi has 1 \[ft_tpsperre\]", r"Testi has 0 \[ft_tpsperre\]",
            an("Spammi", "Teleportieren ist gerade gesperrt \\(Event\\) – noch 5 Min\\. Enderperlen gehen"),
            an("FtTestEn", "Teleporting is blocked right now \\(event\\) – 5 min left"),
            an("Spammi", "Teleportieren ist gerade gesperrt \\(Event\\) – noch .*5.* Min\\. Enderperlen gehen"),
            r"\[Selbsttest\] Teleport von Testi \(Essential Commands",
            r"TP-Sperre an – noch 5 Min\. \(gesetzt von Testi\)", r"TP block on – 5 min left",
            an("Spammi", "✔ Teleportieren ist wieder erlaubt"), an("FtTestEn", "✔ Teleporting is allowed again"),
            r"Spammi has 0 \[ft_tpsperre\]"],
        nein=[an("Testi", "Teleportieren ist gerade gesperrt"), r"\[Selbsttest\] Teleport von Spammi",
              r"\[Selbsttest\] Teleport von FtTestEn"]),

    Fall("tpsperre_nur_owner", FREI + [
        sp("Spammi", "tpsperre 30"), sp("Spammi", "tpblock"), "SLEEP1", "execute as Testi run tpsperre stand"],
        ja=[r"TP-Sperre aus\."], nein=[r"⚠ Teleportieren ist für"]),

    Fall("tpsperre_schalter_und_grenzen", [
        "execute as Testi run tpsperre 0", "execute as Testi run tpsperre 1441", "SLEEP0.5",
        "execute as Testi run tpsperre stand",
        "execute as Testi run tpsperre", "SLEEP0.5", "execute as Testi run tpsperre stand",
        "execute as FtTestEn run tpblock", "SLEEP0.5", "execute as FtTestEn run tpblock status",
        "execute as FtTestEn run tpblock off", "execute as Testi run tpsperre 1440", "SLEEP0.5",
        "execute as Testi run tpsperre stand", "execute as Testi run tpsperre aus"],
        ja=[r"TP-Sperre aus\.", r"TP-Sperre an für 1 Std\.", r"TP-Sperre an – noch 1 Std\.",
            r"TP block off\.", r"There was no TP block\.", r"TP-Sperre an für 24 Std\.", r"noch 24 Std\."],
        nein=[r"TP-Sperre an für 0", r"TP-Sperre an für 1441", r"TP-Sperre an für 24 Std. 1 Min"]),

    Fall("tpsperre_laeuft_von_selbst_ab", [
        "execute as Testi run tpsperre 1", "SLEEP63", "scoreboard players get Spammi ft_tpsperre"],
        ja=[an("Spammi", "✔ Die TP-Sperre ist abgelaufen"), an("FtTestEn", "✔ The TP block has ended"),
            r"Spammi has 0 \[ft_tpsperre\]"], warten=2),

    Fall("tpsperre_beim_beitreten", [
        "execute as Testi run tpsperre 10", "SLEEP1", "player Spammi kill", "SLEEP2", "player Spammi spawn", "SLEEP4",
        "gamemode survival Spammi", "scoreboard players set Spammi ft_lang 0", "SLEEP1.5",
        "scoreboard players get Spammi ft_tpsperre", "execute as Testi run tpsperre aus"],
        ja=[an("Spammi", "Teleportieren ist gerade gesperrt \\(Event\\) – noch 10 Min\\."), r"Spammi has 1 \[ft_tpsperre\]"],
        sprache_egal=True),

    Fall("teamhilfe_owner_tpsperre", ["execute as Testi run teamhilfe owner", "execute as FtTestEn run teamhelp owner"],
         ja=[an("Testi", "/tpsperre <Minuten>"), an("FtTestEn", "/tpblock <minutes>"), an("FtTestEn", "toggle: blocks for 1 hour")]),

    # ---------------- Hilfe-Seiten mit den neuen Regeln
    Fall("hilfe_teleport_regeln", ["execute as Testi run trigger hilfe set 4", "execute as FtTestEn run trigger help set 4",
                                   "execute as Testi run trigger hilfe set 3", "execute as FtTestEn run trigger help set 3"],
         ja=[an("Testi", "Regeln: Spam-Schutz und Teleport"), an("FtTestEn", "Rules: spam protection and teleport"),
             an("Testi", "zusammen höchstens 2× in 10 Minuten"), an("FtTestEn", "together at most 2× in 10 minutes"),
             an("Testi", "Bei Events kann der Owner Teleports"), an("FtTestEn", "During events the owner can block")]),
]

# ---------------- TP-Sperre fuer einzelne Spieler (gilt auch fuer Team/Operator; die Sperre fuer alle bleibt davon unberuehrt)
FAELLE += [
    Fall("tpsperre_einzeln_deutsch", FREI + [
        "schutztest tpreset Spammi", sp("Spammi", "home set e"), "SLEEP0.5",
        "execute as Testi run tpsperre Spammi 5", "SLEEP1.5",
        sp("Spammi", "home tp e"), "SLEEP1", "execute as Spammi run trigger spawn", "SLEEP0.5",
        "scoreboard players get Spammi ft_tpsperre", "scoreboard players get Spammi ft_tprest",
        "scoreboard players get FtTestEn ft_tpsperre", "execute as Testi run tpsperre stand",
        "execute as Testi run tpsperre Spammi aus", "SLEEP1.5", "scoreboard players get Spammi ft_tpsperre"],
        ja=[an("Spammi", "⚠ Teleportieren ist für dich 5 Min\. gesperrt\. Enderperlen gehen weiter\."),
            an("Spammi", "Teleportieren ist für dich gesperrt – noch 5 Min\. Enderperlen gehen\."),
            r"Spammi has 2 \[ft_tpsperre\]", r"Spammi has 5 \[ft_tprest\]", r"FtTestEn( \[AFK\])? has 0 \[ft_tpsperre\]",
            r"TP-Sperre aus\.", r" · Spammi gesperrt – noch 5 Min\. \(von Testi\)",
            an("Spammi", "✔ Du darfst wieder teleportieren\."), r"Spammi has 0 \[ft_tpsperre\]",
            r"TP-Sperre fuer Spammi \(5 Minuten\) von Testi", r"TP-Sperre fuer Spammi aufgehoben von Testi"],
        nein=[an("FtTestEn", "(für dich|for you)"), an("Spammi", "Teleport 1 von")]),

    Fall("tpsperre_einzeln_englisch_auch_team", FREI + [
        "schutztest tpreset FtTestEn", sp("FtTestEn", "home set f"), "SLEEP0.5",
        "execute as Testi run tpsperre FtTestEn 3", "SLEEP1.5", sp("FtTestEn", "home tp f"), "SLEEP1",
        "execute as FtTestEn run trigger spawn", "SLEEP0.5",
        "execute as Testi run tpsperre FtTestEn", "SLEEP1.5", "scoreboard players get FtTestEn ft_tpsperre"],
        ja=[an("FtTestEn", "⚠ Teleporting is blocked for you for 3 min\. Ender pearls still work\."),
            an("FtTestEn", "Teleporting is blocked for you – 3 min left\. Ender pearls still work\."),
            an("FtTestEn", "✔ You may teleport again\."), r"FtTestEn( \[AFK\])? has 0 \[ft_tpsperre\]"]),

    Fall("tpsperre_einzeln_mehrere_schalter_rechte", FREI + [
        "execute as Testi run tpsperre @a[name=!Testi]", "SLEEP1", "execute as Testi run tpblock status",
        sp("Spammi", "tpsperre FtTestEn 5"), "SLEEP0.5",
        "execute as Testi run tpsperre @a[name=!Testi] aus", "SLEEP1", "execute as Testi run tpsperre Spammi aus"],
        ja=[r"TP-Sperre fuer (Spammi, FtTestEn|FtTestEn, Spammi) \(60 Minuten\)", r"Spammi blocked – 1 h left|Spammi gesperrt – noch 1 Std\.",
            r"FtTestEn (blocked – 1 h left|gesperrt – noch 1 Std\.)", an("Spammi", "⚠ Teleportieren ist für dich 1 Std\. gesperrt"),
            r"TP-Sperre aufgehoben für (Spammi, FtTestEn|FtTestEn, Spammi)\.", r"Da war keine TP-Sperre für einzelne Spieler\."],
        nein=[r"TP-Sperre fuer FtTestEn \(5 Minuten\)"]),

    Fall("tpsperre_einzeln_laeuft_ab", FREI + [
        "execute as Testi run tpsperre Spammi 1", "SLEEP63", "scoreboard players get Spammi ft_tpsperre"],
        ja=[an("Spammi", "✔ Deine TP-Sperre ist abgelaufen – du darfst wieder teleportieren\."), r"Spammi has 0 \[ft_tpsperre\]",
            r"TP-Sperre fuer Spammi abgelaufen"], warten=2),
]
