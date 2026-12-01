package de.fischteich.schutz;

import com.google.gson.Gson;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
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

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Chat-Verlauf (N7): normaler Chat, Durchsagen (/durchsage, /say, /me) und private Nachrichten (/msg) werden fuer immer
 * in der Welt gespeichert (fischteich-chat.jsonl, eine Zeile pro Nachricht). /chatverlauf [Seite] [Zeilen] zeigt sie seitenweise;
 * private Nachrichten sieht nur, wer sie geschrieben oder bekommen hat.
 */
public final class ChatVerlauf {
	private ChatVerlauf() {}

	static final class Eintrag {
		long zeit;
		/** chat | durchsage | privat */
		String art;
		String von;
		String vonId;
		List<String> an;
		List<String> anIds;
		String text;
	}

	private static final Gson GSON = new Gson();
	private static final DateTimeFormatter ZEIT = DateTimeFormatter.ofPattern("dd.MM. HH:mm").withZone(ZoneId.of("Europe/Berlin"));
	private static final List<Eintrag> ALLE = new ArrayList<>();
	private static Path datei;

	// ---------------- Mitschreiben

	public static void registrieren() {
		ServerLifecycleEvents.SERVER_STARTED.register(ChatVerlauf::laden);
		ServerMessageEvents.CHAT_MESSAGE.register((nachricht, spieler, art) ->
				merken("chat", spieler.getName().getString(), spieler.getUUID().toString(), null, null, nachricht.decoratedContent().getString()));
		// /say und /me
		ServerMessageEvents.COMMAND_MESSAGE.register((nachricht, quelle, art) -> {
			ServerPlayer p = quelle.getPlayer();
			merken("durchsage", quelle.getTextName(), p == null ? "" : p.getUUID().toString(), null, null, nachricht.decoratedContent().getString());
		});
	}

	/** Aus Durchsage (/durchsage). */
	public static void durchsage(String von, String text) {
		merken("durchsage", von, "", null, null, text);
	}

	/** Private-Nachrichten-Befehle (Styled Chat schickt alles unter einer eigenen Chat-Art, darum hier beim Befehl). */
	private static final java.util.Set<String> PRIVAT = java.util.Set.of("msg", "tell", "w");

	/** Aus dem BefehlMixin: jeder erlaubte Befehl eines Spielers. /msg <Ziel> <Text> wird gemerkt. */
	public static void befehl(ServerPlayer absender, String befehl) {
		String s = befehl.trim();
		if (s.startsWith("/")) s = s.substring(1);
		String[] teile = s.split("\s+", 3);
		if (teile.length < 3) return;
		String name = teile[0].toLowerCase(java.util.Locale.ROOT);
		int dp = name.indexOf(':');
		if (dp >= 0) name = name.substring(dp + 1);
		if (!PRIVAT.contains(name)) return;
		// Ziel wie Minecraft selbst aufloesen (Name oder @a[...]), mit den Rechten des Absenders
		List<ServerPlayer> ziele;
		try {
			ziele = net.minecraft.commands.arguments.EntityArgument.players()
					.parse(new com.mojang.brigadier.StringReader(teile[1]))
					.findPlayers(absender.createCommandSourceStack());
		} catch (Exception e) {
			return;  // ungueltiges Ziel: Minecraft meldet den Fehler selbst, es wird nichts verschickt
		}
		if (ziele.isEmpty()) return;
		List<String> an = new ArrayList<>(), anIds = new ArrayList<>();
		for (ServerPlayer z : ziele) {
			an.add(z.getName().getString());
			anIds.add(z.getUUID().toString());
		}
		merken("privat", absender.getName().getString(), absender.getUUID().toString(), an, anIds, teile[2]);
	}

	private static void merken(String art, String von, String vonId, List<String> an, List<String> anIds, String text) {
		if (!Waechter.einstellungen.chatVerlauf || datei == null || text == null) return;
		Eintrag e = new Eintrag();
		e.zeit = System.currentTimeMillis();
		e.art = art;
		e.von = von;
		e.vonId = vonId;
		e.an = an;
		e.anIds = anIds;
		e.text = text;
		ALLE.add(e);
		try (BufferedWriter w = Files.newBufferedWriter(datei, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
			w.write(GSON.toJson(e));
			w.newLine();
		} catch (Exception ex) {
			Schutz.LOG.error("Chat-Verlauf konnte nicht gespeichert werden: {}", ex.toString());
		}
	}

	private static void laden(MinecraftServer server) {
		datei = server.getWorldPath(LevelResource.ROOT).resolve("fischteich-chat.jsonl");
		ALLE.clear();
		if (!Files.exists(datei)) return;
		int kaputt = 0;
		try (BufferedReader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
			String zeile;
			while ((zeile = r.readLine()) != null) {
				if (zeile.isBlank()) continue;
				try {
					Eintrag e = GSON.fromJson(zeile, Eintrag.class);
					if (e != null && e.text != null && e.art != null) ALLE.add(e);
				} catch (Exception ex) {
					kaputt++;  // z. B. halbe Zeile nach Absturz - ueberspringen
				}
			}
		} catch (Exception ex) {
			Schutz.LOG.error("Chat-Verlauf konnte nicht gelesen werden: {}", ex.toString());
		}
		Schutz.LOG.info("Chat-Verlauf geladen: {} Nachrichten{}", ALLE.size(), kaputt > 0 ? " (" + kaputt + " kaputte Zeilen übersprungen)" : "");
	}

	// ---------------- Anzeigen

	private static boolean sichtbar(Eintrag e, CommandSourceStack q) {
		if (!"privat".equals(e.art)) return true;
		ServerPlayer p = q.getPlayer();
		if (p == null) return true;  // Konsole
		String id = p.getUUID().toString();
		return id.equals(e.vonId) || (e.anIds != null && e.anIds.contains(id));
	}

	public static void befehle(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"chatverlauf", "chathistory"}) {
			boolean de = wort.equals("chatverlauf");
			String seite = de ? "seite" : "page", zeilen = de ? "zeilen" : "lines";
			d.register(Commands.literal(wort)
					.executes(ctx -> zeigen(ctx.getSource(), wort, 1, Waechter.einstellungen.chatVerlaufZeilen))
					.then(Commands.argument(seite, IntegerArgumentType.integer(1))
							.executes(ctx -> zeigen(ctx.getSource(), wort, IntegerArgumentType.getInteger(ctx, seite), Waechter.einstellungen.chatVerlaufZeilen))
							.then(Commands.argument(zeilen, IntegerArgumentType.integer(5, 100))
									.executes(ctx -> zeigen(ctx.getSource(), wort, IntegerArgumentType.getInteger(ctx, seite),
											IntegerArgumentType.getInteger(ctx, zeilen))))));
		}
	}

	/** Seite 1 = die neuesten Nachrichten; innerhalb der Seite alt -> neu (wie im Chat). */
	private static int zeigen(CommandSourceStack q, String wort, int seite, int proSeite) {
		if (!Waechter.einstellungen.chatVerlauf) {
			q.sendFailure(Component.literal(Sprache.t(q, "Der Chat-Verlauf ist ausgeschaltet.", "The chat history is switched off.")));
			return 0;
		}
		List<Eintrag> sicht = new ArrayList<>();
		for (Eintrag e : ALLE) if (sichtbar(e, q)) sicht.add(e);
		int seiten = Math.max(1, (sicht.size() + proSeite - 1) / proSeite);
		if (sicht.isEmpty()) {
			q.sendSuccess(() -> Component.literal(Sprache.t(q, "Im Chat-Verlauf steht noch nichts.", "The chat history is still empty."))
					.withStyle(ChatFormatting.GRAY), false);
			return 1;
		}
		if (seite > seiten) {
			int s = seiten;
			q.sendFailure(Component.literal(Sprache.t(q, "Es gibt nur " + s + " Seiten.", "There are only " + s + " pages.")));
			return 0;
		}
		int bis = sicht.size() - (seite - 1) * proSeite;
		int von = Math.max(0, bis - proSeite);
		List<MutableComponent> zeilen = new ArrayList<>();
		zeilen.add(Component.literal(Sprache.t(q, "━━ Chat-Verlauf · Seite " + seite + " von " + seiten + " ━━",
				"━━ Chat history · page " + seite + " of " + seiten + " ━━")).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
		for (int i = von; i < bis; i++) zeilen.add(zeile(sicht.get(i), q));
		zeilen.add(navi(q, wort, seite, seiten, proSeite));
		for (MutableComponent z : zeilen) q.sendSuccess(() -> z, false);
		return bis - von;
	}

	private static MutableComponent zeile(Eintrag e, CommandSourceStack q) {
		MutableComponent z = Component.literal(ZEIT.format(Instant.ofEpochMilli(e.zeit)) + " ").withStyle(ChatFormatting.DARK_GRAY);
		switch (e.art) {
			case "durchsage" -> z.append(Component.literal("[" + e.von + "] ").withStyle(ChatFormatting.GOLD))
					.append(Component.literal(e.text).withStyle(ChatFormatting.YELLOW));
			case "privat" -> z.append(Component.literal(Sprache.t(q, "[privat] ", "[private] ")).withStyle(ChatFormatting.LIGHT_PURPLE))
					.append(Component.literal(e.von + " → " + String.join(", ", e.an == null ? List.of() : e.an) + ": ").withStyle(ChatFormatting.GRAY))
					.append(Component.literal(e.text).withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC));
			default -> z.append(Component.literal(e.von + ": ").withStyle(ChatFormatting.GRAY))
					.append(Component.literal(e.text).withStyle(ChatFormatting.WHITE));
		}
		return z;
	}

	private static MutableComponent knopf(String text, String befehl, String hover) {
		return Component.literal(text).withStyle(s -> s.withColor(ChatFormatting.GREEN)
				.withClickEvent(new ClickEvent.RunCommand(befehl))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	private static MutableComponent navi(CommandSourceStack q, String wort, int seite, int seiten, int proSeite) {
		String extra = proSeite == Waechter.einstellungen.chatVerlaufZeilen ? "" : " " + proSeite;
		MutableComponent n = Component.empty();
		if (seite < seiten) n.append(knopf(Sprache.t(q, "[« älter]", "[« older]"), "/" + wort + " " + (seite + 1) + extra,
				Sprache.t(q, "Seite " + (seite + 1), "page " + (seite + 1)))).append(" ");
		else n.append(Component.literal(Sprache.t(q, "[« älter] ", "[« older] ")).withStyle(ChatFormatting.DARK_GRAY));
		if (seite > 1) n.append(knopf(Sprache.t(q, "[neuer »]", "[newer »]"), "/" + wort + " " + (seite - 1) + extra,
				Sprache.t(q, "Seite " + (seite - 1), "page " + (seite - 1)))).append(" ");
		else n.append(Component.literal(Sprache.t(q, "[neuer »] ", "[newer »] ")).withStyle(ChatFormatting.DARK_GRAY));
		if (seite < seiten) n.append(knopf(Sprache.t(q, "[Anfang]", "[start]"), "/" + wort + " " + seiten + extra,
				Sprache.t(q, "die ältesten Nachrichten", "the oldest messages")));
		n.append(Component.literal(Sprache.t(q, "  (/" + wort + " <Seite> <Zeilen bis 100>)", "  (/" + wort + " <page> <lines up to 100>)"))
				.withStyle(ChatFormatting.DARK_GRAY));
		return n;
	}

	/** Fuer den Selbsttest. */
	static int anzahl() {
		return ALLE.size();
	}
}
