package de.fischteich.schutz;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
								})))))
				.then(Commands.literal("amboss").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("modus", StringArgumentType.word()).executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
							String text = amboss(p, StringArgumentType.getString(ctx, "modus"));
							ctx.getSource().sendSuccess(() -> Component.literal("schutztest amboss: " + text), false);
							return 1;
						}))))
				// Notizbuch: echtes Buch-Paket wie vom Client (slot, Text; "signieren" = mit Titel)
				.then(Commands.literal("notizbuch").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("slot", IntegerArgumentType.integer(0, 40))
								.then(Commands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
									ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
									String text = StringArgumentType.getString(ctx, "text");
									boolean sign = text.startsWith("signieren ");
									java.util.List<String> seiten = java.util.List.of((sign ? text.substring(10) : text).split("[|]"));
									p.connection.handleEditBook(new net.minecraft.network.protocol.game.ServerboundEditBookPacket(
											IntegerArgumentType.getInteger(ctx, "slot"), seiten,
											sign ? java.util.Optional.of("Titel") : java.util.Optional.empty()));
									ctx.getSource().sendSuccess(() -> Component.literal("schutztest notizbuch: Paket geschickt"), false);
									return 1;
								})))))
				.then(Commands.literal("tpreset").then(Commands.argument("spieler", EntityArgument.player()).executes(ctx -> {
					ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
					Teleport.zuruecksetzen(p.getUUID());
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest tpreset: " + p.getName().getString()), false);
					return 1;
				})))
				.then(Commands.literal("tpzaehler").then(Commands.argument("spieler", EntityArgument.player()).executes(ctx -> {
					ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
					int n = Teleport.zeiten(p.getUUID()).size();
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest tpzaehler: " + p.getName().getString() + " = " + n
							+ ", limit " + Teleport.limit(p)), false);
					return n;
				})))
				.then(Commands.literal("shopoeffnen").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
							String r = ShopShift.oeffnen(p, BlockPosArgument.getLoadedBlockPos(ctx, "pos"));
							ctx.getSource().sendSuccess(() -> Component.literal("schutztest shopoeffnen: " + r), false);
							return 1;
						}))))
				.then(Commands.literal("shopklick").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("slot", IntegerArgumentType.integer(0)).then(Commands.argument("knopf", IntegerArgumentType.integer(0, 1))
								.executes(ctx -> {
									ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
									int slot = IntegerArgumentType.getInteger(ctx, "slot");
									p.containerMenu.clicked(slot, IntegerArgumentType.getInteger(ctx, "knopf"), ContainerInput.QUICK_MOVE, p);
									String rest = slot < p.containerMenu.slots.size() ? p.containerMenu.slots.get(slot).getItem().getCount() + "x" : "-";
									ctx.getSource().sendSuccess(() -> Component.literal("schutztest shopklick: Slot " + slot + " danach " + rest), false);
									return 1;
								})))))
				.then(Commands.literal("shopzu").then(Commands.argument("spieler", EntityArgument.player()).executes(ctx -> {
					ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
					p.closeContainer();
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest shopzu: " + p.containerMenu.getClass().getSimpleName()), false);
					return 1;
				})))
				.then(Commands.literal("shopstand").then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
					String r = ShopShift.stand(ctx.getSource().getLevel(), BlockPosArgument.getLoadedBlockPos(ctx, "pos"));
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest shopstand: " + r), false);
					return 1;
				})))
				.then(Commands.literal("notizbuchstand").executes(ctx -> {
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest notizbuchstand: " + Notizbuch.standText()), false);
					return 1;
				}))
				// Ganzer Chat-Weg wie handleChat: dekorieren + an alle senden (die SONDE im Log zeigt, was ankommt)
				.then(Commands.literal("vollchat").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
							p.connection.handleChat(new net.minecraft.network.protocol.game.ServerboundChatPacket(
									StringArgumentType.getString(ctx, "text"), java.time.Instant.now(), 0L, java.util.Optional.empty(),
									new net.minecraft.network.chat.LastSeenMessages.Update(0, new java.util.BitSet(), (byte) 0)));
							return 1;
						}))))
				// Chat kopieren: Nachricht durch alle Chat-Dekorierer (Styled Chat + unserer) schicken und Ergebnis zeigen
				.then(Commands.literal("kopieren").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
							Component c = ctx.getSource().getServer().getChatDecorator().decorate(p,
									Component.literal(StringArgumentType.getString(ctx, "text")));
							Schutz.LOG.info("schutztest kopieren: {}", c);
							ctx.getSource().sendSuccess(() -> Component.literal("schutztest kopieren: getString=" + c.getString()), false);
							return 1;
						})))));
	}

	/** Spielt einen Amboss durch wie ein Klick im Spiel: modus = umbenennen | umbenennen0 (Spieler ohne Level) | reparieren (mit neuem Namen) | nurreparieren. */
	private static String amboss(ServerPlayer p, String modus) {
		p.setExperienceLevels(modus.equals("umbenennen0") ? 0 : 30);
		int vorher = p.experienceLevel;
		AnvilMenu m = new AnvilMenu(99, p.getInventory(), ContainerLevelAccess.NULL);
		ItemStack schwert = new ItemStack(Items.DIAMOND_SWORD);
		schwert.set(DataComponents.REPAIR_COST, 7);
		boolean rep = modus.endsWith("reparieren");
		if (rep) schwert.setDamageValue(500);
		m.getSlot(AnvilMenu.INPUT_SLOT).set(schwert);
		if (rep) m.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(new ItemStack(Items.DIAMOND, 2));
		m.setItemName(modus.equals("nurreparieren") ? schwert.getHoverName().getString() : "Fischmesser");
		int kosten = m.getCost();
		m.clicked(AnvilMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, p);
		ItemStack inHand = m.getCarried();
		String name = inHand.isEmpty() ? "-" : inHand.getHoverName().getString();
		String txt = modus + ": Kosten " + kosten + ", genommen=" + !inHand.isEmpty() + " (" + name + "), Level " + vorher + " -> " + p.experienceLevel;
		m.setCarried(ItemStack.EMPTY);
		return txt;
	}
}
