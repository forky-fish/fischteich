package de.fischteich.schutz;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.server.level.ServerPlayer;

/**
 * Nur fuer den lokalen Testserver (Java-Option -Dfischteich.schutz.selbsttest=true):
 * schickt Befehle ueber denselben Weg wie ein echter Client, damit man den Schutz ohne Client pruefen kann.
 */
final class Selbsttest {
	private Selbsttest() {}

	static boolean an() {
		return Boolean.getBoolean("fischteich.schutz.selbsttest");
	}

	static void registrieren(CommandDispatcher<CommandSourceStack> d) {
		d.register(Commands.literal("schutztest")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("befehl").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("anzahl", IntegerArgumentType.integer(1, 100))
								.then(Commands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
									ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
									int n = IntegerArgumentType.getInteger(ctx, "anzahl");
									String text = StringArgumentType.getString(ctx, "text");
									for (int i = 0; i < n; i++) p.connection.handleChatCommand(new ServerboundChatCommandPacket(text));
									ctx.getSource().sendSuccess(() -> Component.literal("schutztest: " + n + "x /" + text + " geschickt"), false);
									return n;
								})))))
				.then(Commands.literal("chat").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("anzahl", IntegerArgumentType.integer(1, 100))
								.then(Commands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
									ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
									int n = IntegerArgumentType.getInteger(ctx, "anzahl");
									String text = StringArgumentType.getString(ctx, "text");
									int durch = 0;
									for (int i = 0; i < n; i++) {
										String t = text.replace("#", String.valueOf(i));
										if (ServerMessageEvents.ALLOW_CHAT_MESSAGE.invoker().allowChatMessage(
												PlayerChatMessage.system(t), p, ChatType.bind(ChatType.CHAT, p))) durch++;
									}
									int ok = durch;
									ctx.getSource().sendSuccess(() -> Component.literal("schutztest chat: " + ok + " von " + n + " durchgelassen"), false);
									return ok;
								}))))));
	}
}
