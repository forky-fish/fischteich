package de.fischteich.schutz;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * /teamhilfe (auch /modhilfe, /adminhilfe, englisch /teamhelp, /modhelp, /adminhelp).
 * Ohne Zusatz: Uebersicht (deine Rolle, wer darf was, Knoepfe zu den Seiten).
 * /teamhilfe moderator|admin|owner: die Befehle dieser Rolle - nur die, die man selbst benutzen darf.
 * /teamhilfe rollen (roles): alle Rollen genau erklaert und wie man sie vergibt.
 * Sprache folgt /trigger language.
 */
final class Teamhilfe {
	private Teamhilfe() {}

	/** Recht, Operator-Stufe ohne Rechte-Mod, Befehl und Erklaerung auf Deutsch und Englisch. */
	private record Zeile(String recht, int stufe, String befehlDe, String textDe, String befehlEn, String textEn) {}

	/** Eine Seite: Schluessel (Unterbefehl), Titel, Farbe, Befehle und Hinweise am Ende. */
	private record Abschnitt(String schluessel, String titelDe, String titelEn, ChatFormatting farbe, List<Zeile> zeilen,
							 List<String> hinweiseDe, List<String> hinweiseEn) {}

	private static final String F = "/function fischteich:admin/";

	private static final Abschnitt MODERATOR = new Abschnitt("moderator", "Moderator", "Moderator", ChatFormatting.GREEN, List.of(
			new Zeile("minecraft.command.kick", 3, "/kick <Spieler> <Grund>", "Spieler rauswerfen (darf gleich wieder rein)",
					"/kick <player> <reason>", "kick a player (may rejoin right away)"),
			new Zeile("fischteich.schutz", 2, "/schutz stumm <Spieler> 300", "stumm schalten, Zahl = Sekunden",
					"/antispam mute <player> 300", "mute, number = seconds"),
			new Zeile("fischteich.schutz", 2, "/schutz frei <Spieler>", "Stummschaltung aufheben",
					"/antispam unmute <player>", "unmute"),
			new Zeile("fischteich.schutz", 2, "/schutz", "Spam-Schutz: Stand und Grenzen",
					"/antispam", "spam protection: status and limits"),
			new Zeile("minecraft.command.tp", 2, "/tp <Spieler>", "sofort zu jemandem teleportieren – ohne Annahme (statt /tpa)",
					"/tp <player>", "teleport to someone right away – no accept needed (instead of /tpa)"),
			new Zeile("minecraft.command.tp", 2, "/tp <Spieler> <dein Name>", "jemanden zu dir holen",
					"/tp <player> <your name>", "bring someone to you"),
			new Zeile("ledger.commands.inspect", 2, "/lg inspect", "an/aus: Block anklicken zeigt, wer ihn verändert hat",
					"/lg inspect", "on/off: click a block to see who changed it"),
			new Zeile("ledger.commands.search", 2, "/lg search range:10 after:1h", "was ist hier in der letzten Stunde passiert?",
					"/lg search range:10 after:1h", "what happened here in the last hour?"),
			new Zeile("ledger.commands.search", 2, "/lg search player:<Name> after:1d", "was hat jemand heute gemacht?",
					"/lg search player:<name> after:1d", "what did someone do today?"),
			new Zeile("fischteich.heilung", 2, "/heilung", "wie viele Creeper-Löcher warten?",
					"/creeperheal", "how many creeper holes are waiting?"),
			new Zeile("fischteich.heilung", 2, "/heilung jetzt", "alle Creeper-Löcher sofort heilen",
					"/creeperheal now", "heal all creeper holes right now"),
			new Zeile("fischteich.notizbuch", 2, "/notizbuch verlauf", "alte Fassungen des gemeinsamen Notizbuchs · /notizbuch zurueck <Nr> holt eine zurück",
					"/notebook history", "old versions of the shared notebook · /notebook restore <no> brings one back"),
			new Zeile("minecraft.command.function", 2, F + "projekte_hilfe", "Server-Projekte (alles zum Anklicken)",
					F + "projekte_hilfe", "server projects (all clickable)"),
			new Zeile("minecraft.command.function", 2, F + "event_hier", "Event-Treffpunkt hier setzen",
					F + "event_hier", "set the event meeting point here"),
			new Zeile("minecraft.command.function", 2, F + "event_start {titel:\"Name\",text:\"Beschreibung\"}", "eigenes Event starten",
					F + "event_start {titel:\"Name\",text:\"Description\"}", "start your own event"),
			new Zeile("minecraft.command.function", 2, F + "event_ende", "Event beenden (Danke-Titel für alle)",
					F + "event_ende", "end the event (thank-you title for everyone)"),
			new Zeile("minecraft.command.function", 2, F + "angeln_start", "Angel-Wettbewerb (7 Tage) starten · angeln_ende beendet",
					F + "angeln_start", "start the fishing contest (7 days) · angeln_ende ends it")),
			List.of("Erst reden, dann stumm schalten, kicken nur bei Ärger. Bann und Rollback: einen Admin fragen."),
			List.of("Talk first, then mute, kick only if there is trouble. Bans and rollbacks: ask an admin."));

	private static final Abschnitt ADMIN = new Abschnitt("admin", "Admin", "Admin", ChatFormatting.RED, List.of(
			new Zeile("fischteich.durchsage", 2, "/durchsage <Text>", "Server-Nachricht an alle mit Glocke (&a grün, &6 gold, &l fett)",
					"/broadcast <text>", "server message to everyone with a bell (&a green, &6 gold, &l bold)"),
			new Zeile("fischteich.durchsage", 2, "/durchsage titel <Text>", "dazu groß auf dem Bildschirm",
					"/broadcast title <text>", "also big on screen"),
			new Zeile("minecraft.command.whitelist", 3, "/whitelist add <Name>", "Freund freischalten · remove = wieder entfernen",
					"/whitelist add <name>", "allow a friend to join · remove = take back"),
			new Zeile("minecraft.command.ban", 3, "/ban <Spieler> <Grund>", "sperren · /pardon <Spieler> entsperrt · /banlist",
					"/ban <player> <reason>", "ban · /pardon <player> unbans · /banlist"),
			new Zeile("ledger.commands.rollback", 4, "/lg rollback player:<Name> range:30 after:2h", "Schaden zurückdrehen (Blöcke + Kisten)",
					"/lg rollback player:<name> range:30 after:2h", "undo damage (blocks + chests)"),
			new Zeile("ledger.commands.restore", 4, "/lg restore player:<Name> range:30 after:2h", "ein Rollback wieder rückgängig machen",
					"/lg restore player:<name> range:30 after:2h", "undo a rollback"),
			new Zeile("minecraft.command.gamemode", 2, "/gamemode spectator", "zuschauen · /gamemode survival zurück",
					"/gamemode spectator", "spectate · /gamemode survival to return"),
			new Zeile("minecraft.command.time", 2, "/time set day", "Tag · /weather clear für schönes Wetter",
					"/time set day", "daytime · /weather clear for sunshine"),
			new Zeile("minecraft.command.give", 2, "/give <Spieler> <Item> <Anzahl>", "Items geben (z. B. als Event-Preis)",
					"/give <player> <item> <amount>", "give items (e.g. as an event prize)"),
			new Zeile("minecraft.command.function", 2, F + "spawn_hier", "Spawn für /trigger spawn + Weltspawn hier setzen",
					F + "spawn_hier", "set the spawn for /trigger spawn + world spawn here"),
			new Zeile("spark", 2, "/spark tps", "läuft der Server flüssig? (20 = perfekt) · /spark profiler: was bremst?",
					"/spark tps", "is the server running smoothly? (20 = perfect) · /spark profiler: what slows it down?"),
			new Zeile("chunky.command.pause", 2, "/chunky pause", "Vorgenerieren anhalten · /chunky continue weiter",
					"/chunky pause", "pause pre-generation · /chunky continue to resume"),
			new Zeile("group.admin", 4, "/rolle", "vorübergehend eine Rolle tiefer (Moderator/Spieler, echte Rechte, 1 Std.) · nochmal /rolle = zurück",
					"/role", "temporarily one role lower (moderator/player, real permissions, 1 h) · /role again = back"),
			new Zeile("fischteich.spass", 3, "/streich <Spieler> <Effekt> [Sekunden]", "Spaß: rueckwaerts, kamera, hotbar, haende, mond, winzig, betrunken · @s = du · stopp",
					"/prank <player> <effect> [seconds]", "fun: reversed controls, camera, hotbar, hands, moon, tiny, drunk · @s = you · stop"),
			new Zeile("fischteich.spass", 3, "/spuk <Spieler> <Art> [Sekunden]", "Grusel nur für ihn: herobrine, augen, schritte, fluestern, nacht · stopp",
					"/haunt <player> <kind> [seconds]", "spooky, only for them: herobrine, eyes, steps, whisper, night · stop")),
			List.of("Rollback nur mit player: und range: – sonst trifft es die ganze Welt. Vorher mit /lg search prüfen."),
			List.of("Rollback only with player: and range: – otherwise it hits the whole world. Check with /lg search first."));

	private static final Abschnitt OWNER = new Abschnitt("owner", "Owner", "Owner", ChatFormatting.GOLD, List.of(
			new Zeile("fischteich.tpsperre", 4, "/tpsperre <Minuten>", "Teleports für alle außer dir sperren (Event), höchstens 1440 = 24 Std. · /tpsperre aus · /tpsperre stand",
					"/tpblock <minutes>", "block teleports for everyone but you (event), at most 1440 = 24 h · /tpblock off · /tpblock status"),
			new Zeile("fischteich.tpsperre", 4, "/tpsperre", "Schalter: sperrt für 1 Stunde (danach von selbst wieder frei), nochmal = aus",
					"/tpblock", "toggle: blocks for 1 hour (then free again by itself), again = off"),
			new Zeile("fischteich.tpsperre", 4, "/tpsperre <Spieler> [Minuten|aus]", "nur einzelne Spieler sperren (auch Team), ohne Zahl = 1 Std. bzw. aus",
					"/tpblock <player> [minutes|off]", "block single players only (team too), no number = 1 h or off"),
			new Zeile("fischteich.glaubenskrieg", 4, "/glaubenskrieg start [2h]", "Glaubenskrieg (vorher Nitrado-Backup!) · ende · regel keepinventory|claims an|aus",
					"/holywar start [2h]", "holy war (Nitrado backup first!) · end · rule keepinventory|claims on|off"),
			new Zeile("luckperms.user.parent.add", 4, "/lp user <Name> parent add moderator", "Rolle geben (moderator / admin / owner)",
					"/lp user <name> parent add moderator", "give a role (moderator / admin / owner)"),
			new Zeile("luckperms.user.parent.remove", 4, "/lp user <Name> parent remove moderator", "Rolle wegnehmen",
					"/lp user <name> parent remove moderator", "take a role away"),
			new Zeile("luckperms.user.info", 4, "/lp user <Name> info", "welche Rolle hat jemand?",
					"/lp user <name> info", "which role does someone have?"),
			new Zeile("luckperms.group.listmembers", 4, "/lp group moderator listmembers", "wer hat diese Rolle? (auch admin / owner)",
					"/lp group moderator listmembers", "who has this role? (also admin / owner)"),
			new Zeile("luckperms.group.permission.info", 4, "/lp group moderator permission info", "was darf diese Rolle?",
					"/lp group moderator permission info", "what may this role do?"),
			new Zeile("luckperms.group.permission.set", 4, "/lp group moderator permission set <Recht> true", "einer Rolle ein Recht geben",
					"/lp group moderator permission set <permission> true", "give a role a permission"),
			new Zeile("luckperms.group.permission.unset", 4, "/lp group moderator permission unset <Recht>", "Recht wieder wegnehmen",
					"/lp group moderator permission unset <permission>", "take a permission away"),
			new Zeile("group.owner", 4, "/reload", "Datapack neu laden (nach dem Hochladen von Fischteich.zip)",
					"/reload", "reload the datapack (after uploading Fischteich.zip)"),
			new Zeile("group.owner", 4, "/schutz neu_laden", "config/fischteich-schutz.json neu einlesen",
					"/antispam reload", "re-read config/fischteich-schutz.json"),
			new Zeile("group.owner", 4, "/heilung neu_laden", "config/fischteich-heilung.json neu einlesen",
					"/creeperheal reload", "re-read config/fischteich-heilung.json")),
			List.of("LuckPerms-Befehle am besten in der Nitrado-Konsole: ohne / und nur eine Zeile pro Eingabe.",
					"Nie als Funktion ausführen (wird als Spam geblockt). Rollen einmalig anlegen: server/rollen-einrichten.txt"),
			List.of("LuckPerms commands work best in the Nitrado console: without / and only one line per input.",
					"Never run them as a function (blocked as spam). Create the roles once: server/rollen-einrichten.txt"));

	private static final List<Abschnitt> ABSCHNITTE = List.of(MODERATOR, ADMIN, OWNER);

	static void registrieren(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"teamhilfe", "modhilfe", "adminhilfe", "teamhelp", "modhelp", "adminhelp"}) {
			LiteralArgumentBuilder<CommandSourceStack> b = Commands.literal(wort)
					.requires(q -> Permissions.check(q, "fischteich.schutz", 2))
					.executes(ctx -> uebersicht(ctx.getSource()));
			for (Abschnitt a : ABSCHNITTE) {
				b.then(Commands.literal(a.schluessel()).executes(ctx -> seite(ctx.getSource(), a)));
			}
			b.then(Commands.literal("mod").executes(ctx -> seite(ctx.getSource(), MODERATOR)));
			b.then(Commands.literal("rollen").executes(ctx -> rollen(ctx.getSource())));
			b.then(Commands.literal("roles").executes(ctx -> rollen(ctx.getSource())));
			d.register(b);
		}
	}

	// ------------------------------------------------------------ Bausteine

	private static String rolle(CommandSourceStack q) {
		return Permissions.check(q, "group.owner", false) ? "Owner"
				: Permissions.check(q, "group.admin", false) ? "Admin"
				: Permissions.check(q, "group.moderator", false) ? "Moderator" : "Operator";
	}

	private static String wurzel(boolean en) {
		return en ? "/teamhelp" : "/teamhilfe";
	}

	private static void kopf(CommandSourceStack q, boolean en, String titel) {
		q.sendSystemMessage(Component.empty()
				.append(Component.literal("━━━━━ ").withStyle(ChatFormatting.DARK_AQUA))
				.append(Component.literal(titel).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
				.append(Component.literal(" ━━━━━").withStyle(ChatFormatting.DARK_AQUA)));
	}

	private static MutableComponent knopf(String text, String befehl, ChatFormatting farbe, String hover) {
		return Component.literal(text).withStyle(st -> st.withColor(farbe).withBold(true)
				.withClickEvent(new ClickEvent.RunCommand(befehl))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	private static void grau(CommandSourceStack q, String text) {
		q.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
	}

	private static void rollenZeile(CommandSourceStack q, String titel, ChatFormatting farbe, String text) {
		q.sendSystemMessage(Component.empty().append(Component.literal(" " + titel + " ").withStyle(farbe, ChatFormatting.BOLD))
				.append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
	}

	private static boolean darfEtwas(CommandSourceStack q, Abschnitt a) {
		for (Zeile z : a.zeilen()) if (Permissions.check(q, z.recht(), z.stufe())) return true;
		return false;
	}

	/** Knopfleiste zu allen Seiten, die man benutzen darf. */
	private static void navi(CommandSourceStack q, boolean en) {
		MutableComponent zeile = Component.literal(en ? "Pages: " : "Seiten: ").withStyle(ChatFormatting.DARK_GRAY);
		zeile.append(knopf(en ? "[Overview]" : "[Übersicht]", wurzel(en), ChatFormatting.AQUA, wurzel(en))).append(" ");
		for (Abschnitt a : ABSCHNITTE) {
			if (!darfEtwas(q, a)) continue;
			String befehl = wurzel(en) + " " + a.schluessel();
			zeile.append(knopf("[" + (en ? a.titelEn() : a.titelDe()) + "]", befehl, a.farbe(), befehl)).append(" ");
		}
		String r = wurzel(en) + (en ? " roles" : " rollen");
		zeile.append(knopf(en ? "[Roles]" : "[Rollen]", r, ChatFormatting.YELLOW, r));
		q.sendSystemMessage(zeile);
	}

	// ------------------------------------------------------------ Seiten

	private static int uebersicht(CommandSourceStack q) {
		boolean en = Sprache.englisch(q);
		kopf(q, en, (en ? "Team help · " : "Team-Hilfe · ") + rolle(q));
		q.sendSystemMessage(Component.literal(en ? "Who may do what?" : "Wer darf was?").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
		rollenZeile(q, "[Mod]", ChatFormatting.GREEN, en
				? "keeps the chat friendly: mute, kick, teleport, look up who changed a block, run events and projects"
				: "sorgt für einen netten Chat: stumm schalten, kicken, teleportieren, nachsehen wer einen Block verändert hat, Events und Projekte");
		rollenZeile(q, "[Admin]", ChatFormatting.RED, en
				? "everything a mod can, plus: whitelist, ban, undo damage (rollback), announcements, gamemode, give, day/weather"
				: "alles vom Mod, dazu: Whitelist, sperren, Schäden zurückdrehen (Rollback), Durchsagen, Gamemode, Items geben, Tag/Wetter");
		rollenZeile(q, "[Owner]", ChatFormatting.GOLD, en
				? "may do everything: gives out the roles (LuckPerms), op, reload, settings of our own mods"
				: "darf alles: vergibt die Rollen (LuckPerms), op, reload, Einstellungen der eigenen Mods");
		int n = 0;
		for (Abschnitt a : ABSCHNITTE) {
			for (Zeile z : a.zeilen()) if (Permissions.check(q, z.recht(), z.stufe())) n++;
		}
		q.sendSystemMessage(Component.literal(en ? "You may use " + n + " team commands. Pick a page:"
				: "Du darfst " + n + " Team-Befehle benutzen. Seite wählen:").withStyle(ChatFormatting.GRAY));
		navi(q, en);
		grau(q, en ? "The spam protection does not slow you down. Player help: /trigger help"
				: "Der Spam-Schutz bremst dich nicht. Hilfe für Spieler: /trigger hilfe");
		return n;
	}

	private static int seite(CommandSourceStack q, Abschnitt a) {
		boolean en = Sprache.englisch(q);
		kopf(q, en, (en ? "Team help · " : "Team-Hilfe · ") + (en ? a.titelEn() : a.titelDe()));
		int n = 0;
		for (Zeile z : a.zeilen()) {
			if (!Permissions.check(q, z.recht(), z.stufe())) continue;
			String befehl = en ? z.befehlEn() : z.befehlDe();
			String vorschlag = befehl.contains("<") ? befehl.substring(0, befehl.indexOf('<')) : befehl;
			MutableComponent b = Component.literal(befehl).withStyle(st -> st.withColor(ChatFormatting.GOLD)
					.withClickEvent(new ClickEvent.SuggestCommand(vorschlag))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal(en ? "Click: write into chat" : "Klicken: in den Chat schreiben"))));
			q.sendSystemMessage(Component.empty().append(Component.literal(" ▸ ").withStyle(ChatFormatting.DARK_AQUA)).append(b)
					.append(Component.literal("  " + (en ? z.textEn() : z.textDe())).withStyle(ChatFormatting.GRAY)));
			n++;
		}
		if (n == 0) {
			q.sendSystemMessage(Component.literal(en ? "Your role may not use any of these commands."
					: "Deine Rolle darf keinen dieser Befehle benutzen.").withStyle(ChatFormatting.RED));
		} else {
			for (String h : en ? a.hinweiseEn() : a.hinweiseDe()) {
				q.sendSystemMessage(Component.literal("! " + h).withStyle(ChatFormatting.YELLOW));
			}
		}
		navi(q, en);
		return n;
	}

	private static int rollen(CommandSourceStack q) {
		boolean en = Sprache.englisch(q);
		kopf(q, en, en ? "Team help · Roles" : "Team-Hilfe · Rollen");
		if (en) {
			rollenZeile(q, "[Mod]", ChatFormatting.GREEN, "mute/unmute (/antispam), kick, /tp, Ledger inspect + search, "
					+ "heal creeper holes, all fischteich functions (events, projects, fishing contest). Never slowed down by the spam protection.");
			rollenZeile(q, "[Admin]", ChatFormatting.RED, "everything a mod can, plus: /broadcast, ban/pardon, whitelist, gamemode, give, effect, "
					+ "time, weather, kill, clear, spawnpoint, all Ledger commands (rollback), Flan (all claims), Chunky, spark.");
			rollenZeile(q, "[Owner]", ChatFormatting.GOLD, "everything (permission *): LuckPerms, op/deop, reload, stop, reload of our own mods.");
			q.sendSystemMessage(Component.literal("Roles build on each other: an admin has everything a mod has, an owner everything an admin has.")
					.withStyle(ChatFormatting.GRAY));
			q.sendSystemMessage(Component.literal("Give a role (Nitrado console, without /):").withStyle(ChatFormatting.AQUA));
			q.sendSystemMessage(Component.literal("  lp user NAME parent add moderator   (or admin / owner)").withStyle(ChatFormatting.GOLD));
			q.sendSystemMessage(Component.literal("  lp user NAME parent remove moderator").withStyle(ChatFormatting.GOLD));
			grau(q, "The title [Mod]/[Admin]/[Owner] appears in chat and the tab list by itself. The role works right away.");
		} else {
			rollenZeile(q, "[Mod]", ChatFormatting.GREEN, "stumm schalten/freigeben (/schutz), kicken, /tp, Ledger inspect + search, "
					+ "Creeper-Löcher heilen, alle Fischteich-Funktionen (Events, Projekte, Angel-Wettbewerb). Wird vom Spam-Schutz nie gebremst.");
			rollenZeile(q, "[Admin]", ChatFormatting.RED, "alles vom Mod, dazu: /durchsage, ban/pardon, Whitelist, Gamemode, give, effect, "
					+ "Zeit, Wetter, kill, clear, Spawnpunkt, alle Ledger-Befehle (Rollback), Flan (alle Grundstücke), Chunky, spark.");
			rollenZeile(q, "[Owner]", ChatFormatting.GOLD, "alles (Recht *): LuckPerms, op/deop, reload, stop, Neu-Laden der eigenen Mods.");
			q.sendSystemMessage(Component.literal("Die Rollen bauen aufeinander auf: ein Admin hat alles vom Mod, ein Owner alles vom Admin.")
					.withStyle(ChatFormatting.GRAY));
			q.sendSystemMessage(Component.literal("Rolle vergeben (Nitrado-Konsole, ohne /):").withStyle(ChatFormatting.AQUA));
			q.sendSystemMessage(Component.literal("  lp user NAME parent add moderator   (oder admin / owner)").withStyle(ChatFormatting.GOLD));
			q.sendSystemMessage(Component.literal("  lp user NAME parent remove moderator").withStyle(ChatFormatting.GOLD));
			grau(q, "Der Titel [Mod]/[Admin]/[Owner] erscheint von selbst in Chat und Tab-Liste. Die Rolle wirkt sofort.");
		}
		navi(q, en);
		return 1;
	}
}
