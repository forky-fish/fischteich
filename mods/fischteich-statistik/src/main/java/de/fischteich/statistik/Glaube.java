package de.fischteich.statistik;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.numbers.FixedFormat;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * N2 Kistentum gegen J-Hopper (Owner 01.12./04.12.).
 * Kisten setzen = Kistentum, Trichter setzen = Zeugen J-Hoppers; Abbauen zaehlt (halb) fuer die andere Seite.
 * Ausgleichsfaktor f = Median der Spieler-Verhaeltnisse Kisten gesetzt / Trichter gesetzt (taeglich neu).
 *   K = Kisten gesetzt + 1/2 * f * Trichter abgebaut,  T = f * Trichter gesetzt + 1/2 * Kisten abgebaut.
 * Kistentum-Anteil K/(K+T) in ganzen Prozent: > 50 Kistentum, < 50 J-Hopper, = 50 unentschieden.
 * Titel (Anteil der eigenen Seite): > 90, > 75, > 60, > 50.
 * Werte aus den echten Spieler-Statistiken (alte Werte zaehlen mit): online live, offline aus world/players/stats/*.json.
 * Anzeige: Scoreboard st_glaube (Wert = Kistentum-Anteil) in der Seitenleiste - Titel pro Spieler in seiner Sprache.
 */
final class Glaube {
	private Glaube() {}

	static final String OBJ = "st_glaube";
	private static final int TAKT = 6000;   // alle 5 Minuten
	private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

	/** Rohwerte eines Spielers. */
	record Werte(long kistenGesetzt, long trichterGesetzt, long kistenAbgebaut, long trichterAbgebaut) {}

	/** Ergebnis eines Spielers. prozentK = Kistentum-Anteil (0-100). */
	record Ergebnis(String name, Werte w, double k, double t, int prozentK) {
		int seite() { return prozentK > 50 ? 1 : prozentK < 50 ? -1 : 0; }
		int eigene() { return seite() >= 0 ? prozentK : 100 - prozentK; }
	}

	private static final String[][] TITEL_K = {{"Papst", "Pope"}, {"Bischof", "Bishop"}, {"Priester", "Priest"}, {"Ablasszahler", "Indulgence Payer"}};
	private static final String[][] TITEL_T = {{"Großer Trichterprophet", "Great Hopper Prophet"}, {"Missionar", "Missionary"}, {"Ketzer", "Heretic"}, {"Sünder", "Sinner"}};

	static double faktor = 1.0;
	private static LocalDate faktorTag;
	static Map<String, Ergebnis> stand = new LinkedHashMap<>();
	private static Map<String, Werte> letzteWerte = new HashMap<>();

	static void registrieren() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> aktualisieren(s, true));
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (s.getTickCount() % TAKT == 211) aktualisieren(s, false);
		});
		// Neue Spieler bekommen zuerst die Standard-Anzeige vom Server -> danach ihre Sprache
		ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> s.execute(() -> senden(s, handler.getPlayer())));
	}

	// ------------------------------------------------------------ Rechnen

	/** Alles neu: Werte lesen, Faktor (taeglich oder erzwungen), Ergebnisse, Scoreboard, Anzeige. */
	static void aktualisieren(MinecraftServer s, boolean faktorNeu) {
		try {
			Map<String, Werte> werte = lesen(s);
			LocalDate heute = LocalDate.now(ZONE);
			if (faktorNeu || !heute.equals(faktorTag)) {
				faktor = median(werte.values());
				faktorTag = heute;
			}
			letzteWerte = werte;
			stand = rechnen(werte, faktor);
			schreiben(s);
			for (ServerPlayer p : s.getPlayerList().getPlayers()) senden(s, p);
		} catch (Exception e) {
			Statistik.LOG.error("Kistentum: Fehler beim Rechnen: {}", e.toString());
		}
	}

	/** Median der Verhaeltnisse Kisten/Trichter gesetzt (nur Spieler, die beides gesetzt haben); sonst 1. */
	static double median(Iterable<Werte> alle) {
		List<Double> v = new ArrayList<>();
		for (Werte w : alle) if (w.kistenGesetzt() > 0 && w.trichterGesetzt() > 0) v.add((double) w.kistenGesetzt() / w.trichterGesetzt());
		if (v.isEmpty()) return 1.0;
		Collections.sort(v);
		int n = v.size();
		return n % 2 == 1 ? v.get(n / 2) : (v.get(n / 2 - 1) + v.get(n / 2)) / 2;
	}

	static Map<String, Ergebnis> rechnen(Map<String, Werte> werte, double f) {
		Map<String, Ergebnis> r = new LinkedHashMap<>();
		for (var e : werte.entrySet()) {
			Werte w = e.getValue();
			double k = w.kistenGesetzt() + 0.5 * f * w.trichterAbgebaut();
			double t = f * w.trichterGesetzt() + 0.5 * w.kistenAbgebaut();
			if (k + t <= 0) continue;   // weder Kisten noch Trichter: kein Glaube
			r.put(e.getKey(), new Ergebnis(e.getKey(), w, k, t, (int) Math.round(100 * k / (k + t))));
		}
		return r;
	}

	/** Online-Spieler live, alle anderen aus den Statistik-Dateien (Name aus usercache.json). */
	private static Map<String, Werte> lesen(MinecraftServer s) {
		Map<String, Werte> werte = new HashMap<>();
		Map<String, String> namen = namen();
		Path ordner = s.getWorldPath(LevelResource.ROOT).resolve("players").resolve("stats");
		if (!Files.isDirectory(ordner)) ordner = s.getWorldPath(LevelResource.ROOT).resolve("stats");
		if (Files.isDirectory(ordner)) {
			try (Stream<Path> dateien = Files.list(ordner)) {
				for (Path d : (Iterable<Path>) dateien::iterator) {
					String datei = d.getFileName().toString();
					if (!datei.endsWith(".json")) continue;
					String name = namen.get(datei.substring(0, datei.length() - 5));
					if (name == null) continue;
					try {
						JsonObject st = JsonParser.parseString(Files.readString(d, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("stats");
						if (st == null) continue;
						werte.put(name, new Werte(zahl(st, "minecraft:used", "minecraft:chest"), zahl(st, "minecraft:used", "minecraft:hopper"),
								zahl(st, "minecraft:mined", "minecraft:chest"), zahl(st, "minecraft:mined", "minecraft:hopper")));
					} catch (Exception e) {
						Statistik.LOG.warn("Kistentum: {} nicht lesbar: {}", datei, e.toString());
					}
				}
			} catch (Exception e) {
				Statistik.LOG.warn("Kistentum: Statistik-Ordner nicht lesbar: {}", e.toString());
			}
		}
		for (ServerPlayer p : s.getPlayerList().getPlayers()) werte.put(p.getScoreboardName(), live(p));
		werte.keySet().removeIf(n -> !Statistik.echt(n));
		return werte;
	}

	static Werte live(ServerPlayer p) {
		var st = p.getStats();
		return new Werte(st.getValue(Stats.ITEM_USED.get(Items.CHEST)), st.getValue(Stats.ITEM_USED.get(Items.HOPPER)),
				st.getValue(Stats.BLOCK_MINED.get(Blocks.CHEST)), st.getValue(Stats.BLOCK_MINED.get(Blocks.HOPPER)));
	}

	/** Fuer den Selbsttest: Statistik eines Spielers setzen. */
	static void setzen(ServerPlayer p, int kG, int tG, int kA, int tA) {
		var st = p.getStats();
		setze(st, p, Stats.ITEM_USED.get(Items.CHEST), kG);
		setze(st, p, Stats.ITEM_USED.get(Items.HOPPER), tG);
		setze(st, p, Stats.BLOCK_MINED.get(Blocks.CHEST), kA);
		setze(st, p, Stats.BLOCK_MINED.get(Blocks.HOPPER), tA);
	}

	private static void setze(net.minecraft.stats.ServerStatsCounter st, ServerPlayer p, Stat<?> stat, int n) {
		st.setValue(p, stat, n);
	}

	private static long zahl(JsonObject st, String art, String was) {
		JsonObject a = st.getAsJsonObject(art);
		if (a == null) return 0;
		JsonElement e = a.get(was);
		return e == null ? 0 : e.getAsLong();
	}

	private static Map<String, String> namen() {
		Map<String, String> m = new HashMap<>();
		try {
			Path cache = Path.of("usercache.json");
			if (!Files.exists(cache)) return m;
			JsonArray a = JsonParser.parseString(Files.readString(cache, StandardCharsets.UTF_8)).getAsJsonArray();
			for (JsonElement e : a) {
				JsonObject o = e.getAsJsonObject();
				if (o.has("uuid") && o.has("name")) m.put(o.get("uuid").getAsString(), o.get("name").getAsString());
			}
		} catch (Exception e) {
			Statistik.LOG.warn("Kistentum: usercache.json nicht lesbar: {}", e.toString());
		}
		return m;
	}

	// ------------------------------------------------------------ Texte

	static String titel(Ergebnis e, boolean en) {
		if (e.seite() == 0) return en ? "Undecided" : "Unentschieden";
		String[][] t = e.seite() > 0 ? TITEL_K : TITEL_T;
		int p = e.eigene();
		int i = p > 90 ? 0 : p > 75 ? 1 : p > 60 ? 2 : 3;
		return t[i][en ? 1 : 0];
	}

	static String lager(int seite, boolean en) {
		if (seite > 0) return en ? "Chestianity" : "Kistentum";
		if (seite < 0) return en ? "Jehopper's Witnesses" : "Zeugen J-Hoppers";
		return en ? "undecided" : "unentschieden";
	}

	private static final java.time.format.DateTimeFormatter UHR = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(ZONE);
	private static final java.time.format.DateTimeFormatter TAG_UHR = java.time.format.DateTimeFormatter.ofPattern("dd.MM. HH:mm").withZone(ZONE);
	private static final java.time.format.DateTimeFormatter TAG = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZONE);

	/** "20:30" (heute) oder "05.12. 20:30". */
	static String uhr(long ms, boolean en) {
		var t = java.time.Instant.ofEpochMilli(ms);
		return t.atZone(ZONE).toLocalDate().equals(LocalDate.now(ZONE)) ? UHR.format(t) : TAG_UHR.format(t);
	}

	static String datum(long ms, boolean en) {
		return TAG.format(java.time.Instant.ofEpochMilli(ms));
	}

	static ChatFormatting farbe(Ergebnis e) {
		return e.seite() > 0 ? ChatFormatting.GOLD : e.seite() < 0 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY;
	}

	static String zeichen(Ergebnis e) {
		return e.seite() > 0 ? "▣" : e.seite() < 0 ? "▼" : "◆";
	}

	/** "Bischof 82 %" */
	static String kurz(Ergebnis e, boolean en) {
		return titel(e, en) + " " + e.eigene() + " %";
	}

	static String ueberschrift(boolean en) {
		return en ? "Chestianity ⚔ J-Hopper" : "Kistentum ⚔ J-Hopper";
	}

	/** Genaue Werte fuer den Hover-Text. */
	static String details(Ergebnis e, boolean en) {
		Werte w = e.w();
		String f = String.format(en ? Locale.ROOT : Locale.GERMANY, "%.2f", faktor);
		return en ? lager(e.seite(), en) + ": " + kurz(e, en) + "\nChestianity " + e.prozentK() + " % · J-Hopper " + (100 - e.prozentK()) + " %"
				+ "\nChests placed " + w.kistenGesetzt() + " · mined " + w.kistenAbgebaut()
				+ "\nHoppers placed " + w.trichterGesetzt() + " · mined " + w.trichterAbgebaut()
				+ "\nHopper factor " + f + " (median chests÷hoppers, new every day)"
				: lager(e.seite(), en) + ": " + kurz(e, en) + "\nKistentum " + e.prozentK() + " % · J-Hopper " + (100 - e.prozentK()) + " %"
				+ "\nKisten gesetzt " + w.kistenGesetzt() + " · abgebaut " + w.kistenAbgebaut()
				+ "\nTrichter gesetzt " + w.trichterGesetzt() + " · abgebaut " + w.trichterAbgebaut()
				+ "\nTrichter-Faktor " + f + " (Median Kisten÷Trichter, täglich neu)";
	}

	// ------------------------------------------------------------ Scoreboard und Seitenleiste

	private static void schreiben(MinecraftServer s) {
		ServerScoreboard sb = s.getScoreboard();
		Objective o = sb.getObjective(OBJ);
		if (o == null) return;   // Datapack (legt st_glaube an) fehlt
		for (var e : List.copyOf(sb.listPlayerScores(o))) {
			if (!stand.containsKey(e.owner())) sb.resetSinglePlayerScore(ScoreHolder.forNameOnly(e.owner()), o);
		}
		for (Ergebnis e : stand.values()) {
			var score = sb.getOrCreatePlayerScore(ScoreHolder.forNameOnly(e.name()), o);
			if (score.get() != e.prozentK()) score.set(e.prozentK());
			// Standard-Anzeige (Deutsch) - jeder Spieler bekommt danach seine eigene Sprache geschickt
			String soll = kurz(e, false);
			ReadOnlyScoreInfo info = sb.getPlayerScoreInfo(ScoreHolder.forNameOnly(e.name()), o);
			if (info == null || !(info.numberFormat() instanceof FixedFormat ff) || !ff.value().getString().equals(soll))
				score.numberFormatOverride(new FixedFormat(Component.literal(soll).withStyle(farbe(e))));
		}
	}

	/** Seitenleisten-Titel und alle Titel in der Sprache dieses Spielers. */
	static void senden(MinecraftServer s, ServerPlayer p) {
		ServerScoreboard sb = s.getScoreboard();
		Objective o = sb.getObjective(OBJ);
		if (o == null) return;
		boolean en = Statistik.englisch(sb, p);
		Objective titel = new Objective(sb, OBJ, o.getCriteria(), Component.literal(ueberschrift(en)).withStyle(ChatFormatting.GOLD),
				o.getRenderType(), o.displayAutoUpdate(), o.numberFormat());
		p.connection.send(new ClientboundSetObjectivePacket(titel, ClientboundSetObjectivePacket.METHOD_CHANGE));
		if (Statistik.SELBSTTEST) Statistik.LOG.info("GLAUBE titel an {}: {}", p.getScoreboardName(), ueberschrift(en));
		for (Ergebnis e : stand.values()) {
			MutableComponent text = Component.literal(kurz(e, en)).withStyle(farbe(e));
			p.connection.send(new ClientboundSetScorePacket(e.name(), OBJ, e.prozentK(), java.util.Optional.empty(),
					java.util.Optional.of(new FixedFormat(text))));
			if (Statistik.SELBSTTEST) Statistik.LOG.info("GLAUBE an {}: {} = {}", p.getScoreboardName(), e.name(), text.getString());
		}
	}
}
