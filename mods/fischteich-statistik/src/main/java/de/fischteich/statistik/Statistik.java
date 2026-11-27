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

	/** Kurzname fuer /top, Objective im Datapack, Art der Anzeige. */
	private record Stat(String id, String objective, boolean stunden) {}

	private static final List<Stat> STATS = List.of(
			new Stat("spielzeit", "spielzeit", true),
			new Stat("tode", "tode", false),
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
			new Stat("kuchen", "st_kuchen", false));

	private static final int TOP = 10;

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register((d, r, u) -> registrieren(d));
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
		for (String wort : List.of("top", "rangliste")) {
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
				q.sendFailure(Component.literal("/stats <Spieler>"));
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
			List<PlayerScoreEntry> liste = sortiert(sb, o);
			int wert = wertVon(sb, o, wer);
			int platz = platz(liste, wert);
			MutableComponent teil = Component.empty()
					.append(Component.literal(" ▸ ").withStyle(ChatFormatting.DARK_AQUA))
					.append(o.getDisplayName().copy())
					.append(Component.literal(" " + format(s, wert)).withStyle(ChatFormatting.WHITE))
					.append(Component.literal(wert > 0 ? "  #" + platz : "").withStyle(platzFarbe(platz)))
					.withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/top " + s.id()))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal(en ? "Ranking: /top " + s.id() : "Rangliste: /top " + s.id()))));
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
		q.sendSystemMessage(Component.literal(en ? "Click a value for its ranking · all rankings: /top" : "Wert anklicken = Rangliste · alle Ranglisten: /top")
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
			zeile.append(Component.empty().append(Component.literal("[")).append(o.getDisplayName().copy()).append(Component.literal("]"))
					.withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/top " + s.id()))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal("/top " + s.id())))));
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
			q.sendFailure(Component.literal((en ? "Unknown statistic. " : "Unbekannte Statistik. ") + "/top"));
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
		q.sendSystemMessage(Component.empty()
				.append(knopf(" ◀ ", "/top " + vor.id()))
				.append(Component.literal("━━ ").withStyle(ChatFormatting.DARK_AQUA))
				.append(o.getDisplayName().copy())
				.append(Component.literal(" ━━").withStyle(ChatFormatting.DARK_AQUA))
				.append(knopf(" ▶ ", "/top " + nach.id())));
		List<PlayerScoreEntry> liste = sortiert(sb, o);
		String ich = q.getEntity() instanceof ServerPlayer p ? p.getScoreboardName() : null;
		boolean ichDabei = false;
		for (int i = 0; i < Math.min(TOP, liste.size()); i++) {
			PlayerScoreEntry e = liste.get(i);
			int platz = platz(liste, e.value());
			boolean selbst = e.owner().equals(ich);
			ichDabei |= selbst;
			q.sendSystemMessage(Component.empty()
					.append(Component.literal(String.format(" %2d. ", platz)).withStyle(platzFarbe(platz)))
					.append(Component.literal(e.owner()).withStyle(selbst ? ChatFormatting.YELLOW : ChatFormatting.WHITE))
					.append(Component.literal("  " + format(s, e.value())).withStyle(ChatFormatting.GRAY)));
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
				.append(knopf("[◀ " + (en ? "back" : "zurück") + "]", "/top " + vor.id()))
				.append(Component.literal("  "))
				.append(knopf("[" + (en ? "all" : "alle") + "]", "/top"))
				.append(Component.literal("  "))
				.append(knopf("[" + (en ? "my stats" : "meine Statistik") + "]", "/stats"))
				.append(Component.literal("  "))
				.append(knopf("[" + (en ? "next" : "weiter") + " ▶]", "/top " + nach.id())));
		return liste.size();
	}

	// ------------------------------------------------------------ Hilfen

	private static List<String> spieler(ServerScoreboard sb) {
		Objective o = sb.getObjective("spielzeit");
		List<String> namen = new ArrayList<>();
		if (o != null) for (PlayerScoreEntry e : sb.listPlayerScores(o)) if (echt(e.owner())) namen.add(e.owner());
		namen.sort(String.CASE_INSENSITIVE_ORDER);
		return namen;
	}

	private static boolean echt(String name) {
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

	private static String format(Stat s, int wert) {
		if (s.stunden()) {
			int zehntel = wert / 7200;   // 72000 Ticks = 1 Stunde
			return (zehntel / 10) + "," + (zehntel % 10) + " h";
		}
		return String.format(Locale.GERMANY, "%,d", wert);
	}

	private static ChatFormatting platzFarbe(int platz) {
		return switch (platz) {
			case 1 -> ChatFormatting.GOLD;
			case 2 -> ChatFormatting.GRAY;
			case 3 -> ChatFormatting.RED;
			default -> ChatFormatting.DARK_GRAY;
		};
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
		ServerScoreboard sb = q.getServer().getScoreboard();
		Objective o = sb.getObjective("ft_lang");
		if (o == null) return false;
		ReadOnlyScoreInfo info = sb.getPlayerScoreInfo(p, o);
		return info != null && info.value() == 1;
	}
}
