package de.fischteich.spass;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Spuk nur fuer einen Spieler: Figuren werden NUR an diesen einen Spieler geschickt (nicht in die Welt gesetzt),
 * haben keine Hitbox auf dem Server, machen keinen Schaden und veraendern keine Bloecke. Geraeusche hoert nur er.
 */
final class Spuk {
	private Spuk() {}

	enum Art {
		HEROBRINE("herobrine", "steht weit weg am Rand des Blickfelds – schaut man hin oder kommt näher, ist er weg",
				"herobrine", "stands far away at the edge of view – look at him or come closer and he is gone"),
		AUGEN("augen", "zwei leuchtende Augen in der Nähe, die zurückstarren und dann verschwinden",
				"eyes", "two glowing eyes nearby that stare back and then vanish"),
		SCHRITTE("schritte", "Schritte hinter dem Spieler, die näher kommen", "steps", "footsteps behind the player, coming closer"),
		FLUESTERN("fluestern", "Höhlengeräusch und kurz Dunkelheit", "whisper", "cave sound and a moment of darkness"),
		NACHT("nacht", "alles gemischt, in Abständen", "night", "everything mixed, now and then");

		final String name;
		final String text;
		final String nameEn;
		final String textEn;

		Art(String name, String text, String nameEn, String textEn) {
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

		static Art finden(String n) {
			for (Art a : values()) if (a.name.equals(n) || a.nameEn.equals(n) || a.name().equalsIgnoreCase(n)) return a;
			return switch (n) {
				case "footsteps" -> SCHRITTE;
				case "all" -> NACHT;
				default -> null;
			};
		}
	}

	static List<String> namen(boolean en) {
		List<String> l = new ArrayList<>();
		for (Art a : Art.values()) l.add(a.name(en));
		return l;
	}

	/** Eine sichtbare Figur (nur beim Opfer). */
	private record Figur(int id, Vec3 pos, boolean herobrine, long seit) {}

	private static final class Sitzung {
		final Art art;
		final long ende;
		long naechstes;
		Figur figur;
		long angeschautSeit = -1;
		int schritteRest;
		Vec3 schrittRichtung;

		Sitzung(Art art, long ende, long naechstes) {
			this.art = art;
			this.ende = ende;
			this.naechstes = naechstes;
		}
	}

	private static final Map<UUID, Sitzung> AKTIV = new HashMap<>();
	private static final RandomSource ZUFALL = RandomSource.create();
	private static long jetzt;

	static void starten(ServerPlayer p, Art art, int sekunden) {
		beenden(p);
		AKTIV.put(p.getUUID(), new Sitzung(art, jetzt + sekunden * 20L, jetzt + 20 + ZUFALL.nextInt(40)));
	}

	static void beenden(ServerPlayer p) {
		Sitzung s = AKTIV.remove(p.getUUID());
		if (s != null && s.figur != null) weg(p, s);
	}

	static void tick(MinecraftServer server) {
		jetzt = server.getTickCount();
		Iterator<Map.Entry<UUID, Sitzung>> it = AKTIV.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Sitzung> e = it.next();
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			Sitzung s = e.getValue();
			if (p == null) {
				it.remove();
				continue;
			}
			if (s.figur != null) figurPruefen(p, s);
			if (s.schritteRest > 0 && jetzt % 7 == 0) schritt(p, s);
			if (jetzt >= s.ende) {
				if (s.figur != null) weg(p, s);
				it.remove();
				continue;
			}
			if (s.figur == null && s.schritteRest == 0 && jetzt >= s.naechstes) ereignis(p, s);
		}
	}

	// ------------------------------------------------------------ Ereignisse

	private static void ereignis(ServerPlayer p, Sitzung s) {
		Art a = s.art;
		if (a == Art.NACHT) {
			Art[] wahl = {Art.HEROBRINE, Art.AUGEN, Art.SCHRITTE, Art.FLUESTERN, Art.HEROBRINE};
			a = wahl[ZUFALL.nextInt(wahl.length)];
		}
		boolean ok = switch (a) {
			case HEROBRINE -> herobrine(p, s);
			case AUGEN -> augen(p, s);
			case SCHRITTE -> {
				s.schritteRest = 6;
				Vec3 blick = flach(p.getLookAngle());
				s.schrittRichtung = blick.scale(-1);
				yield true;
			}
			case FLUESTERN -> {
				ton(p, SoundEvents.AMBIENT_CAVE, p.position(), 1f, 0.8f + ZUFALL.nextFloat() * 0.4f);
				p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0, false, false));
				yield true;
			}
			default -> true;
		};
		int pause = switch (s.art) {
			case HEROBRINE -> 300 + ZUFALL.nextInt(300);
			case AUGEN -> 200 + ZUFALL.nextInt(200);
			case NACHT -> 300 + ZUFALL.nextInt(500);
			default -> 160 + ZUFALL.nextInt(200);
		};
		s.naechstes = jetzt + (ok ? pause : 40);   // kein Platz gefunden -> bald nochmal versuchen
	}

	private static boolean herobrine(ServerPlayer p, Sitzung s) {
		Einstellungen e = Einstellungen.aktuell;
		Vec3 ort = platzSuchen(p, e.herobrineMin, e.herobrineMax, 55, 125);
		if (ort == null) return false;
		float yaw = blickZu(ort, p.position());
		String nbt = "{profile:" + snbt(e.herobrineSkin) + ",hide_description:1b,immovable:1b}";
		Entity f = figurBauen(p.level(), EntityTypes.MANNEQUIN, nbt, ort, yaw);
		if (f == null) return false;
		zeigen(p, f, ort, yaw);
		s.figur = new Figur(f.getId(), ort, true, jetzt);
		s.angeschautSeit = -1;
		return true;
	}

	private static boolean augen(ServerPlayer p, Sitzung s) {
		Vec3 boden = platzSuchen(p, 7, 13, 0, 70);
		if (boden == null) return false;
		Vec3 ort = boden.add(0, 1.45, 0);
		String nbt = "{text:{text:\"●  ●\",color:\"#FFFFFF\"},billboard:\"center\",background:0,"
				+ "brightness:{block:15,sky:15},shadow:0b,"
				+ "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[0.9f,0.9f,0.9f]}}";
		Entity f = figurBauen(p.level(), EntityTypes.TEXT_DISPLAY, nbt, ort, 0);
		if (f == null) return false;
		zeigen(p, f, ort, 0);
		s.figur = new Figur(f.getId(), ort, false, jetzt);
		s.angeschautSeit = -1;
		return true;
	}

	/** Verschwinden: zu nah, zu lange angeschaut, oder Zeit um. */
	private static void figurPruefen(ServerPlayer p, Sitzung s) {
		Figur f = s.figur;
		Vec3 auge = p.getEyePosition();
		Vec3 ziel = f.herobrine() ? f.pos().add(0, 1.6, 0) : f.pos();
		double abstand = auge.distanceTo(ziel);
		Vec3 zuFigur = ziel.subtract(auge).normalize();
		double winkel = Math.toDegrees(Math.acos(Mth.clamp(p.getLookAngle().dot(zuFigur), -1, 1)));
		boolean schautHin = winkel < (f.herobrine() ? 14 : 10);
		long alter = jetzt - f.seit();

		if (f.herobrine()) {
			// erst nach 1 s reagieren, damit man ihn ueberhaupt kurz sieht
			if (alter > 20 && (schautHin || abstand < Einstellungen.aktuell.herobrineVerschwindet) || alter > 20 * 25) {
				weg(p, s);
				if (ZUFALL.nextInt(3) == 0) ton(p, SoundEvents.AMBIENT_CAVE, p.position(), 0.8f, 0.6f);
			}
		} else {
			if (schautHin && s.angeschautSeit < 0) s.angeschautSeit = jetzt;
			boolean genugGestarrt = s.angeschautSeit >= 0 && jetzt - s.angeschautSeit > 30;
			if (abstand < 5 || genugGestarrt || alter > 20 * 20) weg(p, s);
		}
	}

	private static void schritt(ServerPlayer p, Sitzung s) {
		double entfernung = 1.5 + s.schritteRest * 0.6;    // kommt naeher
		Vec3 ort = p.position().add(s.schrittRichtung.scale(entfernung)).add(0, 0.1, 0);
		BlockState unten = p.level().getBlockState(BlockPos.containing(ort).below());
		SoundEvent klang = unten.isAir() ? SoundEvents.STONE_STEP : unten.getSoundType().getStepSound();
		ton(p, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(klang), ort, 0.7f, 0.9f + ZUFALL.nextFloat() * 0.2f);
		s.schritteRest--;
	}

	// ------------------------------------------------------------ Hilfen

	/** Bodenplatz im Abstand min..max, seitlich vom Blick (Winkel vonGrad..bisGrad links oder rechts). */
	private static Vec3 platzSuchen(ServerPlayer p, int min, int max, int vonGrad, int bisGrad) {
		ServerLevel level = p.level();
		Vec3 blick = flach(p.getLookAngle());
		double blickWinkel = Math.atan2(blick.z, blick.x);
		for (int versuch = 0; versuch < 12; versuch++) {
			double grad = vonGrad + ZUFALL.nextDouble() * (bisGrad - vonGrad);
			if (ZUFALL.nextBoolean()) grad = -grad;
			double w = blickWinkel + Math.toRadians(grad);
			double r = min + ZUFALL.nextDouble() * (max - min);
			int x = Mth.floor(p.getX() + Math.cos(w) * r);
			int z = Mth.floor(p.getZ() + Math.sin(w) * r);
			if (!level.hasChunkAt(new BlockPos(x, p.getBlockY(), z))) continue;
			for (int dy = 6; dy >= -10; dy--) {
				BlockPos boden = new BlockPos(x, p.getBlockY() + dy, z);
				if (level.getBlockState(boden).isFaceSturdy(level, boden, net.minecraft.core.Direction.UP)
						&& level.getBlockState(boden.above()).getCollisionShape(level, boden.above()).isEmpty()
						&& level.getBlockState(boden.above(2)).getCollisionShape(level, boden.above(2)).isEmpty()
						&& level.getFluidState(boden.above()).isEmpty()) {
					return new Vec3(x + 0.5, boden.getY() + 1, z + 0.5);
				}
			}
		}
		return null;
	}

	private static Entity figurBauen(ServerLevel level, EntityType<?> typ, String nbt, Vec3 ort, float yaw) {
		try {
			CompoundTag tag = TagParser.parseCompoundFully(nbt);
			Entity f = EntityType.loadEntityRecursive(typ, tag, level, EntitySpawnReason.COMMAND, x -> x);
			if (f == null) return null;
			f.snapTo(ort.x, ort.y, ort.z, yaw, 0);
			f.setYHeadRot(yaw);
			return f;   // wird NICHT in die Welt gesetzt
		} catch (Exception ex) {
			Spass.LOG.warn("Spuk-Figur konnte nicht gebaut werden: {}", ex.toString());
			return null;
		}
	}

	private static final boolean TEST = Boolean.getBoolean("fischteich.spass.selbsttest");

	private static void zeigen(ServerPlayer p, Entity f, Vec3 ort, float yaw) {
		if (TEST) Spass.LOG.info("spuktest: {} fuer {} bei {} (Abstand {}), Daten {}", f.getType().toShortString(), p.getScoreboardName(),
				ort, Math.round(ort.distanceTo(p.position())), f.getEntityData().getNonDefaultValues());
		p.connection.send(new ClientboundAddEntityPacket(f.getId(), f.getUUID(), ort.x, ort.y, ort.z, 0f, yaw,
				f.getType(), 0, Vec3.ZERO, yaw));
		List<SynchedEntityData.DataValue<?>> daten = f.getEntityData().getNonDefaultValues();
		if (daten != null && !daten.isEmpty()) p.connection.send(new ClientboundSetEntityDataPacket(f.getId(), daten));
		p.connection.send(new ClientboundRotateHeadPacket(f, (byte) Mth.floor(yaw * 256f / 360f)));
	}

	private static void weg(ServerPlayer p, Sitzung s) {
		if (s.figur == null) return;
		p.connection.send(new ClientboundRemoveEntitiesPacket(s.figur.id()));
		if (TEST) Spass.LOG.info("spuktest: Figur weg nach {} Ticks", jetzt - s.figur.seit());
		s.figur = null;
		s.angeschautSeit = -1;
	}

	private static void ton(ServerPlayer p, Holder<SoundEvent> klang, Vec3 ort, float laut, float hoehe) {
		if (TEST) Spass.LOG.info("spuktest: Ton {} bei {}", klang.getRegisteredName(), ort);
		p.connection.send(new ClientboundSoundPacket(klang, SoundSource.AMBIENT, ort.x, ort.y, ort.z, laut, hoehe, ZUFALL.nextLong()));
	}

	private static Vec3 flach(Vec3 v) {
		Vec3 f = new Vec3(v.x, 0, v.z);
		return f.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : f.normalize();
	}

	/** Minecraft-Yaw, mit dem man von "von" nach "nach" schaut. */
	private static float blickZu(Vec3 von, Vec3 nach) {
		double dx = nach.x - von.x, dz = nach.z - von.z;
		return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
	}

	private static String snbt(String s) {
		return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
	}
}
