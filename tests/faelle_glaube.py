# -*- coding: utf-8 -*-
"""Kistentum gegen J-Hopper (N2) - wird an faelle.FAELLE angehaengt.

"glaubetest setzen <Spieler> <Kisten gesetzt> <Trichter gesetzt> <Kisten abgebaut> <Trichter abgebaut>" setzt die echten
Spieler-Statistiken, "glaubetest neu" rechnet alles neu (Faktor = Median Kisten/Trichter der Spieler mit beidem) und
schreibt jeden Spieler ins Log. "GLAUBE an <Zuschauer>: <Spieler> = <Text>" = was dieser Zuschauer in der Seitenleiste sieht.
K = Kisten gesetzt + 1/2 f Trichter abgebaut, T = f Trichter gesetzt + 1/2 Kisten abgebaut; Anteil = K/(K+T), ganze Prozent.
Titel: > 90, > 75, > 60, > 50 (eigene Seite), genau 50 = unentschieden.
"""
from faelle import Fall, an


def sp(name, befehl):
    return f"schutztest befehl {name} 1 {befehl}"


def setzen(name, kg, tg, ka, ta):
    return f"glaubetest setzen {name} {kg} {tg} {ka} {ta}"


def erg(name, k, t, prozent, de, en):
    return rf"glaubetest {name} K={k} T={t} prozentK={prozent} titel={de}/{en}"


FAELLE = [
    # f = Median(10, 1, 3) = 3
    Fall("glaube_rechnung_median_und_grenze_75", [
        setzen("Testi", 100, 10, 0, 0), setzen("FtTestEn", 20, 20, 0, 0), setzen("Spammi", 30, 10, 0, 0), "glaubetest neu", "SLEEP0.5"],
        ja=[r"glaubetest faktor=3\.0000 spieler=3",
            erg("Testi", "100.00", "30.00", 77, "Bischof", "Bishop"),
            erg("FtTestEn", "20.00", "60.00", 25, "Ketzer", "Heretic"),          # genau 75 % J-Hopper = noch Ketzer
            erg("Spammi", "30.00", "30.00", 50, "Unentschieden", "Undecided"),
            r"GLAUBE an Testi: Testi = Bischof 77 %", r"GLAUBE an FtTestEn: Testi = Bishop 77 %",
            r"GLAUBE an Testi: FtTestEn = Ketzer 75 %", r"GLAUBE an FtTestEn: FtTestEn = Heretic 75 %",
            r"GLAUBE an Spammi: Spammi = Unentschieden 50 %", r"GLAUBE an FtTestEn: Spammi = Undecided 50 %",
            r"GLAUBE titel an Testi: Kistentum ⚔ J-Hopper", r"GLAUBE titel an FtTestEn: Chestianity ⚔ J-Hopper"]),

    # f = 2 (nur Testi hat beides); Abbau zaehlt halb fuer die andere Seite
    Fall("glaube_abbau_zaehlt_halb", [
        setzen("Testi", 200, 100, 0, 4), setzen("FtTestEn", 0, 0, 10, 0), setzen("Spammi", 91, 0, 0, 0), "glaubetest neu", "SLEEP0.5"],
        ja=[r"glaubetest faktor=2\.0000 spieler=3",
            erg("Testi", "204.00", "200.00", 50, "Unentschieden", "Undecided"),      # 50,5 % -> gerundet 50
            erg("FtTestEn", "0.00", "5.00", 0, "Großer Trichterprophet", "Great Hopper Prophet"),
            erg("Spammi", "91.00", "0.00", 100, "Papst", "Pope")]),

    # f = 1 (Spammi 10/10); Grenzen 90/91
    Fall("glaube_grenze_90", [
        setzen("Spammi", 10, 10, 0, 0), setzen("Testi", 90, 0, 20, 0), setzen("FtTestEn", 9, 0, 182, 0), "glaubetest neu", "SLEEP0.5"],
        ja=[r"glaubetest faktor=1\.0000",
            erg("Testi", "90.00", "10.00", 90, "Bischof", "Bishop"),                # genau 90 = noch Bischof
            erg("FtTestEn", "9.00", "91.00", 9, "Großer Trichterprophet", "Great Hopper Prophet"),
            r"GLAUBE an FtTestEn: FtTestEn = Great Hopper Prophet 91 %"]),

    Fall("glaube_priester_suender", [
        setzen("Spammi", 10, 10, 0, 0), setzen("Testi", 61, 0, 78, 0), setzen("FtTestEn", 40, 0, 120, 0), "glaubetest neu", "SLEEP0.5"],
        ja=[erg("Testi", "61.00", "39.00", 61, "Priester", "Priest"), erg("FtTestEn", "40.00", "60.00", 40, "Sünder", "Sinner")]),

    Fall("glaube_ablasszahler_missionar", [
        setzen("Spammi", 10, 10, 0, 0), setzen("Testi", 51, 0, 98, 0), setzen("FtTestEn", 24, 0, 152, 0), "glaubetest neu", "SLEEP0.5"],
        ja=[erg("Testi", "51.00", "49.00", 51, "Ablasszahler", "Indulgence Payer"),
            erg("FtTestEn", "24.00", "76.00", 24, "Missionar", "Missionary"),
            r"GLAUBE an Testi: Testi = Ablasszahler 51 %", r"GLAUBE an FtTestEn: Testi = Indulgence Payer 51 %"]),

    # Weder Kisten noch Trichter = kein Glaube (verschwindet auch aus der Seitenleiste); ohne Spieler mit beidem f = 1
    Fall("glaube_ohne_kisten_kein_glaube", [
        setzen("Testi", 0, 0, 0, 0), setzen("FtTestEn", 0, 5, 0, 0), setzen("Spammi", 0, 0, 0, 0), "glaubetest neu", "SLEEP0.5",
        "scoreboard players get Testi st_glaube", sp("Testi", "stats"), sp("FtTestEn", "rangliste glaube")],
        ja=[r"glaubetest faktor=1\.0000 spieler=1", erg("FtTestEn", "0.00", "5.00", 0, "Großer Trichterprophet", "Great Hopper Prophet"),
            r"Can't get value of st_glaube for Testi|Testi has no st_glaube|No score",
            an("Testi", "Glaube noch keiner"), an("FtTestEn", "▣ Chestianity \\(0\\)"), an("FtTestEn", "Nobody yet\\.")],
        nein=[r"glaubetest Testi K=", r"glaubetest Spammi K=", r"GLAUBE an \w+: Testi ="]),

    # /stats und /rangliste glaube (Werte wie im ersten Fall: Testi Bischof, FtTestEn Ketzer, Spammi unentschieden)
    Fall("glaube_stats_und_top", [
        setzen("Testi", 100, 10, 0, 0), setzen("FtTestEn", 20, 20, 0, 0), setzen("Spammi", 30, 10, 0, 0), "glaubetest neu", "SLEEP0.5",
        sp("Testi", "stats"), sp("FtTestEn", "stats"), sp("Testi", "rangliste glaube"), sp("FtTestEn", "top glaube"),
        sp("Spammi", "rangliste glaube"), sp("Testi", "rangliste"), sp("FtTestEn", "top"), sp("Testi", "stats FtTestEn")],
        ja=[an("Testi", "Glaube ▣ Bischof 77 %"), an("FtTestEn", "Faith ▼ Heretic 75 %"), an("Testi", "Glaube ▼ Ketzer 75 %"),
            an("Testi", "━━ Kistentum ⚔ J-Hopper ━━"), an("Testi", "▣ Kistentum \\(1\\)"), an("Testi", "1\\. Testi  Bischof 77 %"),
            an("Testi", "▼ Zeugen J-Hoppers \\(1\\)"), an("Testi", "1\\. FtTestEn  Ketzer 75 %"), an("Testi", "◆ Unentschieden: Spammi"),
            an("Testi", "Du: Bischof 77 % \\(Kistentum\\)"), an("Testi", "Trichter-Faktor 3,00"),
            an("FtTestEn", "━━ Chestianity ⚔ J-Hopper ━━"), an("FtTestEn", "▼ Jehopper's Witnesses \\(1\\)"),
            an("FtTestEn", "1\\. Testi  Bishop 77 %"), an("FtTestEn", "◆ Undecided: Spammi"),
            an("FtTestEn", "You: Heretic 75 % \\(Jehopper's Witnesses\\)"), an("FtTestEn", "hopper factor 3\\.00"),
            an("Spammi", "Du: Unentschieden 50 %"),
            an("Testi", "\\[Glaube\\]"), an("FtTestEn", "\\[Faith\\]")]),

    # Offline-Spieler: Werte aus der Statistik-Datei (Spammi verlaesst den Server, Datei wird gespeichert)
    Fall("glaube_offline_aus_datei", [
        setzen("Spammi", 7, 0, 0, 0), "player Spammi kill", "SLEEP2", "glaubetest neu", "SLEEP0.5",
        "player Spammi spawn", "SLEEP5", "gamemode survival Spammi", "scoreboard players set Spammi ft_lang 0", "SLEEP1"],
        ja=[erg("Spammi", "7.00", "0.00", 100, "Papst", "Pope")],
        warten=2),
]
