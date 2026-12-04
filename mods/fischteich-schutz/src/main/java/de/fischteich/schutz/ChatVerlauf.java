package de.fischteich.schutz;

import com.google.gson.Gson;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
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

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat-Verlauf (N7): normaler Chat, Durchsagen (/durchsage, /say, /me) und private Nachrichten (/msg) werden fuer immer
 * gespeichert (fischteich-behalten/fischteich-chat.jsonl, eine Zeile pro Nachricht - ausserhalb der Welt, damit er ein
 * Zuruecksetzen der Welt ueberlebt). /chatverlauf [Seite] [Zeilen] zeigt sie seitenweise; private Nachrichten sieht nur,
 * wer sie geschrieben oder bekommen hat.
 * Speicher (Owner 05.12.): im Speicher nur ein schlanker Index (Stelle in der Datei, Zeit, Beteiligte privater Nachrichten)
 * und die neuesten Nachrichten; aeltere Seiten werden bei Bedarf aus der Datei gelesen.
 * Dazu: /chatverlauf suche <Text>, /chatverlauf datum <TT.MM.> [HH:mm].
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
	private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
	private static final DateTimeFormatter ZEIT = DateTimeFormatter.ofPattern("dd.MM. HH:mm").withZone(ZONE);
	private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZONE);
	static final Path ORDNER = Path.of("fischteich-behalten");
	private static final int TREFFER_PRO_SEITE = 10;

	// Index ueber alle Nachrichten (Nr. 0 = die aelteste)
	private static long[] stelle = new long[1024];
	private static int[] laenge = new int[1024];
	private static long[] zeiten = new long[1024];
	private static int anzahl;
	/** Nur private Nachrichten: Nr. -> beteiligte UUIDs (Absender zuerst). */
	private static final Map<Integer, String[]> PRIVAT_BETEILIGT = new HashMap<>();
	/** Die neuesten Nachrichten: NEUESTE.get(i) ist Nr. (anzahl - NEUESTE.size() + i). */
	private static final List<Eintrag> NEUESTE = new ArrayList<>();
	private static Path datei;
	private static long dateiLaenge;

	static int speicherGrenze() {
		return Waechter.einstellungen == null ? 5000 : Math.max(100, Waechter.einstellungen.chatVerlaufSpeicher);
	}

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
		String[] teile = s.split("\\s+", 3);
		if (teile.length < 3) return;
		String name = teile[0].toLowerCase(Locale.ROOT);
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
		byte[] json = GSON.toJson(e).getBytes(StandardCharsets.UTF_8);
		try (OutputStream o = Files.newOutputStream(datei, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
			o.write(json);
			o.write('\n');
		} catch (Exception ex) {
			Schutz.LOG.error("Chat-Verlauf konnte nicht gespeichert werden: {}", ex.toString());
			return;
		}
		indexDazu(dateiLaenge, json.length, e);
		dateiLaenge += json.length + 1;
		NEUESTE.add(e);
		kuerzen();
	}

	private static void indexDazu(long pos, int len, Eintrag e) {
		if (anzahl == stelle.length) {
			int neu = stelle.length * 2;
			stelle = Arrays.copyOf(stelle, neu);
			laenge = Arrays.copyOf(laenge, neu);
			zeiten = Arrays.copyOf(zeiten, neu);
		}
		stelle[anzahl] = pos;
		laenge[anzahl] = len;
		zeiten[anzahl] = e.zeit;
		if ("privat".equals(e.art)) {
			List<String> b = new ArrayList<>();
			b.add(e.vonId == null ? "" : e.vonId);
			if (e.anIds != null) b.addAll(e.anIds);
			PRIVAT_BETEILIGT.put(anzahl, b.toArray(new String[0]));
		}
		anzahl++;
	}

	private static void kuerzen() {
		int grenze = speicherGrenze();
		if (NEUESTE.size() > grenze + grenze / 5) NEUESTE.subList(0, NEUESTE.size() - grenze).clear();
	}

	private static void laden(MinecraftServer server) {
		Path alt = server.getWorldPath(LevelResource.ROOT).resolve("fischteich-chat.jsonl");
		datei = ORDNER.resolve("fischteich-chat.jsonl");
		anzahl = 0;
		dateiLaenge = 0;
		PRIVAT_BETEILIGT.clear();
		NEUESTE.clear();
		try {
			Files.createDirectories(ORDNER);
			// Version 1.2 bis 04.12.: Datei lag in der Welt -> einmal herueber
			if (Files.exists(alt) && !Files.exists(datei)) {
				Files.move(alt, datei, StandardCopyOption.REPLACE_EXISTING);
				Schutz.LOG.info("Chat-Verlauf aus der Welt nach {} verschoben", datei);
			}
		} catch (Exception ex) {
			Schutz.LOG.error("Chat-Verlauf: Ordner {} geht nicht: {}", ORDNER, ex.toString());
		}
		if (!Files.exists(datei)) return;
		int kaputt = 0;
		try (InputStream in = new BufferedInputStream(Files.newInputStream(datei), 1 << 16)) {
			ByteArrayOutputStream zeile = new ByteArrayOutputStream(512);
			long pos = 0, anfang = 0;
			int b;
			while (true) {
				b = in.read();
				if (b == '\n' || b == -1) {
					byte[] roh = zeile.toByteArray();
					int len = roh.length;
					if (len > 0 && roh[len - 1] == '\r') len--;   // alte Dateien mit Windows-Zeilenende
					if (len > 0) {
						try {
							Eintrag e = GSON.fromJson(new String(roh, 0, len, StandardCharsets.UTF_8), Eintrag.class);
							if (e != null && e.text != null && e.art != null) {
								indexDazu(anfang, len, e);
								NEUESTE.add(e);
								kuerzen();
							} else kaputt++;
						} catch (Exception ex) {
							kaputt++;  // z. B. halbe Zeile nach Absturz - ueberspringen
						}
					}
					if (b == -1) {
						dateiLaenge = pos;
						break;
					}
					pos++;
					anfang = pos;
					zeile.reset();
				} else {
					zeile.write(b);
					pos++;
				}
			}
		} catch (Exception ex) {
			Schutz.LOG.error("Chat-Verlauf konnte nicht gelesen werden: {}", ex.toString());
		}
		int grenze = speicherGrenze();
		if (NEUESTE.size() > grenze) NEUESTE.subList(0, NEUESTE.size() - grenze).clear();
		Schutz.LOG.info("Chat-Verlauf geladen: {} Nachrichten, {} im Speicher{}", anzahl, NEUESTE.size(),
				kaputt > 0 ? " (" + kaputt + " kaputte Zeilen übersprungen)" : "");
	}

	/** Nachricht Nr. i: aus dem Speicher oder aus der Datei. */
	private static Eintrag holen(int i, RandomAccessFile[] offen) {
		int erste = anzahl - NEUESTE.size();
		if (i >= erste) return NEUESTE.get(i - erste);
		try {
			if (offen[0] == null) offen[0] = new RandomAccessFile(datei.toFile(), "r");
			byte[] roh = new byte[laenge[i]];
			offen[0].seek(stelle[i]);
			offen[0].readFully(roh);
			return GSON.fromJson(new String(roh, StandardCharsets.UTF_8), Eintrag.class);
		} catch (Exception ex) {
			Schutz.LOG.error("Chat-Verlauf: Nachricht {} nicht lesbar: {}", i, ex.toString());
			return null;
		}
	}

	private static void zu(RandomAccessFile[] offen) {
		try {
			if (offen[0] != null) offen[0].close();
		} catch (Exception ignored) {
		}
	}

	// ---------------- Sichtbarkeit

	private static boolean sichtbar(int i, CommandSourceStack q) {
		String[] b = PRIVAT_BETEILIGT.get(i);
		if (b == null) return true;
		ServerPlayer p = q.getPlayer();
		if (p == null) return true;  // Konsole
		String id = p.getUUID().toString();
		for (String x : b) if (id.equals(x)) return true;
		return false;
	}

	/** Nummern aller Nachrichten, die dieser Spieler sehen darf (alt -> neu). */
	private static int[] sicht(CommandSourceStack q) {
		int[] s = new int[anzahl];
		int n = 0;
		for (int i = 0; i < anzahl; i++) if (sichtbar(i, q)) s[n++] = i;
		return Arrays.copyOf(s, n);
	}

	// ---------------- Befehle

	public static void befehle(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"chatverlauf", "chathistory"}) {
			boolean de = wort.equals("chatverlauf");
			String seite = de ? "seite" : "page", zeilen = de ? "zeilen" : "lines";
			d.register(Commands.literal(wort)
					.executes(ctx -> zeigen(ctx.getSource(), wort, 1, standardZeilen(), -1))
					.then(Commands.literal(de ? "suche" : "search").then(Commands.argument("text", StringArgumentType.greedyString())
							.executes(ctx -> suchen(ctx.getSource(), wort, StringArgumentType.getString(ctx, "text"), 1))))
					.then(Commands.literal(de ? "suchseite" : "searchpage").then(Commands.argument("nr", IntegerArgumentType.integer(1))
							.then(Commands.argument("text", StringArgumentType.greedyString())
									.executes(ctx -> suchen(ctx.getSource(), wort, StringArgumentType.getString(ctx, "text"),
											IntegerArgumentType.getInteger(ctx, "nr"))))))
					.then(Commands.literal(de ? "datum" : "date").then(Commands.argument("wann", StringArgumentType.greedyString())
							.executes(ctx -> datum(ctx.getSource(), wort, StringArgumentType.getString(ctx, "wann")))))
					.then(Commands.argument(seite, IntegerArgumentType.integer(1))
							.executes(ctx -> zeigen(ctx.getSource(), wort, IntegerArgumentType.getInteger(ctx, seite), standardZeilen(), -1))
							.then(Commands.argument(zeilen, IntegerArgumentType.integer(5, 100))
									.executes(ctx -> zeigen(ctx.getSource(), wort, IntegerArgumentType.getInteger(ctx, seite),
											IntegerArgumentType.getInteger(ctx, zeilen), -1)))));
		}
	}

	private static int standardZeilen() {
		return Waechter.einstellungen.chatVerlaufZeilen;
	}

	private static boolean aus(CommandSourceStack q) {
		if (Waechter.einstellungen.chatVerlauf) return false;
		q.sendFailure(Component.literal(Sprache.t(q, "Der Chat-Verlauf ist ausgeschaltet.", "The chat history is switched off.")));
		return true;
	}

	/** Seite 1 = die neuesten Nachrichten; innerhalb der Seite alt -> neu (wie im Chat). markiert = Nr., die hervorgehoben wird. */
	private static int zeigen(CommandSourceStack q, String wort, int seite, int proSeite, int markiert) {
		if (aus(q)) return 0;
		int[] sicht = sicht(q);
		int seiten = Math.max(1, (sicht.length + proSeite - 1) / proSeite);
		if (sicht.length == 0) {
			q.sendSuccess(() -> Component.literal(Sprache.t(q, "Im Chat-Verlauf steht noch nichts.", "The chat history is still empty."))
					.withStyle(ChatFormatting.GRAY), false);
			return 1;
		}
		if (seite > seiten) {
			int s = seiten;
			q.sendFailure(Component.literal(Sprache.t(q, "Es gibt nur " + s + " Seiten.", "There are only " + s + " pages.")));
			return 0;
		}
		int bis = sicht.length - (seite - 1) * proSeite;
		int von = Math.max(0, bis - proSeite);
		List<MutableComponent> zeilen = new ArrayList<>();
		zeilen.add(Component.literal(Sprache.t(q, "━━ Chat-Verlauf · Seite " + seite + " von " + seiten + " ━━",
				"━━ Chat history · page " + seite + " of " + seiten + " ━━")).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
		RandomAccessFile[] offen = new RandomAccessFile[1];
		try {
			for (int k = von; k < bis; k++) {
				Eintrag e = holen(sicht[k], offen);
				if (e == null) continue;
				MutableComponent z = zeile(e, q);
				if (sicht[k] == markiert) z = Component.literal("▶ ").withStyle(ChatFormatting.YELLOW).append(z);
				zeilen.add(z);
			}
		} finally {
			zu(offen);
		}
		zeilen.add(navi(q, wort, seite, seiten, proSeite));
		for (MutableComponent z : zeilen) q.sendSuccess(() -> z, false);
		return bis - von;
	}

	/** Seite (bei Standard-Zeilenzahl), auf der die k-te sichtbare Nachricht steht. */
	private static int seiteVon(int k, int sichtbar) {
		return (sichtbar - 1 - k) / standardZeilen() + 1;
	}

	private static int suchen(CommandSourceStack q, String wort, String text, int seite) {
		if (aus(q)) return 0;
		String such = text.trim().toLowerCase(Locale.ROOT);
		if (such.length() < 2) {
			q.sendFailure(Component.literal(Sprache.t(q, "Bitte mindestens 2 Zeichen suchen.", "Please search for at least 2 characters.")));
			return 0;
		}
		int[] sicht = sicht(q);
		// Treffer von neu nach alt (k = Stelle in sicht)
		List<Integer> treffer = new ArrayList<>();
		RandomAccessFile[] offen = new RandomAccessFile[1];
		List<Eintrag> gefunden = new ArrayList<>();
		try {
			for (int k = sicht.length - 1; k >= 0; k--) {
				Eintrag e = holen(sicht[k], offen);
				if (e == null) continue;
				String in = (e.von + " " + e.text + (e.an == null ? "" : " " + String.join(" ", e.an))).toLowerCase(Locale.ROOT);
				if (in.contains(such)) {
					treffer.add(k);
					gefunden.add(e);
				}
			}
		} finally {
			zu(offen);
		}
		if (treffer.isEmpty()) {
			q.sendSuccess(() -> Component.literal(Sprache.t(q, "Nichts gefunden für „" + text.trim() + "“.", "Nothing found for \"" + text.trim() + "\"."))
					.withStyle(ChatFormatting.GRAY), false);
			return 0;
		}
		int seiten = (treffer.size() + TREFFER_PRO_SEITE - 1) / TREFFER_PRO_SEITE;
		if (seite > seiten) {
			q.sendFailure(Component.literal(Sprache.t(q, "Es gibt nur " + seiten + " Seiten mit Treffern.", "There are only " + seiten + " pages of results.")));
			return 0;
		}
		int n = treffer.size(), s = seite, ss = seiten;
		q.sendSuccess(() -> Component.literal(Sprache.t(q, "━━ Suche „" + text.trim() + "“ · " + n + " Treffer · Seite " + s + " von " + ss + " ━━",
				"━━ Search \"" + text.trim() + "\" · " + n + " results · page " + s + " of " + ss + " ━━")).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
		// auf der Seite alt -> neu, wie im Chat
		int von = (seite - 1) * TREFFER_PRO_SEITE, bis = Math.min(treffer.size(), von + TREFFER_PRO_SEITE);
		for (int t = bis - 1; t >= von; t--) {
			int k = treffer.get(t);
			int ziel = seiteVon(k, sicht.length);
			MutableComponent z = zeile(gefunden.get(t), q).append(Component.literal(" "))
					.append(knopf(Sprache.t(q, "[Seite " + ziel + "]", "[page " + ziel + "]"), "/" + wort + " " + ziel,
							Sprache.t(q, "Im Verlauf an dieser Stelle weiterlesen", "Continue reading the history here")));
			q.sendSuccess(() -> z, false);
		}
		MutableComponent nav = Component.empty();
		String suchWort = Sprache.t(q, "suchseite", "searchpage");
		if (seite < seiten) nav.append(knopf(Sprache.t(q, "[« ältere Treffer]", "[« older results]"), "/" + wort + " " + suchWort + " " + (seite + 1) + " " + text.trim(),
				Sprache.t(q, "Seite " + (seite + 1), "page " + (seite + 1)))).append(" ");
		if (seite > 1) nav.append(knopf(Sprache.t(q, "[neuere Treffer »]", "[newer results »]"), "/" + wort + " " + suchWort + " " + (seite - 1) + " " + text.trim(),
				Sprache.t(q, "Seite " + (seite - 1), "page " + (seite - 1))));
		if (seiten > 1) q.sendSuccess(() -> nav, false);
		return n;
	}

	private static final Pattern DATUM = Pattern.compile("^(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})?(?:\\s+(\\d{1,2}):(\\d{2}))?$");
	private static final Pattern NUR_UHR = Pattern.compile("^(\\d{1,2}):(\\d{2})$");

	/** Zeitpunkt aus "03.12.", "03.12.2026", "03.12. 18:30" oder "18:30" (heute); null = nicht erkannt. */
	static Long zeitpunkt(String wann, long jetzt) {
		String w = wann.trim();
		ZonedDateTime nun = Instant.ofEpochMilli(jetzt).atZone(ZONE);
		try {
			Matcher m = DATUM.matcher(w);
			if (m.matches()) {
				int jahr = m.group(3) != null ? Integer.parseInt(m.group(3)) : nun.getYear();
				LocalDate tag = LocalDate.of(jahr, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
				LocalTime uhr = m.group(4) != null ? LocalTime.of(Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5))) : LocalTime.MIDNIGHT;
				ZonedDateTime z = LocalDateTime.of(tag, uhr).atZone(ZONE);
				if (m.group(3) == null && z.isAfter(nun)) z = z.minusYears(1);   // "28.12." im Januar = letztes Jahr
				return z.toInstant().toEpochMilli();
			}
			m = NUR_UHR.matcher(w);
			if (m.matches()) {
				return nun.toLocalDate().atTime(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))).atZone(ZONE).toInstant().toEpochMilli();
			}
		} catch (Exception e) {
			return null;
		}
		return null;
	}

	private static int datum(CommandSourceStack q, String wort, String wann) {
		if (aus(q)) return 0;
		Long ziel = zeitpunkt(wann, System.currentTimeMillis());
		if (ziel == null) {
			q.sendFailure(Component.literal(Sprache.t(q, "Datum nicht erkannt. Beispiele: /" + wort + " datum 03.12.  ·  03.12. 18:30  ·  18:30",
					"Date not recognised. Examples: /" + wort + " date 03.12.  ·  03.12. 18:30  ·  18:30")));
			return 0;
		}
		int[] sicht = sicht(q);
		// erste sichtbare Nachricht ab diesem Zeitpunkt (Zeiten steigen mit der Nummer)
		int k = -1;
		for (int j = 0; j < sicht.length; j++) if (zeiten[sicht[j]] >= ziel) {
			k = j;
			break;
		}
		String wannText = TAG.format(Instant.ofEpochMilli(ziel));
		if (k < 0) {
			q.sendSuccess(() -> Component.literal(Sprache.t(q, "Ab " + wannText + " steht nichts mehr im Chat-Verlauf.",
					"There is nothing in the chat history from " + wannText + " on.")).withStyle(ChatFormatting.GRAY), false);
			return 0;
		}
		int seite = seiteVon(k, sicht.length);
		int erste = sicht[k];
		q.sendSuccess(() -> Component.literal(Sprache.t(q, "Ab " + wannText + " (▶ = erste Nachricht ab dann):",
				"From " + wannText + " (▶ = first message from then):")).withStyle(ChatFormatting.GRAY), false);
		return zeigen(q, wort, seite, standardZeilen(), erste);
	}

	// ---------------- Anzeige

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
		String extra = proSeite == standardZeilen() ? "" : " " + proSeite;
		MutableComponent n = Component.empty();
		if (seite < seiten) n.append(knopf(Sprache.t(q, "[« älter]", "[« older]"), "/" + wort + " " + (seite + 1) + extra,
				Sprache.t(q, "Seite " + (seite + 1), "page " + (seite + 1)))).append(" ");
		else n.append(Component.literal(Sprache.t(q, "[« älter] ", "[« older] ")).withStyle(ChatFormatting.DARK_GRAY));
		if (seite > 1) n.append(knopf(Sprache.t(q, "[neuer »]", "[newer »]"), "/" + wort + " " + (seite - 1) + extra,
				Sprache.t(q, "Seite " + (seite - 1), "page " + (seite - 1)))).append(" ");
		else n.append(Component.literal(Sprache.t(q, "[neuer »] ", "[newer »] ")).withStyle(ChatFormatting.DARK_GRAY));
		if (seite < seiten) n.append(knopf(Sprache.t(q, "[Anfang]", "[start]"), "/" + wort + " " + seiten + extra,
				Sprache.t(q, "die ältesten Nachrichten", "the oldest messages")));
		n.append(Component.literal(Sprache.t(q, "  (/" + wort + " suche <Text> · datum <TT.MM.>)", "  (/" + wort + " search <text> · date <DD.MM.>)"))
				.withStyle(ChatFormatting.DARK_GRAY));
		return n;
	}

	// ---------------- Selbsttest

	static int anzahl() {
		return anzahl;
	}

	static int imSpeicher() {
		return NEUESTE.size();
	}

	/** Neu einlesen wie nach einem Neustart. */
	static void neuLaden(MinecraftServer s) {
		laden(s);
	}

	/** Fuer den Selbsttest: n Nachrichten mit erfundener Zeit (ab "start", Abstand in Minuten) direkt in die Datei. */
	static void testNachrichten(int n, long start, int abstandMin, String vorsilbe) {
		for (int i = 0; i < n; i++) {
			Eintrag e = new Eintrag();
			e.zeit = start + (long) i * abstandMin * 60_000L;
			e.art = "chat";
			e.von = "Archiv";
			e.vonId = "";
			e.text = vorsilbe + i;
			byte[] json = GSON.toJson(e).getBytes(StandardCharsets.UTF_8);
			try (OutputStream o = Files.newOutputStream(datei, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
				o.write(json);
				o.write('\n');
			} catch (Exception ex) {
				return;
			}
			indexDazu(dateiLaenge, json.length, e);
			dateiLaenge += json.length + 1;
			NEUESTE.add(e);
			kuerzen();
		}
	}
}
