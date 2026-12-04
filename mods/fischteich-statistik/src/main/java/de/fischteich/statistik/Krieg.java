package de.fischteich.statistik;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Glaubenskrieg (Owner 01.12./04.12./05.12.): Kistentum gegen J-Hopper, gekaempft wird in der Welt.
 * Vorher legt der Owner ein Nitrado-Backup an, danach spielt er es wieder ein (die Welt kann nicht im laufenden Betrieb
 * zurueckgesetzt werden). Was bleiben soll (Kriegs-Ergebnis, eigene Kriegs-Statistik, Chat-Verlauf, Notizbuch), liegt im
 * Ordner fischteich-behalten/ ausserhalb der Welt.
 * Regeln im Krieg: PvP nur gegen das andere Lager (wer keinem Lager angehoert, ist geschuetzt), Keep Inventory an, Claims aus
 * (Flan: globalDefaultPerms ALLTRUE + /flan reload), Punkte fuer Kills. Keep Inventory und Claims sind schaltbar.
 * Dauer: mit Zeit (endet von selbst) oder ohne (bis /glaubenskrieg ende).
 */
final class Krieg {
	private Krieg() {}

	static final class Spieler {
		int kills;
		int tode;
		int kriege;
		int siege;
	}

	static final class Ergebnis {
		int nr;
		long start;
		long ende;
		int punkteK;
		int punkteT;
		/** 1 = Kistentum, -1 = J-Hopper, 0 = unentschieden */
		int sieger;
		Map<String, int[]> stats = new LinkedHashMap<>();
	}

	static final class Aktiv {
		int nr;
		long start;
		/** 0 = laeuft, bis der Owner ihn beendet */
		long ende;
		String von;
		/** Name -> 1 Kistentum / -1 J-Hopper (zu Beginn festgelegt; wer spaeter kommt, wird beim ersten Mal eingeordnet) */
		Map<String, Integer> lager = new LinkedHashMap<>();
		int punkteK;
		int punkteT;
		/** Name -> {Kills, Tode} */
		Map<String, int[]> stats = new LinkedHashMap<>();
		boolean keepInventory = true;
		boolean claimsAus = true;
		/** Wert der Spielregel vor dem Krieg */
		boolean keepVorher;
		boolean flanGeaendert;
		boolean gewarnt5;
		boolean gewarnt1;
	}

	static final class Daten {
		Aktiv aktiv;
		List<Ergebnis> kriege = new ArrayList<>();
		Map<String, Spieler> spieler = new LinkedHashMap<>();
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	static final Path ORDNER = Path.of("fischteich-behalten");
	private static final Path DATEI = ORDNER.resolve("glaubenskrieg.json");
	private static final Path FLAN_SICHER = ORDNER.resolve("flan_config.vor-glaubenskrieg.json");
	static final String OBJ = "ft_krieg";
	private static final String HALTER_K = "Kistentum", HALTER_T = "J-Hopper";
	private static final long MINUTE = 60_000L;
	/** Flan-Rechte, die im Krieg fuer alle in allen Claims erlaubt werden (nicht: Claim/Rechte bearbeiten, Fliegen, Teleport ...). */
	static final List<String> FLAN_FREI = List.of("flan:break", "flan:place", "flan:open_container", "flan:interact_block",
			"flan:door", "flan:trapdoor", "flan:fence_gate", "flan:button_lever", "flan:pressure_plate", "flan:redstone",
			"flan:hurt_player", "flan:hurt_animal", "flan:hurt_named", "flan:explosions", "flan:projectiles", "flan:bucket",
			"flan:anvil", "flan:bed", "flan:boat", "flan:minecart", "flan:armorstand", "flan:itemframe_rotate", "flan:interact_sign",
			"flan:lectern_take", "flan:noteblock", "flan:jukebox", "flan:target_block", "flan:trample", "flan:pickup", "flan:drop",
			"flan:xp", "flan:ender_pearl", "flan:chorus_fruit", "flan:fire_spread", "flan:wind_charge", "flan:animal_interact",
			"flan:trading", "flan:vehicle_pass", "flan:can_stay", "flan:portal", "flan:break_non_living", "flan:endcrystal_place",
			"flan:beacon", "flan:enchantment", "flan:archeology", "flan:wither", "flan:raid");

	static Daten daten = new Daten();
	private static MinecraftServer server;
	private static ServerBossEvent leisteDe, leisteEn;
	private static final Map<UUID, Long> ZULETZT_GEMELDET = new HashMap<>();

	static boolean laeuft() {
		return daten.aktiv != null;
	}

	// ------------------------------------------------------------ Befehle

	static void befehle(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"glaubenskrieg", "holywar"}) {
			boolean de = wort.equals("glaubenskrieg");
			LiteralArgumentBuilder<CommandSourceStack> b = Commands.literal(wort)
					.executes(ctx -> stand(ctx.getSource()))
					.then(Commands.literal(de ? "ehrentafel" : "honours").executes(ctx -> ehrentafel(ctx.getSource())));
			String best = de ? "bestaetigt" : "confirmed";
			b.then(Commands.literal("start").requires(Krieg::owner)
					.executes(ctx -> startFrage(ctx.getSource(), wort, null))
					.then(Commands.literal(best).executes(ctx -> starten(ctx.getSource(), 0)))
					.then(Commands.argument(de ? "dauer" : "duration", StringArgumentType.word())
							.executes(ctx -> startFrage(ctx.getSource(), wort, StringArgumentType.getString(ctx, de ? "dauer" : "duration")))
							.then(Commands.literal(best).executes(ctx -> {
								Long ms = dauer(StringArgumentType.getString(ctx, de ? "dauer" : "duration"));
								if (ms == null) return dauerFehler(ctx.getSource());
								return starten(ctx.getSource(), ms);
							}))));
			b.then(Commands.literal(de ? "ende" : "end").requires(Krieg::owner).executes(ctx -> beendenBefehl(ctx.getSource())));
			String an = de ? "an" : "on", aus = de ? "aus" : "off";
			b.then(Commands.literal(de ? "regel" : "rule").requires(Krieg::owner)
					.then(Commands.literal("keepinventory")
							.then(Commands.literal(an).executes(ctx -> regel(ctx.getSource(), "keepinventory", true)))
							.then(Commands.literal(aus).executes(ctx -> regel(ctx.getSource(), "keepinventory", false))))
					.then(Commands.literal("claims")
							.then(Commands.literal(an).executes(ctx -> regel(ctx.getSource(), "claims", true)))
							.then(Commands.literal(aus).executes(ctx -> regel(ctx.getSource(), "claims", false)))));
			d.register(b);
		}
	}

	private static boolean owner(CommandSourceStack q) {
		return Permissions.check(q, "fischteich.glaubenskrieg", 4);
	}

	private static boolean en(CommandSourceStack q) {
		return q.getEntity() instanceof ServerPlayer p && Statistik.englisch(q.getServer().getScoreboard(), p);
	}

	private static boolean en(ServerPlayer p) {
		return Statistik.englisch(p.level().getServer().getScoreboard(), p);
	}

	private static String t(boolean en, String de, String eng) {
		return en ? eng : de;
	}

	private static final Pattern DAUER = Pattern.compile("(?i)^(?:(\\d+)(?:d|t))?(?:(\\d+)(?:h|std))?(?:(\\d+)(m|min)?)?$");

	/** "2h", "90m", "1h30", "45" (Minuten), "1d"; null = nicht erkannt. Hoechstens 7 Tage. */
	static Long dauer(String s) {
		Matcher m = DAUER.matcher(s.trim());
		if (!m.matches() || (m.group(1) == null && m.group(2) == null && m.group(3) == null)) return null;
		if (m.group(3) != null && m.group(4) == null && m.group(2) == null && m.group(1) != null) return null;   // "1d30" unklar
		long ms = 0;
		if (m.group(1) != null) ms += Long.parseLong(m.group(1)) * 24 * 60 * MINUTE;
		if (m.group(2) != null) ms += Long.parseLong(m.group(2)) * 60 * MINUTE;
		if (m.group(3) != null) ms += Long.parseLong(m.group(3)) * MINUTE;
		if (ms < MINUTE) return null;
		return Math.min(ms, 7 * 24 * 60 * MINUTE);
	}

	private static int dauerFehler(CommandSourceStack q) {
		boolean e = en(q);
		q.sendFailure(Component.literal(t(e, "Dauer nicht erkannt. Beispiele: 2h, 90m, 1h30, 45 (Minuten).",
				"Duration not recognised. Examples: 2h, 90m, 1h30, 45 (minutes).")));
		return 0;
	}

	static String rest(long ms, boolean en) {
		long min = Math.max(0, (ms + MINUTE - 1) / MINUTE);
		long h = min / 60, m = min % 60;
		if (h == 0) return m + (en ? " min" : " Min.");
		if (m == 0) return h + (en ? " h" : " Std.");
		return h + (en ? " h " : " Std. ") + m + (en ? " min" : " Min.");
	}

	private static MutableComponent knopf(String text, String befehl, String hover, ChatFormatting farbe) {
		return Component.literal(text).withStyle(s -> s.withColor(farbe)
				.withClickEvent(new ClickEvent.RunCommand(befehl))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	/** Erst fragen: Backup gemacht? Ein Klick startet dann wirklich. */
	private static int startFrage(CommandSourceStack q, String wort, String dauerText) {
		boolean e = en(q);
		if (laeuft()) {
			q.sendFailure(Component.literal(t(e, "Es läuft schon ein Glaubenskrieg.", "A holy war is already running.")));
			return 0;
		}
		if (dauerText != null && dauer(dauerText) == null) return dauerFehler(q);
		String dauerZeile = dauerText == null ? t(e, "ohne Zeitgrenze (bis /" + wort + " ende)", "without a time limit (until /" + wort + " end)")
				: t(e, "Dauer " + rest(dauer(dauerText), false), "duration " + rest(dauer(dauerText), true));
		q.sendSystemMessage(Component.literal(t(e, "⚠ Vor dem Glaubenskrieg: im Nitrado-Webinterface ein BACKUP anlegen! Danach wird die Welt "
						+ "darauf zurückgesetzt (alles in der Kriegszeit Gebaute ist dann weg).",
				"⚠ Before the holy war: create a BACKUP in the Nitrado web interface! Afterwards the world is reset to it "
						+ "(everything built during the war will be gone).")).withStyle(ChatFormatting.GOLD));
		String befehl = "/" + wort + " start" + (dauerText == null ? "" : " " + dauerText) + " " + t(e, "bestaetigt", "confirmed");
		q.sendSystemMessage(Component.literal(dauerZeile + "  ").withStyle(ChatFormatting.GRAY)
				.append(knopf(t(e, "[Backup ist gemacht – Krieg starten]", "[Backup done – start the war]"), befehl, befehl, ChatFormatting.RED)));
		return 1;
	}

	// ------------------------------------------------------------ Starten / Beenden

	private static int starten(CommandSourceStack q, long dauerMs) {
		boolean e = en(q);
		if (laeuft()) {
			q.sendFailure(Component.literal(t(e, "Es läuft schon ein Glaubenskrieg.", "A holy war is already running.")));
			return 0;
		}
		MinecraftServer s = q.getServer();
		Glaube.aktualisieren(s, false);   // Lager nach dem neuesten Stand
		Aktiv a = new Aktiv();
		a.nr = daten.kriege.size() + 1;
		a.start = System.currentTimeMillis();
		a.ende = dauerMs > 0 ? a.start + dauerMs : 0;
		a.von = q.getTextName();
		for (Glaube.Ergebnis g : Glaube.stand.values()) if (g.seite() != 0) a.lager.put(g.name(), g.seite());
		a.keepVorher = keepInventory(s);
		daten.aktiv = a;
		speichern();
		regelnAnwenden(s);
		anzeigeAn(s);
		Statistik.LOG.info("Glaubenskrieg #{} gestartet von {} ({}), Lager: {}", a.nr, a.von,
				a.ende == 0 ? "ohne Zeitgrenze" : rest(dauerMs, false), a.lager);
		for (ServerPlayer p : s.getPlayerList().getPlayers()) {
			boolean pe = en(p);
			p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(t(pe, "⚔ Glaubenskrieg!", "⚔ Holy war!")).withStyle(ChatFormatting.RED, ChatFormatting.BOLD)));
			p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(t(pe, "Kistentum gegen J-Hopper", "Chestianity vs J-Hopper")).withStyle(ChatFormatting.GOLD)));
			p.connection.send(new ClientboundSoundPacket(SoundEvents.RAID_HORN, SoundSource.MASTER, p.getX(), p.getY(), p.getZ(), 1f, 1f, p.getRandom().nextLong()));
			for (MutableComponent z : startText(p, a)) p.sendSystemMessage(z);
		}
		return 1;
	}

	private static List<MutableComponent> startText(ServerPlayer p, Aktiv a) {
		boolean e = en(p);
		List<MutableComponent> z = new ArrayList<>();
		z.add(Component.literal(t(e, "━━ ⚔ Glaubenskrieg #" + a.nr + " – Kistentum gegen J-Hopper ━━", "━━ ⚔ Holy war #" + a.nr + " – Chestianity vs J-Hopper ━━"))
				.withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		Integer mein = lager(p.getScoreboardName());
		z.add(Component.literal(mein == null
				? t(e, " Du gehörst keinem Lager an – du kannst nicht angreifen und wirst nicht angegriffen.",
						" You belong to no camp – you cannot attack and will not be attacked.")
				: t(e, " Dein Lager: ", " Your camp: ") + Glaube.lager(mein, e) + t(e, " – kämpfe gegen ", " – fight ") + Glaube.lager(-mein, e) + "!")
				.withStyle(mein == null ? ChatFormatting.GRAY : mein > 0 ? ChatFormatting.GOLD : ChatFormatting.LIGHT_PURPLE));
		z.add(Component.literal(t(e, " Regeln: Schaden nur gegen das andere Lager · jeder Kill = 1 Punkt · Keep Inventory ", " Rules: damage only against the other camp · every kill = 1 point · keep inventory ")
				+ (a.keepInventory ? t(e, "an", "on") : t(e, "aus", "off")) + t(e, " · Grundstücke ", " · claims ")
				+ (a.claimsAus ? t(e, "offen (Claims aus)", "open (claims off)") : t(e, "geschützt", "protected"))).withStyle(ChatFormatting.GRAY));
		z.add(Component.literal(a.ende == 0 ? t(e, " Dauer: bis der Owner ihn beendet.", " Duration: until the owner ends it.")
				: t(e, " Dauer: bis ", " Duration: until ") + Glaube.uhr(a.ende, e) + " (" + rest(a.ende - System.currentTimeMillis(), e) + ")").withStyle(ChatFormatting.GRAY));
		z.add(Component.literal(t(e, " ⚠ Danach wird die Welt auf den Stand vor dem Krieg zurückgesetzt – alles in der Kriegszeit Gebaute ist dann weg. "
						+ "Kriegs-Statistik, Chat und Notizbuch bleiben.",
				" ⚠ Afterwards the world is reset to how it was before the war – everything built during the war will be gone. "
						+ "War stats, chat and the notebook stay.")).withStyle(ChatFormatting.YELLOW));
		return z;
	}

	private static int beendenBefehl(CommandSourceStack q) {
		if (!laeuft()) {
			q.sendFailure(Component.literal(t(en(q), "Gerade läuft kein Glaubenskrieg.", "No holy war is running right now.")));
			return 0;
		}
		beenden(q.getServer(), q.getTextName(), q.getPlayer());
		return 1;
	}

	static void beenden(MinecraftServer s, String durch, ServerPlayer owner) {
		Aktiv a = daten.aktiv;
		if (a == null) return;
		Ergebnis r = new Ergebnis();
		r.nr = a.nr;
		r.start = a.start;
		r.ende = System.currentTimeMillis();
		r.punkteK = a.punkteK;
		r.punkteT = a.punkteT;
		r.sieger = Integer.compare(a.punkteK, a.punkteT);
		r.stats = a.stats;
		daten.kriege.add(r);
		// Gesamt-Kriegs-Statistik (unabhaengig von den normalen Statistiken, die mit der Welt zurueckgesetzt werden)
		for (var e : a.stats.entrySet()) {
			Spieler sp = daten.spieler.computeIfAbsent(e.getKey(), k -> new Spieler());
			sp.kills += e.getValue()[0];
			sp.tode += e.getValue()[1];
		}
		for (var e : a.lager.entrySet()) {
			if (!a.stats.containsKey(e.getKey())) continue;   // nur wer mitgekaempft hat
			Spieler sp = daten.spieler.computeIfAbsent(e.getKey(), k -> new Spieler());
			sp.kriege++;
			if (r.sieger != 0 && e.getValue() == r.sieger) sp.siege++;
		}
		daten.aktiv = null;
		regelnZurueck(s, a);
		speichern();
		anzeigeAus(s);
		Statistik.LOG.info("Glaubenskrieg #{} beendet ({}): Kistentum {} : {} J-Hopper, Sieger {}", r.nr, durch, r.punkteK, r.punkteT, r.sieger);
		for (ServerPlayer p : s.getPlayerList().getPlayers()) {
			boolean e = en(p);
			String sieg = r.sieger == 0 ? t(e, "Unentschieden!", "A draw!") : t(e, "Sieg für ", "Victory for ") + Glaube.lager(r.sieger, e) + "!";
			p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(t(e, "Frieden", "Peace")).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)));
			p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(sieg).withStyle(ChatFormatting.GOLD)));
			p.sendSystemMessage(Component.literal(t(e, "━━ ⚔ Glaubenskrieg #" + r.nr + " ist vorbei ━━", "━━ ⚔ Holy war #" + r.nr + " is over ━━")).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
			p.sendSystemMessage(Component.literal(" " + Glaube.lager(1, e) + " " + r.punkteK + " : " + r.punkteT + " " + Glaube.lager(-1, e) + " – " + sieg).withStyle(ChatFormatting.GOLD));
			String held = held(r.stats);
			if (held != null) p.sendSystemMessage(Component.literal(t(e, " Meiste Kills: ", " Most kills: ") + held).withStyle(ChatFormatting.YELLOW));
			p.sendSystemMessage(Component.literal(t(e, " Bald wird die Welt auf den Stand vor dem Krieg zurückgesetzt. Ehrentafel: /glaubenskrieg ehrentafel",
					" The world will soon be reset to how it was before the war. Honours: /holywar honours")).withStyle(ChatFormatting.GRAY));
		}
		if (owner != null) {
			boolean e = en(owner);
			for (String z : t(e, "Jetzt zurücksetzen: 1. Server stoppen · 2. Ordner fischteich-behalten per FileZilla herunterladen · "
							+ "3. Nitrado-Backup von vor dem Krieg einspielen · 4. Ordner fischteich-behalten wieder hochladen (überschreiben) · 5. Server starten",
					"Reset now: 1. stop the server · 2. download the folder fischteich-behalten with FileZilla · "
							+ "3. restore the Nitrado backup from before the war · 4. upload the folder fischteich-behalten again (overwrite) · 5. start the server").split(" · "))
				owner.sendSystemMessage(Component.literal(" " + z).withStyle(ChatFormatting.AQUA));
		}
	}

	private static String held(Map<String, int[]> stats) {
		String best = null;
		int k = 0;
		for (var e : stats.entrySet()) if (e.getValue()[0] > k) {
			k = e.getValue()[0];
			best = e.getKey() + " (" + k + ")";
		}
		return best;
	}

	// ------------------------------------------------------------ Regeln

	private static int regel(CommandSourceStack q, String welche, boolean an) {
		boolean e = en(q);
		Aktiv a = daten.aktiv;
		if (a == null) {
			q.sendFailure(Component.literal(t(e, "Gerade läuft kein Glaubenskrieg.", "No holy war is running right now.")));
			return 0;
		}
		MinecraftServer s = q.getServer();
		String text;
		if (welche.equals("keepinventory")) {
			a.keepInventory = an;
			setzeKeepInventory(s, an);
			text = t(e, "Keep Inventory im Krieg: ", "Keep inventory in the war: ") + (an ? t(e, "an", "on") : t(e, "aus", "off"));
		} else {
			// "claims an" = Claims gelten wieder, "claims aus" = Claims ausgesetzt
			boolean aussetzen = !an;
			if (aussetzen != a.claimsAus) {
				if (aussetzen) a.flanGeaendert = flanAus(s);
				else if (a.flanGeaendert) {
					flanZurueck(s);
					a.flanGeaendert = false;
				}
			}
			a.claimsAus = aussetzen;
			text = t(e, "Grundstücke (Claims) im Krieg: ", "Claims in the war: ") + (an ? t(e, "geschützt", "protected") : t(e, "offen", "open"));
		}
		speichern();
		Statistik.LOG.info("Glaubenskrieg: Regel {} = {} ({})", welche, an, q.getTextName());
		for (ServerPlayer p : s.getPlayerList().getPlayers()) {
			boolean pe = en(p);
			String z = welche.equals("keepinventory")
					? t(pe, "⚔ Keep Inventory im Krieg: ", "⚔ Keep inventory in the war: ") + (an ? t(pe, "an", "on") : t(pe, "aus – wer stirbt, verliert seine Sachen", "off – dying drops your items"))
					: t(pe, "⚔ Grundstücke im Krieg: ", "⚔ Claims in the war: ") + (an ? t(pe, "wieder geschützt", "protected again") : t(pe, "offen – Claims gelten nicht", "open – claims do not apply"));
			p.sendSystemMessage(Component.literal(z).withStyle(ChatFormatting.GOLD));
		}
		q.sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	private static void regelnAnwenden(MinecraftServer s) {
		Aktiv a = daten.aktiv;
		setzeKeepInventory(s, a.keepInventory);
		if (a.claimsAus) a.flanGeaendert = flanAus(s);
		speichern();
	}

	private static void regelnZurueck(MinecraftServer s, Aktiv a) {
		setzeKeepInventory(s, a.keepVorher);
		if (a.flanGeaendert) flanZurueck(s);
	}

	static boolean keepInventory(MinecraftServer s) {
		return s.overworld().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY);
	}

	private static void setzeKeepInventory(MinecraftServer s, boolean an) {
		konsole(s, "gamerule keep_inventory " + an);
	}

	private static void konsole(MinecraftServer s, String befehl) {
		s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), befehl);
	}

	private static Path flanDatei() {
		return FabricLoader.getInstance().getConfigDir().resolve("flan").resolve("flan_config.json");
	}

	/** Claims aussetzen: Flan-Config sichern, globale Rechte ALLTRUE eintragen, /flan reload. */
	private static boolean flanAus(MinecraftServer s) {
		Path f = flanDatei();
		if (!FabricLoader.getInstance().isModLoaded("flan") || !Files.exists(f)) {
			Statistik.LOG.warn("Glaubenskrieg: Flan nicht gefunden - Claims bleiben, wie sie sind");
			return false;
		}
		try {
			String text = Files.readString(f, StandardCharsets.UTF_8);
			Files.createDirectories(ORDNER);
			if (!Files.exists(FLAN_SICHER)) Files.writeString(FLAN_SICHER, text, StandardCharsets.UTF_8);
			JsonObject j = JsonParser.parseString(text).getAsJsonObject();
			JsonObject global = j.has("globalDefaultPerms") ? j.getAsJsonObject("globalDefaultPerms") : new JsonObject();
			JsonObject alle = global.has("*") ? global.getAsJsonObject("*") : new JsonObject();
			for (String r : FLAN_FREI) alle.addProperty(r, "ALLTRUE");
			global.add("*", alle);
			j.add("globalDefaultPerms", global);
			Files.writeString(f, GSON.toJson(j), StandardCharsets.UTF_8);
			konsole(s, "flan reload");
			Statistik.LOG.info("Glaubenskrieg: Claims ausgesetzt (Flan globalDefaultPerms, {} Rechte)", FLAN_FREI.size());
			return true;
		} catch (Exception e) {
			Statistik.LOG.error("Glaubenskrieg: Flan-Config nicht änderbar: {}", e.toString());
			return false;
		}
	}

	/** Flan-Config genau wie vorher zurueck. */
	private static void flanZurueck(MinecraftServer s) {
		try {
			if (Files.exists(FLAN_SICHER)) {
				Files.writeString(flanDatei(), Files.readString(FLAN_SICHER, StandardCharsets.UTF_8), StandardCharsets.UTF_8);
				Files.delete(FLAN_SICHER);
				konsole(s, "flan reload");
				Statistik.LOG.info("Glaubenskrieg: Claims gelten wieder (Flan-Config zurück)");
			}
		} catch (Exception e) {
			Statistik.LOG.error("Glaubenskrieg: Flan-Config nicht zurückgesetzt: {} - Sicherung liegt in {}", e.toString(), FLAN_SICHER);
		}
	}

	// ------------------------------------------------------------ Kampf

	/** Lager eines Spielers im laufenden Krieg (null = keinem). Wer erst spaeter kommt, wird beim ersten Mal eingeordnet. */
	static Integer lager(String name) {
		Aktiv a = daten.aktiv;
		if (a == null) return null;
		if (!a.lager.containsKey(name)) {
			Glaube.Ergebnis g = Glaube.stand.get(name);
			if (g == null || g.seite() == 0) return null;
			a.lager.put(name, g.seite());
			speichern();
		}
		return a.lager.get(name);
	}

	private static ServerPlayer angreifer(DamageSource quelle) {
		return quelle.getEntity() instanceof ServerPlayer p ? p : null;
	}

	/** false = Schaden verhindern. Nur im Krieg und nur zwischen Spielern. */
	static boolean schadenErlaubt(LivingEntity opfer, DamageSource quelle) {
		if (!laeuft() || !(opfer instanceof ServerPlayer o)) return true;
		ServerPlayer a = angreifer(quelle);
		if (a == null || a == o) return true;
		Integer la = lager(a.getScoreboardName()), lo = lager(o.getScoreboardName());
		if (la != null && lo != null && !la.equals(lo)) return true;
		long jetzt = System.currentTimeMillis();
		Long zuletzt = ZULETZT_GEMELDET.get(a.getUUID());
		if (zuletzt == null || jetzt - zuletzt > 3000) {
			ZULETZT_GEMELDET.put(a.getUUID(), jetzt);
			boolean e = en(a);
			String text = la == null ? t(e, "Du gehörst keinem Lager an – kein Kampf für dich.", "You belong to no camp – no fighting for you.")
					: lo == null ? t(e, o.getScoreboardName() + " gehört keinem Lager an – geschützt.", o.getScoreboardName() + " belongs to no camp – protected.")
					: t(e, o.getScoreboardName() + " ist in deinem Lager.", o.getScoreboardName() + " is in your camp.");
			a.sendSystemMessage(Component.literal("⚔ " + text).withStyle(ChatFormatting.GRAY), true);
		}
		return false;
	}

	static void tod(LivingEntity opfer, DamageSource quelle) {
		if (!laeuft() || !(opfer instanceof ServerPlayer o)) return;
		ServerPlayer a = angreifer(quelle);
		if (a == null || a == o) return;
		Integer la = lager(a.getScoreboardName()), lo = lager(o.getScoreboardName());
		if (la == null || lo == null || la.equals(lo)) return;
		Aktiv k = daten.aktiv;
		if (la > 0) k.punkteK++;
		else k.punkteT++;
		k.stats.computeIfAbsent(a.getScoreboardName(), x -> new int[2])[0]++;
		k.stats.computeIfAbsent(o.getScoreboardName(), x -> new int[2])[1]++;
		speichern();
		Statistik.LOG.info("Glaubenskrieg: {} besiegt {} - Kistentum {} : {} J-Hopper", a.getScoreboardName(), o.getScoreboardName(), k.punkteK, k.punkteT);
		MinecraftServer s = o.level().getServer();
		for (ServerPlayer p : s.getPlayerList().getPlayers()) {
			boolean e = en(p);
			p.sendSystemMessage(Component.literal("⚔ " + a.getScoreboardName() + " (" + Glaube.lager(la, e) + ")" + t(e, " besiegt ", " defeats ")
					+ o.getScoreboardName() + " (" + Glaube.lager(lo, e) + ") – " + k.punkteK + " : " + k.punkteT).withStyle(ChatFormatting.RED));
		}
		anzeigen(s);
	}

	// ------------------------------------------------------------ Anzeige: Seitenleiste + Leiste oben

	private static void anzeigeAn(MinecraftServer s) {
		ServerScoreboard sb = s.getScoreboard();
		Objective o = sb.getObjective(OBJ);
		if (o == null) o = sb.addObjective(OBJ, ObjectiveCriteria.DUMMY, Component.literal("⚔ Glaubenskrieg").withStyle(ChatFormatting.RED),
				ObjectiveCriteria.RenderType.INTEGER, true, null);
		for (var e : List.copyOf(sb.listPlayerScores(o))) sb.resetSinglePlayerScore(ScoreHolder.forNameOnly(e.owner()), o);
		Objective konst = sb.getObjective("ft_konst");
		if (konst != null) sb.getOrCreatePlayerScore(ScoreHolder.forNameOnly("#krieg"), konst).set(1);   // Datapack: Seitenleiste nicht wechseln
		sb.setDisplayObjective(DisplaySlot.SIDEBAR, o);
		if (leisteDe == null) {
			leisteDe = new ServerBossEvent(UUID.randomUUID(), Component.literal("⚔"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
			leisteEn = new ServerBossEvent(UUID.randomUUID(), Component.literal("⚔"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
		}
		anzeigen(s);
	}

	private static void anzeigeAus(MinecraftServer s) {
		ServerScoreboard sb = s.getScoreboard();
		Objective o = sb.getObjective(OBJ);
		if (o != null) {
			if (sb.getDisplayObjective(DisplaySlot.SIDEBAR) == o) sb.setDisplayObjective(DisplaySlot.SIDEBAR, null);
			sb.removeObjective(o);
		}
		Objective konst = sb.getObjective("ft_konst");
		if (konst != null) sb.getOrCreatePlayerScore(ScoreHolder.forNameOnly("#krieg"), konst).set(0);
		if (leisteDe != null) {
			leisteDe.removeAllPlayers();
			leisteEn.removeAllPlayers();
		}
	}

	/** Punkte, Kills und Restzeit neu anzeigen (jeder in seiner Sprache). */
	static void anzeigen(MinecraftServer s) {
		Aktiv a = daten.aktiv;
		if (a == null) return;
		ServerScoreboard sb = s.getScoreboard();
		Objective o = sb.getObjective(OBJ);
		if (o == null) return;
		setze(sb, o, HALTER_K, a.punkteK);
		setze(sb, o, HALTER_T, a.punkteT);
		List<Map.Entry<String, int[]>> beste = new ArrayList<>(a.stats.entrySet());
		beste.removeIf(e -> e.getValue()[0] == 0);
		beste.sort(Comparator.comparingInt((Map.Entry<String, int[]> e) -> e.getValue()[0]).reversed());
		for (int i = 0; i < Math.min(8, beste.size()); i++) setze(sb, o, beste.get(i).getKey(), beste.get(i).getValue()[0]);
		long jetzt = System.currentTimeMillis();
		float anteil = a.ende == 0 ? 1f : Math.max(0f, Math.min(1f, (a.ende - jetzt) / (float) Math.max(1, a.ende - a.start)));
		for (boolean en : new boolean[]{false, true}) {
			ServerBossEvent l = en ? leisteEn : leisteDe;
			if (l == null) continue;
			l.setName(Component.literal(t(en, "⚔ Glaubenskrieg · ", "⚔ Holy war · ") + Glaube.lager(1, en) + " " + a.punkteK + " : " + a.punkteT + " "
					+ Glaube.lager(-1, en) + (a.ende == 0 ? "" : t(en, " · noch ", " · ") + rest(a.ende - jetzt, en) + t(en, "", " left"))));
			l.setProgress(anteil);
		}
		for (ServerPlayer p : s.getPlayerList().getPlayers()) senden(p, o);
	}

	private static void setze(ServerScoreboard sb, Objective o, String halter, int wert) {
		var sc = sb.getOrCreatePlayerScore(ScoreHolder.forNameOnly(halter), o);
		if (sc.get() != wert) sc.set(wert);
	}

	/** Titel der Seitenleiste und die beiden Lager-Zeilen in der Sprache dieses Spielers, Leiste oben. */
	private static void senden(ServerPlayer p, Objective o) {
		Aktiv a = daten.aktiv;
		if (a == null) return;
		boolean e = en(p);
		ServerScoreboard sb = p.level().getServer().getScoreboard();
		Objective titel = new Objective(sb, OBJ, o.getCriteria(), Component.literal(t(e, "⚔ Glaubenskrieg", "⚔ Holy war")).withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
				o.getRenderType(), o.displayAutoUpdate(), o.numberFormat());
		p.connection.send(new ClientboundSetObjectivePacket(titel, ClientboundSetObjectivePacket.METHOD_CHANGE));
		p.connection.send(new ClientboundSetScorePacket(HALTER_K, OBJ, a.punkteK,
				Optional.of(Component.literal("▣ " + Glaube.lager(1, e)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)), Optional.empty()));
		p.connection.send(new ClientboundSetScorePacket(HALTER_T, OBJ, a.punkteT,
				Optional.of(Component.literal("▼ " + Glaube.lager(-1, e)).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)), Optional.empty()));
		ServerBossEvent richtig = e ? leisteEn : leisteDe, falsch = e ? leisteDe : leisteEn;
		if (richtig != null) {
			falsch.removePlayer(p);
			richtig.addPlayer(p);
		}
		if (Statistik.SELBSTTEST) Statistik.LOG.info("KRIEG an {}: {} {} : {} {}", p.getScoreboardName(), Glaube.lager(1, e), a.punkteK, a.punkteT, Glaube.lager(-1, e));
	}

	// ------------------------------------------------------------ Stand, Ehrentafel

	private static int stand(CommandSourceStack q) {
		boolean e = en(q);
		Aktiv a = daten.aktiv;
		if (a == null) {
			int k = 0, j = 0;
			for (Ergebnis r : daten.kriege) if (r.sieger > 0) k++; else if (r.sieger < 0) j++;
			int kk = k, jj = j;
			q.sendSuccess(() -> Component.literal(t(e, "Gerade kein Glaubenskrieg. ", "No holy war right now. ")
					+ (daten.kriege.isEmpty() ? t(e, "Es gab noch keinen.", "There has not been one yet.")
					: t(e, "Bisher " + daten.kriege.size() + " – Siege: Kistentum " + kk + ", J-Hopper " + jj + ".",
					"So far " + daten.kriege.size() + " – wins: Chestianity " + kk + ", J-Hopper " + jj + ".")) + " ").withStyle(ChatFormatting.GRAY)
					.append(knopf(t(e, "[Ehrentafel]", "[honours]"), "/" + t(e, "glaubenskrieg ehrentafel", "holywar honours"),
							t(e, "Ehrentafel", "Honours"), ChatFormatting.YELLOW)), false);
			return 1;
		}
		long jetzt = System.currentTimeMillis();
		q.sendSuccess(() -> Component.literal(t(e, "⚔ Glaubenskrieg #" + a.nr + " läuft · ", "⚔ Holy war #" + a.nr + " is on · ")
				+ Glaube.lager(1, e) + " " + a.punkteK + " : " + a.punkteT + " " + Glaube.lager(-1, e) + " · "
				+ (a.ende == 0 ? t(e, "bis der Owner ihn beendet", "until the owner ends it") : t(e, "noch ", "") + rest(a.ende - jetzt, e) + t(e, "", " left")))
				.withStyle(ChatFormatting.RED), false);
		if (q.getEntity() instanceof ServerPlayer p) {
			Integer l = lager(p.getScoreboardName());
			int[] st = a.stats.getOrDefault(p.getScoreboardName(), new int[2]);
			q.sendSuccess(() -> Component.literal(l == null ? t(e, " Du gehörst keinem Lager an.", " You belong to no camp.")
					: t(e, " Dein Lager: ", " Your camp: ") + Glaube.lager(l, e) + " · " + st[0] + t(e, " Kills · ", " kills · ") + st[1] + t(e, " Tode", " deaths"))
					.withStyle(ChatFormatting.GRAY), false);
		}
		q.sendSuccess(() -> Component.literal(t(e, " Keep Inventory ", " Keep inventory ") + (a.keepInventory ? t(e, "an", "on") : t(e, "aus", "off"))
				+ t(e, " · Grundstücke ", " · claims ") + (a.claimsAus ? t(e, "offen", "open") : t(e, "geschützt", "protected"))).withStyle(ChatFormatting.DARK_GRAY), false);
		return 1;
	}

	private static int ehrentafel(CommandSourceStack q) {
		boolean e = en(q);
		q.sendSuccess(() -> Component.literal(t(e, "━━ ⚔ Ehrentafel der Glaubenskriege ━━", "━━ ⚔ Holy war honours ━━")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
		if (daten.kriege.isEmpty() && daten.spieler.isEmpty()) {
			q.sendSuccess(() -> Component.literal(t(e, " Noch kein Glaubenskrieg.", " No holy war yet.")).withStyle(ChatFormatting.GRAY), false);
			return 1;
		}
		List<Map.Entry<String, Spieler>> l = new ArrayList<>(daten.spieler.entrySet());
		l.sort(Comparator.comparingInt((Map.Entry<String, Spieler> x) -> x.getValue().kills).reversed()
				.thenComparing(x -> x.getKey(), String.CASE_INSENSITIVE_ORDER));
		for (int i = 0; i < Math.min(10, l.size()); i++) {
			var x = l.get(i);
			int platz = i + 1;
			Spieler sp = x.getValue();
			q.sendSuccess(() -> Component.literal(String.format(" %2d. ", platz)).withStyle(ChatFormatting.GOLD)
					.append(Component.literal(x.getKey()).withStyle(ChatFormatting.WHITE))
					.append(Component.literal("  " + sp.kills + t(e, " Kills · ", " kills · ") + sp.tode + t(e, " Tode · ", " deaths · ")
							+ sp.kriege + t(e, " Kriege · ", " wars · ") + sp.siege + t(e, " Siege", " wins")).withStyle(ChatFormatting.GRAY)), false);
		}
		for (int i = Math.max(0, daten.kriege.size() - 5); i < daten.kriege.size(); i++) {
			Ergebnis r = daten.kriege.get(i);
			String sieg = r.sieger == 0 ? t(e, "unentschieden", "draw") : Glaube.lager(r.sieger, e);
			String held = held(r.stats);
			q.sendSuccess(() -> Component.literal(" #" + r.nr + " " + Glaube.datum(r.start, e) + ": " + r.punkteK + " : " + r.punkteT + " – " + sieg
					+ (held == null ? "" : t(e, " · meiste Kills ", " · most kills ") + held)).withStyle(ChatFormatting.DARK_GRAY), false);
		}
		return 1;
	}

	// ------------------------------------------------------------ Start, Takt, Speichern

	static void registrieren() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			laden();
			if (laeuft()) {
				Statistik.LOG.info("Glaubenskrieg #{} läuft weiter", daten.aktiv.nr);
				anzeigeAn(s);
			} else anzeigeAus(s);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> server = null);
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (!laeuft() || s.getTickCount() % 20 != 7) return;
			Aktiv a = daten.aktiv;
			long jetzt = System.currentTimeMillis();
			if (a.ende != 0 && jetzt >= a.ende) {
				beenden(s, "Zeit", null);
				return;
			}
			if (a.ende != 0 && !a.gewarnt5 && a.ende - jetzt <= 5 * MINUTE && a.ende - a.start > 5 * MINUTE) {
				a.gewarnt5 = true;
				speichern();
				warnen(s, 5);
			}
			if (a.ende != 0 && !a.gewarnt1 && a.ende - jetzt <= MINUTE) {
				a.gewarnt1 = true;
				speichern();
				warnen(s, 1);
			}
			anzeigen(s);
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> s.execute(() -> {
			if (!laeuft()) return;
			ServerPlayer p = handler.getPlayer();
			for (MutableComponent z : startText(p, daten.aktiv)) p.sendSystemMessage(z);
			Objective o = s.getScoreboard().getObjective(OBJ);
			if (o != null) senden(p, o);
		}));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> {
			if (leisteDe != null) {
				leisteDe.removePlayer(handler.getPlayer());
				leisteEn.removePlayer(handler.getPlayer());
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((opfer, quelle, menge) -> schadenErlaubt(opfer, quelle));
		ServerLivingEntityEvents.AFTER_DEATH.register(Krieg::tod);
	}

	private static void warnen(MinecraftServer s, int minuten) {
		for (ServerPlayer p : s.getPlayerList().getPlayers()) {
			boolean e = en(p);
			p.sendSystemMessage(Component.literal(t(e, "⚔ Der Glaubenskrieg endet in " + minuten + " Min.!", "⚔ The holy war ends in " + minuten + " min!"))
					.withStyle(ChatFormatting.GOLD));
		}
	}

	static void laden() {
		daten = new Daten();
		try {
			if (Files.exists(DATEI)) {
				try (Reader r = Files.newBufferedReader(DATEI, StandardCharsets.UTF_8)) {
					Daten d = GSON.fromJson(r, Daten.class);
					if (d != null) daten = d;
				}
			}
		} catch (Exception e) {
			Statistik.LOG.error("Glaubenskrieg: {} nicht lesbar: {}", DATEI, e.toString());
		}
		if (daten.kriege == null) daten.kriege = new ArrayList<>();
		if (daten.spieler == null) daten.spieler = new LinkedHashMap<>();
		if (daten.aktiv != null) {
			if (daten.aktiv.lager == null) daten.aktiv.lager = new LinkedHashMap<>();
			if (daten.aktiv.stats == null) daten.aktiv.stats = new LinkedHashMap<>();
		}
	}

	static void speichern() {
		try {
			Files.createDirectories(ORDNER);
			Path tmp = DATEI.resolveSibling("glaubenskrieg.json.tmp");
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(daten, w);
			}
			Files.move(tmp, DATEI, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			Statistik.LOG.error("Glaubenskrieg konnte nicht gespeichert werden: {}", e.toString());
		}
	}
}
