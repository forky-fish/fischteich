package de.fischteich.spass;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/fischteich-spass.json (wird beim ersten Start angelegt). */
public class Einstellungen {
	/** Minecraft-Name, dessen Skin Herobrine traegt (der Spieler-Client laedt den Skin selbst von Mojang). */
	public String herobrineSkin = "Herobrine";
	/** So weit weg erscheint Herobrine (Bloecke). */
	public int herobrineMin = 18;
	public int herobrineMax = 30;
	/** Kommt man naeher als das, ist er weg. */
	public int herobrineVerschwindet = 12;

	static Einstellungen aktuell = new Einstellungen();

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	static void laden() {
		Path datei = FabricLoader.getInstance().getConfigDir().resolve("fischteich-spass.json");
		Einstellungen e = new Einstellungen();
		try {
			if (Files.exists(datei)) {
				try (Reader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
					Einstellungen gelesen = GSON.fromJson(r, Einstellungen.class);
					if (gelesen != null) e = gelesen;
				}
			}
			if (e.herobrineSkin == null || e.herobrineSkin.isBlank()) e.herobrineSkin = "Herobrine";
			try (Writer w = Files.newBufferedWriter(datei, StandardCharsets.UTF_8)) {
				GSON.toJson(e, w);
			}
		} catch (Exception ex) {
			Spass.LOG.error("Konnte {} nicht lesen, nehme Standardwerte", datei, ex);
		}
		aktuell = e;
	}
}
