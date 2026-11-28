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
			LiteralArgumentBuilder<CommandSourceStack> b = Commands.literal(wort).requires(Permissions.require(RECHT, 3))
					.executes(ctx -> hilfeStreich(ctx.getSource()))
					.then(Commands.argument("spieler", EntityArgument.players())
							.then(Commands.literal("stopp").executes(ctx -> streichStopp(ctx)))
							.then(Commands.literal("stop").executes(ctx -> streichStopp(ctx)))
							.then(Commands.argument("effekt", StringArgumentType.word())
									.suggests((c, s) -> SharedSuggestionProvider.suggest(Streiche.namen(), s))
									.executes(ctx -> streich(ctx, 20))
									.then(Commands.argument("sekunden", IntegerArgumentType.integer(3, 300))
											.executes(ctx -> streich(ctx, IntegerArgumentType.getInteger(ctx, "sekunden"))))));
			d.register(b);
		}
		for (String wort : new String[]{"spuk", "haunt"}) {
			LiteralArgumentBuilder<CommandSourceStack> b = Commands.literal(wort).requires(Permissions.require(RECHT, 3))
					.executes(ctx -> hilfeSpuk(ctx.getSource()))
					.then(Commands.argument("spieler", EntityArgument.players())
							.then(Commands.literal("stopp").executes(ctx -> spukStopp(ctx)))
							.then(Commands.literal("stop").executes(ctx -> spukStopp(ctx)))
							.then(Commands.argument("art", StringArgumentType.word())
									.suggests((c, s) -> SharedSuggestionProvider.suggest(Spuk.namen(), s))
									.executes(ctx -> spuk(ctx, 60))
									.then(Commands.argument("sekunden", IntegerArgumentType.integer(5, 1800))
											.executes(ctx -> spuk(ctx, IntegerArgumentType.getInteger(ctx, "sekunden"))))));
			d.register(b);
		}
	}

	private static int streich(CommandContext<CommandSourceStack> ctx, int sek) throws CommandSyntaxException {
		Collection<ServerPlayer> ziele = EntityArgument.getPlayers(ctx, "spieler");
		String name = StringArgumentType.getString(ctx, "effekt").toLowerCase(Locale.ROOT);
		Streiche.Effekt e = Streiche.Effekt.finden(name);
		if (e == null) {
			ctx.getSource().sendFailure(Component.literal("Unbekannter Streich: " + name + ". Moeglich: " + String.join(", ", Streiche.namen())));
			return 0;
		}
		for (ServerPlayer p : ziele) Streiche.starten(p, e, sek);
		ctx.getSource().sendSuccess(() -> Component.literal("Streich \"" + e.name + "\" fuer " + namen(ziele) + ", " + sek + " s.")
				.withStyle(ChatFormatting.LIGHT_PURPLE), true);
		return ziele.size();
	}

	private static int streichStopp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		Collection<ServerPlayer> ziele = EntityArgument.getPlayers(ctx, "spieler");
		for (ServerPlayer p : ziele) Streiche.alleBeenden(p);
		ctx.getSource().sendSuccess(() -> Component.literal("Alle Streiche beendet fuer " + namen(ziele) + "."), true);
		return ziele.size();
	}

	private static int spuk(CommandContext<CommandSourceStack> ctx, int sek) throws CommandSyntaxException {
		Collection<ServerPlayer> ziele = EntityArgument.getPlayers(ctx, "spieler");
		String name = StringArgumentType.getString(ctx, "art").toLowerCase(Locale.ROOT);
		Spuk.Art a = Spuk.Art.finden(name);
		if (a == null) {
			ctx.getSource().sendFailure(Component.literal("Unbekannter Spuk: " + name + ". Moeglich: " + String.join(", ", Spuk.namen())));
			return 0;
		}
		for (ServerPlayer p : ziele) Spuk.starten(p, a, sek);
		ctx.getSource().sendSuccess(() -> Component.literal("Spuk \"" + a.name + "\" fuer " + namen(ziele) + ", " + sek + " s.")
				.withStyle(ChatFormatting.DARK_PURPLE), true);
		return ziele.size();
	}

	private static int spukStopp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		Collection<ServerPlayer> ziele = EntityArgument.getPlayers(ctx, "spieler");
		for (ServerPlayer p : ziele) Spuk.beenden(p);
		ctx.getSource().sendSuccess(() -> Component.literal("Spuk beendet fuer " + namen(ziele) + "."), true);
		return ziele.size();
	}

	private static String namen(Collection<ServerPlayer> ziele) {
		return String.join(", ", ziele.stream().map(p -> p.getGameProfile().name()).toList());
	}

	private static int hilfeStreich(CommandSourceStack q) {
		q.sendSystemMessage(Component.literal("━━ /streich <Spieler> <Effekt> [Sekunden] ━━").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
		for (Streiche.Effekt e : Streiche.Effekt.values())
			q.sendSystemMessage(Component.literal(" ▸ " + e.name).withStyle(ChatFormatting.AQUA)
					.append(Component.literal("  " + e.text).withStyle(ChatFormatting.GRAY)));
		q.sendSystemMessage(Component.literal(" /streich <Spieler> stopp  - alles sofort beenden. Standard 20 s, hoechstens 300 s. @s = du selbst.").withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}

	private static int hilfeSpuk(CommandSourceStack q) {
		q.sendSystemMessage(Component.literal("━━ /spuk <Spieler> <Art> [Sekunden] ━━").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
		for (Spuk.Art a : Spuk.Art.values())
			q.sendSystemMessage(Component.literal(" ▸ " + a.name).withStyle(ChatFormatting.AQUA)
					.append(Component.literal("  " + a.text).withStyle(ChatFormatting.GRAY)));
		q.sendSystemMessage(Component.literal(" Nur der Spieler selbst sieht und hoert es. /spuk <Spieler> stopp beendet. Standard 60 s.").withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}
}
