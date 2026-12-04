package de.fischteich.schutz;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Universal Shops, Menue "Shop-Einstellungen": Shift-Klick auf ein Item im eigenen Inventar uebernimmt es direkt.
 * Shift+Linksklick = Ware, Shift+Rechtsklick = Preis. Kopiert wird das ganze Item (Name, Verzauberungen, Anzahl),
 * wie beim Ablegen mit der Maus; das Item bleibt beim Spieler.
 * Kein Kompilier-Bezug auf Universal Shops/sgui: alles per Name und Reflexion. Fehlt der Mod oder passt etwas nicht,
 * passiert nichts (normales Verhalten), Fehler einmal ins Log.
 */
public final class ShopShift {
	private static final String MENUE = "eu.pb4.sgui.api.containerwrappers.SlotBasedWrapperMenu";
	private static final String EINSTELLUNGEN = "eu.pb4.universalshops.gui.setup.ShopSettingsGui";
	private static final String HALTER = "eu.pb4.universalshops.gui.setup.ItemModificatorGui$ItemStackHolder";
	private static final String TRADE = "eu.pb4.universalshops.trade.";
	private static boolean fehlerGemeldet = false;

	private ShopShift() {}

	/** true = Klick erledigt (Vanilla-Verhalten abbrechen). */
	public static boolean klick(AbstractContainerMenu menue, int slot, int knopf, ServerPlayer p) {
		Einstellungen e = Waechter.einstellungen;
		if (e != null && !e.shopShiftKlick) return false;
		if (!istKlasse(menue.getClass(), MENUE)) return false;
		try {
			Object gui = aufrufen(menue, "getBackingGui");
			if (gui == null || !gui.getClass().getName().equals(EINSTELLUNGEN)) return false;
			int groesse = (int) aufrufen(gui, "getVirtualSize");
			if (slot < groesse || slot >= menue.slots.size()) return false;
			ItemStack item = menue.slots.get(slot).getItem();
			if (item.isEmpty()) return true;

			boolean preis = knopf == 1;
			Object be = gui.getClass().getField("be").get(gui);
			Field feld = be.getClass().getField(preis ? "priceHandler" : "stockHandler");
			Object handler = feld.get(be);
			ClassLoader cl = be.getClass().getClassLoader();
			if (handler.getClass().getName().endsWith("$Invalid")) {
				// frischer Shop: Art noch nicht gewaehlt -> "Items" einstellen, wie der erste Klick auf das Art-Symbol
				Class<?> einzel = Class.forName(TRADE + (preis ? "PriceHandler$SingleItem" : "StockHandler$SingleItem"), true, cl);
				Object def = einzel.getField("DEFINITION").get(null);
				handler = methode(def.getClass(), "createInitial", 1).invoke(def, be);
				feld.set(be, handler);
			}
			Class<?> halter = Class.forName(HALTER, true, cl);
			if (!halter.isInstance(handler)) {
				p.sendSystemMessage(Component.literal(Sprache.t(p,
						preis ? "Shift-Klick geht nur, wenn der Preis in Items bezahlt wird (Symbol links daneben umstellen)."
								: "Shift-Klick geht nur bei der Art „ein bestimmtes Item“ (Symbol links daneben umstellen).",
						preis ? "Shift-click only works when the price is paid in items (switch the icon to the left)."
								: "Shift-click only works for the type \"single item\" (switch the icon to the left)."))
						.withStyle(ChatFormatting.RED));
				menue.broadcastFullState();
				return true;
			}
			ItemStack kopie = item.copy();
			halter.getMethod("setItemStack", ItemStack.class).invoke(handler, kopie);
			((BlockEntity) be).setChanged();
			Method neu = gui.getClass().getDeclaredMethod(preis ? "updatePrice" : "updateStock");
			neu.setAccessible(true);
			neu.invoke(gui);
			try { methode(gui.getClass(), "markDirty", 0).invoke(gui); } catch (Throwable ignoriert) { }
			try { methode(gui.getClass(), "playClickSound", 0).invoke(gui); } catch (Throwable ignoriert) { }
			menue.broadcastFullState();
			p.sendSystemMessage(meldung(p, preis, kopie));
			Schutz.LOG.info("Shop Shift-Klick: {} setzt {} = {}x {}", p.getName().getString(), preis ? "Preis" : "Ware",
					kopie.getCount(), kopie.getHoverName().getString());
			return true;
		} catch (Throwable t) {
			if (!fehlerGemeldet) {
				fehlerGemeldet = true;
				Schutz.LOG.warn("Shop Shift-Klick geht nicht (Universal Shops geaendert?): {}", t.toString());
			}
			return false;
		}
	}

	private static final String KAUFEN = "eu.pb4.universalshops.gui.selling.SingleItemShopGui";
	/** Feld "Kaufen" im Kauf-Menue (9x3, Reihe 2, Spalte 7 = 1*9+6). */
	private static final int KAUF_SLOT = 15;
	private static boolean kaufFehlerGemeldet = false;

	/**
	 * Kauf-Menue: normaler Klick auf "Kaufen" bei einer Ware, die nicht auf ein Feld passt (Anzahl > Stapelgroesse,
	 * z.B. 3 Traenke) -> als Shift-Klick weitergeben, damit die Ware ins Inventar geht statt auf den Mauszeiger.
	 */
	public static net.minecraft.network.protocol.game.ServerboundContainerClickPacket kaufKlick(ServerPlayer p,
			net.minecraft.network.protocol.game.ServerboundContainerClickPacket k) {
		try {
			Einstellungen e = Waechter.einstellungen;
			if (e != null && !e.shopMehrereKaufen) return k;
			if (k.slotNum() != KAUF_SLOT || k.containerInput() != net.minecraft.world.inventory.ContainerInput.PICKUP || k.buttonNum() > 1) return k;
			AbstractContainerMenu m = p.containerMenu;
			if (m.containerId != k.containerId() || !istKlasse(m.getClass(), MENUE)) return k;
			Object gui = aufrufen(m, "getBackingGui");
			if (gui == null || !gui.getClass().getName().equals(KAUFEN)) return k;
			Object be = gui.getClass().getField("be").get(gui);
			Object ware = be.getClass().getField("stockHandler").get(be);
			ItemStack stueck = (ItemStack) ware.getClass().getField("value").get(ware);
			if (stueck.isEmpty() || stueck.getCount() <= stueck.getMaxStackSize()) return k;
			Schutz.LOG.info("Shop-Kauf: {} kauft {}x {} (passt nicht auf ein Feld) -> direkt ins Inventar",
					p.getName().getString(), stueck.getCount(), stueck.getHoverName().getString());
			return new net.minecraft.network.protocol.game.ServerboundContainerClickPacket(k.containerId(), k.stateId(),
					k.slotNum(), (byte) 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, k.changedSlots(), k.carriedItem());
		} catch (Throwable t) {
			if (!kaufFehlerGemeldet) {
				kaufFehlerGemeldet = true;
				Schutz.LOG.warn("Shop-Kauf mehrere Stueck geht nicht (Universal Shops geaendert?): {}", t.toString());
			}
			return k;
		}
	}

	private static Component meldung(ServerPlayer p, boolean preis, ItemStack item) {
		MutableComponent name = Component.empty().append(item.getHoverName()).withStyle(ChatFormatting.YELLOW);
		boolean umbenannt = item.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
		MutableComponent text = Component.literal(Sprache.t(p, preis ? "Preis pro Kauf: " : "Ware pro Kauf: ",
				preis ? "Price per purchase: " : "Item per purchase: ") + item.getCount() + "× ").withStyle(ChatFormatting.GREEN).append(name);
		if (umbenannt) {
			text.append(Component.literal(Sprache.t(p, " (nur genau dieses Item mit diesem Namen)",
					" (only exactly this item with this name)")).withStyle(ChatFormatting.GRAY));
		}
		if (item.getMaxStackSize() < 64) {   // Traenke (1), Enderperlen (16) ...: mehrere pro Kauf ueber das Menue
			text.append(Component.literal(Sprache.t(p, " · Mehrere pro Kauf: das Item im Menü anklicken, dann +",
					" · Several per purchase: click the item in the menu, then +")).withStyle(ChatFormatting.GRAY));
		}
		text.append(Component.literal(Sprache.t(p,
				preis ? " · Shift+Linksklick = Ware" : " · Shift+Rechtsklick = Preis",
				preis ? " · Shift+left-click = item" : " · Shift+right-click = price")).withStyle(ChatFormatting.GRAY));
		return text;
	}

	private static boolean istKlasse(Class<?> c, String name) {
		for (; c != null; c = c.getSuperclass()) if (c.getName().equals(name)) return true;
		return false;
	}

	private static Object aufrufen(Object o, String name) throws Exception {
		return methode(o.getClass(), name, 0).invoke(o);
	}

	/** Sucht eine Methode in der Klasse, ihren Oberklassen und Interfaces (auch nicht-oeffentliche). */
	private static Method methode(Class<?> c, String name, int parameter) throws NoSuchMethodException {
		for (Class<?> k = c; k != null; k = k.getSuperclass()) {
			Method m = suche(k, name, parameter);
			if (m != null) return m;
		}
		throw new NoSuchMethodException(c.getName() + "." + name);
	}

	private static Method suche(Class<?> k, String name, int parameter) {
		for (Method m : k.getDeclaredMethods()) {
			if (m.getName().equals(name) && m.getParameterCount() == parameter && !m.isBridge()) {
				m.setAccessible(true);
				return m;
			}
		}
		for (Class<?> i : k.getInterfaces()) {
			Method m = suche(i, name, parameter);
			if (m != null) return m;
		}
		return null;
	}

	/** Fuer den Selbsttest: Shop-Einstellungen am Block oeffnen. */
	public static String oeffnen(ServerPlayer p, net.minecraft.core.BlockPos pos) {
		BlockEntity be = p.level().getBlockEntity(pos);
		if (be == null) return "kein Block-Entity";
		try {
			// per /setblock gesetzt = ohne Besitzer (Flan stuerzt dann ab) -> Testspieler als Besitzer eintragen
			Field besitzer = be.getClass().getField("owner");
			if (besitzer.get(be) == null) besitzer.set(be, new net.minecraft.server.players.NameAndId(p.getUUID(), p.getName().getString()));
			methode(be.getClass(), "openSettings", 1).invoke(be, p);
			return "offen: " + p.containerMenu.getClass().getSimpleName() + ", slots " + p.containerMenu.slots.size();
		} catch (Throwable t) {
			return "Fehler " + t;
		}
	}

	/** Fuer den Selbsttest: was ist als Ware / Preis eingestellt? */
	public static String stand(net.minecraft.server.level.ServerLevel w, net.minecraft.core.BlockPos pos) {
		BlockEntity be = w.getBlockEntity(pos);
		if (be == null) return "kein Block-Entity";
		try {
			return "Ware=" + beschreiben(be.getClass().getField("stockHandler").get(be))
					+ " Preis=" + beschreiben(be.getClass().getField("priceHandler").get(be));
		} catch (Throwable t) {
			return "Fehler " + t;
		}
	}

	private static String beschreiben(Object handler) {
		String art = handler.getClass().getSimpleName();
		try {
			ItemStack s = (ItemStack) methode(handler.getClass(), "getItemStack", 0).invoke(handler);
			return art + ":" + s.getCount() + "x " + s.getItem() + " '" + s.getHoverName().getString() + "'";
		} catch (Throwable t) {
			return art;
		}
	}
}
