# -*- coding: utf-8 -*-
"""Automatischer Testlauf auf dem lokalen Testserver (ohne Fenster).

Aufruf (Git Bash, im Repo):   python -I tests/testlauf.py            -> alle Faelle
                               python -I tests/testlauf.py notiz amboss  -> nur Faelle, deren Name das enthaelt

Vorher bauen: python datapack/build.py --streng  und  ./gradlew.bat build  in jeder Mod.
Der Lauf
  - kopiert unsere Jars, das Datapack sowie die Configs von Styled Chat und Mc2Discord in den Testserver,
  - nimmt LuckPerms/vanilla-permissions fuer die Dauer heraus (sonst haben die Carpet-Testspieler keine Rechte)
    und legt dafuer die permissions-api 0.7.0 hin - danach wird alles wieder zurueckgelegt,
  - startet mit frischer Welt und allen Selbsttest-Schaltern,
  - Testspieler: Testi (Deutsch), FtTestEn (Englisch), beide Operator; Spammi (Deutsch, kein Operator),
  - prueft jeden Fall (faelle.py) und zusaetzlich JEDE Nachricht an Testi/FtTestEn auf die richtige Sprache,
  - schreibt das ganze Log nach testserver/logs/testlauf.log und endet mit Fehlercode 1, wenn etwas schiefging.
"""
import os
import re
import shutil
import subprocess
import sys
import threading
import time

HIER = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HIER)
sys.path.insert(0, HIER)
import faelle  # noqa: E402

SERVER = os.path.normpath(os.path.join(REPO, "..", "minecraft-server", "testserver"))
JAVA = os.environ.get("JAVA") or os.path.join(os.environ.get("APPDATA", ""), "ModrinthApp", "meta", "java_versions",
                                               "zulu25.38.109-ca-jre25.0.5.0.3-win_x64", "bin", "java.exe")
PERM_API = os.path.expanduser("~/.gradle/caches/modules-2/files-2.1/maven.modrinth/fabric-permissions-api/0.7.0/"
                              "8c536967c417676af59b4574fc079444a19c87fd/fabric-permissions-api-0.7.0.jar")
WEG = ["LuckPerms-Fabric-5.5.85.jar", "vanilla-permissions-0.3.6+26.1.2.jar"]
EIGENE = {"fischteich-schutz-1.0.0.jar": "mods/fischteich-schutz",
          "fischteich-spass-1.0.0.jar": "mods/fischteich-spass",
          "fischteich-statistik-1.0.0.jar": "mods/fischteich-statistik",
          "fischteich-heilung-1.0.0.jar": "mods/creeper-heilung"}


def vorbereiten(mit_lp=False):
    mods = os.path.join(SERVER, "mods")
    for jar, ordner in EIGENE.items():
        quelle = os.path.join(REPO, ordner, "build", "libs", jar)
        if os.path.exists(quelle):
            shutil.copy(quelle, mods)
        else:
            print(f"WARNUNG: {quelle} fehlt (nicht gebaut?) - es wird die alte Jar im Testserver benutzt")
    shutil.copy(os.path.join(REPO, "server", "config", "styled-chat.json"), os.path.join(SERVER, "config"))
    shutil.copy(os.path.join(REPO, "server", "config", "mc2discord.toml"), os.path.join(SERVER, "config"))
    beiseite = os.path.join(SERVER, "mods-weg")
    os.makedirs(beiseite, exist_ok=True)
    if not mit_lp:
        for jar in WEG:
            if os.path.exists(os.path.join(mods, jar)):
                shutil.move(os.path.join(mods, jar), os.path.join(beiseite, jar))
        shutil.copy(PERM_API, mods)
    welt = os.path.join(SERVER, "testwelt")
    if os.path.exists(welt):
        shutil.rmtree(welt)
    if os.path.exists(FLAN):
        shutil.copy(FLAN, FLAN_SICHER)
    behalten = os.path.join(SERVER, "fischteich-behalten")  # Chat, Notizbuch, Glaubenskrieg (ausserhalb der Welt)
    if os.path.exists(behalten):
        shutil.rmtree(behalten)
    os.makedirs(os.path.join(welt, "datapacks"))
    shutil.copy(os.path.join(REPO, "build", "Fischteich.zip"), os.path.join(welt, "datapacks"))
    with open(os.path.join(SERVER, "eula.txt"), "w") as f:
        f.write("eula=true\n")
    with open(os.path.join(SERVER, "server.properties"), "w") as f:
        f.write("level-name=testwelt\nonline-mode=false\nserver-port=25599\nlevel-type=minecraft\\:flat\n"
                "spawn-protection=0\nmax-players=5\ngenerate-structures=false\nview-distance=3\nsimulation-distance=3\n")


FLAN = os.path.join(SERVER, "config", "flan", "flan_config.json")
FLAN_SICHER = FLAN + ".testlauf"


def aufraeumen():
    # Glaubenskrieg-Tests aendern die Flan-Config; bricht ein Test mitten im Krieg ab, kommt sie hier zurueck
    if os.path.exists(FLAN_SICHER):
        shutil.copy(FLAN_SICHER, FLAN)
        os.remove(FLAN_SICHER)
    mods = os.path.join(SERVER, "mods")
    beiseite = os.path.join(SERVER, "mods-weg")
    for jar in WEG:
        if os.path.exists(os.path.join(beiseite, jar)):
            shutil.move(os.path.join(beiseite, jar), os.path.join(mods, jar))
    api = os.path.join(mods, os.path.basename(PERM_API))
    for _ in range(30):  # der Server gibt die Datei erst nach dem Beenden frei
        try:
            if os.path.exists(api):
                os.remove(api)
            break
        except PermissionError:
            time.sleep(1)


class Server:
    def __init__(self):
        flags = 0x08000000 if os.name == "nt" else 0  # kein Fenster
        self.p = subprocess.Popen(
            [JAVA, "-Xmx2G", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-Dfile.encoding=UTF-8",
             "-Dfischteich.schutz.selbsttest=true", "-Dfischteich.spass.selbsttest=true",
             "-Dfischteich.statistik.selbsttest=true", "-jar", "fabric-server.jar", "nogui"],
            cwd=SERVER, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            text=True, encoding="utf-8", errors="replace", creationflags=flags)
        self.log = []
        self.bereit = threading.Event()
        threading.Thread(target=self._lesen, daemon=True).start()

    def _lesen(self):
        for zeile in self.p.stdout:
            self.log.append(zeile.rstrip())
            if "Done (" in zeile:
                self.bereit.set()

    def befehl(self, b):
        self.p.stdin.write(b + "\n")
        self.p.stdin.flush()

    def stopp(self):
        try:
            self.befehl("stop")
            self.p.wait(120)
        except Exception:
            self.p.kill()


MARKE = re.compile(r"System chat: \[Server\] ##FALL (\S+)$")  # nur die echte Ansage, nicht die Wiederholung im Chat-Verlauf


def ausfuehren(s, fall):
    s.befehl(f"say ##FALL {fall.name}")
    for b in fall.befehle:
        if b.startswith("SLEEP"):
            time.sleep(float(b[5:]))
        else:
            s.befehl(b)
            time.sleep(0.4)
    time.sleep(fall.warten)


def abschnitte(log):
    teile, name = {}, None
    for zeile in log:
        m = MARKE.search(zeile)
        if m:
            name = m.group(1)
            teile[name] = []
        elif name:
            teile[name].append(zeile)
    return teile


def pruefe_fall(fall, zeilen):
    fehler = []
    text = "\n".join(zeilen)
    for muster in fall.ja:
        if not re.search(muster, text):
            fehler.append(f"fehlt: {muster}")
    for muster in fall.nein:
        m = re.search(muster, text)
        if m:
            fehler.append(f"darf nicht vorkommen: {muster}  ->  {m.group(0)[:160]}")
    if fall.pruef:
        fehler += fall.pruef(text)
    return fehler


# Sprache jeder Nachricht an die Testspieler
DEUTSCH = re.compile(r"[äöüÄÖÜß]|\b(und|der|die|das|nicht|ist|dein|deine|deinen|für|mit|oder|jetzt|noch|schon|Spieler|"
                     r"Sekunden|wurde|hier|alle|Seite|zum|zur|kein|keine|hat|wer|wie|heute|auch|nur|ein|eine|zu|im|"
                     r"auf|von|bei|sich|sind|kann|darf|nach|wieder|aus|ein|du|dich|dir|euch|bitte|danke)\b")
ENGLISCH = re.compile(r"\b(the|and|your|you|is|not|with|player|players|seconds|now|already|here|page|were|all)\b")
SONDE = re.compile(r"SONDE system an (\w+): (.*)$")


def sprachfehler(log, faelle_liste):
    erwartet = {"Testi": "de", "Spammi": "de", "FtTestEn": "en"}
    egal = {f.name for f in faelle_liste if f.sprache_egal}  # Faelle, in denen jemand absichtlich die Sprache wechselt
    fehler = []
    fall = None  # Meldungen beim Beitreten kommen, bevor der Test die Sprache setzt
    for zeile in log:
        marke = MARKE.search(zeile)
        if marke:
            fall = marke.group(1)
        if fall is None or fall in egal or fall == "ENDE":  # nach ENDE: Start des LuckPerms-Durchgangs (Beitreten)
            continue
        m = SONDE.search(zeile)
        if not m or m.group(1) not in erwartet:
            continue
        text = m.group(2)
        if text.startswith("[client-uebersetzt] "):
            continue
        # Zeilen aus dem Chat-Verlauf ("01.12. 21:34 Name: ...") zeigen Spieler-Text, wie er geschrieben wurde
        if re.match(r"\d\d\.\d\d\. \d\d:\d\d ", text):
            continue
        # Rueckmeldungen von Befehlen an Operatoren ("[FtTestEn: ...]", "[Server: ...]") sind in der Sprache des Ausloesers
        if re.match(r"\[(Server|Testi|FtTestEn|Spammi|Rcon): ", text):
            continue
        rein = re.sub(r"/\S+|\b(Testi|FtTestEn|Spammi)\b|https?://\S+", " ", text)
        # beide Sprachen in einer Zeile (" · " oder " / ") sind gewollt
        if " · " in rein or " / " in rein:
            if DEUTSCH.search(rein) and ENGLISCH.search(rein):
                continue
        if erwartet[m.group(1)] == "en" and DEUTSCH.search(rein):
            fehler.append(f"FtTestEn (Englisch) bekam Deutsch: {text[:200]}")
        if erwartet[m.group(1)] == "de" and ENGLISCH.search(rein) and not DEUTSCH.search(rein):
            fehler.append(f"{m.group(1)} (Deutsch) bekam Englisch: {text[:200]}")
    return sorted(set(fehler))


EIGENE_FEHLER = re.compile(r"(?i)(exception|error).*(fischteich|de\.fischteich)|fischteich.*(exception|error)"
                           r"|Failed to load function fischteich|"
                           r"Couldn't load function|Whilst parsing command")


def discord_pruefen(log):
    """Mc2Discord (ohne Token im Test): Config gelesen und nicht umgeschrieben, keine Ausnahme aus dem Mod."""
    fehler = []
    if not any("mc2discord" in z for z in log):
        return ["Mc2Discord nicht geladen (Jar fehlt im Testserver?)"]
    if not any("Invalid Discord bot token" in z for z in log):
        fehler.append("Mc2Discord: erwartete Meldung 'Invalid Discord bot token' fehlt (Config nicht gelesen?)")
    for z in log:
        if re.search(r"(?i)(exception|caused by|stacktrace).*(mc2discord|denisd3d)|(mc2discord|denisd3d).*exception", z):
            fehler.append("Mc2Discord: " + z[:200])
    with open(os.path.join(SERVER, "config", "mc2discord.toml"), encoding="utf-8") as f:
        cfg = f.read()
    if (len(re.findall(r"(?m)^\s*\[\[Channels\.Channel\]\]", cfg)) != 2
            or len(re.findall(r"(?m)^\s*\[\[Commands\.Permission\]\]", cfg)) != 2):
        fehler.append("Mc2Discord hat Kanaele oder Befehls-Rechte aus der Config entfernt")
    for muss in ['broadcast_commands = ["say", "me"]', 'subscriptions = ["logs", "command"]', 'permission_level = 4',
                 'permission_level = -1', 'allowed_mention = ["USER"]',
                 '"player_death", "chat"]', 'Der Fischteich ist online', '${color_start|#5865F2}[Discord]']:
        if muss not in cfg:
            fehler.append(f"Mc2Discord hat die Config veraendert, fehlt: {muss}")
    return fehler


def durchgang(liste, mit_lp, logname):
    """Ein Serverstart mit frischer Welt fuer diese Faelle. Liefert das Log (Liste von Zeilen) oder None."""
    vorbereiten(mit_lp)
    s = None
    try:
        s = Server()
        if not s.bereit.wait(300):
            print("Server kam nicht hoch")
            return None
        for b in faelle.START:
            if b.startswith("SLEEP"):
                time.sleep(float(b[5:]))
            else:
                s.befehl(b)
                time.sleep(0.5)
        for f in liste:
            ausfuehren(s, f)
        s.befehl("say ##FALL ENDE")
        time.sleep(1)
    finally:
        if s:
            s.stopp()
        aufraeumen()

    os.makedirs(os.path.join(SERVER, "logs"), exist_ok=True)
    with open(os.path.join(SERVER, "logs", logname), "w", encoding="utf-8") as f:
        f.write("\n".join(s.log))
    return s.log


def main():
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    auswahl = sys.argv[1:]
    liste = [f for f in faelle.FAELLE if not auswahl or any(a in f.name for a in auswahl)]
    ohne = [f for f in liste if not getattr(f, "mit_lp", False)]
    mit = [f for f in liste if getattr(f, "mit_lp", False)]
    log = []
    for teil, mit_lp, name in ((ohne, False, "testlauf.log"), (mit, True, "testlauf-lp.log")):
        if not teil:
            continue
        if mit_lp:
            print(f"(zweiter Durchgang mit LuckPerms: {len(teil)} Faelle, Log testlauf-lp.log)")
        zeilen = durchgang(teil, mit_lp, name)
        if zeilen is None:
            return 2
        log += zeilen
    s = type("Lauf", (), {"log": log})()

    teile = abschnitte(s.log)
    gut = schlecht = 0
    for f in liste:
        fehler = pruefe_fall(f, teile.get(f.name, []))
        if fehler:
            schlecht += 1
            print(f"FEHLER  {f.name}")
            for x in fehler:
                print(f"          {x}")
        else:
            gut += 1
            print(f"ok      {f.name}")
    allgemein = [z for z in s.log if EIGENE_FEHLER.search(z) and 'SONDE ' not in z and 'System chat:' not in z]
    allgemein += discord_pruefen(s.log)
    sprache = sprachfehler(s.log, liste)
    if allgemein:
        print("FEHLER  Log enthaelt Fehler unserer Mods/des Datapacks:")
        for z in allgemein[:30]:
            print("          " + z[:220])
    if sprache:
        print("FEHLER  falsche Sprache:")
        for z in sprache[:40]:
            print("          " + z)
    print(f"\n{gut} ok, {schlecht} Fehler, {len(allgemein)} Log-Fehler, {len(sprache)} Sprachfehler"
          f"  (ganzes Log: {os.path.join(SERVER, 'logs', 'testlauf.log')})")
    return 1 if (schlecht or allgemein or sprache) else 0


if __name__ == "__main__":
    sys.exit(main())
