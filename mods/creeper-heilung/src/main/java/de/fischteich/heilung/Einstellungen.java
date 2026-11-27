package de.fischteich.heilung;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Einstellungen aus config/fischteich-heilung.json (wird beim ersten Start angelegt). */
public class Einstellungen {
	/** Heilung an/aus. */
	public boolean aktiv = true;
	/** So lange nach der Explosion bleibt das Loch offen. */
	public int verzoegerungSekunden = 60;
	/** Alle so viele Ticks waechst ein Block nach (20 Ticks = 1 Sekunde). */
	public int ticksProBlock = 2;
	/** Welche Explosionen geheilt werden (Wesen-IDs). Z. B. auch "minecraft:fireball" fuer Ghast-Feuerbaelle. */
	public List<String> quellen = List.of("minecraft:creeper");

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static Einstellungen laden() {
		Path datei = FabricLoader.getInstance().getConfigDir().resolve("fischteich-heilung.json");
		Einstellungen e = new Einstellungen();
		try {
			if (Files.exists(datei)) {
				try (Reader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
					Einstellungen gelesen = GSON.fromJson(r, Einstellungen.class);
					if (gelesen != null) e = gelesen;
				}
			}
			if (e.quellen == null) e.quellen = List.of("minecraft:creeper");
			if (e.ticksProBlock < 1) e.ticksProBlock = 1;
			if (e.verzoegerungSekunden < 0) e.verzoegerungSekunden = 0;
			try (Writer w = Files.newBufferedWriter(datei, StandardCharsets.UTF_8)) {
				GSON.toJson(e, w);
			}
		} catch (Exception ex) {
			Heilung.LOG.error("Konnte {} nicht lesen, nehme Standardwerte", datei, ex);
		}
		return e;
	}
}
