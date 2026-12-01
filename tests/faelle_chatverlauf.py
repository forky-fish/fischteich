# -*- coding: utf-8 -*-
"""Chat-Verlauf (N7) - wird an faelle.FAELLE angehaengt.

Testi/FtTestEn sind Operator (Spam-Schutz frei), Spammi ist normaler Spieler.
Was ein Mod-Befehl als Antwort schickt, kommt beim Spieler nur an, wenn er ihn selbst schickt: schutztest befehl <Name> 1 <Befehl>.
Chat-Inhalte bewusst ohne typisch deutsche/englische Woerter (die Sprachpruefung schaut auf jede Zeile).
"""
from faelle import Fall, an


def sp(name, befehl):
    return f"schutztest befehl {name} 1 {befehl}"


FAELLE = [
    Fall("chatverlauf_mitschreiben", [
        "schutz frei Spammi", "SLEEP11",
        "schutztest vollchat Testi Verlauf A1", "schutztest vollchat FtTestEn Fisch B2 :herz:",
        "execute as Testi run durchsage Verlaufsdurchsage", "say Konsolensatz",
        sp("Testi", "msg FtTestEn geheim123"), "SLEEP1",
        sp("Spammi", "chatverlauf"), sp("FtTestEn", "chathistory"), sp("Testi", "chatverlauf")],
        ja=[an("Spammi", "━━ Chat-Verlauf · Seite 1 von \\d+ ━━"), an("Spammi", "\\d\\d\\.\\d\\d\\. \\d\\d:\\d\\d Testi: Verlauf A1"),
            an("Spammi", "FtTestEn: Fisch B2 ❤"), an("Spammi", "\\[Testi\\] Verlaufsdurchsage"), an("Spammi", "\\[Server\\] Konsolensatz"),
            an("FtTestEn", "━━ Chat history · page 1 of \\d+ ━━"), an("FtTestEn", "\\[private\\] Testi → FtTestEn: geheim123"),
            an("Testi", "\\[privat\\] Testi → FtTestEn: geheim123"), an("Spammi", "\\[« älter\\]"), an("FtTestEn", "\\[newer »\\]")],
        nein=[an("Spammi", "geheim123")]),

    Fall("chatverlauf_seiten", [f"schutztest vollchat Testi Zeile{i:02d}" for i in range(25)] + [
        "SLEEP1", "schutz frei Spammi", "SLEEP11",
        sp("Spammi", "chatverlauf 1"), sp("Spammi", "chatverlauf 2"), sp("Spammi", "chatverlauf 999"),
        sp("Spammi", "chatverlauf 1 5"), sp("Spammi", "chatverlauf 1 101"), sp("Spammi", "chatverlauf 0"),
        "SLEEP11", sp("FtTestEn", "chathistory 999"), sp("FtTestEn", "chathistory 2 20")],
        ja=[an("Spammi", "Testi: Zeile24"), an("Spammi", "Testi: Zeile15"), an("Spammi", "Testi: Zeile14"), an("Spammi", "Testi: Zeile05"),
            an("Spammi", "Es gibt nur \\d+ Seiten"), an("FtTestEn", "There are only \\d+ pages"),
            an("Spammi", "Seite 2 von"), an("FtTestEn", "page 2 of"), an("FtTestEn", "Testi: Zeile04")]),

    Fall("chatverlauf_sonderzeichen", [
        "schutztest vollchat Testi Ümlaute äöü ß – \"Zitat\" {json} \\n ❤", "SLEEP1", sp("Testi", "chatverlauf 1 5")],
        ja=[an("Testi", "Testi: Ümlaute äöü ß – \"Zitat\" \\{json\\} \\\\n ❤")]),

    Fall("chatverlauf_privat_mehrere", [
        sp("FtTestEn", "msg @a[name=!FtTestEn] Gruppe77"), sp("FtTestEn", "msg Niemand Leer55"), sp("FtTestEn", "msg Testi"),
        "SLEEP1", sp("Spammi", "chatverlauf 1 5"), sp("Testi", "chatverlauf 1 5"), sp("FtTestEn", "chathistory 1 5")],
        ja=[an("Spammi", "→ .*Spammi.*: Gruppe77"), an("Testi", "→ .*Testi.*: Gruppe77"), an("FtTestEn", "FtTestEn → .*: Gruppe77")],
        nein=[r"SONDE system an \w+: .*Leer55"]),

    Fall("chatverlauf_in_hilfe", ["execute as Testi run trigger hilfe", "execute as FtTestEn run trigger help",
                                  "execute as Testi run trigger hilfe set 3", "execute as FtTestEn run trigger help set 3"],
         ja=[an("Testi", "/chatverlauf.*nachlesen, was im Chat stand"), an("FtTestEn", "/chathistory.*read what was in the chat"),
             an("Testi", r"private Nachrichten \(/msg\) sehen nur"), an("FtTestEn", r"private messages \(/msg\) are only shown")]),
]
