# -*- coding: utf-8 -*-
"""Glaubenskrieg - wird an faelle.FAELLE angehaengt. Die Faelle bauen aufeinander auf (gleiche Reihenfolge lassen).

Lager per echter Statistik: Testi = Kistentum, FtTestEn = J-Hopper, Spammi = keinem Lager (glaubetest setzen + glaubetest neu).
Testi/FtTestEn sind Operator Stufe 4 = duerfen den Krieg steuern; Spammi nicht.
"kriegtest schaden|kill <Angreifer> <Opfer>" = Schlag des Angreifers; "getroffen=false" = Schaden wurde verhindert.
"kriegtest bald" = Krieg endet in 4,5 Min. (Warnung), "kriegtest ablauf" = endet jetzt, "kriegtest neuladen" = Datei neu lesen.
"KRIEG an <Name>: ..." = was dieser Spieler in der Seitenleiste sieht (in seiner Sprache).
Flan: Spammi bekommt einen Claim; FtTestEn (kurz ohne Operator) darf dort vor und nach dem Krieg nichts abbauen, im Krieg schon.
"""
from faelle import Fall, an


def sp(name, befehl):
    return f"schutztest befehl {name} 1 {befehl}"


FREI = ["schutz frei Spammi", "schutz frei FtTestEn", "SLEEP11"]
LAGER = ["glaubetest setzen Testi 100 0 0 0", "glaubetest setzen FtTestEn 0 100 0 0", "glaubetest setzen Spammi 0 0 0 0", "glaubetest neu"]
CLAIM = ["execute at Spammi run fill ~-4 ~ ~-4 ~4 ~3 ~4 air", "execute at Spammi run flan add ~-4 ~-3 ~-4 ~4 ~6 ~4 minecraft:overworld Spammi",
         "SLEEP1"]


def abbauen(nr):
    """FtTestEn (ohne Operator) baut einen frischen Stein in Spammis Claim ab."""
    return [f"execute at Spammi run setblock ~2 ~{nr} ~2 minecraft:stone", "deop FtTestEn", "SLEEP0.5",
            f"execute at Spammi run schutztest abbauen FtTestEn ~2 ~{nr} ~2", "op FtTestEn", "SLEEP0.5"]


FAELLE = [
    Fall("krieg_1_claim_vorher_geschuetzt", FREI + LAGER + ["gamerule keep_inventory false"] + CLAIM + abbauen(1),
         ja=[r"schutztest abbauen: nicht abgebaut, dort jetzt stone"]),

    Fall("krieg_2_start_erst_fragen", [
        sp("Testi", "glaubenskrieg start 2h"), sp("FtTestEn", "holywar start"), sp("Testi", "glaubenskrieg start zwei"),
        sp("Spammi", "glaubenskrieg start"), "SLEEP0.5", "kriegtest neuladen"],
        ja=[an("Testi", "⚠ Vor dem Glaubenskrieg: im Nitrado-Webinterface ein BACKUP anlegen!"),
            an("Testi", "Dauer 2 Std\\.  \\[Backup ist gemacht – Krieg starten\\]"),
            an("FtTestEn", "⚠ Before the holy war: create a BACKUP in the Nitrado web interface!"),
            an("FtTestEn", "without a time limit \\(until /holywar end\\)  \\[Backup done – start the war\\]"),
            an("Testi", "Dauer nicht erkannt\\. Beispiele: 2h, 90m, 1h30, 45"),
            r"kriegtest neuladen: aktiv=false"],
        nein=[an("Spammi", "BACKUP"), an("\\w+", "(Glaubenskrieg #1 –|Holy war #1 –)")]),

    Fall("krieg_3_start", [
        sp("Testi", "glaubenskrieg start 2h bestaetigt"), "SLEEP2", "kriegtest neuladen",
        "scoreboard players get #krieg ft_konst", sp("Testi", "glaubenskrieg"), sp("FtTestEn", "holywar"), sp("Spammi", "glaubenskrieg")],
        ja=[an("Testi", "━━ ⚔ Glaubenskrieg #1 – Kistentum gegen J-Hopper ━━"), an("FtTestEn", "━━ ⚔ Holy war #1 – Chestianity vs J-Hopper ━━"),
            an("Testi", "Dein Lager: Kistentum – kämpfe gegen Zeugen J-Hoppers!"),
            an("FtTestEn", "Your camp: Jehopper's Witnesses – fight Chestianity!"),
            an("Spammi", "Du gehörst keinem Lager an – du kannst nicht angreifen und wirst nicht angegriffen\\."),
            an("Testi", "Keep Inventory an · Grundstücke offen \\(Claims aus\\)"), an("FtTestEn", "keep inventory on · claims open \\(claims off\\)"),
            an("Testi", "Dauer: bis \\d\\d:\\d\\d \\((1 Std\\. 59 Min\\.|2 Std\\.)\\)"),
            an("Spammi", "⚠ Danach wird die Welt auf den Stand vor dem Krieg zurückgesetzt"),
            an("FtTestEn", "⚠ Afterwards the world is reset to how it was before the war"),
            r"kriegtest neuladen: aktiv=true kriege=0 .*keepinventory=true", r"#krieg has 1 \[ft_konst\]",
            r"Glaubenskrieg: Claims ausgesetzt", r"KRIEG an FtTestEn: Chestianity 0 : 0 Jehopper's Witnesses",
            r"KRIEG an Testi: Kistentum 0 : 0 Zeugen J-Hoppers",
            an("Testi", "⚔ Glaubenskrieg #1 läuft · Kistentum 0 : 0 Zeugen J-Hoppers · noch"),
            an("FtTestEn", "⚔ Holy war #1 is on · Chestianity 0 : 0 Jehopper's Witnesses · .* left"),
            an("FtTestEn", "Your camp: Jehopper's Witnesses · 0 kills · 0 deaths"), an("Spammi", "Du gehörst keinem Lager an\\.")]),

    Fall("krieg_4_claim_im_krieg_offen", abbauen(2), ja=[r"schutztest abbauen: abgebaut, dort jetzt air"]),

    Fall("krieg_5_kampf", [
        "kriegtest schaden Testi FtTestEn", "kriegtest schaden FtTestEn Testi", "kriegtest schaden Testi Spammi",
        "kriegtest schaden Spammi FtTestEn", "SLEEP3.5",
        # Spammi wird jetzt Kistentum (war beim Start in keinem Lager) -> gehoert beim ersten Kontakt dazu
        "glaubetest setzen Spammi 50 0 0 0", "glaubetest neu", "kriegtest schaden Testi Spammi",
        "give FtTestEn minecraft:diamond 5", "kriegtest kill Testi FtTestEn", "SLEEP3",
        # Carpet-Testspieler verlassen beim Tod den Server -> wieder beitreten (Inventar kommt aus seinen gespeicherten Daten)
        "player FtTestEn spawn", "SLEEP5", "op FtTestEn", "gamemode survival FtTestEn", "scoreboard players set FtTestEn ft_lang 1", "SLEEP1",
        "clear FtTestEn minecraft:diamond 0", sp("FtTestEn", "holywar")],
        ja=[r"kriegtest schaden Testi -> FtTestEn: getroffen=true", r"kriegtest schaden FtTestEn -> Testi: getroffen=true",
            r"kriegtest schaden Testi -> Spammi: getroffen=false", r"kriegtest schaden Spammi -> FtTestEn: getroffen=false",
            an("Testi", "⚔ Spammi gehört keinem Lager an – geschützt\\."), an("Spammi", "⚔ Du gehörst keinem Lager an – kein Kampf für dich\\."),
            an("Testi", "⚔ Spammi ist in deinem Lager\\."),
            an("Testi", "⚔ Testi \\(Kistentum\\) besiegt FtTestEn \\(Zeugen J-Hoppers\\) – 1 : 0"),
            an("FtTestEn", "⚔ Testi \\(Chestianity\\) defeats FtTestEn \\(Jehopper's Witnesses\\) – 1 : 0"),
            r"Glaubenskrieg: Testi besiegt FtTestEn - Kistentum 1 : 0 J-Hopper",
            r"Found 5 matching item", r"KRIEG an FtTestEn: Chestianity 1 : 0 Jehopper's Witnesses",
            an("FtTestEn", "0 kills · 1 deaths")]),

    Fall("krieg_6_regeln_schalten", [
        sp("Testi", "glaubenskrieg regel keepinventory aus"), "SLEEP0.5", "kriegtest neuladen",
        sp("FtTestEn", "holywar rule claims on"), "SLEEP1", sp("FtTestEn", "holywar rule claims off"), "SLEEP1",
        sp("Spammi", "glaubenskrieg regel claims an"), sp("Testi", "glaubenskrieg regel keepinventory an"), "SLEEP0.5", "kriegtest neuladen"],
        ja=[an("Testi", "⚔ Keep Inventory im Krieg: aus – wer stirbt, verliert seine Sachen"),
            an("FtTestEn", "⚔ Keep inventory in the war: off – dying drops your items"),
            r"kriegtest neuladen: aktiv=true .*keepinventory=false",
            an("Testi", "⚔ Grundstücke im Krieg: wieder geschützt"), an("FtTestEn", "⚔ Claims in the war: open – claims do not apply"),
            r"Glaubenskrieg: Claims gelten wieder", r"Glaubenskrieg: Claims ausgesetzt",
            r"kriegtest neuladen: aktiv=true .*keepinventory=true"],
        nein=[r"Glaubenskrieg: Regel claims = true \(Spammi\)"]),

    Fall("krieg_7_warnung_und_ende", [
        "kriegtest bald", "SLEEP2.5", "kriegtest ablauf", "SLEEP2.5", "kriegtest neuladen",
        "scoreboard players get #krieg ft_konst", sp("Spammi", "glaubenskrieg"),
        "execute as Testi at @s run tp @s ~ ~ ~30", "execute as Spammi at @s run tp @s ~ ~ ~31", "SLEEP0.5", "kriegtest schaden Spammi Testi"],   # ausserhalb des Test-Claims (dort schuetzt Flan)
        ja=[an("Testi", "⚔ Der Glaubenskrieg endet in 5 Min\\.!"), an("FtTestEn", "⚔ The holy war ends in 5 min!"),
            an("Testi", "━━ ⚔ Glaubenskrieg #1 ist vorbei ━━"), an("FtTestEn", "━━ ⚔ Holy war #1 is over ━━"),
            an("Testi", "Kistentum 1 : 0 Zeugen J-Hoppers – Sieg für Kistentum!"),
            an("FtTestEn", "Chestianity 1 : 0 Jehopper's Witnesses – Victory for Chestianity!"),
            an("Testi", "Meiste Kills: Testi \\(1\\)"), an("FtTestEn", "Most kills: Testi \\(1\\)"),
            r"kriegtest neuladen: aktiv=false kriege=1 spieler=2 keepinventory=false", r"#krieg has 0 \[ft_konst\]",
            r"Glaubenskrieg: Claims gelten wieder", an("Spammi", "Gerade kein Glaubenskrieg\\. Bisher 1 – Siege: Kistentum 1, J-Hopper 0\\."),
            r"kriegtest schaden Spammi -> Testi: getroffen=true"],
        nein=[an("Testi", "Jetzt zurücksetzen")]),   # Ende durch Zeit: keine Anleitung

    Fall("krieg_8_claim_nachher_wieder_geschuetzt", ["execute as Spammi at @s run tp @s ~ ~ ~-31", "SLEEP0.5"] + abbauen(3), ja=[r"schutztest abbauen: nicht abgebaut, dort jetzt stone"]),

    Fall("krieg_9_ohne_zeit_ende_ehrentafel", [
        sp("FtTestEn", "holywar start confirmed"), "SLEEP1.5", sp("Testi", "glaubenskrieg"),
        sp("Testi", "glaubenskrieg ende"), "SLEEP1", sp("Spammi", "glaubenskrieg ehrentafel"), sp("FtTestEn", "holywar honours"),
        sp("Spammi", "glaubenskrieg ende"), "gamerule keep_inventory true"],
        ja=[an("FtTestEn", "Duration: until the owner ends it\\."), an("Testi", "Dauer: bis der Owner ihn beendet\\."),
            an("Testi", "⚔ Glaubenskrieg #2 läuft · Kistentum 0 : 0 Zeugen J-Hoppers · bis der Owner ihn beendet"),
            an("Testi", "Unentschieden!"), an("FtTestEn", "A draw!"),
            an("Testi", "Jetzt zurücksetzen: 1\\. Server stoppen"), an("Testi", "3\\. Nitrado-Backup von vor dem Krieg einspielen"),
            an("Spammi", "━━ ⚔ Ehrentafel der Glaubenskriege ━━"), an("Spammi", " 1\\. Testi  1 Kills · 0 Tode · 1 Kriege · 1 Siege"),
            an("Spammi", "FtTestEn  0 Kills · 1 Tode · 1 Kriege · 0 Siege"),
            an("Spammi", "#1 \\d\\d\\.\\d\\d\\.\\d{4}: 1 : 0 – Kistentum · meiste Kills Testi \\(1\\)"),
            an("Spammi", "#2 \\d\\d\\.\\d\\d\\.\\d{4}: 0 : 0 – unentschieden"),
            an("FtTestEn", "━━ ⚔ Holy war honours ━━"), an("FtTestEn", "1\\. Testi  1 kills · 0 deaths · 1 wars · 1 wins"),
            an("FtTestEn", "#2 \\d\\d\\.\\d\\d\\.\\d{4}: 0 : 0 – draw")],
        nein=[an("FtTestEn", "(Jetzt zurücksetzen|Reset now)"), an("Spammi", "Jetzt zurücksetzen")]),
]
