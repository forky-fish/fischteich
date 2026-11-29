package de.fischteich.spass;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.Locale;

/**
 * /streich (= /prank) und /spuk (= /haunt) - nur fuer Admin und Owner (Recht fischteich.spass, sonst Operator-Stufe 3).
 * Auch auf sich selbst anwendbar. Nichts davon veraendert die Welt oder macht Schaden.
 */
public class Spass implements ModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("Fischteich-Spass");
	static final String RECHT = "fischteich.spass";

	@Override
	public void onInitialize() {
		Einstellungen.laden();
		CommandRegistrationCallback.EVENT.register((d, r, u) -> registrieren(d));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Streiche.tick(server);
			Spuk.tick(server);
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Streiche.aufraeumen(handler.player));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			Streiche.alleBeenden(handler.player);
			Spuk.beenden(handler.player);
		});
	}

	private static void registrieren(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"streich", "prank"}) {
			boolean en = wort.equals("prank");
			LiteralArgumentBuilder<CommandSourceStack> b = Commands.literal(wort).requires(Permissions.require(RECHT, 3))
					.executes(ctx -> hilfeStreich(ctx.getSource(), en))
					.then(Commands.argument(en ? "player" : "spieler", EntityArgument.players())
							.then(Commands.literal("stopp").executes(ctx -> streichStopp(ctx, en)))
							.then(Commands.literal("stop").executes(ctx -> streichStopp(ctx, en)))
							.then(Commands.argument(en ? "effect" : "effekt", StringArgumentType.word())
									.suggests((c, s) -> SharedSuggestionProvider.suggest(Streiche.namen(englisch(c.getSource(), en)), s))
									.executes(ctx -> streich(ctx, en, 20))
									.then(Commands.argument(en ? "seconds" : "sekunden", IntegerArgumentType.integer(3, 300))
											.executes(ctx -> streich(ctx, en, IntegerArgumentType.getInteger(ctx, en ? "seconds" : "sekunden"))))));
			d.register(b);
		}
		for (String wort : new String[]{"spuk", "haunt"}) {
			boolean en = wort.equals("haunt");
			LiteralArgumentBuilder<CommandSourceStack> b = Commands.literal(wort).requires(Permissions.require(RECHT, 3))
					.executes(ctx -> hilfeSpuk(ctx.getSource(), en))
					.then(Commands.argument(en ? "player" : "spieler", EntityArgument.players())
							.then(Commands.literal("stopp").executes(ctx -> spukStopp(ctx, en)))
							.then(Commands.literal("stop").executes(ctx -> spukStopp(ctx, en)))
							.then(Commands.argument(en ? "kind" : "art", StringArgumentType.word())
									.suggests((c, s) -> SharedSuggestionProvider.suggest(Spuk.namen(englisch(c.getSource(), en)), s))
									.executes(ctx -> spuk(ctx, en, 60))
									.then(Commands.argument(en ? "seconds" : "sekunden", IntegerArgumentType.integer(5, 1800))
											.executes(ctx -> spuk(ctx, en, IntegerArgumentType.getInteger(ctx, en ? "seconds" : "sekunden"))))));
			d.register(b);
		}
	}

	/** Englisch, wenn der Befehl englisch (/prank, /haunt) getippt wurde oder der Spieler Englisch gewaehlt hat. */
	private static boolean englisch(CommandSourceStack q, boolean befehlEn) {
		return befehlEn || Sprache.englisch(q);
	}

	private static String t(CommandSourceStack q, boolean befehlEn, String de, String en) {
		return englisch(q, befehlEn) ? en : de;
	}

	private static int streich(CommandContext<CommandSourceStack> ctx, boolean befehlEn, int sek) throws CommandSyntaxException {
		CommandSourceStack q = ctx.getSource();
		boolean en = englisch(q, befehlEn);
		Collection<ServerPlayer> ziele = EntityArgument.getPlayers(ctx, befehlEn ? "player" : "spieler");
		String name = StringArgumentType.getString(ctx, befehlEn ? "effect" : "effekt").toLowerCase(Locale.ROOT);
		Streiche.Effekt e = Streiche.Effekt.finden(name);
		if (e == null) {
			q.sendFailure(Component.literal(t(q, befehlEn, "Unbekannter Streich: " + name + ". Möglich: ", "Unknown prank: " + name + ". Possible: ")
					+ String.join(", ", Streiche.namen(en))));
			return 0;
		}
		for (ServerPlayer p : ziele) Streiche.starten(p, e, sek);
		q.sendSuccess(() -> Component.literal(t(q, befehlEn, "Streich „" + e.name(false) + "“ für " + namen(ziele) + ", " + sek + " s.",
				"Prank \"" + e.name(true) + "\" for " + namen(ziele) + ", " + sek + " s.")).withStyle(ChatFormatting.LIGHT_PURPLE), true);
		return ziele.size();
	}

	private static int streichStopp(CommandContext<CommandSourceStack> ctx, boolean befehlEn) throws CommandSyntaxException {
		CommandSourceStack q = ctx.getSource();
		Collection<ServerPlayer> ziele = EntityArgument.getPlayers(ctx, befehlEn ? "player" : "spieler");
		for (ServerPlayer p : ziele) Streiche.alleBeenden(p);
		q.sendSuccess(() -> Component.literal(t(q, befehlEn, "Alle Streiche beendet für " + namen(ziele) + ".",
				"All pranks stopped for " + namen(ziele) + ".")), true);
		return ziele.size();
	}

	private static int spuk(CommandContext<CommandSourceStack> ctx, boolean befehlEn, int sek) throws CommandSyntaxException {
		CommandSourceStack q = ctx.getSource();
		boolean en = englisch(q, befehlEn);
		Collection<ServerPlayer> ziele = EntityArgument.getPlayers(ctx, befehlEn ? "player" : "spieler");
		String name = StringArgumentType.getString(ctx, befehlEn ? "kind" : "art").toLowerCase(Locale.ROOT);
		Spuk.Art a = Spuk.Art.finden(name);
		if (a == null) {
			q.sendFailure(Component.literal(t(q, befehlEn, "Unbekannter Spuk: " + name + ". Möglich: ", "Unknown haunting: " + name + ". Possible: ")
					+ String.join(", ", Spuk.namen(en))));
			return 0;
		}
		for (ServerPlayer p : ziele) Spuk.starten(p, a, sek);
		q.sendSuccess(() -> Component.literal(t(q, befehlEn, "Spuk „" + a.name(false) + "“ für " + namen(ziele) + ", " + sek + " s.",
				"Haunting \"" + a.name(true) + "\" for " + namen(ziele) + ", " + sek + " s.")).withStyle(ChatFormatting.DARK_PURPLE), true);
		return ziele.size();
	}

	private static int spukStopp(CommandContext<CommandSourceStack> ctx, boolean befehlEn) throws CommandSyntaxException {
		CommandSourceStack q = ctx.getSource();
		Collection<ServerPlayer> ziele = EntityArgument.getPlayers(ctx, befehlEn ? "player" : "spieler");
		for (ServerPlayer p : ziele) Spuk.beenden(p);
		q.sendSuccess(() -> Component.literal(t(q, befehlEn, "Spuk beendet für " + namen(ziele) + ".",
				"Haunting stopped for " + namen(ziele) + ".")), true);
		return ziele.size();
	}

	private static String namen(Collection<ServerPlayer> ziele) {
		return String.join(", ", ziele.stream().map(p -> p.getGameProfile().name()).toList());
	}

	private static int hilfeStreich(CommandSourceStack q, boolean befehlEn) {
		boolean en = englisch(q, befehlEn);
		q.sendSystemMessage(Component.literal(en ? "━━ /prank <player> <effect> [seconds] ━━" : "━━ /streich <Spieler> <Effekt> [Sekunden] ━━")
				.withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
		for (Streiche.Effekt e : Streiche.Effekt.values())
			q.sendSystemMessage(Component.literal(" ▸ " + e.name(en)).withStyle(ChatFormatting.AQUA)
					.append(Component.literal("  " + e.text(en)).withStyle(ChatFormatting.GRAY)));
		q.sendSystemMessage(Component.literal(en
				? " /prank <player> stop – end everything at once. Default 20 s, at most 300 s. @s = yourself."
				: " /streich <Spieler> stopp – alles sofort beenden. Standard 20 s, höchstens 300 s. @s = du selbst.").withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}

	private static int hilfeSpuk(CommandSourceStack q, boolean befehlEn) {
		boolean en = englisch(q, befehlEn);
		q.sendSystemMessage(Component.literal(en ? "━━ /haunt <player> <kind> [seconds] ━━" : "━━ /spuk <Spieler> <Art> [Sekunden] ━━")
				.withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
		for (Spuk.Art a : Spuk.Art.values())
			q.sendSystemMessage(Component.literal(" ▸ " + a.name(en)).withStyle(ChatFormatting.AQUA)
					.append(Component.literal("  " + a.text(en)).withStyle(ChatFormatting.GRAY)));
		q.sendSystemMessage(Component.literal(en
				? " Only that player sees and hears it. /haunt <player> stop ends it. Default 60 s."
				: " Nur der Spieler selbst sieht und hört es. /spuk <Spieler> stopp beendet. Standard 60 s.").withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}
}
