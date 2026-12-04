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

# ---------------- Speicher, Datei, Suche, Datum (Owner 05.12.)
# "schutztest chatarchiv 300 60 Alt" = 300 erfundene Nachrichten "Archiv: Alt0..Alt299", stuendlich ab 01.01.2030 00:00.
# Mit "chatspeicher 100" liegen nur die neuesten 100 im Speicher, Alt0..Alt~199 muessen aus der Datei kommen.
FAELLE += [
    Fall("chatverlauf_alt_aus_datei_und_datum", [
        "schutz frei Spammi", "SLEEP11", "schutztest chatspeicher 100", "schutztest chatarchiv 300 60 Alt", "SLEEP0.5",
        sp("Spammi", "chatverlauf datum 01.01.2030 05:00"), sp("FtTestEn", "chathistory date 01.01.2030"),
        "schutztest chatneuladen", "SLEEP0.5", sp("Testi", "chatverlauf datum 02.01.2030 01:00"),
        sp("Spammi", "chatverlauf datum 01.01.2031"), sp("Spammi", "chatverlauf datum gestern"), sp("FtTestEn", "chathistory date 99.99.")],
        ja=[r"chatarchiv: \d+ gesamt, 1[01]\d im Speicher", r"chatneuladen: \d+ gesamt, 100 im Speicher",
            an("Spammi", "Ab 01\.01\.2030 05:00 \(▶ = erste Nachricht ab dann\):"), an("Spammi", "▶ 01\.01\. 05:00 Archiv: Alt5(?!\\d)"),
            an("FtTestEn", "From 01\.01\.2030 00:00 \(▶ = first message from then\):"), an("FtTestEn", "▶ 01\.01\. 00:00 Archiv: Alt0(?!\\d)"),
            an("Testi", "▶ 02\.01\. 01:00 Archiv: Alt25(?!\\d)"),
            an("Spammi", "Ab 01\.01\.2031 00:00 steht nichts mehr im Chat-Verlauf\."),
            an("Spammi", "Datum nicht erkannt\. Beispiele: /chatverlauf datum 03\.12\."),
            an("FtTestEn", "Date not recognised\. Examples: /chathistory date 03\.12\.")],
        nein=[r"Chat-Verlauf: Nachricht \d+ nicht lesbar"]),

    Fall("chatverlauf_suche", [
        "schutz frei Spammi", "SLEEP11",
        sp("Spammi", "chatverlauf suche Alt25"), sp("Spammi", "chatverlauf suchseite 2 Alt25"), sp("FtTestEn", "chathistory search alt29"),
        sp("Spammi", "chatverlauf suche zzqq"), sp("FtTestEn", "chathistory search zzqq"), sp("Spammi", "chatverlauf suche x"),
        sp("Spammi", "chatverlauf suche geheim123"), sp("Testi", "chatverlauf suche geheim123"), sp("Spammi", "chatverlauf suchseite 9 Alt25"),
        "schutztest chatspeicher 5000"],
        ja=[an("Spammi", "━━ Suche „Alt25“ · 11 Treffer · Seite 1 von 2 ━━"), an("Spammi", "Archiv: Alt259 \[Seite \d+\]"),
            an("Spammi", "\[« ältere Treffer\]"), an("Spammi", "Seite 2 von 2 ━━"), an("Spammi", "02\.01\. 01:00 Archiv: Alt25 \[Seite \d+\]"),
            an("Spammi", "\[neuere Treffer »\]"),
            an("FtTestEn", "━━ Search \"alt29\" · 11 results · page 1 of 2 ━━"), an("FtTestEn", "Archiv: Alt299 \[page \d+\]"),
            an("Spammi", "Nichts gefunden für „zzqq“\."), an("FtTestEn", "Nothing found for \"zzqq\"\."),
            an("Spammi", "Bitte mindestens 2 Zeichen suchen\."), an("Spammi", "Nichts gefunden für „geheim123“\."),
            an("Testi", "1 Treffer · Seite 1 von 1"), an("Testi", "\[privat\] Testi → FtTestEn: geheim123 \[Seite"),
            an("Spammi", "Es gibt nur 2 Seiten mit Treffern\.")],
        nein=[an("Spammi", "geheim123 \[")]),
]
