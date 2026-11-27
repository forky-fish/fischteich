package de.fischteich.schutz;

import com.mojang.brigadier.CommandDispatcher;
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
 * /teamhilfe (auch /modhilfe, /adminhilfe, englisch /teamhelp, /modhelp, /adminhelp):
 * zeigt nur die Befehle, die man mit seiner Rolle wirklich benutzen darf. Sprache folgt /trigger language.
 */
final class Teamhilfe {
	private Teamhilfe() {}

	/** Recht, Operator-Stufe ohne Rechte-Mod, Befehl und Erklaerung auf Deutsch und Englisch. */
	private record Zeile(String recht, int stufe, String befehlDe, String textDe, String befehlEn, String textEn) {}

	private record Abschnitt(String titel, ChatFormatting farbe, List<Zeile> zeilen) {}

	private static final String F = "/function fischteich:admin/";

	private static final List<Abschnitt> ABSCHNITTE = List.of(
			new Abschnitt("Moderator", ChatFormatting.GREEN, List.of(
					new Zeile("minecraft.command.kick", 3, "/kick <Spieler> <Grund>", "Spieler rauswerfen",
							"/kick <player> <reason>", "kick a player"),
					new Zeile("fischteich.schutz", 2, "/schutz stumm <Spieler> 300", "stumm schalten (Sekunden)",
							"/antispam mute <player> 300", "mute (seconds)"),
					new Zeile("fischteich.schutz", 2, "/schutz frei <Spieler>", "Stummschaltung aufheben",
							"/antispam unmute <player>", "unmute"),
					new Zeile("minecraft.command.tp", 2, "/tp <Spieler>", "zu jemandem teleportieren",
							"/tp <player>", "teleport to someone"),
					new Zeile("ledger.commands.inspect", 2, "/lg inspect", "an/aus: Block anklicken zeigt, wer ihn verändert hat",
							"/lg inspect", "on/off: click a block to see who changed it"),
					new Zeile("ledger.commands.search", 2, "/lg search range:10 after:1h", "was ist hier passiert?",
							"/lg search range:10 after:1h", "what happened here?"),
					new Zeile("fischteich.heilung", 2, "/heilung jetzt", "Creeper-Löcher sofort heilen",
							"/creeperheal now", "heal creeper holes right now"),
					new Zeile("minecraft.command.function", 2, F + "projekte_hilfe", "Server-Projekte (alles zum Anklicken)",
							F + "projekte_hilfe", "server projects (all clickable)"),
					new Zeile("minecraft.command.function", 2, F + "event_hier", "Event-Treffpunkt hier setzen",
							F + "event_hier", "set the event meeting point here"),
					new Zeile("minecraft.command.function", 2, F + "event_start {titel:\"Name\",text:\"Beschreibung\"}", "eigenes Event starten",
							F + "event_start {titel:\"Name\",text:\"Description\"}", "start your own event"),
					new Zeile("minecraft.command.function", 2, F + "event_ende", "Event beenden",
							F + "event_ende", "end the event"),
					new Zeile("minecraft.command.function", 2, F + "angeln_start", "Angel-Wettbewerb (7 Tage) starten",
							F + "angeln_start", "start the fishing contest (7 days)"))),
			new Abschnitt("Admin", ChatFormatting.RED, List.of(
					new Zeile("fischteich.durchsage", 2, "/durchsage <Text>", "Server-Nachricht an alle (&a grün, &6 gold, &l fett)",
							"/broadcast <text>", "server message to everyone (&a green, &6 gold, &l bold)"),
					new Zeile("fischteich.durchsage", 2, "/durchsage titel <Text>", "dazu groß auf dem Bildschirm",
							"/broadcast title <text>", "also big on screen"),
					new Zeile("minecraft.command.ban", 3, "/ban <Spieler> <Grund>", "sperren, /pardon <Spieler> entsperren",
							"/ban <player> <reason>", "ban, /pardon <player> to unban"),
					new Zeile("minecraft.command.whitelist", 3, "/whitelist add <Name>", "Freund freischalten",
							"/whitelist add <name>", "allow a friend to join"),
					new Zeile("ledger.commands.rollback", 4, "/lg rollback player:<Name> range:30 after:2h", "Schaden rückgängig machen",
							"/lg rollback player:<name> range:30 after:2h", "undo damage"),
					new Zeile("minecraft.command.gamemode", 2, "/gamemode spectator", "zuschauen, /gamemode survival zurück",
							"/gamemode spectator", "spectate, /gamemode survival to return"),
					new Zeile("minecraft.command.time", 2, "/time set day", "Tag, /weather clear für schönes Wetter",
							"/time set day", "daytime, /weather clear for sunshine"),
					new Zeile("spark", 2, "/spark tps", "läuft der Server flüssig? (20 = perfekt)",
							"/spark tps", "is the server running smoothly? (20 = perfect)"))),
			new Abschnitt("Owner", ChatFormatting.GOLD, List.of(
					new Zeile("luckperms.user.parent.add", 4, "/lp user <Name> parent add moderator", "Rolle geben (moderator / admin / owner)",
							"/lp user <name> parent add moderator", "give a role (moderator / admin / owner)"),
					new Zeile("luckperms.user.parent.remove", 4, "/lp user <Name> parent remove moderator", "Rolle wegnehmen",
							"/lp user <name> parent remove moderator", "take a role away"),
					new Zeile("luckperms.group.listmembers", 4, "/lp group admin listmembers", "wer hat welche Rolle?",
							"/lp group admin listmembers", "who has which role?"))));

	static void registrieren(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"teamhilfe", "modhilfe", "adminhilfe", "teamhelp", "modhelp", "adminhelp"}) {
			d.register(Commands.literal(wort)
					.requires(q -> Permissions.check(q, "fischteich.schutz", 2))
					.executes(ctx -> zeigen(ctx.getSource())));
		}
	}

	private static int zeigen(CommandSourceStack q) {
		boolean en = Sprache.englisch(q);
		String rolle = Permissions.check(q, "group.owner", false) ? "Owner"
				: Permissions.check(q, "group.admin", false) ? "Admin"
				: Permissions.check(q, "group.moderator", false) ? "Moderator" : "Operator";
		q.sendSystemMessage(Component.empty()
				.append(Component.literal("━━━━━ ").withStyle(ChatFormatting.DARK_AQUA))
				.append(Component.literal((en ? "Team help · " : "Team-Hilfe · ") + rolle).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
				.append(Component.literal(" ━━━━━").withStyle(ChatFormatting.DARK_AQUA)));
		int n = 0;
		for (Abschnitt a : ABSCHNITTE) {
			boolean titel = false;
			for (Zeile z : a.zeilen()) {
				if (!Permissions.check(q, z.recht(), z.stufe())) continue;
				if (!titel) {
					q.sendSystemMessage(Component.literal(a.titel()).withStyle(a.farbe(), ChatFormatting.BOLD));
					titel = true;
				}
				String befehl = en ? z.befehlEn() : z.befehlDe();
				String vorschlag = befehl.contains("<") ? befehl.substring(0, befehl.indexOf('<')) : befehl;
				MutableComponent b = Component.literal(befehl).withStyle(st -> st.withColor(ChatFormatting.GOLD)
						.withClickEvent(new ClickEvent.SuggestCommand(vorschlag))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal(en ? "Click: write into chat" : "Klicken: in den Chat schreiben"))));
				q.sendSystemMessage(Component.empty().append(Component.literal(" ▸ ").withStyle(ChatFormatting.DARK_AQUA)).append(b)
						.append(Component.literal("  " + (en ? z.textEn() : z.textDe())).withStyle(ChatFormatting.GRAY)));
				n++;
			}
		}
		q.sendSystemMessage(Component.literal(en ? "The spam protection does not slow you down. For players: /trigger help"
				: "Du wirst vom Spam-Schutz nicht gebremst. Für Spieler: /trigger hilfe").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
		return n;
	}
}
