# -*- coding: utf-8 -*-
"""Mc2Discord (Discord-Bruecke) - wird an faelle.FAELLE angehaengt.

Im Test gibt es keinen Token, also keine echte Verbindung zu Discord. Geprueft wird, dass der Mod mit unserer Config
nichts kaputtmacht: Chat, tellraw-Meldungen und /discord laufen normal. Die Config-Pruefung selbst steht in
testlauf.discord_pruefen().
"""
from faelle import Fall, an

FAELLE = [
    Fall("discord_befehl_und_chat", [
        "execute as Testi run discord", "execute as FtTestEn run discord",
        "tellraw Testi {\"text\":\"DiscordTellrawTest\"}",
        "say DiscordSayTest"],
        # /discord per "execute as" von der Konsole: die Antwort geht an die Konsole (System chat), einmal je Aufruf
        ja=[r"System chat: Fischteich-Discord \(Einladung / invite\)",
            an("Testi", r"DiscordTellrawTest"), r"\[Server\] DiscordSayTest"],
        nein=[r"(?i)mc2discord.*(exception|error)"]),
]
