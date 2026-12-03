package de.fischteich.schutz;

import me.lucko.fabric.api.permissions.v0.Permissions;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;

import java.util.UUID;

/**
 * Universal Shops: die Kiste (bzw. der Behaelter), an der ein Shop-Kopf haengt, ist das Warenlager des Shops.
 * Ausserhalb eines Flan-Claims koennte sie jeder oeffnen und leerraeumen. Hier wird sie fuer alle ausser dem
 * Shop-Besitzer (und Admins/Owner) gesperrt:
 *  - oeffnen (auch die andere Haelfte einer Doppelkiste),
 *  - abbauen,
 *  - darunter bauen (Trichter / Schienen fuer Trichterlore wuerden die Kiste von unten leeren),
 *  - eine Kiste daneben stellen, die sich mit der Shop-Kiste verbinden wuerde,
 *  - einen eigenen Shop-Kopf an eine fremde Shop-Kiste haengen (sonst verkauft man die Ware eines anderen).
 * Kein Kompilier-Bezug auf Universal Shops: Klasse und Felder per Name (aus dem GitHub-Quellcode, main = 1.16.0+26.3).
 */
public final class ShopKiste {
	private static final String SHOP_BE = "eu.pb4.universalshops.registry.TradeShopBlockEntity";
	private static final String SHOP_BLOCK = "universal_shops:trade_block";
	private static boolean fehlerGemeldet = false;

	private ShopKiste() {}

	/** Gesperrter Shop zu einem Behaelter: Besitzer-UUID und -Name. */
	record Shop(UUID besitzer, String name) {}

	static void registrieren() {
		UseBlockCallback.EVENT.register(ShopKiste::benutzen);
		PlayerBlockBreakEvents.BEFORE.register((w, spieler, pos, zustand, be) -> {
			if (!(spieler instanceof ServerPlayer p) || !an()) return true;
			Shop s = shopVon(w, pos);
			if (s == null || darf(p, s)) return true;
			melden(p, s, "abbauen", "Nur %s darf die Shop-Kiste abbauen.", "Only %s can break this shop chest.");
			return false;
		});
	}

	private static boolean an() {
		Einstellungen e = Waechter.einstellungen;
		return e == null || e.shopKisteSperren;
	}

	private static InteractionResult benutzen(Player spieler, Level w, InteractionHand hand, BlockHitResult treffer) {
		if (w.isClientSide() || !(spieler instanceof ServerPlayer p) || !an()) return InteractionResult.PASS;
		try {
			BlockPos pos = treffer.getBlockPos();
			ItemStack item = p.getItemInHand(hand);
			boolean setzt = item.getItem() instanceof BlockItem;
			// Schleichen mit einem Block in der Hand oeffnet nichts, sondern setzt den Block
			boolean oeffnet = !(p.isSecondaryUseActive() && !item.isEmpty());
			if (oeffnet) {
				Shop s = shopVon(w, pos);
				if (s != null && !darf(p, s)) {
					melden(p, s, "oeffnen", "Diese Kiste gehört zum Shop von %s. Kaufen: Rechtsklick auf den Shop-Kopf.",
							"This chest belongs to %s's shop. To buy, right-click the shop head.");
					return InteractionResult.FAIL;
				}
			}
			if (setzt) {
				InteractionResult r = setzen(p, w, hand, item, treffer);
				if (r != null) return r;
			}
		} catch (Throwable t) {
			fehler(t);
		}
		return InteractionResult.PASS;
	}

	/** Pruefung beim Setzen eines Blocks; null = erlaubt. */
	private static InteractionResult setzen(ServerPlayer p, Level w, InteractionHand hand, ItemStack item, BlockHitResult treffer) {
		BlockPlaceContext ctx = new BlockPlaceContext(p, hand, item, treffer);
		if (!ctx.canPlace()) return null;
		BlockPos ziel = ctx.getClickedPos();
		// 1. direkt unter einer Shop-Kiste (Trichter, Schiene fuer Trichterlore, ...)
		Shop unten = shopVon(w, ziel.above());
		if (unten != null && !darf(p, unten)) {
			melden(p, unten, "darunter bauen", "Unter der Shop-Kiste von %s darf nur der Besitzer bauen.",
					"Only the owner may build below %s's shop chest.");
			return InteractionResult.FAIL;
		}
		BlockState neu = ((BlockItem) item.getItem()).getBlock().getStateForPlacement(ctx);
		if (neu == null) return null;
		// 2. Kiste, die sich mit einer Shop-Kiste verbinden wuerde
		if (neu.getBlock() instanceof ChestBlock && neu.hasProperty(ChestBlock.TYPE) && neu.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			Shop s = shopVon(w, ziel.relative(ChestBlock.getConnectedDirection(neu)));
			if (s != null && !darf(p, s)) {
				melden(p, s, "Kiste verbinden", "Deine Kiste würde sich mit der Shop-Kiste von %s verbinden. Stell sie woanders hin.",
						"Your chest would join %s's shop chest. Place it somewhere else.");
				return InteractionResult.FAIL;
			}
		}
		// 3. eigener Shop-Kopf an einer fremden Shop-Kiste
		if (SHOP_BLOCK.equals(BuiltInRegistries.BLOCK.getKey(neu.getBlock()).toString())) {
			for (var eig : neu.getProperties()) {
				if (eig.getName().equals("attachment") && neu.getValue(eig) instanceof Direction d) {
					Shop s = shopVon(w, ziel.relative(d));
					if (s != null && !s.besitzer().equals(p.getUUID()) && !admin(p)) {
						melden(p, s, "fremden Shop anhaengen", "Diese Kiste gehört schon zum Shop von %s.",
								"That chest already belongs to %s's shop.");
						return InteractionResult.FAIL;
					}
				}
			}
		}
		return null;
	}

	/** Shop, dessen Warenlager der Block an pos ist (auch ueber die andere Haelfte einer Doppelkiste); null = keiner. */
	static Shop shopVon(Level w, BlockPos pos) {
		Shop s = shopDirekt(w, pos);
		if (s != null) return s;
		BlockState st = w.getBlockState(pos);
		if (st.getBlock() instanceof ChestBlock && st.hasProperty(ChestBlock.TYPE) && st.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			return shopDirekt(w, pos.relative(ChestBlock.getConnectedDirection(st)));
		}
		return null;
	}

	private static Shop shopDirekt(Level w, BlockPos pos) {
		for (Direction d : Direction.values()) {
			BlockPos n = pos.relative(d);
			if (!w.isLoaded(n)) continue;
			BlockEntity be = w.getBlockEntity(n);
			if (be == null || !be.getClass().getName().equals(SHOP_BE)) continue;
			try {
				Object lager = be.getClass().getField("containerPos").get(be);
				if (!pos.equals(lager)) continue;
				Object besitzer = be.getClass().getField("owner").get(be);
				if (besitzer instanceof net.minecraft.server.players.NameAndId b) return new Shop(b.id(), b.name());
			} catch (Throwable t) {
				fehler(t);
			}
		}
		return null;
	}

	private static boolean darf(ServerPlayer p, Shop s) {
		return s.besitzer().equals(p.getUUID()) || admin(p);
	}

	private static boolean admin(ServerPlayer p) {
		return Permissions.check(p, "fischteich.shopkiste.alle", 3);
	}

	private static void melden(ServerPlayer p, Shop s, String was, String de, String en) {
		p.sendSystemMessage(Component.literal("🔒 " + String.format(Sprache.t(p, de, en), s.name())).withStyle(ChatFormatting.RED));
		Schutz.LOG.info("Shop-Kiste gesperrt: {} wollte {} (Shop von {})", p.getName().getString(), was, s.name());
	}

	private static void fehler(Throwable t) {
		if (!fehlerGemeldet) {
			fehlerGemeldet = true;
			Schutz.LOG.warn("Shop-Kiste: Pruefung geht nicht (Universal Shops geaendert?): {}", t.toString());
		}
	}
}
