package de.fischteich.heilung;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Merkt sich die Bloecke einer Creeper-Explosion und baut sie nach der Wartezeit Block fuer Block wieder auf.
 * Offene Loecher werden beim Stoppen (und alle 5 Minuten) in "Welt/data/fischteich_heilung.dat" gespeichert.
 */
public final class Heiler {
	public static Einstellungen einstellungen = new Einstellungen();

	/** Entfernen: ohne Drops, ohne dass Kisten ihren Inhalt verlieren, ohne Nachbar-Updates (nichts faellt ab). */
	private static final int ENTFERNEN = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
			| Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
	/** Setzen: gespeicherter Zustand passt schon (Tueren, Zaeune ...), daher keine Form-Updates. */
	private static final int SETZEN = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	private static final int SPEICHERN_ALLE = 20 * 60 * 5;
	private static final String DATEI = "fischteich_heilung.dat";

	private record Eintrag(BlockPos pos, BlockState zustand, CompoundTag daten) {}

	private static final class Loch {
		final ResourceKey<Level> welt;
		long faellig;
		final ArrayDeque<Eintrag> rest = new ArrayDeque<>();
		final List<Eintrag> alle = new ArrayList<>();

		Loch(ResourceKey<Level> welt, long faellig) {
			this.welt = welt;
			this.faellig = faellig;
		}
	}

	private static final List<Loch> LOECHER = new ArrayList<>();
	private static long takt;

	private Heiler() {}

	public static boolean sollHeilen(Entity quelle) {
		return einstellungen.aktiv && quelle != null
				&& einstellungen.quellen.contains(EntityType.getKey(quelle.getType()).toString());
	}

	/** Aus der Explosion: Bloecke merken und ohne Drops entfernen. */
	public static void aufnehmen(ServerLevel level, List<BlockPos> positionen) {
		List<Eintrag> liste = new ArrayList<>();
		for (BlockPos p : positionen) {
			BlockState s = level.getBlockState(p);
			if (s.isAir() || s.getBlock() instanceof LiquidBlock) continue;
			BlockEntity be = level.getBlockEntity(p);
			CompoundTag daten = be == null ? null : be.saveWithFullMetadata(level.registryAccess());
			liste.add(new Eintrag(p.immutable(), s, daten));
		}
		if (liste.isEmpty()) return;
		// erst Fackeln, Tueren usw. entfernen, dann die festen Bloecke
		liste.sort(reihenfolge().reversed());
		for (Eintrag e : liste) {
			level.setBlock(e.pos(), Blocks.AIR.defaultBlockState(), ENTFERNEN);
		}
		// aufbauen: feste Bloecke von unten nach oben, danach alles, was irgendwo dran haengt
		liste.sort(reihenfolge());
		Loch loch = new Loch(level.dimension(), takt + einstellungen.verzoegerungSekunden * 20L);
		loch.rest.addAll(liste);
		loch.alle.addAll(liste);
		LOECHER.add(loch);
	}

	private static Comparator<Eintrag> reihenfolge() {
		return Comparator.<Eintrag>comparingInt(e -> e.zustand().isSolidRender() ? 0 : 1)
				.thenComparingInt(e -> e.pos().getY());
	}

	public static void takt(MinecraftServer server) {
		takt++;
		if (takt % SPEICHERN_ALLE == 0 && !LOECHER.isEmpty()) speichern(server);
		if (LOECHER.isEmpty() || takt % einstellungen.ticksProBlock != 0) return;
		Iterator<Loch> it = LOECHER.iterator();
		while (it.hasNext()) {
			Loch loch = it.next();
			if (takt < loch.faellig) continue;
			ServerLevel level = server.getLevel(loch.welt);
			if (level == null) {
				it.remove();
				continue;
			}
			Eintrag e = loch.rest.peekFirst();
			if (e == null || !level.isLoaded(e.pos())) continue;   // Gegend nicht geladen: warten, bis jemand da ist
			loch.rest.pollFirst();
			if (!e.zustand().getCollisionShape(level, e.pos()).isEmpty()
					&& !level.getEntitiesOfClass(LivingEntity.class, new AABB(e.pos())).isEmpty()) {
				loch.rest.addLast(e);   // jemand steht im Weg: spaeter nochmal
				continue;
			}
			setzen(level, e);
			if (loch.rest.isEmpty()) {
				for (Eintrag a : loch.alle) {
					level.updateNeighborsAt(a.pos(), a.zustand().getBlock(), null);
				}
				it.remove();
			}
		}
	}

	private static void setzen(ServerLevel level, Eintrag e) {
		BlockState jetzt = level.getBlockState(e.pos());
		if (!jetzt.isAir() && !jetzt.canBeReplaced()) {
			abwerfen(level, e);   // inzwischen hat dort jemand gebaut: Block als Item hinlegen
			return;
		}
		level.setBlock(e.pos(), e.zustand(), SETZEN);
		if (e.daten() != null) {
			BlockEntity be = level.getBlockEntity(e.pos());
			if (be != null) {
				be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), e.daten()));
				be.setChanged();
				level.sendBlockUpdated(e.pos(), e.zustand(), e.zustand(), Block.UPDATE_CLIENTS);
			}
		}
		level.playSound(null, e.pos(), e.zustand().getSoundType().getPlaceSound(), SoundSource.BLOCKS,
				0.35f, 0.8f + level.getRandom().nextFloat() * 0.4f);
	}

	private static void abwerfen(ServerLevel level, Eintrag e) {
		ItemStack stack = new ItemStack(e.zustand().getBlock());
		if (!stack.is(Items.AIR)) Block.popResource(level, e.pos(), stack);
		if (e.daten() != null) {
			BlockEntity be = BlockEntity.loadStatic(e.pos(), e.zustand(), e.daten(), level.registryAccess());
			if (be instanceof Container c) Containers.dropContents(level, e.pos(), c);
		}
	}

	public static int jetztHeilen() {
		for (Loch l : LOECHER) l.faellig = takt;
		return LOECHER.size();
	}

	public static String status(boolean en) {
		int bloecke = LOECHER.stream().mapToInt(l -> l.rest.size()).sum();
		if (en) return "Creeper healing " + (einstellungen.aktiv ? "on" : "off") + " · " + LOECHER.size() + " holes, " + bloecke
				+ " blocks waiting · delay " + einstellungen.verzoegerungSekunden + " s · sources " + einstellungen.quellen;
		return "Creeper-Heilung " + (einstellungen.aktiv ? "an" : "aus") + " · " + LOECHER.size() + " Löcher, "
				+ bloecke + " Blöcke warten · Wartezeit " + einstellungen.verzoegerungSekunden + " s · Quellen "
				+ einstellungen.quellen;
	}

	// ------------------------------------------------------------ Speichern / Laden

	private static Path datei(MinecraftServer server) {
		return server.getWorldPath(LevelResource.DATA).resolve(DATEI);
	}

	public static void speichern(MinecraftServer server) {
		Path pfad = datei(server);
		try {
			if (LOECHER.isEmpty()) {
				Files.deleteIfExists(pfad);
				return;
			}
			ListTag loecher = new ListTag();
			for (Loch l : LOECHER) {
				CompoundTag t = new CompoundTag();
				t.putString("welt", l.welt.identifier().toString());
				t.putLong("wartezeit", Math.max(0, l.faellig - takt));
				ListTag bloecke = new ListTag();
				for (Eintrag e : l.rest) {
					CompoundTag b = new CompoundTag();
					b.putLong("pos", e.pos().asLong());
					b.put("zustand", NbtUtils.writeBlockState(e.zustand()));
					if (e.daten() != null) b.put("daten", e.daten());
					bloecke.add(b);
				}
				t.put("bloecke", bloecke);
				loecher.add(t);
			}
			CompoundTag wurzel = new CompoundTag();
			wurzel.put("loecher", loecher);
			Files.createDirectories(pfad.getParent());
			NbtIo.writeCompressed(wurzel, pfad);
		} catch (Exception ex) {
			Heilung.LOG.error("Konnte offene Creeper-Löcher nicht speichern", ex);
		}
	}

	public static void laden(MinecraftServer server) {
		LOECHER.clear();
		takt = 0;
		Path pfad = datei(server);
		if (!Files.exists(pfad)) return;
		try {
			CompoundTag wurzel = NbtIo.readCompressed(pfad, NbtAccounter.unlimitedHeap());
			HolderGetter<Block> bloeckeReg = server.registryAccess().lookupOrThrow(Registries.BLOCK);
			ListTag loecher = wurzel.getListOrEmpty("loecher");
			int anzahl = 0;
			for (int i = 0; i < loecher.size(); i++) {
				CompoundTag t = loecher.getCompoundOrEmpty(i);
				ResourceKey<Level> welt = ResourceKey.create(Registries.DIMENSION, Identifier.parse(t.getStringOr("welt", "minecraft:overworld")));
				Loch l = new Loch(welt, t.getLongOr("wartezeit", 0));
				ListTag bloecke = t.getListOrEmpty("bloecke");
				for (int k = 0; k < bloecke.size(); k++) {
					CompoundTag b = bloecke.getCompoundOrEmpty(k);
					Eintrag e = new Eintrag(BlockPos.of(b.getLongOr("pos", 0)),
							NbtUtils.readBlockState(bloeckeReg, b.getCompoundOrEmpty("zustand")),
							b.getCompound("daten").orElse(null));
					l.rest.add(e);
					l.alle.add(e);
				}
				if (!l.rest.isEmpty()) {
					LOECHER.add(l);
					anzahl += l.rest.size();
				}
			}
			Heilung.LOG.info("{} offene Creeper-Löcher mit {} Blöcken geladen", LOECHER.size(), anzahl);
		} catch (Exception ex) {
			Heilung.LOG.error("Konnte {} nicht lesen", pfad, ex);
		}
	}
}
