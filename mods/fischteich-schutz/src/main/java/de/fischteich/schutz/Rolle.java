package de.fischteich.schutz;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import me.lucko.fabric.api.permissions.v0.Permissions;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * N5 Rollen-Umschalter (Owner 01.12./04.12.): Owner und Admins gehen voruebergehend eine Rolle tiefer, um alles aus
 * deren Sicht zu sehen - mit ECHTEN Rechten (LuckPerms-Gruppen werden getauscht, Operator-Status wird kurz abgegeben).
 * Spaetestens nach 1 Stunde zurueck (verlaengerbar); derselbe Befehl /rolle bringt einen jederzeit zurueck.
 *   /rolle                      Stand + Knoepfe  (EN /role)
 *   /rolle admin|moderator|spieler   eine Rolle tiefer   (EN admin|moderator|player, auch "mod")
 *   /rolle verlaengern          wieder volle Stunde   (EN extend)
 *   /rolle zurueck              zurueck   (EN back)
 * Gespeichert in der Welt: fischteich-rollen.json (nach einem Neustart wird abgelaufenes sofort zurueckgestellt).
 */
public final class Rolle {
	static final class Eintrag {
		String name;
		String echt;          // owner / admin
		String ziel;          // admin / moderator / spieler
		List<String> weg = new ArrayList<>();   // entfernte LuckPerms-Gruppen
		int opStufe;          // 0 = war kein Operator
		long ende;
		boolean gewarnt;
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final long MINUTE = 60_000L;
	private static Map<String, Eintrag> aktiv = new LinkedHashMap<>();
	private static Path datei;
	private static MinecraftServer server;
	private static int ticks;

	private Rolle() {}

	static long minuten() {
		return Waechter.einstellungen == null ? 60 : Math.max(1, Waechter.einstellungen.rolleMinuten);
	}

	// ---------------- Befehle

	static void befehle(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"rolle", "role"}) {
			boolean de = wort.equals("rolle");
			LiteralArgumentBuilder<CommandSourceStack> b = Commands.literal(wort)
					.requires(q -> q.getPlayer() == null || aktiv.containsKey(q.getPlayer().getUUID().toString())
							|| Permissions.check(q, "group.admin", 4))
					.executes(ctx -> haupt(ctx.getSource()))
					.then(Commands.literal(de ? "verlaengern" : "extend").executes(ctx -> verlaengern(ctx.getSource())))
					.then(Commands.literal(de ? "zurueck" : "back").executes(ctx -> zurueckBefehl(ctx.getSource())));
			String[][] ziele = de ? new String[][]{{"admin", "admin"}, {"moderator", "moderator"}, {"mod", "moderator"}, {"spieler", "spieler"}}
					: new String[][]{{"admin", "admin"}, {"moderator", "moderator"}, {"mod", "moderator"}, {"player", "spieler"}};
			for (String[] z : ziele) b.then(Commands.literal(z[0]).executes(ctx -> runter(ctx.getSource(), z[1])));
			d.register(b);
		}
	}

	static String anzeige(String rolle, boolean en) {
		return switch (rolle) {
			case "owner" -> "Owner";
			case "admin" -> "Admin";
			case "moderator" -> "Moderator";
			default -> en ? "Player" : "Spieler";
		};
	}

	private static boolean lpDa() {
		return FabricLoader.getInstance().isModLoaded("luckperms");
	}

	private static ServerPlayer spieler(CommandSourceStack q) {
		ServerPlayer p = q.getPlayer();
		if (p == null) q.sendFailure(Component.literal(Sprache.t(q, "Nur für Spieler.", "Players only.")));
		return p;
	}

	private static boolean pruefen(CommandSourceStack q) {
		if (Waechter.einstellungen != null && !Waechter.einstellungen.rollenUmschalter) {
			q.sendFailure(Component.literal(Sprache.t(q, "Der Rollen-Umschalter ist abgeschaltet.", "The role switcher is switched off.")));
			return false;
		}
		if (!lpDa()) {
			q.sendFailure(Component.literal(Sprache.t(q, "LuckPerms fehlt – der Rollen-Umschalter geht nicht.", "LuckPerms is missing – the role switcher does not work.")));
			return false;
		}
		return true;
	}

	/** /rolle: aktiv -> zurueck (derselbe Befehl bringt immer zurueck), sonst Stand + Knoepfe. */
	private static int haupt(CommandSourceStack q) {
		ServerPlayer p = spieler(q);
		if (p == null || !pruefen(q)) return 0;
		if (aktiv.containsKey(p.getUUID().toString())) return zurueckBefehl(q);
		RolleLp.rolle(p.getUUID()).thenAcceptAsync(echt -> {
			int rang = RolleLp.rang(echt);
			if (rang < 2) {
				p.sendSystemMessage(Component.literal(Sprache.t(p, "Nur Owner und Admins können vorübergehend eine Rolle tiefer gehen (deine Rolle: " + anzeige(echt, false) + ").",
						"Only owner and admins can temporarily step down a role (your role: " + anzeige(echt, true) + ").")).withStyle(ChatFormatting.RED));
				return;
			}
			MutableComponent z = Component.literal(Sprache.t(p, "Deine Rolle: " + anzeige(echt, false) + ". Vorübergehend tiefer (echte Rechte, " + minuten() + " Min.): ",
					"Your role: " + anzeige(echt, true) + ". Temporarily lower (real permissions, " + minuten() + " min): ")).withStyle(ChatFormatting.GRAY);
			for (String r : new String[]{"admin", "moderator", "spieler"}) {
				if (RolleLp.rang(r) >= rang) continue;
				String arg = r.equals("spieler") ? Sprache.t(p, "spieler", "player") : r;
				z.append(knopf("[" + anzeige(r, Sprache.englisch(p)) + "]", "/" + Sprache.t(p, "rolle", "role") + " " + arg,
						Sprache.t(p, "Jetzt " + anzeige(r, false) + " werden", "Become " + anzeige(r, true) + " now"))).append(Component.literal(" "));
			}
			p.sendSystemMessage(z);
		}, server).exceptionally(e -> fehler(p, e));
		return 1;
	}

	private static int runter(CommandSourceStack q, String ziel) {
		ServerPlayer p = spieler(q);
		if (p == null || !pruefen(q)) return 0;
		String id = p.getUUID().toString();
		Eintrag alt = aktiv.get(id);
		if (alt != null && alt.ziel.equals(ziel)) {
			p.sendSystemMessage(Component.literal(Sprache.t(p, "Du bist schon vorübergehend " + anzeige(ziel, false) + ". Zurück: /rolle",
					"You already are " + anzeige(ziel, true) + " for now. Back: /role")).withStyle(ChatFormatting.YELLOW));
			return 0;
		}
		// Schon tiefer und will die eigene (oder eine hoehere) Rolle: einfach zurueck
		if (alt != null && RolleLp.rang(ziel) >= RolleLp.rang(alt.echt)) return zurueckBefehl(q);
		// Schon tiefer und will eine andere Rolle: erst zurueck, dann neu
		var vorher = alt == null ? RolleLp.rolle(p.getUUID())
				: RolleLp.zurueck(p.getUUID(), alt.ziel, alt.weg).thenCompose(v -> RolleLp.rolle(p.getUUID()));
		vorher.thenComposeAsync(echt -> {
			if (RolleLp.rang(echt) < 2) {
				p.sendSystemMessage(Component.literal(Sprache.t(p, "Nur Owner und Admins können vorübergehend eine Rolle tiefer gehen.",
						"Only owner and admins can temporarily step down a role.")).withStyle(ChatFormatting.RED));
				return java.util.concurrent.CompletableFuture.completedFuture(null);
			}
			if (RolleLp.rang(ziel) >= RolleLp.rang(echt)) {
				p.sendSystemMessage(Component.literal(Sprache.t(p, anzeige(ziel, false) + " ist nicht tiefer als deine Rolle (" + anzeige(echt, false) + ").",
						anzeige(ziel, true) + " is not lower than your role (" + anzeige(echt, true) + ").")).withStyle(ChatFormatting.RED));
				return java.util.concurrent.CompletableFuture.completedFuture(null);
			}
			return RolleLp.runter(p.getUUID(), ziel, minuten()).thenAcceptAsync(weg -> {
				Eintrag e = new Eintrag();
				e.name = p.getName().getString();
				e.echt = echt;
				e.ziel = ziel;
				e.weg = new ArrayList<>(weg);
				e.opStufe = alt != null ? alt.opStufe : opStufe(p.getUUID());
				e.ende = System.currentTimeMillis() + minuten() * MINUTE;
				aktiv.put(id, e);   // zuerst merken: nach "deop" schickt der Server die Befehlsliste neu, /rolle muss drin bleiben
				speichern();
				if (alt == null && e.opStufe > 0) konsole("deop " + e.name);
				Schutz.LOG.info("Rolle: {} ist vorübergehend {} statt {} (entfernt {}, Operator {}) bis {}", e.name, ziel, echt, weg, e.opStufe,
						Umfrage.zeit(e.ende, false));
				p.sendSystemMessage(Component.literal(Sprache.t(p, "Du bist jetzt vorübergehend " + anzeige(ziel, false) + " – mit echten Rechten, bis "
								+ Umfrage.zeit(e.ende, false) + ". ", "You are now temporarily " + anzeige(ziel, true) + " – with real permissions, until "
								+ Umfrage.zeit(e.ende, true) + ". ")).withStyle(ChatFormatting.GOLD).append(knoepfe(p)));
			}, server);
		}, server).exceptionally(e -> fehler(p, e));
		return 1;
	}

	private static int verlaengern(CommandSourceStack q) {
		ServerPlayer p = spieler(q);
		if (p == null || !pruefen(q)) return 0;
		Eintrag e = aktiv.get(p.getUUID().toString());
		if (e == null) {
			p.sendSystemMessage(Component.literal(Sprache.t(p, "Du hast gerade keine vorübergehende Rolle.", "You do not have a temporary role right now."))
					.withStyle(ChatFormatting.YELLOW));
			return 0;
		}
		RolleLp.verlaengern(p.getUUID(), e.ziel, minuten()).thenRunAsync(() -> {
			e.ende = System.currentTimeMillis() + minuten() * MINUTE;
			e.gewarnt = false;
			speichern();
			Schutz.LOG.info("Rolle: {} verlängert bis {}", e.name, Umfrage.zeit(e.ende, false));
			p.sendSystemMessage(Component.literal(Sprache.t(p, "Verlängert: " + anzeige(e.ziel, false) + " bis " + Umfrage.zeit(e.ende, false) + ". ",
					"Extended: " + anzeige(e.ziel, true) + " until " + Umfrage.zeit(e.ende, true) + ". ")).withStyle(ChatFormatting.GOLD).append(knoepfe(p)));
		}, server).exceptionally(x -> fehler(p, x));
		return 1;
	}

	private static int zurueckBefehl(CommandSourceStack q) {
		ServerPlayer p = spieler(q);
		if (p == null || !pruefen(q)) return 0;
		Eintrag e = aktiv.get(p.getUUID().toString());
		if (e == null) {
			p.sendSystemMessage(Component.literal(Sprache.t(p, "Du hast gerade keine vorübergehende Rolle.", "You do not have a temporary role right now."))
					.withStyle(ChatFormatting.YELLOW));
			return 0;
		}
		zurueck(p.getUUID().toString(), e, false);
		return 1;
	}

	/** Zurueckstellen (Befehl, Ablauf oder nach Neustart). */
	private static void zurueck(String id, Eintrag e, boolean abgelaufen) {
		aktiv.remove(id);
		speichern();
		RolleLp.zurueck(UUID.fromString(id), e.ziel, e.weg).thenRunAsync(() -> {
			if (e.opStufe > 0) konsole("op " + e.name);
			Schutz.LOG.info("Rolle: {} ist wieder {} ({}, Gruppen {}, Operator {})", e.name, e.echt, abgelaufen ? "abgelaufen" : "zurück", e.weg, e.opStufe);
			ServerPlayer p = server == null ? null : server.getPlayerList().getPlayer(UUID.fromString(id));
			if (p != null) p.sendSystemMessage(Component.literal(abgelaufen
					? Sprache.t(p, "Deine Zeit als " + anzeige(e.ziel, false) + " ist um – du bist wieder " + anzeige(e.echt, false) + ".",
							"Your time as " + anzeige(e.ziel, true) + " is up – you are " + anzeige(e.echt, true) + " again.")
					: Sprache.t(p, "Du bist wieder " + anzeige(e.echt, false) + ".", "You are " + anzeige(e.echt, true) + " again.")).withStyle(ChatFormatting.GREEN));
		}, server).exceptionally(x -> {
			// Nicht verlieren: Eintrag bleibt gespeichert, naechster Versuch beim naechsten Ablauf-Takt
			aktiv.put(id, e);
			speichern();
			Schutz.LOG.error("Rolle: {} konnte nicht zurückgestellt werden: {}", e.name, x.toString());
			return null;
		});
	}

	private static MutableComponent knoepfe(ServerPlayer p) {
		String r = Sprache.t(p, "rolle", "role");
		return Component.empty()
				.append(knopf(Sprache.t(p, "[zurück]", "[back]"), "/" + r, Sprache.t(p, "Sofort wieder die eigene Rolle", "Your own role again right now")))
				.append(Component.literal(" "))
				.append(knopf(Sprache.t(p, "[+1 Std.]", "[+1 h]"), "/" + r + " " + Sprache.t(p, "verlaengern", "extend"),
						Sprache.t(p, "Wieder volle Zeit ab jetzt", "Full time again from now")));
	}

	private static MutableComponent knopf(String text, String befehl, String hover) {
		return Component.literal(text).withStyle(s -> s.withColor(ChatFormatting.YELLOW)
				.withClickEvent(new ClickEvent.RunCommand(befehl))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	private static Void fehler(ServerPlayer p, Throwable e) {
		Schutz.LOG.error("Rolle: Fehler für {}: {}", p.getName().getString(), e.toString());
		if (server != null) server.execute(() -> p.sendSystemMessage(Component.literal(Sprache.t(p, "Das hat nicht geklappt (LuckPerms). Bitte im Server-Log nachsehen.",
				"That did not work (LuckPerms). Please check the server log.")).withStyle(ChatFormatting.RED)));
		return null;
	}

	// ---------------- Operator

	/** Operator-Stufe aus ops.json (0 = kein Operator). */
	static int opStufe(UUID id) {
		try {
			Path ops = Path.of("ops.json");
			if (!Files.exists(ops)) return 0;
			for (JsonElement el : JsonParser.parseString(Files.readString(ops, StandardCharsets.UTF_8)).getAsJsonArray()) {
				var o = el.getAsJsonObject();
				if (o.has("uuid") && o.get("uuid").getAsString().equals(id.toString())) return o.has("level") ? o.get("level").getAsInt() : 4;
			}
		} catch (Exception e) {
			Schutz.LOG.warn("Rolle: ops.json nicht lesbar: {}", e.toString());
		}
		return 0;
	}

	private static void konsole(String befehl) {
		if (server == null) return;
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), befehl);
	}

	// ---------------- Ablauf, Beitreten, Speichern

	public static void registrieren() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			laden(s);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> server = null);
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (++ticks % 20 != 0 || aktiv.isEmpty() || !lpDa()) return;
			long jetzt = System.currentTimeMillis();
			for (var e : new ArrayList<>(aktiv.entrySet())) {
				Eintrag x = e.getValue();
				if (x.ende <= jetzt) {
					zurueck(e.getKey(), x, true);
				} else if (!x.gewarnt && x.ende - jetzt <= 5 * MINUTE) {
					x.gewarnt = true;
					speichern();
					ServerPlayer p = s.getPlayerList().getPlayer(UUID.fromString(e.getKey()));
					if (p != null) p.sendSystemMessage(Component.literal(Sprache.t(p, "Noch " + Umfrage.rest(x.ende - jetzt, false) + " als " + anzeige(x.ziel, false) + ". ",
							"" + Umfrage.rest(x.ende - jetzt, true) + " left as " + anzeige(x.ziel, true) + ". ")).withStyle(ChatFormatting.YELLOW).append(knoepfe(p)));
				}
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> s.execute(() -> {
			ServerPlayer p = handler.getPlayer();
			Eintrag e = aktiv.get(p.getUUID().toString());
			if (e == null) return;
			p.sendSystemMessage(Component.literal(Sprache.t(p, "Du bist gerade vorübergehend " + anzeige(e.ziel, false) + " (bis " + Umfrage.zeit(e.ende, false) + "). ",
					"You are temporarily " + anzeige(e.ziel, true) + " right now (until " + Umfrage.zeit(e.ende, true) + "). ")).withStyle(ChatFormatting.GOLD).append(knoepfe(p)));
		}));
	}

	private static void laden(MinecraftServer s) {
		datei = s.getWorldPath(LevelResource.ROOT).resolve("fischteich-rollen.json");
		aktiv = new LinkedHashMap<>();
		try {
			if (Files.exists(datei)) {
				try (Reader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
					Map<String, Eintrag> g = GSON.fromJson(r, new com.google.gson.reflect.TypeToken<LinkedHashMap<String, Eintrag>>() {}.getType());
					if (g != null) aktiv = g;
				}
			}
		} catch (Exception e) {
			Schutz.LOG.error("Rollen konnten nicht gelesen werden: {}", e.toString());
		}
		if (!aktiv.isEmpty()) Schutz.LOG.info("Rollen-Umschalter: {} vorübergehende Rolle(n) geladen", aktiv.size());
	}

	private static void speichern() {
		if (datei == null) return;
		try {
			Path tmp = datei.resolveSibling(datei.getFileName() + ".tmp");
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(aktiv, w);
			}
			Files.move(tmp, datei, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			Schutz.LOG.error("Rollen konnten nicht gespeichert werden: {}", e.toString());
		}
	}

	/** Fuer den Selbsttest: vorübergehende Rolle sofort ablaufen lassen / Stand. */
	static String ablaufen(String name) {
		for (Eintrag e : aktiv.values()) if (e.name.equalsIgnoreCase(name)) {
			e.ende = System.currentTimeMillis() - 1;
			return name + " laeuft ab";
		}
		return "keine Rolle fuer " + name;
	}

	/** Fuer den Selbsttest: nur noch 4 Minuten (Warnung "noch 5 Min." testen). */
	static String bald(String name) {
		for (Eintrag e : aktiv.values()) if (e.name.equalsIgnoreCase(name)) {
			e.ende = System.currentTimeMillis() + 4 * MINUTE;
			return name + " noch 4 Min.";
		}
		return "keine Rolle fuer " + name;
	}

	static String stand() {
		List<String> t = new ArrayList<>();
		for (Eintrag e : aktiv.values()) t.add(e.name + ":" + e.echt + "->" + e.ziel + " weg=" + e.weg + " op=" + e.opStufe);
		return t.isEmpty() ? "leer" : String.join("; ", t);
	}

	/** Fuer den Selbsttest: Datei neu lesen (wie nach einem Neustart). */
	static String neuLaden() {
		if (server == null) return "kein Server";
		laden(server);
		return stand();
	}
}
