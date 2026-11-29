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
			try (Writer w = Files.newBufferedWriter(datei, StandardCharsets.UTF_8)) {
				GSON.toJson(e, w);
			}
		} catch (Exception ex) {
			Schutz.LOG.error("Konnte {} nicht lesen, nehme Standardwerte", datei, ex);
		}
		return e;
	}
}
