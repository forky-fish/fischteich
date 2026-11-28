package de.fischteich.statistik;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.FixedFormat;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.ScoreHolder;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Seitenleiste rechts: grosse Zahlen kurz (9,12 K · 65,6 K · 187 K · 1,25 M), Spielzeit als "12,3 h" -
 * fuer ALLE Eintraege, auch fuer Spieler, die gerade offline sind (das Datapack erreicht nur Spieler, die online sind).
 * Genau dasselbe Format wie im Datapack (fischteich:kurz, fischteich:zeit), damit nichts flackert.
 * Alle 5 Sekunden; geschickt wird nur, was sich wirklich aendert.
 */
final class Seitenleiste {
	private Seitenleiste() {}

	/** Werte, die in der Seitenleiste vorkommen (wie SEITEN im Datapack) + Projekte + Angel-Event. */
	private static final List<String> ZAHLEN = new ArrayList<>(List.of(
			"kills", "tode", "st_abgebaut", "st_diamanten", "st_km", "st_flugkm", "st_creeper", "st_spielerkills",
			"st_handel", "st_spruenge", "st_zuechten", "st_schaden", "st_debris", "st_verzaubert", "st_schlafen",
			"st_kuchen", "st_fische", "st_platziert", "ft_event"));
	static {
		for (int n = 1; n <= 8; n++) ZAHLEN.add("pj" + n);
	}
	/** Spielzeit in Zehntelstunden (vom Datapack ausgerechnet). */
	private static final String ZEIT = "zeit";
	private static final int TAKT = 100;

	static void registrieren() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % TAKT == 37) aktualisieren(server);
		});
	}

	static void aktualisieren(MinecraftServer server) {
		ServerScoreboard sb = server.getScoreboard();
		Set<String> namen = new LinkedHashSet<>(ZAHLEN);
		Objective seite = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (seite != null && !seite.getName().equals(ZEIT)) namen.add(seite.getName());
		for (String name : namen) {
			Objective o = sb.getObjective(name);
			if (o != null) bearbeiten(sb, o, false);
		}
		Objective zeit = sb.getObjective(ZEIT);
		if (zeit != null) bearbeiten(sb, zeit, true);
	}

	private static void bearbeiten(ServerScoreboard sb, Objective o, boolean stunden) {
		for (PlayerScoreEntry e : List.copyOf(sb.listPlayerScores(o))) {
			if (!echt(e.owner())) continue;
			String soll = stunden ? stunden(e.value()) : kurz(e.value());
			NumberFormat ist = e.numberFormatOverride();
			if (soll == null) {
				// unter 1000: nur unsere eigene Kurz-Anzeige wieder entfernen
				if (ist instanceof FixedFormat f && istKurz(f.value().getString()))
					sb.getOrCreatePlayerScore(ScoreHolder.forNameOnly(e.owner()), o).numberFormatOverride(null);
				continue;
			}
			if (ist instanceof FixedFormat f && f.value().getString().equals(soll)) continue;
			sb.getOrCreatePlayerScore(ScoreHolder.forNameOnly(e.owner()), o).numberFormatOverride(
					new FixedFormat(Component.literal(soll).withStyle(stunden ? ChatFormatting.YELLOW : ChatFormatting.RED)));
		}
	}

	private static boolean echt(String name) {
		return !name.isEmpty() && name.charAt(0) != '#' && name.charAt(0) != '$' && !name.contains("-");
	}

	private static boolean istKurz(String text) {
		return text.endsWith(" K") || text.endsWith(" M") || text.endsWith(" G");
	}

	/** Zehntelstunden -> "12,3 h" (wie fischteich:zeit). */
	static String stunden(int zehntel) {
		if (zehntel < 0) zehntel = 0;
		return (zehntel / 10) + "," + (zehntel % 10) + " h";
	}

	/** Wie fischteich:kurz im Datapack: 3 Stellen, halb aufrunden; unter 1000 -> null (normale Zahl). */
	static String kurz(int wert) {
		long v = wert;
		if (v < 1000) return null;
		if (v >= 999_500 && v <= 999_999) v = 1_000_000;
		if (v >= 999_500_000L && v <= 999_999_999L) v = 1_000_000_000L;
		long q;
		String e;
		if (v <= 999_999) { q = 10; e = " K"; }
		else if (v <= 999_999_999L) { q = 10_000; e = " M"; }
		else { q = 10_000_000; e = " G"; }
		long n = v / q + ((v % q) * 2 >= q ? 1 : 0);   // Hundertstel der Einheit, gerundet
		if (n >= 10_000) return ((v + 50 * q) / (100 * q)) + e;
		if (n >= 1_000) {
			long t = (v + 5 * q) / (10 * q);
			if (t >= 1_000) return ((v + 50 * q) / (100 * q)) + e;
			return (t / 10) + "," + (t % 10) + e;
		}
		long b = n % 100;
		return (n / 100) + "," + (b < 10 ? "0" : "") + b + e;
	}
}
