package de.fischteich.statistik;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * /stats [Spieler]  - die ganze Statistik mit Platz in jeder Kategorie
 * /top [Statistik]  - Top 10, mit ◀ ▶ zum Durchblaettern
 * Liest die Werte aus den Scoreboards des Fischteich-Datapacks (auch von Spielern, die gerade offline sind).
 */
public class Statistik implements ModInitializer {
	static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("fischteich-statistik");
	static final boolean SELBSTTEST = Boolean.getBoolean("fischteich.statistik.selbsttest");

	/** Kurzname fuer /top, Objective im Datapack, Art der Anzeige. */
	private record Stat(String id, String objective, boolean stunden, boolean wenigerBesser) {
		Stat(String id, String objective, boolean stunden) {
			this(id, objective, stunden, false);
		}
	}

	private static final List<Stat> STATS = List.of(
			new Stat("spielzeit", "spielzeit", true),
			new Stat("tode", "tode", false, true),   // weniger Tode = besser
			new Stat("kills", "kills", false),
			new Stat("abgebaut", "st_abgebaut", false),
			new Stat("platziert", "st_platziert", false),
			new Stat("diamanten", "st_diamanten", false),
			new Stat("km", "st_km", false),
			new Stat("elytra", "st_flugkm", false),
			new Stat("fische", "st_fische", false),
			new Stat("creeper", "st_creeper", false),
			new Stat("pvp", "st_spielerkills", false),
			new Stat("handel", "st_handel", false),
			new Stat("spruenge", "st_spruenge", false),
			new Stat("tiere", "st_zuechten", false),
			new Stat("schaden", "st_schaden", false),
			new Stat("schrott", "st_debris", false),
			new Stat("verzaubert", "st_verzaubert", false),
			new Stat("schlafen", "st_schlafen", false),
			new Stat("kuchen", "st_kuchen", false),
			new Stat("glaube", Glaube.OBJ, false));   // Kistentum gegen J-Hopper: eigene Anzeige (Glaube.java)

	private static final int TOP = 10;

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register((d, r, u) -> registrieren(d));
		Seitenleiste.registrieren();
		Glaube.registrieren();
		Krieg.registrieren();
		CommandRegistrationCallback.EVENT.register((d, r, u) -> Krieg.befehle(d));
		if (SELBSTTEST) CommandRegistrationCallback.EVENT.register((d, r, u) -> d.register(Commands.literal("kriegtest")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				// kriegtest schaden|kill <Angreifer> <Opfer>: Treffer wie ein Schlag des Angreifers
				.then(Commands.argument("art", StringArgumentType.word())
						.then(Commands.argument("angreifer", net.minecraft.commands.arguments.EntityArgument.player())
								.then(Commands.argument("opfer", net.minecraft.commands.arguments.EntityArgument.player()).executes(ctx -> {
									ServerPlayer a = net.minecraft.commands.arguments.EntityArgument.getPlayer(ctx, "angreifer");
									ServerPlayer o = net.minecraft.commands.arguments.EntityArgument.getPlayer(ctx, "opfer");
									boolean kill = StringArgumentType.getString(ctx, "art").equals("kill");
									float vorher = o.getHealth();
									boolean ok = o.hurtServer((net.minecraft.server.level.ServerLevel) o.level(), o.level().damageSources().playerAttack(a), kill ? 1000f : 2f);
									float nachher = o.getHealth();
									ctx.getSource().sendSuccess(() -> Component.literal("kriegtest " + (kill ? "kill" : "schaden") + " " + a.getScoreboardName() + " -> "
											+ o.getScoreboardName() + ": getroffen=" + ok + " leben " + vorher + " -> " + nachher), false);
									if (!kill && ok) o.setHealth(o.getMaxHealth());
									return 1;
								}))))
				.then(Commands.literal("ablauf").executes(ctx -> {
					if (Krieg.daten.aktiv != null) Krieg.daten.aktiv.ende = System.currentTimeMillis() - 1;
					ctx.getSource().sendSuccess(() -> Component.literal("kriegtest ablauf"), false);
					return 1;
				}))
				.then(Commands.literal("bald").executes(ctx -> {
					if (Krieg.daten.aktiv != null) Krieg.daten.aktiv.ende = System.currentTimeMillis() + 4 * 60_000L + 30_000L;
					ctx.getSource().sendSuccess(() -> Component.literal("kriegtest bald"), false);
					return 1;
				}))
				.then(Commands.literal("neuladen").executes(ctx -> {
					Krieg.laden();
					ctx.getSource().sendSuccess(() -> Component.literal("kriegtest neuladen: aktiv=" + (Krieg.daten.aktiv != null)
							+ " kriege=" + Krieg.daten.kriege.size() + " spieler=" + Krieg.daten.spieler.size()
							+ " keepinventory=" + Krieg.keepInventory(ctx.getSource().getServer())), false);
					return 1;
				}))));
		if (SELBSTTEST) CommandRegistrationCallback.EVENT.register((d, r, u) -> d.register(Commands.literal("glaubetest")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				// glaubetest setzen <Spieler> <Kisten gesetzt> <Trichter gesetzt> <Kisten abgebaut> <Trichter abgebaut>
				.then(Commands.literal("setzen").then(Commands.argument("spieler", net.minecraft.commands.arguments.EntityArgument.player())
						.then(Commands.argument("kg", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
						.then(Commands.argument("tg", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
						.then(Commands.argument("ka", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
						.then(Commands.argument("ta", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0)).executes(ctx -> {
							ServerPlayer p = net.minecraft.commands.arguments.EntityArgument.getPlayer(ctx, "spieler");
							Glaube.setzen(p, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "kg"),
									com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "tg"),
									com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "ka"),
									com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "ta"));
							ctx.getSource().sendSuccess(() -> Component.literal("glaubetest setzen: " + p.getScoreboardName() + " " + Glaube.live(p)), false);
							return 1;
						})))))))
				// glaubetest neu = alles neu rechnen (mit Faktor) und jeden Spieler ins Log schreiben
				.then(Commands.literal("neu").executes(ctx -> {
					Glaube.aktualisieren(ctx.getSource().getServer(), true);
					ctx.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "glaubetest faktor=%.4f spieler=%d", Glaube.faktor, Glaube.stand.size())), false);
					for (Glaube.Ergebnis e : Glaube.stand.values())
						ctx.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "glaubetest %s K=%.2f T=%.2f prozentK=%d titel=%s/%s",
								e.name(), e.k(), e.t(), e.prozentK(), Glaube.titel(e, false), Glaube.titel(e, true))), false);
					return 1;
				}))));
		// nur lokaler Testserver (-Dfischteich.statistik.selbsttest=true): zeigt die Anzeige eines Eintrags
		if (Boolean.getBoolean("fischteich.statistik.selbsttest")) CommandRegistrationCallback.EVENT.register((d, r, u) ->
				d.register(Commands.literal("seitentest").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.argument("objective", StringArgumentType.word()).executes(ctx -> {
							ServerScoreboard sb = ctx.getSource().getServer().getScoreboard();
							Seitenleiste.aktualisieren(ctx.getSource().getServer());
							Objective o = sb.getObjective(StringArgumentType.getString(ctx, "objective"));
							if (o == null) return 0;
							for (PlayerScoreEntry e : sb.listPlayerScores(o))
								ctx.getSource().sendSuccess(() -> Component.literal("seitentest " + o.getName() + " " + e.owner() + " " + e.value()
										+ " -> " + (e.numberFormatOverride() == null ? "(normal)" : e.formatValue(null).getString())), false);
							return 1;
						}))));
	}

	private static void registrieren(CommandDispatcher<CommandSourceStack> d) {
		SuggestionProvider<CommandSourceStack> namen = (ctx, b) ->
				SharedSuggestionProvider.suggest(spieler(ctx.getSource().getServer().getScoreboard()), b);
		SuggestionProvider<CommandSourceStack> stats = (ctx, b) ->
				SharedSuggestionProvider.suggest(STATS.stream().map(Stat::id), b);
		for (String wort : List.of("stats", "statistik")) {
			d.register(Commands.literal(wort)
					.executes(ctx -> zeigeStats(ctx, null))
					.then(Commands.argument("spieler", StringArgumentType.word()).suggests(namen)
							.executes(ctx -> zeigeStats(ctx, StringArgumentType.getString(ctx, "spieler")))));
		}
		for (String wort : List.of("top", "rangliste", "ranking")) {
			d.register(Commands.literal(wort)
					.executes(Statistik::zeigeUebersicht)
					.then(Commands.argument("statistik", StringArgumentType.word()).suggests(stats)
							.executes(ctx -> zeigeTop(ctx, StringArgumentType.getString(ctx, "statistik")))));
		}
	}

	// ------------------------------------------------------------ /stats

	private static int zeigeStats(CommandContext<CommandSourceStack> ctx, String name) {
		CommandSourceStack q = ctx.getSource();
		ServerScoreboard sb = q.getServer().getScoreboard();
		boolean en = englisch(q);
		if (name == null) {
			if (!(q.getEntity() instanceof ServerPlayer p)) {
				q.sendFailure(Component.literal(en ? "/stats <player>" : "/stats <Spieler>"));
				return 0;
			}
			name = p.getScoreboardName();
		} else {
			String gesucht = name;
			Optional<String> treffer = spieler(sb).stream().filter(n -> n.equalsIgnoreCase(gesucht)).findFirst();
			if (treffer.isEmpty()) {
				q.sendFailure(Component.literal(en ? "No statistics for " + name + "." : "Keine Statistik für " + name + " gefunden."));
				return 0;
			}
			name = treffer.get();
		}
		String wer = name;
		q.sendSystemMessage(rahmen(Component.literal((en ? "Statistics: " : "Statistik: ") + wer).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)));
		MutableComponent zeile = null;
		int n = 0;
		for (Stat s : STATS) {
			Objective o = sb.getObjective(s.objective());
			if (o == null) continue;
			MutableComponent teil;
			if (s.id().equals("glaube")) {
				teil = glaubeTeil(wer, en);
			} else {
			List<PlayerScoreEntry> liste = sortiert(sb, o);
			int wert = wertVon(sb, o, wer);
			int platz = platz(liste, wert);
			teil = Component.empty()
					.append(Component.literal(" ▸ ").withStyle(ChatFormatting.DARK_AQUA))
					.append(o.getDisplayName().copy())
					.append(Component.literal(" " + format(s, wert)).withStyle(st -> st.withColor(farbe(liste, wert, s.wenigerBesser()))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal(genau(s, wert))))))
					.append(Component.literal(wert > 0 ? "  #" + platz : "").withStyle(farbe(liste, wert, s.wenigerBesser())))
					.withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/rangliste " + s.id()))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal(en ? "Ranking: /rangliste " + s.id() : "Rangliste: /rangliste " + s.id()))));
			}
			if (zeile == null) {
				zeile = teil;
			} else {
				zeile.append(Component.literal("   "));
				zeile.append(teil);
				q.sendSystemMessage(zeile);
				zeile = null;
			}
			n++;
		}
		if (zeile != null) q.sendSystemMessage(zeile);
		q.sendSystemMessage(Component.literal(en ? "Click a value for its ranking · all rankings: /rangliste" : "Wert anklicken = Rangliste · alle Ranglisten: /rangliste")
				.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
		return n;
	}

	// ------------------------------------------------------------ /top

	private static int zeigeUebersicht(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack q = ctx.getSource();
		ServerScoreboard sb = q.getServer().getScoreboard();
		boolean en = englisch(q);
		q.sendSystemMessage(rahmen(Component.literal(en ? "Rankings" : "Ranglisten").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
		MutableComponent zeile = Component.literal(" ");
		int i = 0;
		for (Stat s : STATS) {
			Objective o = sb.getObjective(s.objective());
			if (o == null) continue;
			Component name = s.id().equals("glaube") ? Component.literal(en ? "Faith" : "Glaube").withStyle(ChatFormatting.GOLD) : o.getDisplayName().copy();
			zeile.append(Component.empty().append(Component.literal("[")).append(name).append(Component.literal("]"))
					.withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/rangliste " + s.id()))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal("/rangliste " + s.id())))));
			zeile.append(Component.literal(" "));
			if (++i % 3 == 0) {
				q.sendSystemMessage(zeile);
				zeile = Component.literal(" ");
			}
		}
		if (i % 3 != 0) q.sendSystemMessage(zeile);
		q.sendSystemMessage(Component.literal(en ? "Click to open · your own stats: /stats" : "Anklicken zum Öffnen · deine eigene Statistik: /stats")
				.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
		return i;
	}

	private static int zeigeTop(CommandContext<CommandSourceStack> ctx, String id) {
		CommandSourceStack q = ctx.getSource();
		ServerScoreboard sb = q.getServer().getScoreboard();
		boolean en = englisch(q);
		int idx = -1;
		for (int i = 0; i < STATS.size(); i++) if (STATS.get(i).id().equals(id.toLowerCase(Locale.ROOT))) idx = i;
		if (idx < 0) {
			q.sendFailure(Component.literal((en ? "Unknown statistic. " : "Unbekannte Statistik. ") + "/rangliste"));
			return 0;
		}
		Stat s = STATS.get(idx);
		Objective o = sb.getObjective(s.objective());
		if (o == null) {
			q.sendFailure(Component.literal(en ? "This statistic is not set up yet." : "Diese Statistik gibt es noch nicht."));
			return 0;
		}
		Stat vor = STATS.get((idx + STATS.size() - 1) % STATS.size());
		Stat nach = STATS.get((idx + 1) % STATS.size());
		if (s.id().equals("glaube")) return glaubeTop(q, en, vor, nach);
		q.sendSystemMessage(Component.empty()
				.append(knopf(" ◀ ", "/rangliste " + vor.id()))
				.append(Component.literal("━━ ").withStyle(ChatFormatting.DARK_AQUA))
				.append(o.getDisplayName().copy())
				.append(Component.literal(" ━━").withStyle(ChatFormatting.DARK_AQUA))
				.append(knopf(" ▶ ", "/rangliste " + nach.id())));
		List<PlayerScoreEntry> liste = sortiert(sb, o);
		String ich = q.getEntity() instanceof ServerPlayer p ? p.getScoreboardName() : null;
		boolean ichDabei = false;
		for (int i = 0; i < Math.min(TOP, liste.size()); i++) {
			PlayerScoreEntry e = liste.get(i);
			int platz = platz(liste, e.value());
			boolean selbst = e.owner().equals(ich);
			ichDabei |= selbst;
			q.sendSystemMessage(Component.empty()
					.append(Component.literal(String.format(" %2d. ", platz)).withStyle(farbe(liste, e.value(), s.wenigerBesser())))
					.append(Component.literal(e.owner()).withStyle(selbst ? ChatFormatting.YELLOW : ChatFormatting.WHITE))
					.append(Component.literal("  " + format(s, e.value())).withStyle(st -> st.withColor(farbe(liste, e.value(), s.wenigerBesser()))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal(genau(s, e.value())))))));
		}
		if (liste.isEmpty()) {
			q.sendSystemMessage(Component.literal(en ? " Nobody yet." : " Noch niemand.").withStyle(ChatFormatting.GRAY));
		}
		if (ich != null && !ichDabei) {
			int wert = wertVon(sb, o, ich);
			q.sendSystemMessage(Component.literal((en ? " You: " : " Du: ") + format(s, wert)
					+ (wert > 0 ? (en ? " · place " : " · Platz ") + platz(liste, wert) + "/" + liste.size() : "")).withStyle(ChatFormatting.YELLOW));
		}
		q.sendSystemMessage(Component.empty()
				.append(knopf("[◀ " + (en ? "back" : "zurück") + "]", "/rangliste " + vor.id()))
				.append(Component.literal("  "))
				.append(knopf("[" + (en ? "all" : "alle") + "]", "/rangliste"))
				.append(Component.literal("  "))
				.append(knopf("[" + (en ? "my stats" : "meine Statistik") + "]", "/stats"))
				.append(Component.literal("  "))
				.append(knopf("[" + (en ? "next" : "weiter") + " ▶]", "/rangliste " + nach.id())));
		return liste.size();
	}

	// ------------------------------------------------------------ Kistentum gegen J-Hopper

	private static MutableComponent glaubeTeil(String wer, boolean en) {
		Glaube.Ergebnis e = Glaube.stand.get(wer);
		MutableComponent teil = Component.empty()
				.append(Component.literal(" ▸ ").withStyle(ChatFormatting.DARK_AQUA))
				.append(Component.literal(en ? "Faith" : "Glaube"));
		if (e == null) {
			teil.append(Component.literal(en ? " none yet" : " noch keiner").withStyle(ChatFormatting.GRAY));
		} else {
			teil.append(Component.literal(" " + Glaube.zeichen(e) + " " + Glaube.kurz(e, en)).withStyle(st -> st.withColor(Glaube.farbe(e))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal(Glaube.details(e, en))))));
		}
		return teil.withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/rangliste glaube")));
	}

	private static int glaubeTop(CommandSourceStack q, boolean en, Stat vor, Stat nach) {
		q.sendSystemMessage(Component.empty()
				.append(knopf(" ◀ ", "/rangliste " + vor.id()))
				.append(Component.literal("━━ ").withStyle(ChatFormatting.DARK_AQUA))
				.append(Component.literal(Glaube.ueberschrift(en)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
				.append(Component.literal(" ━━").withStyle(ChatFormatting.DARK_AQUA))
				.append(knopf(" ▶ ", "/rangliste " + nach.id())));
		String ich = q.getEntity() instanceof ServerPlayer p ? p.getScoreboardName() : null;
		int n = 0;
		for (int seite : new int[]{1, -1}) {
			List<Glaube.Ergebnis> liste = new ArrayList<>();
			for (Glaube.Ergebnis e : Glaube.stand.values()) if (e.seite() == seite) liste.add(e);
			liste.sort(Comparator.comparingInt(Glaube.Ergebnis::eigene).reversed().thenComparing(Glaube.Ergebnis::name, String.CASE_INSENSITIVE_ORDER));
			q.sendSystemMessage(Component.literal((seite > 0 ? " ▣ " : " ▼ ") + Glaube.lager(seite, en) + " (" + liste.size() + ")")
					.withStyle(seite > 0 ? ChatFormatting.GOLD : ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
			if (liste.isEmpty()) q.sendSystemMessage(Component.literal(en ? "   Nobody yet." : "   Noch niemand.").withStyle(ChatFormatting.GRAY));
			for (int i = 0; i < Math.min(TOP, liste.size()); i++) {
				Glaube.Ergebnis e = liste.get(i);
				int platz = 1;
				for (Glaube.Ergebnis x : liste) if (x.eigene() > e.eigene()) platz++;
				q.sendSystemMessage(Component.empty()
						.append(Component.literal(String.format("   %2d. ", platz)).withStyle(Glaube.farbe(e)))
						.append(Component.literal(e.name()).withStyle(e.name().equals(ich) ? ChatFormatting.YELLOW : ChatFormatting.WHITE))
						.append(Component.literal("  " + Glaube.kurz(e, en)).withStyle(st -> st.withColor(Glaube.farbe(e))
								.withHoverEvent(new HoverEvent.ShowText(Component.literal(Glaube.details(e, en)))))));
				n++;
			}
		}
		List<String> offen = new ArrayList<>();
		for (Glaube.Ergebnis e : Glaube.stand.values()) if (e.seite() == 0) offen.add(e.name());
		if (!offen.isEmpty()) q.sendSystemMessage(Component.literal((en ? " ◆ Undecided: " : " ◆ Unentschieden: ") + String.join(", ", offen)).withStyle(ChatFormatting.GRAY));
		if (ich != null) {
			Glaube.Ergebnis e = Glaube.stand.get(ich);
			q.sendSystemMessage(Component.literal(e == null
					? (en ? " You: no faith yet – place chests or hoppers!" : " Du: noch kein Glaube – setz Kisten oder Trichter!")
					: (en ? " You: " : " Du: ") + Glaube.kurz(e, en) + (e.seite() == 0 ? "" : " (" + Glaube.lager(e.seite(), en) + ")")).withStyle(ChatFormatting.YELLOW));
		}
		q.sendSystemMessage(Component.literal(String.format(en ? Locale.ROOT : Locale.GERMANY, en
				? " Chests placed = Chestianity, hoppers placed = J-Hopper, mining counts half for the other side · hopper factor %.2f"
				: " Kisten setzen = Kistentum, Trichter setzen = J-Hopper, Abbauen zählt halb für die andere Seite · Trichter-Faktor %.2f",
				Glaube.faktor)).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
		q.sendSystemMessage(Component.empty()
				.append(knopf("[◀ " + (en ? "back" : "zurück") + "]", "/rangliste " + vor.id()))
				.append(Component.literal("  "))
				.append(knopf("[" + (en ? "all" : "alle") + "]", "/rangliste"))
				.append(Component.literal("  "))
				.append(knopf("[" + (en ? "my stats" : "meine Statistik") + "]", "/stats"))
				.append(Component.literal("  "))
				.append(knopf("[" + (en ? "next" : "weiter") + " ▶]", "/rangliste " + nach.id())));
		return n;
	}

	// ------------------------------------------------------------ Hilfen

	private static List<String> spieler(ServerScoreboard sb) {
		Objective o = sb.getObjective("spielzeit");
		List<String> namen = new ArrayList<>();
		if (o != null) for (PlayerScoreEntry e : sb.listPlayerScores(o)) if (echt(e.owner())) namen.add(e.owner());
		namen.sort(String.CASE_INSENSITIVE_ORDER);
		return namen;
	}

	static boolean echt(String name) {
		return !name.isEmpty() && name.charAt(0) != '#' && name.charAt(0) != '$' && !name.contains("-");
	}

	private static List<PlayerScoreEntry> sortiert(ServerScoreboard sb, Objective o) {
		List<PlayerScoreEntry> l = new ArrayList<>();
		for (PlayerScoreEntry e : sb.listPlayerScores(o)) if (echt(e.owner()) && e.value() > 0) l.add(e);
		l.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER));
		return l;
	}

	private static int wertVon(ServerScoreboard sb, Objective o, String name) {
		ReadOnlyScoreInfo info = sb.getPlayerScoreInfo(ScoreHolder.forNameOnly(name), o);
		return info == null ? 0 : info.value();
	}

	/** Gleicher Wert = gleicher Platz. */
	private static int platz(List<PlayerScoreEntry> sortiert, int wert) {
		int besser = 0;
		for (PlayerScoreEntry e : sortiert) if (e.value() > wert) besser++;
		return besser + 1;
	}

	/** Kurz: 950 · 8,22 K · 1,25 M · 2,00 G (Spielzeit in Stunden, z. B. 164,8 h oder 1,25 K h). */
	private static String format(Stat s, int wert) {
		if (s.stunden()) {
			double h = wert / 72000.0;   // 72000 Ticks = 1 Stunde
			return h >= 1000 ? kurz(h) + " h" : String.format(Locale.GERMANY, "%.1f h", Math.floor(h * 10) / 10);
		}
		return kurz(wert);
	}

	private static String kurz(double wert) {
		String[] einheit = {"", " K", " M", " G", " T"};
		int stufe = 0;
		while (Math.abs(wert) >= 1000 && stufe < einheit.length - 1) {
			wert /= 1000;
			stufe++;
		}
		if (stufe == 0) return String.format(Locale.GERMANY, "%,d", (long) wert);
		return String.format(Locale.GERMANY, "%.2f", Math.floor(wert * 100) / 100) + einheit[stufe];
	}

	/** Genaue Zahl fuer den Hover-Text. */
	private static String genau(Stat s, int wert) {
		if (s.stunden()) return String.format(Locale.GERMANY, "%,.2f h", wert / 72000.0);
		return String.format(Locale.GERMANY, "%,d", wert);
	}

	/**
	 * Bester dunkelgruen, Zweitbester hellgruen, Schlechtester rot, Zweitschlechtester orange, Rest weiss.
	 * Gleiche Werte bekommen dieselbe Farbe. Bei Toden ist weniger besser.
	 */
	private static ChatFormatting farbe(List<PlayerScoreEntry> sortiert, int wert, boolean wenigerBesser) {
		List<Integer> stufen = new ArrayList<>();
		for (PlayerScoreEntry e : sortiert) if (stufen.isEmpty() || stufen.get(stufen.size() - 1) != e.value()) stufen.add(e.value());
		int idx = stufen.indexOf(wert);
		if (idx < 0) return wenigerBesser ? ChatFormatting.DARK_GREEN : ChatFormatting.GRAY;   // 0 = nicht in der Liste
		int vonOben = idx;
		int vonUnten = stufen.size() - 1 - idx;
		int gut = wenigerBesser ? vonUnten : vonOben;
		int schlecht = wenigerBesser ? vonOben : vonUnten;
		if (gut == 0) return ChatFormatting.DARK_GREEN;
		if (gut == 1) return ChatFormatting.GREEN;
		if (schlecht == 0) return ChatFormatting.RED;
		if (schlecht == 1) return ChatFormatting.GOLD;
		return ChatFormatting.WHITE;
	}

	private static MutableComponent knopf(String text, String befehl) {
		return Component.literal(text).withStyle(st -> st.withColor(ChatFormatting.GREEN)
				.withClickEvent(new ClickEvent.RunCommand(befehl))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(befehl))));
	}

	private static MutableComponent rahmen(Component titel) {
		return Component.empty().append(Component.literal("━━━━━ ").withStyle(ChatFormatting.DARK_AQUA)).append(titel)
				.append(Component.literal(" ━━━━━").withStyle(ChatFormatting.DARK_AQUA));
	}

	/** Sprache aus dem Datapack: /trigger language setzt ft_lang = 1. */
	private static boolean englisch(CommandSourceStack q) {
		if (!(q.getEntity() instanceof ServerPlayer p)) return false;
		return englisch(q.getServer().getScoreboard(), p);
	}

	static boolean englisch(ServerScoreboard sb, ServerPlayer p) {
		Objective o = sb.getObjective("ft_lang");
		if (o == null) return false;
		ReadOnlyScoreInfo info = sb.getPlayerScoreInfo(p, o);
		return info != null && info.value() == 1;
	}
}
