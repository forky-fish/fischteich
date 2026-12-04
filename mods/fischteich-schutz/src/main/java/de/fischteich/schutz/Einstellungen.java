package de.fischteich.schutz;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Einstellungen aus config/fischteich-schutz.json (wird beim ersten Start angelegt). */
public class Einstellungen {
	public boolean aktiv = true;
	/** Operatoren werden nicht gebremst. */
	public boolean opsAusgenommen = true;

	/** Hoechstens so viele Chat-Nachrichten ... */
	public int chatMax = 5;
	/** ... innerhalb so vieler Sekunden. */
	public int chatSekunden = 10;
	/** Dieselbe Nachricht erst nach so vielen Sekunden wieder (0 = aus). */
	public int gleicheNachrichtSekunden = 30;

	/** Hoechstens so viele Befehle ... */
	public int befehleMax = 10;
	/** ... innerhalb so vieler Sekunden. */
	public int befehleSekunden = 10;
	/** Befehle mit eigener Wartezeit in Sekunden (z. B. Teleport-Anfragen nicht im Sekundentakt). */
	public Map<String, Integer> langsameBefehle = Map.of("tpa", 20, "tpahere", 20, "tpask", 20, "tpaskhere", 20);

	/** Befehle, die nie gebremst werden (betreffen nur den Spieler selbst, z. B. Ranglisten durchblaettern). */
	public List<String> freieBefehle = List.of("top", "rangliste", "stats", "statistik");

	/** So viele gebremste Versuche innerhalb einer Minute ... */
	public int verstoesseBisStumm = 5;
	/** ... schalten den Spieler fuer so viele Sekunden stumm (Chat und Befehle). */
	public int stummSekunden = 60;

	/** Nur Umbenennen am Amboss (ohne Reparieren/Verzaubern) kostet keine Level. */
	public boolean ambossUmbenennenGratis = true;

	/** Klick auf eine Chat-Nachricht kopiert ihren Text in die Zwischenablage. */
	public boolean chatKopieren = true;

	/** Geteiltes Notizbuch (/trigger notizbuch): alle schreiben in dasselbe Buch. */
	public boolean notizbuch = true;
	/** So viele alte Fassungen des Notizbuchs werden aufgehoben (/notizbuch verlauf). */
	public int notizbuchVerlauf = 30;

	/** TP-Limit: /tpa, /tpahere, /home, /back ... zusammen hoechstens so oft im Zeitfenster (Owner unbegrenzt). */
	public boolean tpLimitAn = true;
	public int tpLimitSekunden = 600;
	public int tpLimitSpieler = 2;
	public int tpLimitMod = 5;
	public int tpLimitAdmin = 10;
	/** Teleports nach diesen Befehlen zaehlen nicht (z. B. /spawn). */
	public List<String> tpLimitFrei = List.of("spawn");
	/** Bei diesen Befehlen wird der Befehlsgeber selbst teleportiert: schon beim Eintippen pruefen, ob noch Teleports frei sind. */
	public List<String> tpLimitVorab = List.of("tpa", "tpask", "home", "back", "warp", "rtp");
	/** Teleports aus Klassen, deren Name das enthaelt, zaehlen (Essential Commands). */
	public String tpErkennung = "essentialcommands";
	/** Waehrend der TP-Sperre verboten (fuer alle ausser dem Owner); die Teleports von Essential Commands werden zusaetzlich abgefangen. */
	public List<String> tpSperreBefehle = List.of("tpa", "tpask", "tpahere", "tpaskhere", "tpaccept", "home", "back", "spawn", "warp",
			"rtp", "tp", "teleport");
	/** Unterbefehle, die nicht teleportieren (/home set, /home list, /warp list ...). */
	public List<String> tpOhneTeleport = List.of("set", "list", "delete", "remove", "add");
	/** /tpsperre ohne Zahl: so viele Minuten, danach von selbst wieder aus. */
	public int tpSchalterMinuten = 60;

	/** Chat-Verlauf: Chat, Durchsagen und private Nachrichten in der Welt speichern, /chatverlauf zeigt sie. */
	public boolean chatVerlauf = true;
	/** So viele Zeilen pro Seite, wenn man keine Zahl angibt. */
	public int chatVerlaufZeilen = 10;

	/** So viele der neuesten Chat-Nachrichten bleiben im Speicher; aeltere werden bei Bedarf aus der Datei gelesen. */
	public int chatVerlaufSpeicher = 5000;

	/** Universal Shops: Shift-Klick im Inventar setzt Ware (links) bzw. Preis (rechts) in den Shop-Einstellungen. */
	public boolean shopShiftKlick = true;

	/** Universal Shops: die Kiste am Shop (Warenlager) nur fuer Besitzer und Admins - oeffnen, abbauen, darunter bauen, verbinden. */
	public boolean shopKisteSperren = true;

	/** Universal Shops: Ware, die nicht auf ein Feld passt (z.B. 3 Traenke), geht beim Kaufen direkt ins Inventar. */
	public boolean shopMehrereKaufen = true;

	/** N1 Umfragen: /umfrage (/poll) und /abstimmen (/vote). */
	public boolean umfragen = true;

	/** Hoechstens so viele offene Umfragen pro Spieler (Team: unbegrenzt). */
	public int umfrageMaxProSpieler = 2;

	/** N5 Rollen-Umschalter: /rolle (/role) fuer Owner und Admins. */
	public boolean rollenUmschalter = true;

	/** So lange gilt eine vorübergehende Rolle (Minuten), dann automatisch zurueck; /rolle verlaengern = wieder voll. */
	public int rolleMinuten = 60;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static Einstellungen laden() {
		Path datei = FabricLoader.getInstance().getConfigDir().resolve("fischteich-schutz.json");
		Einstellungen e = new Einstellungen();
		try {
			if (Files.exists(datei)) {
				try (Reader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
					Einstellungen gelesen = GSON.fromJson(r, Einstellungen.class);
					if (gelesen != null) e = gelesen;
				}
			}
			if (e.langsameBefehle == null) e.langsameBefehle = Map.of();
			if (e.freieBefehle == null) e.freieBefehle = List.of();
			if (e.tpLimitFrei == null) e.tpLimitFrei = List.of();
			if (e.tpLimitVorab == null) e.tpLimitVorab = List.of();
			if (e.tpSperreBefehle == null) e.tpSperreBefehle = List.of();
			if (e.tpOhneTeleport == null) e.tpOhneTeleport = List.of();
			if (e.tpErkennung == null) e.tpErkennung = "";
			if (e.tpLimitSekunden < 60) e.tpLimitSekunden = 60;
			if (e.chatVerlaufZeilen < 5 || e.chatVerlaufZeilen > 100) e.chatVerlaufZeilen = 10;
			try (Writer w = Files.newBufferedWriter(datei, StandardCharsets.UTF_8)) {
				GSON.toJson(e, w);
			}
		} catch (Exception ex) {
			Schutz.LOG.error("Konnte {} nicht lesen, nehme Standardwerte", datei, ex);
		}
		return e;
	}
}
