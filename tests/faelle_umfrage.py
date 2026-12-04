# -*- coding: utf-8 -*-
"""Umfragen (N1) - wird an faelle.FAELLE angehaengt.

Testi/FtTestEn sind Operator (= Team, duerfen fremde Umfragen beenden, keine Grenze); Spammi ist normaler Spieler.
Fuer einen englischen Nicht-Team-Spieler wird FtTestEn kurz deop.
Jeder Fall beginnt mit "schutztest umfrageleeren" (Nummern starten wieder bei 1).
Zeitangaben prueft "schutztest umfragezerlegen" mit fester Uhrzeit Fr 04.12.2026 18:00 (Berlin); "EN " davor = englischer Spieler.
Fragen/Antworten bewusst ohne typisch deutsche/englische Woerter (die Sprachpruefung schaut auf jede Zeile).
"""
from faelle import Fall, an


def sp(name, befehl):
    return f"schutztest befehl {name} 1 {befehl}"


def z(text):
    return f"schutztest umfragezerlegen {text}"


FREI = ["schutz frei Spammi", "schutz frei FtTestEn", "SLEEP11", "schutztest umfrageleeren"]
ZL = r"schutztest umfragezerlegen: "

FAELLE = [
    # ---------------- Zeitangaben und Zerlegen (feste Uhrzeit 04.12.2026 18:00)
    Fall("umfrage_zerlegen_zeiten", [
        z("Pizza?"), z("20:30 Ramen?"), z("17:00 Tacos?"), z("05.12. 20:30 Sushi?"), z("06.12. Curry?"),
        z("45 Pasta?"), z("90m Kebab?"), z("2h Falafel?"), z("1h30m Waffel?"), z("1h30 Donut?"), z("2std Bagel?"),
        z("3d Nudel?"), z("3t Brezel?"), z("0 Muffin?"), z("05.12.2026 08:15 Toast?"), z("5:05 Fondue?")],
        ja=[ZL + r"ende=04\.12\.2026 18:30 gekuerzt=false anonym=false mehrfach=false frage=Pizza\? antworten=\[Ja, Nein\]",
            ZL + r"ende=04\.12\.2026 20:30 .*frage=Ramen\?",
            ZL + r"ende=05\.12\.2026 17:00 .*frage=Tacos\?",       # Uhrzeit vorbei = morgen
            ZL + r"ende=05\.12\.2026 20:30 .*frage=Sushi\?",
            ZL + r"ende=06\.12\.2026 23:59 .*frage=Curry\?",       # Tag ohne Uhrzeit = bis Tagesende
            ZL + r"ende=04\.12\.2026 18:45 .*frage=Pasta\?",
            ZL + r"ende=04\.12\.2026 19:30 .*frage=Kebab\?",
            ZL + r"ende=04\.12\.2026 20:00 .*frage=Falafel\?",
            ZL + r"ende=04\.12\.2026 19:30 .*frage=Waffel\?",
            ZL + r"ende=04\.12\.2026 19:30 .*frage=Donut\?",
            ZL + r"ende=04\.12\.2026 20:00 .*frage=Bagel\?",
            ZL + r"ende=07\.12\.2026 18:00 gekuerzt=false .*frage=Nudel\?",   # genau 72 Std. = nicht gekuerzt
            ZL + r"ende=07\.12\.2026 18:00 gekuerzt=false .*frage=Brezel\?",
            ZL + r"ende=04\.12\.2026 18:01 .*frage=Muffin\?",      # mindestens 1 Minute
            ZL + r"ende=05\.12\.2026 08:15 .*frage=Toast\?",
            ZL + r"ende=05\.12\.2026 05:05 .*frage=Fondue\?"]),

    Fall("umfrage_zerlegen_grenzen", [
        z("4d Tofu?"), z("80h Tofu2?"), z("03.12. 10:00 Tofu3?"), z("01.01.2026 Tofu4?"), z("31.02. Tofu5?"),
        z("25:00 Tofu6?"), z("anonym"), z("Tofu7? | Solo"), z("Tofu8? | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10"),
        z("Q" * 151), z("Tofu9? | " + "A" * 41 + " | B"), z("Tofu10? | A | | B |"), z("EN Tofu11?"),
        z("EN anonymous multi 2h Tofu12? | A | B | C"), z("mehrfach anonym 20:30 Tofu13? | A | B"),
        z("Wer „gewinnt“? {x} \"q\" | Ä ö | ❤"), z("3d2 Tofu14?"), z("EN 01.01.2026 Tofu15?")],
        ja=[ZL + r"ende=07\.12\.2026 18:00 gekuerzt=true .*frage=Tofu\?",
            ZL + r"ende=07\.12\.2026 18:00 gekuerzt=true .*frage=Tofu2\?",
            ZL + r"ende=07\.12\.2026 18:00 gekuerzt=true .*frage=Tofu3\?",   # 03.12. ist vorbei = naechstes Jahr = gekuerzt
            ZL + r"fehler=Dieser Zeitpunkt ist schon vorbei\. \| That time has already passed\.",
            ZL + r"fehler=Datum nicht erkannt: 31\.02\. \| Date not recognised: 31\.02\.",
            ZL + r"ende=04\.12\.2026 18:30 .*frage=25:00 Tofu6\?",            # keine Uhrzeit = gehoert zur Frage
            ZL + r"fehler=Es fehlt die Frage\. .* \| The question is missing\.",
            ZL + r"fehler=Bitte mindestens 2 Antworten, getrennt mit \| \| Please give at least 2 answers",
            ZL + r"fehler=Höchstens 9 Antworten\. \| At most 9 answers\.",
            ZL + r"fehler=Die Frage ist zu lang \(höchstens 150 Zeichen\)\. \| The question is too long",
            ZL + r"fehler=Eine Antwort ist zu lang \(höchstens 40 Zeichen\)\. \| An answer is too long",
            ZL + r"ende=.* frage=Tofu10\? antworten=\[A, B\]",                # leere Antworten fallen weg
            ZL + r"ende=04\.12\.2026 18:30 .*frage=Tofu11\? antworten=\[Yes, No\]",
            ZL + r"ende=04\.12\.2026 20:00 gekuerzt=false anonym=true mehrfach=true frage=Tofu12\? antworten=\[A, B, C\]",
            ZL + r"ende=04\.12\.2026 20:30 gekuerzt=false anonym=true mehrfach=true frage=Tofu13\?",
            ZL + r"ende=.* frage=Wer „gewinnt“\? \{x\} \"q\" antworten=\[Ä ö, ❤\]",
            ZL + r"ende=04\.12\.2026 18:30 .*frage=3d2 Tofu14\?",               # unklare Dauer = gehoert zur Frage
            ZL + r"fehler=.*That time has already passed"]),

    # ---------------- Starten, Abstimmen, Stimme aendern/zuruecknehmen, Ablauf mit Ergebnis
    Fall("umfrage_ablauf_deutsch_englisch", FREI + [
        sp("Spammi", "umfrage neu Pizza? | Pasta | Sushi | Ramen"), "SLEEP0.5",
        sp("Testi", "abstimmen 1 1"), sp("FtTestEn", "vote 1 2"), sp("Spammi", "abstimmen 1 1"), sp("Spammi", "abstimmen 1 2"),
        sp("Testi", "abstimmen 1 1"), sp("Spammi", "umfrage 1"), sp("FtTestEn", "poll"), sp("Testi", "umfrage"),
        "schutztest umfrageablauf 1", "SLEEP2.5",
        sp("Testi", "abstimmen 1 3"), sp("FtTestEn", "poll 1"), sp("Spammi", "umfrage")],
        ja=[an("Testi", "📊 Umfrage #1 · Spammi: Pizza\\?"), an("FtTestEn", "📊 Poll #1 · Spammi: Pizza\\?"),
            an("Spammi", "📊 Umfrage #1 · Spammi: Pizza\\?"),
            an("Testi", "\\[1\\] Pasta"), an("FtTestEn", "\\[3\\] Ramen"),
            an("Testi", "bis \\d\\d:\\d\\d \\(noch 30 Min\\.\\) · 0 Stimmen · Maus auf die Zahl = wer"),
            an("FtTestEn", "until \\d\\d:\\d\\d \\(30 min left\\) · 0 votes · hover a number = who"),
            an("Testi", "✔ Deine Stimme: Pasta"), an("FtTestEn", "✔ Your vote: Sushi"),
            an("Spammi", "✔ Deine Stimme: Pasta"), an("Spammi", "✔ Deine Stimme: Sushi"),
            an("Testi", "Stimme für „Pasta“ zurückgenommen\\."),
            an("Spammi", "\\[2\\] Sushi ✔ .*2 \\(100 %\\)"), an("Spammi", "2 Stimmen"),
            an("FtTestEn", "━━ Open polls ━━"), an("FtTestEn", "#1 Pizza\\? · until \\d\\d:\\d\\d \\[view\\]"),
            an("Testi", "━━ Offene Umfragen ━━"), an("Testi", "#1 Pizza\\? · bis \\d\\d:\\d\\d \\[ansehen\\]"),
            an("Testi", "📊 Ergebnis – Umfrage #1"), an("FtTestEn", "📊 Result – poll #1"),
            an("Testi", "Gewonnen: Sushi \\(2\\)"), an("FtTestEn", "Winner: Sushi \\(2\\)"), an("Spammi", "Gewonnen: Sushi \\(2\\)"),
            an("Testi", "Umfrage #1 läuft nicht \\(mehr\\)\\."),
            an("FtTestEn", "ended · 2 votes"),
            an("Spammi", "Gerade läuft keine Umfrage"),
            r"Umfrage #1 Ergebnis: \[0, 2, 0\] \[Sushi\]"],
        nein=[an("Testi", "Ergebnis.*Pasta \\(")]),

    Fall("umfrage_falsche_zahlen", FREI + [
        sp("FtTestEn", "poll new Pizza? | Pasta | Sushi"), "SLEEP0.5",
        sp("Spammi", "abstimmen 1 5"), sp("FtTestEn", "vote 1 3"), sp("Spammi", "abstimmen 99 1"), sp("FtTestEn", "vote 42 1"),
        sp("Spammi", "umfrage 77"), sp("FtTestEn", "poll 77"), sp("Spammi", "umfrage ende 55"), sp("FtTestEn", "poll cancel 55"),
        "execute as Testi run abstimmen 1 1"],
        ja=[an("Spammi", "Diese Umfrage hat nur 2 Antworten\\."), an("FtTestEn", "This poll only has 2 answers\\."),
            an("Spammi", "Umfrage #99 läuft nicht \\(mehr\\)\\."), an("FtTestEn", "Poll #42 is not running \\(any more\\)\\."),
            an("Spammi", "Umfrage #77 gibt es nicht\\."), an("FtTestEn", "Poll #77 does not exist\\."),
            an("Spammi", "Umfrage #55 läuft nicht"), an("FtTestEn", "Poll #55 is not running"),
            an("Testi", "📊 Umfrage #1 · FtTestEn: Pizza\\?"), an("Testi", "\\[1\\] Pasta")],
        nein=[an("Spammi", "✔ Deine Stimme"), an("FtTestEn", "✔ Your vote")]),

    # ---------------- Mehrfach, anonym
    Fall("umfrage_mehrfach", FREI + [
        sp("Testi", "umfrage neu mehrfach Pizza? | Pasta | Sushi | Ramen"), "SLEEP0.5",
        sp("Testi", "abstimmen 1 1"), sp("Testi", "abstimmen 1 3"), sp("FtTestEn", "vote 1 2"), sp("FtTestEn", "vote 1 3"),
        sp("Testi", "abstimmen 1 1"), "schutztest umfrageablauf 1", "SLEEP2.5"],
        ja=[an("Testi", "✔ Deine Stimme: Pasta, Ramen"), an("FtTestEn", "✔ Your vote: Sushi, Ramen"),
            an("Testi", "Stimme für „Pasta“ zurückgenommen"), an("Testi", "mehrere Antworten möglich"),
            an("FtTestEn", "several answers allowed"), an("Testi", "Gewonnen: Ramen \\(2\\)"), an("FtTestEn", "Winner: Ramen \\(2\\)"),
            r"Umfrage #1 Ergebnis: \[0, 1, 2\] \[Ramen\]"]),

    Fall("umfrage_anonym_und_gleichstand", FREI + [
        sp("FtTestEn", "poll new anonymous 2h Pizza? | Pasta | Sushi"), sp("Spammi", "umfrage neu anonym Tacos? | Mais | Bohne"), "SLEEP0.5",
        sp("Testi", "abstimmen 1 1"), sp("Spammi", "abstimmen 1 2"), "schutztest umfrageablauf 1", "SLEEP2.5",
        sp("Spammi", "umfrage ende 2")],
        ja=[an("Testi", "anonym"), an("FtTestEn", "· anonymous"), an("Testi", "bis \\d\\d:\\d\\d \\(noch (1 Std\\. 59 Min\\.|2 Std\\.)\\)"),
            an("FtTestEn", "until \\d\\d:\\d\\d \\((1 h 59 min|2 h) left\\)"),
            an("Testi", "Gleichstand: Pasta, Sushi \\(je 1\\)"), an("FtTestEn", "Tie: Pasta, Sushi \\(1 each\\)"),
            an("Spammi", "Keine Stimmen abgegeben\\."), an("FtTestEn", "No votes were cast\\.")],
        nein=[an("\\w+", "anonym.*Maus auf die Zahl"), an("FtTestEn", "anonymous.*hover a number")]),

    # ---------------- Beenden/Abbrechen: nur Ersteller oder Team
    Fall("umfrage_ende_rechte", FREI + [
        "deop FtTestEn", "SLEEP0.5",
        sp("Spammi", "umfrage neu Pizza? | Pasta | Sushi"), sp("FtTestEn", "poll new Tacos? | Mais | Bohne"), "SLEEP0.5",
        sp("FtTestEn", "poll end 1"), sp("FtTestEn", "poll cancel 1"), sp("Spammi", "umfrage abbrechen 2"),
        sp("Testi", "umfrage abbrechen 1"), sp("FtTestEn", "poll end 2"), "op FtTestEn"],
        ja=[an("FtTestEn", "Only Spammi \\(or the team\\) can end this poll\\."),
            an("Spammi", "Nur FtTestEn \\(oder das Team\\) kann diese Umfrage beenden\\."),
            an("Spammi", "📊 Umfrage #1 \\(„Pizza\\?“\\) wurde abgebrochen\\."), an("FtTestEn", "📊 Poll #1 \\(\"Pizza\\?\"\\) was cancelled\\."),
            an("FtTestEn", "📊 Result – poll #2"), an("Testi", "📊 Ergebnis – Umfrage #2"),
            r"Umfrage #1 abgebrochen von Testi", r"Umfrage #2 beendet von FtTestEn"],
        nein=[an("\\w+", "Ergebnis – Umfrage #1"), an("\\w+", "Result – poll #1")]),

    # ---------------- Grenze 2 offene Umfragen pro Spieler (Team frei), 72-Std.-Hinweis
    Fall("umfrage_grenze_pro_spieler", FREI + [
        "deop FtTestEn", "SLEEP0.5",
        sp("Spammi", "umfrage neu A1? | X | Y"), sp("Spammi", "umfrage neu A2? | X | Y"), sp("Spammi", "umfrage neu A3? | X | Y"),
        sp("FtTestEn", "poll new B1?"), sp("FtTestEn", "poll new 5d B2?"), sp("FtTestEn", "poll new B3?"),
        sp("Testi", "umfrage neu C1?"), sp("Testi", "umfrage neu C2?"), sp("Testi", "umfrage neu 100h C3?"), "op FtTestEn",
        "SLEEP0.5", sp("Spammi", "umfrage"), sp("FtTestEn", "poll")],
        ja=[an("Spammi", "Du hast schon 2 offene Umfrage\\(n\\) – höchstens 2\\. Beende erst eine \\(/umfrage ende <Nr>\\)\\."),
            an("FtTestEn", "You already have 2 open poll\\(s\\) – max 2\\. End one first \\(/poll end <no>\\)\\."),
            an("FtTestEn", "Note: max 72 hours – shortened to 72 h\\."),
            an("Testi", "Hinweis: höchstens 72 Stunden – auf 72 Std\\. gekürzt\\."),
            an("Testi", "📊 Umfrage #7 · Testi: C3\\?"), an("FtTestEn", "#7 C3\\?")],
        nein=[an("\\w+", "A3\\?"), an("\\w+", "B3\\?"), an("Testi", "Du hast schon")]),

    # ---------------- Hinweis beim Beitreten (bis 3 Umfragen, dann "… und N weitere"), Neustart (Datei neu laden)
    Fall("umfrage_beitreten_und_neustart", FREI + [
        sp("Testi", "umfrage neu Q1?"), sp("Testi", "umfrage neu Q2?"), sp("Testi", "umfrage neu Q3?"), sp("Testi", "umfrage neu Q4?"),
        sp("Spammi", "abstimmen 2 1"), "SLEEP0.5", "schutztest umfrageneuladen", "SLEEP0.5",
        "player Spammi kill", "player FtTestEn kill", "SLEEP2", "player Spammi spawn", "player FtTestEn spawn", "SLEEP5",
        "op FtTestEn", "gamemode survival Spammi", "gamemode survival FtTestEn",
        "scoreboard players set Spammi ft_lang 0", "scoreboard players set FtTestEn ft_lang 1", "SLEEP1",
        sp("Spammi", "umfrage 2")],
        ja=[r"schutztest umfrageneuladen: 4 offen, 0 fertig, naechste 5",
            an("Spammi", "📊 Offene Umfragen:"), an("Spammi", "#1 Q1\\? \\[abstimmen\\]"), an("Spammi", "#3 Q3\\? \\[abstimmen\\]"),
            an("Spammi", "… und 1 weitere: /umfrage"),
            an("FtTestEn", "📊 Open polls:"), an("FtTestEn", "#2 Q2\\? \\[vote\\]"), an("FtTestEn", "… and 1 more: /poll"),
            an("Spammi", "\\[1\\] Ja ✔")],   # Stimme hat das Neuladen ueberlebt
        nein=[an("\\w+", "#4 Q4\\? \\[")]),

    # ---------------- Hilfe, Chat-Verlauf, Sonderzeichen
    Fall("umfrage_hilfe_verlauf_sonderzeichen", FREI + [
        sp("Spammi", "umfrage hilfe"), sp("FtTestEn", "poll help"),
        sp("Spammi", "umfrage neu „Q“? {x} | É ñ | ❤"), "SLEEP0.5", sp("Testi", "abstimmen 1 2"),
        "schutztest umfrageablauf 1", "SLEEP2.5", sp("Spammi", "chatverlauf 1 10"), sp("FtTestEn", "chathistory 1 10")],
        ja=[an("Spammi", "━━ Umfragen ━━"), an("Spammi", "/umfrage neu 20:30 Frage\\? \\| A \\| B"),
            an("Spammi", "anonym \\(keiner sieht, wer was gewählt hat\\)"),
            an("FtTestEn", "━━ Polls ━━"), an("FtTestEn", "/poll new 20:30 Question\\? \\| A \\| B"),
            an("FtTestEn", "anonymous \\(nobody sees who voted what\\)"),
            an("FtTestEn", "📊 Poll #1 · Spammi: „Q“\\? \\{x\\}"), an("Testi", "\\[1\\] É ñ"), an("Testi", "✔ Deine Stimme: ❤"),
            an("FtTestEn", "Winner: ❤ \\(1\\)"),
            an("Spammi", "\\[Spammi\\] 📊 Umfrage/Poll #1: „Q“\\? \\{x\\} \\(É ñ / ❤\\)"),
            an("FtTestEn", "\\[Spammi\\] 📊 Ergebnis/Result #1 „Q“\\? \\{x\\}: ❤ \\(1\\)")]),
]
