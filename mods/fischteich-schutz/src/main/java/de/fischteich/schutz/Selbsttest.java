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

	/** Rechtsklick mit dem Item in der Hand auf eine Blockseite, wie vom Client (UseBlockCallback laeuft mit). */
	private static int benutze(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx, boolean schleichen)
			throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
		var pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
		var seite = net.minecraft.core.Direction.byName(StringArgumentType.getString(ctx, "seite"));
		if (seite == null) seite = net.minecraft.core.Direction.UP;
		var treffer = new net.minecraft.world.phys.BlockHitResult(
				net.minecraft.world.phys.Vec3.atCenterOf(pos).relative(seite, 0.5), seite, pos, false);
		p.setShiftKeyDown(schleichen);
		var r = p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, treffer);
		p.setShiftKeyDown(false);
		String menue = p.containerMenu.getClass().getSimpleName();
		p.closeContainer();
		String ziel = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(p.level().getBlockState(pos.relative(seite)).getBlock()).getPath();
		ctx.getSource().sendSuccess(() -> Component.literal("schutztest benutze: " + r.getClass().getSimpleName()
				+ " menue=" + menue + " daneben=" + ziel), false);
		return 1;
	}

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
				// Shop-Kiste: Besitzer setzen, Rechtsklick / Abbauen auf dem echten Weg (Fabric-Ereignisse laufen mit)
				.then(Commands.literal("shopbesitzer").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
							String r;
							try {
								var be = ctx.getSource().getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(ctx, "pos"));
								be.getClass().getField("owner").set(be, new net.minecraft.server.players.NameAndId(p.getUUID(), p.getName().getString()));
								r = "Besitzer " + p.getName().getString();
							} catch (Throwable t) {
								r = "Fehler " + t;
							}
							String text = r;
							ctx.getSource().sendSuccess(() -> Component.literal("schutztest shopbesitzer: " + text), false);
							return 1;
						}))))
				.then(Commands.literal("umfrageablauf").then(Commands.argument("nr", IntegerArgumentType.integer(1)).executes(ctx -> {
					String r = Umfrage.ablaufen(IntegerArgumentType.getInteger(ctx, "nr"));
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest umfrageablauf: " + r), false);
					return 1;
				})))
				// Zerlegen von "/umfrage neu ..." mit fester Uhrzeit 04.12.2026 18:00 (Berlin), damit Zeitangaben pruefbar sind
				.then(Commands.literal("umfragezerlegen").then(Commands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
					long jetzt = java.time.ZonedDateTime.of(2026, 12, 4, 18, 0, 0, 0, java.time.ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli();
					String text = StringArgumentType.getString(ctx, "text");
					boolean en = text.startsWith("EN ");
					Umfrage.Plan p = Umfrage.zerlegen(en ? text.substring(3) : text, jetzt, en);
					String r = p.fehlerDe() != null ? "fehler=" + p.fehlerDe() + " | " + p.fehlerEn()
							: "ende=" + java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").format(
									java.time.Instant.ofEpochMilli(p.ende()).atZone(java.time.ZoneId.of("Europe/Berlin")))
							+ " gekuerzt=" + p.gekuerzt() + " anonym=" + p.anonym() + " mehrfach=" + p.mehrfach()
							+ " frage=" + p.frage() + " antworten=" + p.antworten();
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest umfragezerlegen: " + r), false);
					return 1;
				})))
				.then(Commands.literal("umfrageneuladen").executes(ctx -> {
					String r = Umfrage.neuLaden();
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest umfrageneuladen: " + r), false);
					return 1;
				}))
				.then(Commands.literal("rolleablauf").then(Commands.argument("name", StringArgumentType.word()).executes(ctx -> {
					String r = Rolle.ablaufen(StringArgumentType.getString(ctx, "name"));
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest rolleablauf: " + r), false);
					return 1;
				})))
				.then(Commands.literal("rollebald").then(Commands.argument("name", StringArgumentType.word()).executes(ctx -> {
					String r = Rolle.bald(StringArgumentType.getString(ctx, "name"));
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest rollebald: " + r), false);
					return 1;
				})))
				.then(Commands.literal("rollestand").executes(ctx -> {
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest rollestand: " + Rolle.stand()), false);
					return 1;
				}))
				.then(Commands.literal("rolleneuladen").executes(ctx -> {
					String r = Rolle.neuLaden();
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest rolleneuladen: " + r), false);
					return 1;
				}))
				// Chat-Verlauf: Speichergrenze setzen, n erfundene Nachrichten ab 01.01.2030 00:00 (Abstand Minuten), neu laden, Stand
				.then(Commands.literal("chatspeicher").then(Commands.argument("n", IntegerArgumentType.integer(1)).executes(ctx -> {
					Waechter.einstellungen.chatVerlaufSpeicher = IntegerArgumentType.getInteger(ctx, "n");
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest chatspeicher: " + Waechter.einstellungen.chatVerlaufSpeicher), false);
					return 1;
				})))
				.then(Commands.literal("chatarchiv").then(Commands.argument("n", IntegerArgumentType.integer(1, 5000))
						.then(Commands.argument("abstand", IntegerArgumentType.integer(1))
								.then(Commands.argument("vorsilbe", StringArgumentType.word()).executes(ctx -> {
									long start = java.time.ZonedDateTime.of(2030, 1, 1, 0, 0, 0, 0, java.time.ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli();
									ChatVerlauf.testNachrichten(IntegerArgumentType.getInteger(ctx, "n"), start,
											IntegerArgumentType.getInteger(ctx, "abstand"), StringArgumentType.getString(ctx, "vorsilbe"));
									ctx.getSource().sendSuccess(() -> Component.literal("schutztest chatarchiv: " + ChatVerlauf.anzahl()
											+ " gesamt, " + ChatVerlauf.imSpeicher() + " im Speicher"), false);
									return 1;
								})))))
				.then(Commands.literal("chatneuladen").executes(ctx -> {
					ChatVerlauf.neuLaden(ctx.getSource().getServer());
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest chatneuladen: " + ChatVerlauf.anzahl()
							+ " gesamt, " + ChatVerlauf.imSpeicher() + " im Speicher"), false);
					return 1;
				}))
				.then(Commands.literal("umfrageleeren").executes(ctx -> {
					Umfrage.leeren();
					ctx.getSource().sendSuccess(() -> Component.literal("schutztest umfrageleeren: ok"), false);
					return 1;
				}))
				.then(Commands.literal("shopanzahl").then(Commands.argument("pos", BlockPosArgument.blockPos())
						.then(Commands.argument("anzahl", IntegerArgumentType.integer(1, 64)).executes(ctx -> {
							String r;
							try {
								var be = ctx.getSource().getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(ctx, "pos"));
								Object ware = be.getClass().getField("stockHandler").get(be);
								((ItemStack) ware.getClass().getField("value").get(ware)).setCount(IntegerArgumentType.getInteger(ctx, "anzahl"));
								be.setChanged();
								r = "Ware jetzt " + IntegerArgumentType.getInteger(ctx, "anzahl");
							} catch (Throwable t) {
								r = "Fehler " + t;
							}
							String text = r;
							ctx.getSource().sendSuccess(() -> Component.literal("schutztest shopanzahl: " + text), false);
							return 1;
						}))))
				// Kauf-Menue oeffnen (Rechtsklick auf den Shop-Kopf) und "Kaufen" anklicken - als echtes Klick-Paket
				.then(Commands.literal("shopkaufen").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("pos", BlockPosArgument.blockPos()).then(Commands.argument("art", StringArgumentType.word()).executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
							var pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
							boolean shift = StringArgumentType.getString(ctx, "art").equals("shift");
							p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND,
									new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
											net.minecraft.core.Direction.UP, pos, false));
							var m = p.containerMenu;
							String menue = m.getClass().getSimpleName();
							p.connection.handleContainerClick(new net.minecraft.network.protocol.game.ServerboundContainerClickPacket(
									m.containerId, m.getStateId(), (short) 15, (byte) 0, shift ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP,
									it.unimi.dsi.fastutil.ints.Int2ObjectMaps.emptyMap(), net.minecraft.network.HashedStack.EMPTY));
							ItemStack zeiger = p.containerMenu.getCarried().copy();
							p.closeContainer();
							int traenke = 0, diamanten = 0, kabeljau = 0;
							for (ItemStack s : p.getInventory().getNonEquipmentItems()) {
								if (s.is(Items.POTION)) traenke += s.getCount();
								if (s.is(Items.DIAMOND)) diamanten += s.getCount();
								if (s.is(Items.COD)) kabeljau += s.getCount();
							}
							String text = menue + " Zeiger=" + zeiger.getCount() + "x Inventar: Traenke=" + traenke + " Kabeljau=" + kabeljau + " Diamanten=" + diamanten;
							ctx.getSource().sendSuccess(() -> Component.literal("schutztest shopkaufen: " + text), false);
							return 1;
						})))))
				.then(Commands.literal("benutze").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("pos", BlockPosArgument.blockPos()).then(Commands.argument("seite", StringArgumentType.word())
								.executes(ctx -> benutze(ctx, false))
								.then(Commands.literal("schleichen").executes(ctx -> benutze(ctx, true)))))))
				.then(Commands.literal("abbauen").then(Commands.argument("spieler", EntityArgument.player())
						.then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
							var pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
							boolean ok = p.gameMode.destroyBlock(pos);
							String jetzt = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(p.level().getBlockState(pos).getBlock()).getPath();
							ctx.getSource().sendSuccess(() -> Component.literal("schutztest abbauen: " + (ok ? "abgebaut" : "nicht abgebaut") + ", dort jetzt " + jetzt), false);
							return 1;
						}))))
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
