# -*- coding: utf-8 -*-
"""Rollen-Umschalter (N5) - laeuft im zweiten Durchgang MIT LuckPerms (mit_lp=True, Log testlauf-lp.log).

Testi = owner (Deutsch), FtTestEn = admin (Englisch), beide zusaetzlich Operator Stufe 4 (wie der Owner auf dem Server).
Spammi = keine Rolle, kein Operator. Die Rollen werden zu Beginn mit echten LuckPerms-Befehlen angelegt.
"lp user <Name> parent info" schreibt die echten Gruppen ins Log; "schutztest rollestand" den Stand der Mod.
Hinweis: Carpet-Spieler haben bei LuckPerms keine geladenen Daten - ob die Rechte im Spiel wirken, zeigt nur ein echter Client.
"""
from faelle import Fall, an


def sp(name, befehl):
    return f"schutztest befehl {name} 1 {befehl}"


# LuckPerms findet die Carpet-Spieler nicht ueber den Namen (nie richtig eingeloggt) -> UUID aus usercache.json
def _uuids():
    import json
    import os
    datei = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "minecraft-server", "testserver", "usercache.json"))
    try:
        return {e["name"]: e["uuid"] for e in json.load(open(datei, encoding="utf-8"))}
    except Exception:
        return {}


_U = _uuids()


def lpu(name):
    return _U.get(name, name)


EINRICHTEN = [
    "lp creategroup moderator", "lp creategroup admin", "lp creategroup owner", "SLEEP1",
    "lp group admin parent add moderator", "lp group owner parent add admin", "SLEEP1",
    f"lp user {lpu('Testi')} parent clear", f"lp user {lpu('FtTestEn')} parent clear", f"lp user {lpu('Spammi')} parent clear", "SLEEP1",
    f"lp user {lpu('Testi')} parent add owner", f"lp user {lpu('FtTestEn')} parent add admin", "SLEEP1",
    "op Testi", "op FtTestEn", "deop Spammi", "SLEEP0.5",
]


def info(name):
    return [f"lp user {lpu(name)} parent info", "SLEEP1"]


FAELLE = [
    Fall("rolle_owner_runter_und_zurueck", EINRICHTEN + [
        sp("Testi", "rolle"), "SLEEP1",
        sp("Testi", "rolle moderator"), "SLEEP2", "schutztest rollestand"] + info("Testi") + [
        sp("Testi", "rolle"), "SLEEP2", "schutztest rollestand"] + info("Testi"),
        ja=[an("Testi", "Deine Rolle: Owner\\. Vorübergehend tiefer \\(echte Rechte, 60 Min\\.\\): \\[Admin\\] \\[Moderator\\] \\[Spieler\\]"),
            an("Testi", "Du bist jetzt vorübergehend Moderator – mit echten Rechten, bis \\d\\d:\\d\\d\\. \\[zurück\\] \\[\\+1 Std\\.\\]"),
            r"Rolle: Testi ist vorübergehend moderator statt owner \(entfernt \[owner\], Operator 4\)",
            r"Made Testi no longer a server operator",
            r"rollestand: Testi:owner->moderator weg=\[owner\] op=4",
            r"übergeordnete Gruppen:  \(Seite 1 von 1 - 2 Einträge\)\n.*System chat: > moderator\n.*läuft ab in 59 Minuten",
            r"System chat: > default\n.*System chat: > owner",
            an("Testi", "Du bist wieder Owner\\."), r"Made Testi a server operator",
            r"rollestand: leer", r"Rolle: Testi ist wieder owner \(zurück"],
        mit_lp=True),

    Fall("rolle_admin_englisch_verlaengern_ablauf", [
        sp("FtTestEn", "role"), "SLEEP1", sp("FtTestEn", "role player"), "SLEEP2", "schutztest rollestand",
        sp("FtTestEn", "role extend"), "SLEEP1", "schutztest rollebald FtTestEn", "SLEEP2",
        "schutztest rolleablauf FtTestEn", "SLEEP3", "schutztest rollestand"] + info("FtTestEn"),
        ja=[an("FtTestEn", "Your role: Admin\\. Temporarily lower \\(real permissions, 60 min\\): \\[Moderator\\] \\[Player\\]"),
            an("FtTestEn", "You are now temporarily Player – with real permissions, until \\d\\d:\\d\\d\\. \\[back\\] \\[\\+1 h\\]"),
            r"rollestand: FtTestEn:admin->spieler weg=\[admin\] op=4", r"Made FtTestEn no longer a server operator",
            an("FtTestEn", "Extended: Player until \\d\\d:\\d\\d\\."),
            an("FtTestEn", "4 min left as Player\\. \\[back\\] \\[\\+1 h\\]"),
            an("FtTestEn", "Your time as Player is up – you are Admin again\\."), r"Made FtTestEn a server operator",
            r"Rolle: FtTestEn ist wieder admin \(abgelaufen", r"übergeordnete Gruppen: .*\n.*System chat: > admin\n"],
        nein=[an("FtTestEn", "\\[Admin\\] \\[Moderator\\]")],   # Admin bekommt kein [Admin]
        mit_lp=True),

    Fall("rolle_falsch_und_rechte", [
        f"lp user {lpu('Spammi')} parent add moderator", "SLEEP1",
        sp("FtTestEn", "role admin"), sp("Testi", "rolle verlaengern"), sp("FtTestEn", "role back"),
        sp("Spammi", "rolle"), sp("Spammi", "rolle spieler"), "SLEEP2", "schutztest rollestand", f"lp user {lpu('Spammi')} parent clear", "SLEEP1"],
        ja=[an("FtTestEn", "Admin is not lower than your role \\(Admin\\)\\."),
            an("Testi", "Du hast gerade keine vorübergehende Rolle\\."),
            an("FtTestEn", "You do not have a temporary role right now\\."),
            r"rollestand: leer"],
        nein=[r"Rolle: Spammi", an("Spammi", "Deine Rolle")],
        mit_lp=True),

    Fall("rolle_wechseln_neuladen_beitreten", [
        sp("Testi", "rolle admin"), "SLEEP2", sp("Testi", "rolle spieler"), "SLEEP3", "schutztest rollestand"] + info("Testi") + [
        "schutztest rolleneuladen", "player Testi kill", "SLEEP2", "player Testi spawn", "SLEEP5",
        "gamemode survival Testi", "scoreboard players set Testi ft_lang 0", "SLEEP1",
        sp("Testi", "rolle admin"), "SLEEP3", "schutztest rollestand",
        sp("Testi", "rolle zurueck"), "SLEEP3", "schutztest rollestand"] + info("Testi"),
        ja=[an("Testi", "Du bist jetzt vorübergehend Admin"), an("Testi", "Du bist jetzt vorübergehend Spieler"),
            r"rollestand: Testi:owner->spieler weg=\[owner\] op=4",
            r"rolleneuladen: Testi:owner->spieler weg=\[owner\] op=4",
            an("Testi", "Du bist gerade vorübergehend Spieler \\(bis \\d\\d:\\d\\d\\)\\. \\[zurück\\] \\[\\+1 Std\\.\\]"),
            r"rollestand: Testi:owner->admin weg=\[owner\] op=4",
            an("Testi", "Du bist wieder Owner\\."), r"rollestand: leer",
            r"übergeordnete Gruppen:  \(Seite 1 von 1 - 1 Einträge\)\n.*System chat: > default",   # als "Spieler": keine Rolle
            r"System chat: > default\n.*System chat: > owner"],
        mit_lp=True),
]
