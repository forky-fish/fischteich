package de.fischteich.spass;

import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Streiche auf Zeit. Alles nur ueber Werte, die Minecraft ohnehin an den Client schickt
 * (Attribute, Blickrichtung, Hotbar-Slot, Bewegung) - Spieler brauchen keine Mod.
 * Nach Ablauf (oder beim Abmelden) wird alles zurueckgesetzt; beim Anmelden werden Reste entfernt.
 */
final class Streiche {
	private Streiche() {}

	enum Effekt {
		RUECKWAERTS("rueckwaerts", "W/S und A/D vertauscht (der Server schiebt in die Gegenrichtung)",
				"backwards", "W/S and A/D swapped (the server pushes the other way)"),
		KAMERA("kamera", "Blick dreht und wackelt", "camera", "view turns and shakes"),
		HOTBAR("hotbar", "Hotbar-Slot springt wild hin und her", "hotbar", "hotbar slot jumps around wildly"),
		HAENDE("haende", "Hände kaputt: nichts abbauen, nichts benutzen, nichts anklicken",
				"hands", "broken hands: no mining, no using, no clicking"),
		MOND("mond", "Mondschwerkraft: hohe, langsame Sprünge, kein Fallschaden",
				"moon", "moon gravity: high, slow jumps, no fall damage"),
		WINZIG("winzig", "Spieler wird winzig", "tiny", "player becomes tiny"),
		BETRUNKEN("betrunken", "Übelkeit und leichtes Torkeln", "drunk", "nausea and a little staggering");

		final String name;
		final String text;
		final String nameEn;
		final String textEn;

		Effekt(String name, String text, String nameEn, String textEn) {
			this.name = name;
			this.text = text;
			this.nameEn = nameEn;
			this.textEn = textEn;
		}

		String name(boolean en) {
			return en ? nameEn : name;
		}

		String text(boolean en) {
			return en ? textEn : text;
		}

		Identifier id() {
			return Identifier.fromNamespaceAndPath("fischteich_spass", name);
		}

		static Effekt finden(String n) {
			for (Effekt e : values()) if (e.name.equals(n) || e.nameEn.equals(n) || e.name().equalsIgnoreCase(n)) return e;
			return n.equals("reverse") ? RUECKWAERTS : null;
		}
	}

	static List<String> namen(boolean en) {
		List<String> l = new ArrayList<>();
		for (Effekt e : Effekt.values()) l.add(e.name(en));
		return l;
	}

	private static final Map<UUID, EnumMap<Effekt, Long>> AKTIV = new HashMap<>();
	private static final RandomSource ZUFALL = RandomSource.create();
	private static long jetzt;

	static void starten(ServerPlayer p, Effekt e, int sekunden) {
		AKTIV.computeIfAbsent(p.getUUID(), u -> new EnumMap<>(Effekt.class)).put(e, jetzt + sekunden * 20L);
		switch (e) {
			case RUECKWAERTS -> modifier(p, Attributes.MOVEMENT_SPEED, e, -1.0);
			case HAENDE -> {
				modifier(p, Attributes.BLOCK_INTERACTION_RANGE, e, -1.0);
				modifier(p, Attributes.ENTITY_INTERACTION_RANGE, e, -1.0);
			}
			case MOND -> {
				modifier(p, Attributes.GRAVITY, e, -0.83);
				modifier(p, Attributes.FALL_DAMAGE_MULTIPLIER, e, -1.0);
			}
			case WINZIG -> modifier(p, Attributes.SCALE, e, -0.75);
			case BETRUNKEN -> p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, sekunden * 20 + 40, 0, false, false));
			default -> { }
		}
	}

	static void tick(MinecraftServer server) {
		jetzt = server.getTickCount();
		Iterator<Map.Entry<UUID, EnumMap<Effekt, Long>>> it = AKTIV.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, EnumMap<Effekt, Long>> eintrag = it.next();
			ServerPlayer p = server.getPlayerList().getPlayer(eintrag.getKey());
			if (p == null) {
				it.remove();
				continue;
			}
			Iterator<Map.Entry<Effekt, Long>> ei = eintrag.getValue().entrySet().iterator();
			while (ei.hasNext()) {
				Map.Entry<Effekt, Long> x = ei.next();
				if (jetzt >= x.getValue()) {
					beenden(p, x.getKey());
					ei.remove();
				} else {
					laufen(p, x.getKey());
				}
			}
			if (eintrag.getValue().isEmpty()) it.remove();
		}
	}

	private static void laufen(ServerPlayer p, Effekt e) {
		switch (e) {
			case RUECKWAERTS -> rueckwaerts(p);
			case KAMERA -> {
				if (jetzt % 6 == 0) {
					float dy = (ZUFALL.nextFloat() - 0.5f) * 50f;
					float dx = (ZUFALL.nextFloat() - 0.5f) * 20f;
					p.forceSetRotation(dy, true, dx, true);   // relativ zur aktuellen Blickrichtung
				}
			}
			case HOTBAR -> {
				if (jetzt % 12 == 0) {
					int slot = ZUFALL.nextInt(9);
					p.getInventory().setSelectedSlot(slot);
					p.connection.send(new ClientboundSetHeldSlotPacket(slot));
				}
			}
			case BETRUNKEN -> {
				if (jetzt % 14 == 0 && p.onGround()) {
					double w = ZUFALL.nextDouble() * Math.PI * 2;
					p.push(Math.cos(w) * 0.25, 0, Math.sin(w) * 0.25);
					p.connection.send(new ClientboundSetEntityMotionPacket(p));
				}
			}
			default -> { }
		}
	}

	/** Tasten auslesen (schickt der Client jedem Server) und in die Gegenrichtung schieben. Eigene Laufgeschwindigkeit ist 0. */
	private static void rueckwaerts(ServerPlayer p) {
		Input in = p.getLastClientInput();
		double vor = (in.backward() ? 1 : 0) - (in.forward() ? 1 : 0);   // vertauscht
		double seit = (in.right() ? 1 : 0) - (in.left() ? 1 : 0);        // vertauscht (+ = links)
		if (vor == 0 && seit == 0) return;
		double laenge = Math.sqrt(vor * vor + seit * seit);
		vor /= laenge;
		seit /= laenge;
		double yaw = Math.toRadians(p.getYRot());
		double sin = Math.sin(yaw), cos = Math.cos(yaw);
		double dx = seit * cos - vor * sin;
		double dz = vor * cos + seit * sin;
		double tempo = p.onGround() ? (in.sprint() ? 0.42 : 0.32) : 0.16;
		Vec3 alt = p.getDeltaMovement();
		p.setDeltaMovement(dx * tempo, alt.y, dz * tempo);
		p.connection.send(new ClientboundSetEntityMotionPacket(p));
	}

	private static void beenden(ServerPlayer p, Effekt e) {
		switch (e) {
			case RUECKWAERTS -> weg(p, Attributes.MOVEMENT_SPEED, e);
			case HAENDE -> {
				weg(p, Attributes.BLOCK_INTERACTION_RANGE, e);
				weg(p, Attributes.ENTITY_INTERACTION_RANGE, e);
			}
			case MOND -> {
				weg(p, Attributes.GRAVITY, e);
				weg(p, Attributes.FALL_DAMAGE_MULTIPLIER, e);
				// wer gerade hoch in der Luft ist, soll nicht abstuerzen
				p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
			}
			case WINZIG -> weg(p, Attributes.SCALE, e);
			case BETRUNKEN -> p.removeEffect(MobEffects.NAUSEA);
			default -> { }
		}
	}

	static void alleBeenden(ServerPlayer p) {
		EnumMap<Effekt, Long> m = AKTIV.remove(p.getUUID());
		if (m != null) for (Effekt e : m.keySet()) beenden(p, e);
	}

	/** Beim Anmelden: Reste entfernen (z. B. nach Absturz des Servers mitten im Streich). */
	static void aufraeumen(ServerPlayer p) {
		for (Effekt e : Effekt.values()) {
			for (Holder<Attribute> a : List.of(Attributes.MOVEMENT_SPEED, Attributes.BLOCK_INTERACTION_RANGE,
					Attributes.ENTITY_INTERACTION_RANGE, Attributes.GRAVITY, Attributes.FALL_DAMAGE_MULTIPLIER, Attributes.SCALE)) {
				weg(p, a, e);
			}
		}
	}

	private static void modifier(ServerPlayer p, Holder<Attribute> a, Effekt e, double wert) {
		AttributeInstance i = p.getAttribute(a);
		if (i == null) return;
		i.removeModifier(e.id());
		i.addTransientModifier(new AttributeModifier(e.id(), wert, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	}

	private static void weg(ServerPlayer p, Holder<Attribute> a, Effekt e) {
		AttributeInstance i = p.getAttribute(a);
		if (i != null) i.removeModifier(e.id());
	}
}
