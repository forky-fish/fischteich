package de.fischteich.schutz;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * TP-Limit (N6): /tpa, /tpahere, /home, /back ... zusammen nur ein paar Mal pro Zeitfenster (Rolle bestimmt die Zahl), /spawn frei.
 * Gezaehlt wird der echte Teleport von Essential Commands (abgelehnte Anfragen kosten nichts).
 * TP-Sperre (N4): der Owner sperrt fuer eine Zeit alle Teleports (ausser fuer sich); Enderperlen bleiben erlaubt.
 */
public final class Teleport {
	private Teleport() {}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** Ein Teleport-Vorgang ruft intern mehrere Teleport-Methoden auf: innerhalb dieser Zeit nur einmal zaehlen. */
	private static final long DOPPELT_MS = 2000;
	/** So lange nach /spawn gilt ein Teleport von Essential Commands als Spawn-Teleport (Wartezeit 3 s + Puffer). */
	private static final long FREI_NACH_BEFEHL_MS = 15000;

	private static final class Konto {
		final ArrayDeque<Long> teleports = new ArrayDeque<>();
		String letzterBefehl = "";
		long letzterBefehlZeit;
		long zuletztGezaehlt;
		long zuletztGemeldet;
	}

	private static final Map<UUID, Konto> KONTEN = new HashMap<>();

	/** Gespeichert in der Welt, damit die Sperre einen Neustart ueberlebt. */
	private static final class Sperre {
		long bis;
		String von = "";
	}

	private static Sperre sperre = new Sperre();
	private static Path datei;
	private static MinecraftServer server;
	private static int ticks;

	private static Konto konto(ServerPlayer p) {
		return KONTEN.computeIfAbsent(p.getUUID(), u -> new Konto());
	}

	// ---------------- Rollen

	/** Wie viele Teleports im Zeitfenster; -1 = unbegrenzt. */
	static int limit(ServerPlayer p) {
		Einstellungen e = Waechter.einstellungen;
		if (Permissions.check(p, "fischteich.tplimit.unbegrenzt", 4)) return -1;
		if (Permissions.check(p, "fischteich.tplimit.admin", 3)) return e.tpLimitAdmin;
		if (Permissions.check(p, "fischteich.tplimit.mod", 2)) return e.tpLimitMod;
		return e.tpLimitSpieler;
	}

	static boolean vonSperreAusgenommen(ServerPlayer p) {
		return Permissions.check(p, "fischteich.tpsperre.ausgenommen", 4);
	}

	public static boolean gesperrt() {
		return sperre.bis > System.currentTimeMillis();
	}

	private static long restMinuten() {
		return Math.max(1, (sperre.bis - System.currentTimeMillis() + 59999) / 60000);
	}

	private static String dauerEn(long minuten) {
		if (minuten < 60) return minuten + " min";
		long h = minuten / 60, m = minuten % 60;
		return h + " h" + (m > 0 ? " " + m + " min" : "");
	}

	private static String dauerDe(long minuten) {
		if (minuten < 60) return minuten + " Min.";
		long h = minuten / 60, m = minuten % 60;
		return h + " Std." + (m > 0 ? " " + m + " Min." : "");
	}

	private static void sperrMeldung(ServerPlayer p) {
		long rest = restMinuten();
		p.sendSystemMessage(Component.literal(Sprache.t(p,
				"Teleportieren ist gerade gesperrt (Event) – noch " + dauerDe(rest) + ". Enderperlen gehen.",
				"Teleporting is blocked right now (event) – " + dauerEn(rest) + " left. Ender pearls still work."))
				.withStyle(ChatFormatting.RED));
	}

	// ---------------- Befehle (aus Waechter.erlaubeBefehl, VOR dem Spam-Schutz und auch fuer das Team)

	/** name = Befehl ohne / und Namensraum, klein; rest = alles nach dem Befehlsnamen. */
	public static boolean erlaubeBefehl(ServerPlayer p, String name, String rest) {
		Einstellungen e = Waechter.einstellungen;
		Konto k = konto(p);
		long jetzt = System.currentTimeMillis();
		String erstes = rest.isBlank() ? "" : rest.trim().split("\\s+")[0].toLowerCase(Locale.ROOT);

		if (gesperrt() && !vonSperreAusgenommen(p) && e.tpSperreBefehle.contains(name)
				&& !e.tpOhneTeleport.contains(erstes)) {
			sperrMeldung(p);
			return false;
		}
		k.letzterBefehl = name;
		k.letzterBefehlZeit = jetzt;

		// Vorab-Pruefung, damit man nicht erst die Wartezeit abwartet: nur wo der Befehlsgeber selbst teleportiert wird
		if (e.tpLimitAn && e.tpLimitVorab.contains(name) && !e.tpOhneTeleport.contains(erstes)) {
			int max = limit(p);
			if (max >= 0 && frei(k, jetzt, max) <= 0) {
				limitMeldung(p, k, jetzt, max);
				return false;
			}
		}
		return true;
	}

	private static int frei(Konto k, long jetzt, int max) {
		long grenze = jetzt - Waechter.einstellungen.tpLimitSekunden * 1000L;
		while (!k.teleports.isEmpty() && k.teleports.peekFirst() < grenze) k.teleports.pollFirst();
		return max - k.teleports.size();
	}

	private static void limitMeldung(ServerPlayer p, Konto k, long jetzt, int max) {
		long naechster = k.teleports.isEmpty() ? 0 : k.teleports.peekFirst() + Waechter.einstellungen.tpLimitSekunden * 1000L - jetzt;
		long min = Math.max(1, (naechster + 59999) / 60000);
		int fenster = Waechter.einstellungen.tpLimitSekunden / 60;
		p.sendSystemMessage(Component.literal(Sprache.t(p,
				"Du hast deine " + max + " Teleports für " + fenster + " Minuten verbraucht – der nächste geht in " + min + " Min. (/spawn geht immer).",
				"You have used your " + max + " teleports for " + fenster + " minutes – the next one is possible in " + min + " min (/spawn always works)."))
				.withStyle(ChatFormatting.GOLD));
	}

	// ---------------- Teleport (aus TeleportMixin)

	/** false = Teleport abbrechen. */
	public static boolean vorTeleport(ServerPlayer p) {
		Einstellungen e = Waechter.einstellungen;
		if (!vonEssentialCommands(e)) return true;
		Konto k = konto(p);
		long jetzt = System.currentTimeMillis();
		if (Selbsttest.an()) Schutz.LOG.info("[Selbsttest] Teleport von {} (Essential Commands, letzter Befehl /{})",
				p.getName().getString(), k.letzterBefehl);

		if (gesperrt() && !vonSperreAusgenommen(p)) {
			if (jetzt - k.zuletztGemeldet > DOPPELT_MS) sperrMeldung(p);
			k.zuletztGemeldet = jetzt;
			return false;
		}
		if (!e.tpLimitAn) return true;
		if (e.tpLimitFrei.contains(k.letzterBefehl) && jetzt - k.letzterBefehlZeit < FREI_NACH_BEFEHL_MS) return true;
		if (jetzt - k.zuletztGezaehlt < DOPPELT_MS) return true;  // derselbe Teleport, schon gezaehlt
		int max = limit(p);
		if (max < 0) return true;
		if (frei(k, jetzt, max) <= 0) {
			if (jetzt - k.zuletztGemeldet > DOPPELT_MS) limitMeldung(p, k, jetzt, max);
			k.zuletztGemeldet = jetzt;
			return false;
		}
		k.teleports.addLast(jetzt);
		k.zuletztGezaehlt = jetzt;
		int uebrig = max - k.teleports.size();
		int fenster = e.tpLimitSekunden / 60;
		p.sendSystemMessage(Component.literal(Sprache.t(p,
				"Teleport " + k.teleports.size() + " von " + max + " in " + fenster + " Minuten" + (uebrig == 0 ? " – das war der letzte." : "."),
				"Teleport " + k.teleports.size() + " of " + max + " in " + fenster + " minutes" + (uebrig == 0 ? " – that was the last one." : ".")))
				.withStyle(ChatFormatting.GRAY));
		return true;
	}

	/** Kommt der Teleport von Essential Commands (/tpa, /home, /back, /spawn, /warp ...)? Enderperlen, Portale, /tp nicht. */
	private static boolean vonEssentialCommands(Einstellungen e) {
		String such = e.tpErkennung.toLowerCase(Locale.ROOT);
		if (such.isBlank()) return false;
		return StackWalker.getInstance().walk(s -> s.anyMatch(f -> f.getClassName().toLowerCase(Locale.ROOT).contains(such)));
	}

	// ---------------- /tpsperre (/tpblock) - nur Owner

	public static void befehle(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"tpsperre", "tpblock"}) {
			boolean de = wort.equals("tpsperre");
			d.register(Commands.literal(wort)
					.requires(Permissions.require("fischteich.tpsperre", 4))
					// ohne Zahl: Schalter - an fuer die Schalter-Zeit (1 Stunde), bzw. aus, wenn sie laeuft
					.executes(ctx -> gesperrt() ? aus(ctx.getSource()) : setzen(ctx.getSource(), Waechter.einstellungen.tpSchalterMinuten))
					.then(Commands.argument(de ? "minuten" : "minutes", IntegerArgumentType.integer(1, 1440))
							.executes(ctx -> setzen(ctx.getSource(), IntegerArgumentType.getInteger(ctx, de ? "minuten" : "minutes"))))
					.then(Commands.literal(de ? "aus" : "off").executes(ctx -> aus(ctx.getSource())))
					.then(Commands.literal(de ? "stand" : "status").executes(ctx -> {
						CommandSourceStack q = ctx.getSource();
						String text = gesperrt()
								? Sprache.t(q, "TP-Sperre an – noch " + dauerDe(restMinuten()) + " (gesetzt von " + sperre.von + ").",
										"TP block on – " + dauerEn(restMinuten()) + " left (set by " + sperre.von + ").")
								: Sprache.t(q, "TP-Sperre aus.", "TP block off.");
						q.sendSuccess(() -> Component.literal(text), false);
						return 1;
					})));
		}
	}

	private static int setzen(CommandSourceStack q, int minuten) {
		minuten = Math.max(1, Math.min(1440, minuten));
		sperre.bis = System.currentTimeMillis() + minuten * 60000L;
		sperre.von = q.getTextName();
		speichern();
		int m = minuten;
		Schutz.LOG.info("TP-Sperre fuer {} Minuten von {}", m, q.getTextName());
		q.sendSuccess(() -> Component.literal(Sprache.t(q, "TP-Sperre an für " + dauerDe(m) + ".", "TP block on for " + dauerEn(m) + ".")), true);
		an_alle(p -> Sprache.t(p, "⚠ Teleportieren ist für " + dauerDe(m) + " gesperrt (Event). Enderperlen gehen weiter.",
				"⚠ Teleporting is blocked for " + dauerEn(m) + " (event). Ender pearls still work."), ChatFormatting.GOLD);
		marken();
		return 1;
	}

	private static int aus(CommandSourceStack q) {
		boolean war = gesperrt();
		sperre.bis = 0;
		speichern();
		q.sendSuccess(() -> Component.literal(Sprache.t(q, war ? "TP-Sperre aus." : "Es war keine TP-Sperre an.",
				war ? "TP block off." : "There was no TP block.")), true);
		if (war) {
			Schutz.LOG.info("TP-Sperre aufgehoben von {}", q.getTextName());
			an_alle(p -> Sprache.t(p, "✔ Teleportieren ist wieder erlaubt.", "✔ Teleporting is allowed again."), ChatFormatting.GREEN);
		}
		marken();
		return 1;
	}

	private static void an_alle(java.util.function.Function<ServerPlayer, String> text, ChatFormatting farbe) {
		if (server == null) return;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			p.sendSystemMessage(Component.literal(text.apply(p)).withStyle(farbe));
		}
	}

	/** Score ft_tpsperre fuer das Datapack (/trigger spawn, event, projekte): 1 = gesperrt; #rest = Restminuten. */
	private static void marken() {
		if (server == null) return;
		Scoreboard sb = server.getScoreboard();
		Objective o = sb.getObjective("ft_tpsperre");
		if (o == null) return;
		boolean an = gesperrt();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			int wert = an && !vonSperreAusgenommen(p) ? 1 : 0;
			sb.getOrCreatePlayerScore(p, o).set(wert);
		}
		sb.getOrCreatePlayerScore(ScoreHolder.forNameOnly("#rest"), o).set(an ? (int) restMinuten() : 0);
	}

	// ---------------- Start, Ablauf, Beitreten

	public static void registrieren() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			laden(s);
			marken();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> server = null);
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (++ticks % 20 != 0) return;
			if (sperre.bis != 0 && !gesperrt()) {
				sperre.bis = 0;
				speichern();
				Schutz.LOG.info("TP-Sperre abgelaufen");
				an_alle(p -> Sprache.t(p, "✔ Die TP-Sperre ist abgelaufen – Teleportieren ist wieder erlaubt.",
						"✔ The TP block has ended – teleporting is allowed again."), ChatFormatting.GREEN);
			}
			marken();
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> s.execute(() -> {
			ServerPlayer p = handler.getPlayer();
			marken();
			if (gesperrt() && !vonSperreAusgenommen(p)) sperrMeldung(p);
		}));
	}

	private static void laden(MinecraftServer s) {
		datei = s.getWorldPath(LevelResource.ROOT).resolve("fischteich-tpsperre.json");
		sperre = new Sperre();
		try {
			if (Files.exists(datei)) {
				try (Reader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
					Sperre g = GSON.fromJson(r, Sperre.class);
					if (g != null) sperre = g;
				}
			}
		} catch (Exception e) {
			Schutz.LOG.error("TP-Sperre konnte nicht gelesen werden: {}", e.toString());
		}
		if (sperre.von == null) sperre.von = "";
		if (gesperrt()) Schutz.LOG.info("TP-Sperre aktiv, noch {} Minuten", restMinuten());
	}

	private static void speichern() {
		if (datei == null) return;
		try {
			Path tmp = datei.resolveSibling(datei.getFileName() + ".tmp");
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(sperre, w);
			}
			Files.move(tmp, datei, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			Schutz.LOG.error("TP-Sperre konnte nicht gespeichert werden: {}", e.toString());
		}
	}

	/** Fuer den Selbsttest: Zaehler eines Spielers leeren. */
	static void zuruecksetzen(UUID id) {
		KONTEN.remove(id);
	}

	static List<Long> zeiten(UUID id) {
		Konto k = KONTEN.get(id);
		return k == null ? List.of() : List.copyOf(k.teleports);
	}
}
