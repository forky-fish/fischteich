package de.fischteich.schutz;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.level.storage.LevelResource;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Geteiltes Notizbuch: ein Buch mit Feder, das fuer alle denselben Inhalt hat.
 * Erkennungszeichen am Item: custom_data {fischteich_notizbuch:1b} (gibt das Datapack mit /trigger notizbuch).
 * Der Inhalt liegt in der Welt (fischteich-notizbuch.json); jede Sekunde bekommen alle Exemplare
 * in Inventar und Endertruhe der Spieler den aktuellen Stand. Signieren geht nicht.
 */
public final class Notizbuch {
	public static final String MARKE = "fischteich_notizbuch";
	private static final String VERSION = "fischteich_notizbuch_v";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final DateTimeFormatter ZEIT = DateTimeFormatter.ofPattern("dd.MM. HH:mm");
	/** Schreibt ein anderer innerhalb dieser Zeit, gibt es einen Hinweis (moeglicherweise ueberschrieben). */
	private static final long KONFLIKT_MS = 5 * 60 * 1000;

	/** Gespeicherter Stand. */
	static final class Stand {
		int version = 0;
		List<String> seiten = new ArrayList<>();
		String zuletzt = "";
		long zeitMs = 0;
		List<Fassung> verlauf = new ArrayList<>();
	}

	/** Alte Fassung (vor einer Aenderung). */
	static final class Fassung {
		int version;
		String zeit;
		String spieler;
		List<String> seiten;
	}

	private static Stand stand = new Stand();
	private static Path datei;

	private Notizbuch() {}

	public static void registrieren() {
		ServerLifecycleEvents.SERVER_STARTED.register(Notizbuch::laden);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (!Waechter.einstellungen.notizbuch || server.getTickCount() % 20 != 11) return;
			for (ServerPlayer p : server.getPlayerList().getPlayers()) abgleichen(p);
		});
	}

	public static boolean istNotizbuch(ItemStack stack) {
		if (stack.isEmpty() || !stack.is(Items.WRITABLE_BOOK)) return false;
		CustomData d = stack.get(DataComponents.CUSTOM_DATA);
		return d != null && d.copyTag().getBooleanOr(MARKE, false);
	}

	private static int versionVon(ItemStack stack) {
		CustomData d = stack.get(DataComponents.CUSTOM_DATA);
		return d == null ? -1 : d.copyTag().getIntOr(VERSION, -1);
	}

	/** Alle Notizbuecher eines Spielers auf den aktuellen Stand bringen. */
	public static void abgleichen(ServerPlayer p) {
		abgleichen(p.getInventory());
		abgleichen(p.getEnderChestInventory());
		ItemStack maus = p.containerMenu.getCarried();
		if (istNotizbuch(maus) && versionVon(maus) != stand.version) {
			setzen(maus);
			p.containerMenu.broadcastChanges();
		}
	}

	private static void abgleichen(Container c) {
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack s = c.getItem(i);
			if (istNotizbuch(s) && versionVon(s) != stand.version) {
				setzen(s);
				c.setChanged();
			}
		}
	}

	private static void setzen(ItemStack s) {
		List<Filterable<String>> seiten = new ArrayList<>();
		for (String t : stand.seiten) seiten.add(Filterable.passThrough(t));
		s.set(DataComponents.WRITABLE_BOOK_CONTENT, new WritableBookContent(seiten));
		int v = stand.version;
		CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putInt(VERSION, v));
	}

	/** Nach dem Bearbeiten (Buch geschlossen): Inhalt uebernehmen. Aufruf aus NotizbuchMixin. */
	public static void bearbeitet(ServerPlayer p, ItemStack stack) {
		if (!Waechter.einstellungen.notizbuch || !istNotizbuch(stack)) return;
		WritableBookContent inhalt = stack.get(DataComponents.WRITABLE_BOOK_CONTENT);
		List<String> neu = new ArrayList<>();
		if (inhalt != null) inhalt.getPages(false).forEach(neu::add);
		while (!neu.isEmpty() && neu.get(neu.size() - 1).isBlank()) neu.remove(neu.size() - 1);
		int alteVersion = versionVon(stack);
		if (neu.equals(stand.seiten)) {
			setzen(stack);
			return;
		}
		String name = p.getName().getString();
		// Ob jemand das Buch schon offen hatte, als ein anderer gespeichert hat, sieht der Server nicht (Oeffnen passiert
		// nur im Client). Darum: hat in den letzten Minuten ein ANDERER geschrieben, immer warnen - sein Stand bleibt im Verlauf.
		boolean andererKuerzlich = !stand.zuletzt.isEmpty() && !stand.zuletzt.equals(name)
				&& (alteVersion != stand.version || System.currentTimeMillis() - stand.zeitMs < KONFLIKT_MS);
		if (andererKuerzlich) {
			p.sendSystemMessage(Component.literal(Sprache.t(p,
					"Achtung: " + stand.zuletzt + " hat gerade auch ins Notizbuch geschrieben. Dein Text gilt jetzt. "
							+ "Fehlt etwas von " + stand.zuletzt + ", kann das Team den Stand davor zurückholen (/notizbuch verlauf).",
					"Note: " + stand.zuletzt + " also wrote in the notebook just now. Your text counts now. "
							+ "If something from " + stand.zuletzt + " is missing, the team can bring back the previous state (/notebook history)."))
					.withStyle(ChatFormatting.YELLOW));
			ServerPlayer anderer = p.level().getServer().getPlayerList().getPlayerByName(stand.zuletzt);
			if (anderer != null) anderer.sendSystemMessage(Component.literal(Sprache.t(anderer,
					name + " hat das Notizbuch gleich nach dir geändert – schau nach, ob dein Text noch drin ist.",
					name + " changed the notebook right after you – check that your text is still in it.")).withStyle(ChatFormatting.YELLOW));
		}
		merken(stand.zuletzt.isEmpty() ? "?" : stand.zuletzt);
		stand.seiten = neu;
		stand.zuletzt = name;
		stand.zeitMs = System.currentTimeMillis();
		stand.version++;
		speichern();
		setzen(stack);
		Schutz.LOG.info("Notizbuch: {} hat geschrieben ({} Seiten, Fassung {})", name, neu.size(), stand.version);
	}

	/** Signieren verhindern - das Notizbuch bleibt fuer alle offen. */
	public static void signierenAbgelehnt(ServerPlayer p) {
		p.sendSystemMessage(Component.literal(Sprache.t(p,
				"Das Notizbuch kann man nicht signieren. Es bleibt für alle zum Schreiben offen.",
				"The notebook can't be signed. It stays open for everyone to write in.")).withStyle(ChatFormatting.YELLOW));
		p.inventoryMenu.sendAllDataToRemote();
	}

	private static void merken(String vorher) {
		Fassung f = new Fassung();
		f.version = stand.version;
		f.zeit = LocalDateTime.now().format(ZEIT);
		f.spieler = vorher;
		f.seiten = new ArrayList<>(stand.seiten);
		stand.verlauf.add(0, f);
		int max = Math.max(1, Waechter.einstellungen.notizbuchVerlauf);
		while (stand.verlauf.size() > max) stand.verlauf.remove(stand.verlauf.size() - 1);
	}

	// ---------------- Speichern

	private static void laden(MinecraftServer server) {
		// ausserhalb der Welt (fischteich-behalten/), damit das Notizbuch ein Zuruecksetzen der Welt (Glaubenskrieg) ueberlebt
		Path alt = server.getWorldPath(LevelResource.ROOT).resolve("fischteich-notizbuch.json");
		datei = ChatVerlauf.ORDNER.resolve("fischteich-notizbuch.json");
		try {
			Files.createDirectories(ChatVerlauf.ORDNER);
			if (Files.exists(alt) && !Files.exists(datei)) {
				Files.move(alt, datei);
				Schutz.LOG.info("Notizbuch aus der Welt nach {} verschoben", datei);
			}
		} catch (Exception e) {
			Schutz.LOG.error("Notizbuch: Ordner {} geht nicht: {}", ChatVerlauf.ORDNER, e.toString());
		}
		stand = new Stand();
		try {
			if (Files.exists(datei)) {
				try (Reader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
					Stand s = GSON.fromJson(r, Stand.class);
					if (s != null) stand = s;
				}
			}
		} catch (Exception e) {
			Schutz.LOG.error("Notizbuch konnte nicht gelesen werden: {}", e.toString());
		}
		if (stand.seiten == null) stand.seiten = new ArrayList<>();
		if (stand.verlauf == null) stand.verlauf = new ArrayList<>();
		if (stand.zuletzt == null) stand.zuletzt = "";
		Schutz.LOG.info("Notizbuch geladen: {} Seiten, Fassung {}", stand.seiten.size(), stand.version);
	}

	private static void speichern() {
		if (datei == null) return;
		try {
			Path tmp = datei.resolveSibling(datei.getFileName() + ".tmp");
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(stand, w);
			}
			Files.move(tmp, datei, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			Schutz.LOG.error("Notizbuch konnte nicht gespeichert werden: {}", e.toString());
		}
	}

	// ---------------- /notizbuch (Team): Verlauf ansehen, alte Fassung zurueckholen

	public static void befehle(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"notizbuch", "notebook"}) {
			boolean de = wort.equals("notizbuch");
			d.register(Commands.literal(wort)
					.requires(Permissions.require("fischteich.notizbuch", 2))
					.executes(ctx -> zeigeStand(ctx.getSource()))
					.then(Commands.literal(de ? "verlauf" : "history").executes(ctx -> verlauf(ctx.getSource())))
					.then(Commands.literal(de ? "zurueck" : "restore")
							.then(Commands.argument("nr", IntegerArgumentType.integer(1))
									.executes(ctx -> zurueck(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "nr"))))));
		}
	}

	private static int zeigeStand(CommandSourceStack q) {
		q.sendSuccess(() -> Component.literal(Sprache.t(q,
				"Notizbuch: " + stand.seiten.size() + " Seiten, Fassung " + stand.version + ", zuletzt von " + leer(stand.zuletzt)
						+ " · /notizbuch verlauf · /notizbuch zurueck <Nr>",
				"Notebook: " + stand.seiten.size() + " pages, version " + stand.version + ", last by " + leer(stand.zuletzt)
						+ " · /notebook history · /notebook restore <no>")), false);
		return 1;
	}

	private static int verlauf(CommandSourceStack q) {
		if (stand.verlauf.isEmpty()) {
			q.sendSuccess(() -> Component.literal(Sprache.t(q, "Noch keine alten Fassungen.", "No old versions yet.")), false);
			return 0;
		}
		q.sendSuccess(() -> Component.literal(Sprache.t(q, "Alte Fassungen (Nr · Zeit · geschrieben von · Seiten · Anfang):",
				"Old versions (no · time · written by · pages · start):")).withStyle(ChatFormatting.AQUA), false);
		for (int i = 0; i < stand.verlauf.size(); i++) {
			Fassung f = stand.verlauf.get(i);
			String anfang = f.seiten.isEmpty() ? "" : f.seiten.get(0).replace('\n', ' ');
			if (anfang.length() > 40) anfang = anfang.substring(0, 40) + "…";
			String zeile = (i + 1) + " · " + f.zeit + " · " + leer(f.spieler) + " · " + f.seiten.size() + " · " + anfang;
			q.sendSuccess(() -> Component.literal(zeile).withStyle(ChatFormatting.GRAY), false);
		}
		return stand.verlauf.size();
	}

	private static int zurueck(CommandSourceStack q, int nr) {
		if (nr > stand.verlauf.size()) {
			q.sendFailure(Component.literal(Sprache.t(q, "Diese Nummer gibt es nicht (siehe /notizbuch verlauf).",
					"No such number (see /notebook history).")));
			return 0;
		}
		Fassung f = stand.verlauf.get(nr - 1);
		merken(stand.zuletzt.isEmpty() ? "?" : stand.zuletzt);
		stand.seiten = new ArrayList<>(f.seiten);
		stand.zuletzt = q.getTextName() + " (zurück)";
		stand.version++;
		speichern();
		q.sendSuccess(() -> Component.literal(Sprache.t(q, "Notizbuch auf die Fassung vom " + f.zeit + " zurückgesetzt.",
				"Notebook restored to the version from " + f.zeit + ".")), true);
		Schutz.LOG.info("Notizbuch: {} hat Fassung vom {} zurueckgeholt", q.getTextName(), f.zeit);
		return 1;
	}

	private static String leer(String s) {
		return s == null || s.isEmpty() ? "–" : s;
	}

	/** Fuer den Selbsttest: wie nach dem Schliessen des Buchs, mit diesen Seiten. */
	static void testSchreiben(ServerPlayer p, int slot, List<String> seiten) {
		ItemStack s = p.getInventory().getItem(slot);
		List<Filterable<String>> f = new ArrayList<>();
		for (String t : seiten) f.add(Filterable.passThrough(t));
		s.set(DataComponents.WRITABLE_BOOK_CONTENT, new WritableBookContent(f));
		bearbeitet(p, s);
	}

	static String standText() {
		return "Fassung " + stand.version + ", " + stand.seiten.size() + " Seiten, zuletzt " + leer(stand.zuletzt)
				+ ", Verlauf " + stand.verlauf.size() + ", Seite1=" + (stand.seiten.isEmpty() ? "" : stand.seiten.get(0));
	}
}
