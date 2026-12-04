package de.fischteich.schutz;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.storage.LevelResource;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * N1 Umfragen (Owner 01.12./04.12.): jeder Spieler darf eine Umfrage starten.
 *   /umfrage neu [Dauer] [anonym] [mehrfach] Frage? | Antwort 1 | Antwort 2 ...     (EN /poll new ... anonymous multi)
 *   Dauer: Standard 30 Min., hoechstens 72 Std. (mehr wird gekuerzt). Formate: 20:30 (bis dann), 05.12. 20:30, 45 (Minuten),
 *   90m, 2h, 1h30m, 3d. Ohne Antworten: Ja | Nein.
 *   /abstimmen <Nr> <Antwort> (/vote) - Stimme aendern erlaubt; nochmal dieselbe = zuruecknehmen; bei "mehrfach" an/aus.
 *   /umfrage = offene Umfragen, /umfrage <Nr> = Stand, /umfrage ende <Nr> = jetzt beenden (mit Ergebnis),
 *   /umfrage abbrechen <Nr> = ohne Ergebnis. Beenden/Abbrechen: wer sie gestartet hat, oder Team (fischteich.umfrage.team).
 * Gespeichert in der Welt: fischteich-umfragen.json (ueberlebt Neustarts).
 */
public final class Umfrage {
	static final class Poll {
		int nr;
		String frage;
		List<String> antworten = new ArrayList<>();
		String von;
		String vonId;
		long start;
		long ende;
		boolean anonym;
		boolean mehrfach;
		/** Spieler-UUID -> gewaehlte Antworten (0-basiert). */
		Map<String, List<Integer>> stimmen = new LinkedHashMap<>();
		/** Spieler-UUID -> Name (fuer offene Umfragen). */
		Map<String, String> namen = new LinkedHashMap<>();
	}

	static final class Speicher {
		int naechste = 1;
		List<Poll> offen = new ArrayList<>();
		/** Die letzten beendeten Umfragen (zum Nachschauen mit /umfrage <Nr>). */
		List<Poll> fertig = new ArrayList<>();
	}

	static final long MINUTE = 60_000L;
	static final long STANDARD = 30 * MINUTE;
	static final long HOECHSTENS = 72 * 60 * MINUTE;
	private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
	private static final DateTimeFormatter UHR = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter TAG_UHR = DateTimeFormatter.ofPattern("dd.MM. HH:mm");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int MAX_ANTWORTEN = 9;
	private static final int FERTIG_BEHALTEN = 20;

	private static Speicher speicher = new Speicher();
	private static Path datei;
	private static MinecraftServer server;
	private static int ticks;

	private Umfrage() {}

	// ---------------- Befehle

	static void befehle(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"umfrage", "poll"}) {
			boolean de = wort.equals("umfrage");
			d.register(Commands.literal(wort)
					.executes(ctx -> liste(ctx.getSource()))
					.then(Commands.literal(de ? "neu" : "new").then(Commands.argument("text", StringArgumentType.greedyString())
							.executes(ctx -> neu(ctx.getSource(), StringArgumentType.getString(ctx, "text")))))
					.then(Commands.literal(de ? "ende" : "end").then(Commands.argument("nr", IntegerArgumentType.integer(1))
							.executes(ctx -> beenden(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "nr"), true))))
					.then(Commands.literal(de ? "abbrechen" : "cancel").then(Commands.argument("nr", IntegerArgumentType.integer(1))
							.executes(ctx -> beenden(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "nr"), false))))
					.then(Commands.literal(de ? "hilfe" : "help").executes(ctx -> hilfe(ctx.getSource())))
					.then(Commands.argument("nr", IntegerArgumentType.integer(1))
							.executes(ctx -> zeigen(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "nr")))));
		}
		for (String wort : new String[]{"abstimmen", "vote"}) {
			d.register(Commands.literal(wort).then(Commands.argument("nr", IntegerArgumentType.integer(1))
					.then(Commands.argument("antwort", IntegerArgumentType.integer(1, MAX_ANTWORTEN))
							.executes(ctx -> abstimmen(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "nr"),
									IntegerArgumentType.getInteger(ctx, "antwort"))))));
		}
	}

	private static int hilfe(CommandSourceStack q) {
		for (String z : Sprache.t(q,
				"━━ Umfragen ━━\n"
						+ "/umfrage neu Frage? | Antwort 1 | Antwort 2   (läuft 30 Min.)\n"
						+ "/umfrage neu 20:30 Frage? | A | B   (bis 20:30) · auch 45, 90m, 2h, 1h30m, 3d, 05.12. 18:00 (höchstens 72 Std.)\n"
						+ "Vor die Frage auch: anonym (keiner sieht, wer was gewählt hat) · mehrfach (mehrere Antworten)\n"
						+ "Ohne Antworten: Ja | Nein. Abstimmen: auf die Antwort klicken. Stimme ändern geht.\n"
						+ "/umfrage = offene Umfragen · /umfrage <Nr> = Stand · /umfrage ende <Nr> · /umfrage abbrechen <Nr>",
				"━━ Polls ━━\n"
						+ "/poll new Question? | Answer 1 | Answer 2   (runs 30 min)\n"
						+ "/poll new 20:30 Question? | A | B   (until 20:30) · also 45, 90m, 2h, 1h30m, 3d, 05.12. 18:00 (max 72 h)\n"
						+ "Before the question also: anonymous (nobody sees who voted what) · multi (several answers)\n"
						+ "No answers given: Yes | No. Vote: click an answer. You can change your vote.\n"
						+ "/poll = open polls · /poll <no> = status · /poll end <no> · /poll cancel <no>").split("\n")) {
			q.sendSuccess(() -> Component.literal(z).withStyle(z.startsWith("━") ? ChatFormatting.AQUA : ChatFormatting.GRAY), false);
		}
		return 1;
	}

	/** Ergebnis des Zerlegens von "/umfrage neu ...". */
	record Plan(long ende, boolean gekuerzt, boolean anonym, boolean mehrfach, String frage, List<String> antworten, String fehlerDe, String fehlerEn) {}

	private static final Pattern DAUER = Pattern.compile("(?i)^(?:(\\d+)(?:d|t))?(?:(\\d+)(?:h|std))?(?:(\\d+)(m|min)?)?$");
	private static final Pattern NUR_ZAHL = Pattern.compile("^\\d{1,5}$");
	private static final Pattern UHRZEIT = Pattern.compile("^(\\d{1,2}):(\\d{2})$");
	private static final Pattern DATUM = Pattern.compile("^(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})?$");

	/** Zerlegt den Text nach "/umfrage neu" (oeffentlich fuer den Selbsttest). */
	static Plan zerlegen(String text, long jetzt, boolean englisch) {
		String[] teile = text.trim().split("\\s+");
		Long ende = null;
		boolean anonym = false, mehrfach = false;
		int i = 0;
		ZonedDateTime nun = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(jetzt), ZONE);
		for (; i < teile.length; i++) {
			String t = teile[i];
			String k = t.toLowerCase(Locale.ROOT);
			if (k.equals("anonym") || k.equals("anonymous")) { anonym = true; continue; }
			if (k.equals("mehrfach") || k.equals("multi") || k.equals("multiple")) { mehrfach = true; continue; }
			if (ende != null) break;  // nur eine Zeitangabe
			Matcher m;
			if (NUR_ZAHL.matcher(t).matches()) { ende = jetzt + Long.parseLong(t) * MINUTE; continue; }
			if ((m = UHRZEIT.matcher(t)).matches()) {
				LocalTime uhr = uhrzeit(m);
				if (uhr == null) break;
				ZonedDateTime z = nun.with(uhr).withSecond(0).withNano(0);
				if (!z.isAfter(nun)) z = z.plusDays(1);
				ende = z.toInstant().toEpochMilli();
				continue;
			}
			if ((m = DATUM.matcher(t)).matches()) {
				try {
					int jahr = m.group(3) != null ? Integer.parseInt(m.group(3)) : nun.getYear();
					LocalDate tag = LocalDate.of(jahr, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
					LocalTime uhr = LocalTime.of(23, 59);
					if (i + 1 < teile.length) {
						Matcher mu = UHRZEIT.matcher(teile[i + 1]);
						if (mu.matches() && uhrzeit(mu) != null) { uhr = uhrzeit(mu); i++; }
					}
					ZonedDateTime z = LocalDateTime.of(tag, uhr).atZone(ZONE);
					if (m.group(3) == null && !z.isAfter(nun)) z = z.plusYears(1);  // 02.01. im Dezember = naechstes Jahr
					if (!z.isAfter(nun)) return fehler("Dieser Zeitpunkt ist schon vorbei.", "That time has already passed.");
					ende = z.toInstant().toEpochMilli();
					continue;
				} catch (Exception e) {
					return fehler("Datum nicht erkannt: " + t, "Date not recognised: " + t);
				}
			}
			// "1h30" = 1 Std. 30 Min.; Minuten ohne Einheit nur nach Stunden (sonst waere "3d2" unklar)
			if (!t.isEmpty() && (m = DAUER.matcher(t)).matches() && (m.group(1) != null || m.group(2) != null || m.group(3) != null)
					&& (m.group(3) == null || m.group(4) != null || m.group(2) != null)) {
				long dauer = 0;
				if (m.group(1) != null) dauer += Long.parseLong(m.group(1)) * 24 * 60 * MINUTE;
				if (m.group(2) != null) dauer += Long.parseLong(m.group(2)) * 60 * MINUTE;
				if (m.group(3) != null) dauer += Long.parseLong(m.group(3)) * MINUTE;
				ende = jetzt + dauer;
				continue;
			}
			break;
		}
		StringBuilder rest = new StringBuilder();
		for (int j = i; j < teile.length; j++) rest.append(j > i ? " " : "").append(teile[j]);
		String[] stuecke = rest.toString().split("\\|");
		String frage = stuecke.length > 0 ? stuecke[0].trim() : "";
		if (frage.isEmpty()) return fehler("Es fehlt die Frage. Beispiel: /umfrage neu Grillen wir heute? | Ja | Nein",
				"The question is missing. Example: /poll new BBQ today? | Yes | No");
		if (frage.length() > 150) return fehler("Die Frage ist zu lang (höchstens 150 Zeichen).", "The question is too long (max 150 characters).");
		List<String> antworten = new ArrayList<>();
		for (int j = 1; j < stuecke.length; j++) {
			String a = stuecke[j].trim();
			if (a.isEmpty()) continue;
			if (a.length() > 40) return fehler("Eine Antwort ist zu lang (höchstens 40 Zeichen).", "An answer is too long (max 40 characters).");
			antworten.add(a);
		}
		if (antworten.isEmpty()) antworten = englisch ? List.of("Yes", "No") : List.of("Ja", "Nein");
		if (antworten.size() == 1) return fehler("Bitte mindestens 2 Antworten, getrennt mit |", "Please give at least 2 answers, separated by |");
		if (antworten.size() > MAX_ANTWORTEN) return fehler("Höchstens " + MAX_ANTWORTEN + " Antworten.", "At most " + MAX_ANTWORTEN + " answers.");
		long e = ende == null ? jetzt + STANDARD : ende;
		boolean gekuerzt = false;
		if (e - jetzt > HOECHSTENS) { e = jetzt + HOECHSTENS; gekuerzt = true; }
		if (e - jetzt < MINUTE) e = jetzt + MINUTE;
		return new Plan(e, gekuerzt, anonym, mehrfach, frage, antworten, null, null);
	}

	private static LocalTime uhrzeit(Matcher m) {
		int h = Integer.parseInt(m.group(1)), min = Integer.parseInt(m.group(2));
		return h <= 23 && min <= 59 ? LocalTime.of(h, min) : null;
	}

	private static Plan fehler(String de, String en) {
		return new Plan(0, false, false, false, null, null, de, en);
	}

	private static int neu(CommandSourceStack q, String text) {
		if (!an()) return aus(q);
		long jetzt = System.currentTimeMillis();
		Plan plan = zerlegen(text, jetzt, Sprache.englisch(q));
		if (plan.fehlerDe() != null) {
			q.sendFailure(Component.literal(Sprache.t(q, plan.fehlerDe(), plan.fehlerEn())));
			return 0;
		}
		ServerPlayer p = q.getPlayer();
		String vonId = p == null ? "" : p.getUUID().toString();
		if (p != null && !team(q)) {
			long eigene = speicher.offen.stream().filter(x -> x.vonId.equals(vonId)).count();
			int max = Waechter.einstellungen.umfrageMaxProSpieler;
			if (eigene >= max) {
				q.sendFailure(Component.literal(Sprache.t(q, "Du hast schon " + eigene + " offene Umfrage(n) – höchstens " + max + ". Beende erst eine (/umfrage ende <Nr>).",
						"You already have " + eigene + " open poll(s) – max " + max + ". End one first (/poll end <no>).")));
				return 0;
			}
		}
		if (speicher.offen.size() >= 10) {
			q.sendFailure(Component.literal(Sprache.t(q, "Es laufen schon 10 Umfragen – bitte warten.", "There are already 10 polls running – please wait.")));
			return 0;
		}
		Poll u = new Poll();
		u.nr = speicher.naechste++;
		u.frage = plan.frage();
		u.antworten = new ArrayList<>(plan.antworten());
		u.von = q.getTextName();
		u.vonId = vonId;
		u.start = jetzt;
		u.ende = plan.ende();
		u.anonym = plan.anonym();
		u.mehrfach = plan.mehrfach();
		speicher.offen.add(u);
		speichern();
		if (plan.gekuerzt()) q.sendSuccess(() -> Component.literal(Sprache.t(q, "Hinweis: höchstens 72 Stunden – auf 72 Std. gekürzt.",
				"Note: max 72 hours – shortened to 72 h.")).withStyle(ChatFormatting.YELLOW), false);
		ankuendigen(u);
		ChatVerlauf.durchsage(u.von, "📊 Umfrage/Poll #" + u.nr + ": " + u.frage + " (" + String.join(" / ", u.antworten) + ")");
		Schutz.LOG.info("Umfrage #{} von {}: {} {} bis {}{}{}", u.nr, u.von, u.frage, u.antworten, zeit(u.ende, false),
				u.anonym ? " anonym" : "", u.mehrfach ? " mehrfach" : "");
		return 1;
	}

	private static int abstimmen(CommandSourceStack q, int nr, int antwort) {
		if (!an()) return aus(q);
		ServerPlayer p = q.getPlayer();
		if (p == null) {
			q.sendFailure(Component.literal(Sprache.t(q, "Nur Spieler können abstimmen.", "Only players can vote.")));
			return 0;
		}
		Poll u = offen(nr);
		if (u == null) {
			q.sendFailure(Component.literal(Sprache.t(q, "Umfrage #" + nr + " läuft nicht (mehr).", "Poll #" + nr + " is not running (any more).")));
			return 0;
		}
		if (antwort > u.antworten.size()) {
			q.sendFailure(Component.literal(Sprache.t(q, "Diese Umfrage hat nur " + u.antworten.size() + " Antworten.",
					"This poll only has " + u.antworten.size() + " answers.")));
			return 0;
		}
		String id = p.getUUID().toString();
		int a = antwort - 1;
		List<Integer> meine = new ArrayList<>(u.stimmen.getOrDefault(id, List.of()));
		String meldungDe, meldungEn;
		if (meine.contains(a)) {
			meine.remove(Integer.valueOf(a));
			meldungDe = "Stimme für „" + u.antworten.get(a) + "“ zurückgenommen.";
			meldungEn = "Vote for \"" + u.antworten.get(a) + "\" taken back.";
		} else {
			if (!u.mehrfach) meine.clear();
			meine.add(a);
			meine.sort(null);
			meldungDe = "✔ Deine Stimme: " + auswahl(u, meine);
			meldungEn = "✔ Your vote: " + auswahl(u, meine);
		}
		if (meine.isEmpty()) {
			u.stimmen.remove(id);
			u.namen.remove(id);
		} else {
			u.stimmen.put(id, meine);
			u.namen.put(id, p.getName().getString());
		}
		speichern();
		String de = meldungDe, en = meldungEn;
		q.sendSuccess(() -> Component.literal(Sprache.t(q, de, en)).withStyle(ChatFormatting.GREEN), false);
		zeigen(q, nr);
		return 1;
	}

	private static String auswahl(Poll u, List<Integer> meine) {
		List<String> t = new ArrayList<>();
		for (int i : meine) t.add(u.antworten.get(i));
		return String.join(", ", t);
	}

	private static int beenden(CommandSourceStack q, int nr, boolean mitErgebnis) {
		if (!an()) return aus(q);
		Poll u = offen(nr);
		if (u == null) {
			q.sendFailure(Component.literal(Sprache.t(q, "Umfrage #" + nr + " läuft nicht (mehr).", "Poll #" + nr + " is not running (any more).")));
			return 0;
		}
		ServerPlayer p = q.getPlayer();
		boolean eigene = p == null || u.vonId.equals(p.getUUID().toString());
		if (!eigene && !team(q)) {
			q.sendFailure(Component.literal(Sprache.t(q, "Nur " + u.von + " (oder das Team) kann diese Umfrage beenden.",
					"Only " + u.von + " (or the team) can end this poll.")));
			return 0;
		}
		Schutz.LOG.info("Umfrage #{} {} von {}", u.nr, mitErgebnis ? "beendet" : "abgebrochen", q.getTextName());
		abschliessen(u, mitErgebnis, q.getTextName());
		return 1;
	}

	private static int liste(CommandSourceStack q) {
		if (!an()) return aus(q);
		if (speicher.offen.isEmpty()) {
			q.sendSuccess(() -> Component.literal(Sprache.t(q, "Gerade läuft keine Umfrage. Neue: /umfrage neu Frage? | A | B  ·  Hilfe: /umfrage hilfe",
					"No poll running right now. New: /poll new Question? | A | B  ·  Help: /poll help")).withStyle(ChatFormatting.GRAY), false);
			return 1;
		}
		q.sendSuccess(() -> Component.literal(Sprache.t(q, "━━ Offene Umfragen ━━", "━━ Open polls ━━")).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
		for (Poll u : speicher.offen) {
			MutableComponent z = Component.literal("#" + u.nr + " ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal(u.frage).withStyle(ChatFormatting.WHITE))
					.append(Component.literal(" · " + Sprache.t(q, "bis ", "until ") + zeit(u.ende, Sprache.englisch(q)) + " ").withStyle(ChatFormatting.GRAY))
					.append(knopf(Sprache.t(q, "[ansehen]", "[view]"), "/" + Sprache.t(q, "umfrage", "poll") + " " + u.nr,
							Sprache.t(q, "Umfrage ansehen und abstimmen", "View poll and vote")));
			q.sendSuccess(() -> z, false);
		}
		return 1;
	}

	/** Stand einer Umfrage (offen: mit Knoepfen zum Abstimmen). */
	private static int zeigen(CommandSourceStack q, int nr) {
		if (!an()) return aus(q);
		Poll u = offen(nr);
		boolean laeuft = u != null;
		if (u == null) u = speicher.fertig.stream().filter(x -> x.nr == nr).findFirst().orElse(null);
		if (u == null) {
			q.sendFailure(Component.literal(Sprache.t(q, "Umfrage #" + nr + " gibt es nicht.", "Poll #" + nr + " does not exist.")));
			return 0;
		}
		Poll v = u;
		ServerPlayer p = q.getPlayer();
		List<Integer> meine = p == null ? List.of() : u.stimmen.getOrDefault(p.getUUID().toString(), List.of());
		for (MutableComponent z : block(v, laeuft, meine, w -> Sprache.t(q, w[0], w[1]), Sprache.englisch(q))) q.sendSuccess(() -> z, false);
		return 1;
	}

	// ---------------- Anzeige

	/** Kopf, Antwortzeilen (mit Balken), Fusszeile - in der Sprache des Empfaengers. */
	private static List<MutableComponent> block(Poll u, boolean laeuft, List<Integer> meine, Function<String[], String> t, boolean en) {
		List<MutableComponent> zeilen = new ArrayList<>();
		zeilen.add(Component.literal("📊 " + t.apply(new String[]{"Umfrage", "Poll"}) + " #" + u.nr + " · " + u.von + ": ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
				.append(Component.literal(u.frage).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
		int[] zahl = zaehlen(u);
		int waehler = u.stimmen.size();
		int summe = 0;
		for (int z : zahl) summe += z;
		for (int i = 0; i < u.antworten.size(); i++) {
			int prozent = summe == 0 ? 0 : Math.round(100f * zahl[i] / summe);
			boolean mein = meine.contains(i);
			MutableComponent zeile = Component.literal(" ");
			String nrText = "[" + (i + 1) + "] " + u.antworten.get(i);
			if (laeuft) {
				zeile.append(knopf(nrText, "/" + t.apply(new String[]{"abstimmen", "vote"}) + " " + u.nr + " " + (i + 1),
						mein ? t.apply(new String[]{"Nochmal klicken = Stimme zurücknehmen", "Click again = take back your vote"})
								: t.apply(new String[]{"Klicken = dafür stimmen", "Click = vote for this"})));
			} else {
				zeile.append(Component.literal(nrText).withStyle(ChatFormatting.WHITE));
			}
			if (mein) zeile.append(Component.literal(" ✔").withStyle(ChatFormatting.GREEN));
			MutableComponent balken = Component.literal("  " + balken(prozent) + " " + zahl[i] + " (" + prozent + " %)").withStyle(ChatFormatting.GRAY);
			if (!u.anonym && zahl[i] > 0) {
				List<String> wer = new ArrayList<>();
				for (var e : u.stimmen.entrySet()) if (e.getValue().contains(i)) wer.add(u.namen.getOrDefault(e.getKey(), "?"));
				balken.withStyle(s -> s.withHoverEvent(new HoverEvent.ShowText(Component.literal(String.join(", ", wer)))));
			}
			zeile.append(balken);
			zeilen.add(zeile);
		}
		List<String> info = new ArrayList<>();
		if (laeuft) info.add(t.apply(new String[]{"bis ", "until "}) + zeit(u.ende, en) + " (" + t.apply(new String[]{"noch ", ""}) + rest(u.ende - System.currentTimeMillis(), en)
				+ t.apply(new String[]{"", " left"}) + ")");
		else info.add(t.apply(new String[]{"beendet", "ended"}));
		info.add(waehler + " " + t.apply(waehler == 1 ? new String[]{"Stimme", "vote"} : new String[]{"Stimmen", "votes"}));
		if (u.anonym) info.add(t.apply(new String[]{"anonym", "anonymous"}));
		if (u.mehrfach) info.add(t.apply(new String[]{"mehrere Antworten möglich", "several answers allowed"}));
		if (!u.anonym && laeuft) info.add(t.apply(new String[]{"Maus auf die Zahl = wer", "hover a number = who"}));
		zeilen.add(Component.literal(" " + String.join(" · ", info)).withStyle(ChatFormatting.DARK_GRAY));
		return zeilen;
	}

	private static int[] zaehlen(Poll u) {
		int[] zahl = new int[u.antworten.size()];
		for (List<Integer> l : u.stimmen.values()) for (int i : l) if (i >= 0 && i < zahl.length) zahl[i]++;
		return zahl;
	}

	private static String balken(int prozent) {
		int voll = Math.round(prozent / 10f);
		return "█".repeat(voll) + "░".repeat(10 - voll);
	}

	private static MutableComponent knopf(String text, String befehl, String hover) {
		return Component.literal(text).withStyle(s -> s.withColor(ChatFormatting.YELLOW)
				.withClickEvent(new ClickEvent.RunCommand(befehl))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	/** "20:30" (heute), sonst "05.12. 20:30". */
	static String zeit(long ms, boolean en) {
		ZonedDateTime z = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), ZONE);
		ZonedDateTime nun = ZonedDateTime.now(ZONE);
		return z.toLocalDate().equals(nun.toLocalDate()) ? z.format(UHR) : z.format(TAG_UHR);
	}

	static String rest(long ms, boolean en) {
		long min = Math.max(0, (ms + MINUTE - 1) / MINUTE);
		long h = min / 60, m = min % 60;
		if (h == 0) return m + (en ? " min" : " Min.");
		if (m == 0) return h + (en ? " h" : " Std.");
		return h + (en ? " h " : " Std. ") + m + (en ? " min" : " Min.");
	}

	private static void ankuendigen(Poll u) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			for (MutableComponent z : block(u, true, List.of(), w -> Sprache.t(p, w[0], w[1]), Sprache.englisch(p))) p.sendSystemMessage(z);
			p.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_BELL, SoundSource.MASTER,
					p.getX(), p.getY(), p.getZ(), 0.6f, 1.5f, p.getRandom().nextLong()));
		}
	}

	private static void abschliessen(Poll u, boolean mitErgebnis, String durch) {
		speicher.offen.remove(u);
		if (mitErgebnis) {
			speicher.fertig.add(u);
			while (speicher.fertig.size() > FERTIG_BEHALTEN) speicher.fertig.remove(0);
		}
		speichern();
		int[] zahl = zaehlen(u);
		int best = 0;
		for (int z : zahl) best = Math.max(best, z);
		List<String> sieger = new ArrayList<>();
		if (best > 0) for (int i = 0; i < zahl.length; i++) if (zahl[i] == best) sieger.add(u.antworten.get(i));
		if (server == null) return;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (!mitErgebnis) {
				p.sendSystemMessage(Component.literal(Sprache.t(p, "📊 Umfrage #" + u.nr + " („" + u.frage + "“) wurde abgebrochen.",
						"📊 Poll #" + u.nr + " (\"" + u.frage + "\") was cancelled.")).withStyle(ChatFormatting.GRAY));
				continue;
			}
			p.sendSystemMessage(Component.literal(Sprache.t(p, "📊 Ergebnis – Umfrage #" + u.nr, "📊 Result – poll #" + u.nr)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			for (MutableComponent z : block(u, false, List.of(), w -> Sprache.t(p, w[0], w[1]), Sprache.englisch(p))) p.sendSystemMessage(z);
			String text;
			if (sieger.isEmpty()) text = Sprache.t(p, "Keine Stimmen abgegeben.", "No votes were cast.");
			else if (sieger.size() == 1) text = Sprache.t(p, "Gewonnen: " + sieger.get(0) + " (" + best + ")", "Winner: " + sieger.get(0) + " (" + best + ")");
			else text = Sprache.t(p, "Gleichstand: " + String.join(", ", sieger) + " (je " + best + ")", "Tie: " + String.join(", ", sieger) + " (" + best + " each)");
			p.sendSystemMessage(Component.literal(" " + text).withStyle(ChatFormatting.GOLD));
		}
		if (mitErgebnis) ChatVerlauf.durchsage(u.von, "📊 Ergebnis/Result #" + u.nr + " " + u.frage + ": "
				+ (sieger.isEmpty() ? "–" : String.join(", ", sieger) + " (" + best + ")"));
		Schutz.LOG.info("Umfrage #{} Ergebnis: {} {}", u.nr, java.util.Arrays.toString(zahl), sieger);
	}

	// ---------------- Hilfen

	private static Poll offen(int nr) {
		for (Poll u : speicher.offen) if (u.nr == nr) return u;
		return null;
	}

	private static boolean team(CommandSourceStack q) {
		return Permissions.check(q, "fischteich.umfrage.team", 2);
	}

	private static boolean an() {
		return Waechter.einstellungen == null || Waechter.einstellungen.umfragen;
	}

	private static int aus(CommandSourceStack q) {
		q.sendFailure(Component.literal(Sprache.t(q, "Umfragen sind abgeschaltet.", "Polls are switched off.")));
		return 0;
	}

	// ---------------- Start, Ablauf, Beitreten, Speichern

	public static void registrieren() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			laden(s);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> server = null);
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (++ticks % 20 != 0 || speicher.offen.isEmpty()) return;
			long jetzt = System.currentTimeMillis();
			for (Poll u : new ArrayList<>(speicher.offen)) if (u.ende <= jetzt) abschliessen(u, true, "Zeit");
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> s.execute(() -> {
			if (!an() || speicher.offen.isEmpty()) return;
			ServerPlayer p = handler.getPlayer();
			p.sendSystemMessage(Component.literal(Sprache.t(p, "📊 Offene Umfragen:", "📊 Open polls:")).withStyle(ChatFormatting.AQUA));
			int n = 0;
			for (Poll u : speicher.offen) {
				if (++n > 3) {
					int mehr = speicher.offen.size() - 3;
					p.sendSystemMessage(Component.literal(Sprache.t(p, " … und " + mehr + " weitere: /umfrage", " … and " + mehr + " more: /poll"))
							.withStyle(ChatFormatting.GRAY));
					break;
				}
				p.sendSystemMessage(Component.literal(" #" + u.nr + " " + u.frage + " ").withStyle(ChatFormatting.WHITE)
						.append(knopf(Sprache.t(p, "[abstimmen]", "[vote]"), "/" + Sprache.t(p, "umfrage", "poll") + " " + u.nr,
								Sprache.t(p, "Umfrage ansehen und abstimmen", "View poll and vote"))));
			}
		}));
	}

	private static void laden(MinecraftServer s) {
		datei = s.getWorldPath(LevelResource.ROOT).resolve("fischteich-umfragen.json");
		speicher = new Speicher();
		try {
			if (Files.exists(datei)) {
				try (Reader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
					Speicher g = GSON.fromJson(r, Speicher.class);
					if (g != null) speicher = g;
				}
			}
		} catch (Exception e) {
			Schutz.LOG.error("Umfragen konnten nicht gelesen werden: {}", e.toString());
		}
		if (speicher.offen == null) speicher.offen = new ArrayList<>();
		if (speicher.fertig == null) speicher.fertig = new ArrayList<>();
		for (Poll u : speicher.offen) {
			if (u.stimmen == null) u.stimmen = new LinkedHashMap<>();
			if (u.namen == null) u.namen = new LinkedHashMap<>();
		}
		if (!speicher.offen.isEmpty()) Schutz.LOG.info("Umfragen geladen: {} offen", speicher.offen.size());
	}

	private static void speichern() {
		if (datei == null) return;
		try {
			Path tmp = datei.resolveSibling(datei.getFileName() + ".tmp");
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(speicher, w);
			}
			Files.move(tmp, datei, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			Schutz.LOG.error("Umfragen konnten nicht gespeichert werden: {}", e.toString());
		}
	}

	/** Fuer den Selbsttest: Umfrage sofort ablaufen lassen. */
	static String ablaufen(int nr) {
		Poll u = offen(nr);
		if (u == null) return "keine offene Umfrage " + nr;
		u.ende = System.currentTimeMillis() - 1;
		return "Umfrage " + nr + " laeuft ab";
	}

	/** Fuer den Selbsttest: Datei neu einlesen (wie nach einem Neustart). */
	static String neuLaden() {
		if (server == null) return "kein Server";
		laden(server);
		return speicher.offen.size() + " offen, " + speicher.fertig.size() + " fertig, naechste " + speicher.naechste;
	}

	/** Fuer den Selbsttest: alle Umfragen loeschen (frischer Stand je Fall). */
	static void leeren() {
		speicher = new Speicher();
		speichern();
	}
}
