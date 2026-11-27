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
 * /teamhilfe (auch /modhilfe, /adminhilfe): zeigt nur die Befehle, die man mit seiner Rolle wirklich benutzen darf.
 * Klick schreibt den Befehl in den Chat.
 */
final class Teamhilfe {
	private Teamhilfe() {}

	/** Recht, ab welcher Operator-Stufe ohne Rechte-Mod, Befehl, Erklaerung. */
	private record Zeile(String recht, int stufe, String befehl, String text) {}

	private record Abschnitt(String titel, ChatFormatting farbe, List<Zeile> zeilen) {}

	private static final String F = "/function fischteich:admin/";

	private static final List<Abschnitt> ABSCHNITTE = List.of(
			new Abschnitt("Moderator", ChatFormatting.GREEN, List.of(
					new Zeile("minecraft.command.kick", 3, "/kick <Spieler> <Grund>", "Spieler rauswerfen"),
					new Zeile("fischteich.schutz", 2, "/schutz stumm <Spieler> 300", "stumm schalten (Sekunden)"),
					new Zeile("fischteich.schutz", 2, "/schutz frei <Spieler>", "Stummschaltung aufheben"),
					new Zeile("minecraft.command.tp", 2, "/tp <Spieler>", "zu jemandem teleportieren"),
					new Zeile("ledger.commands.inspect", 2, "/lg inspect", "an/aus: Block anklicken zeigt, wer ihn verändert hat"),
					new Zeile("ledger.commands.search", 2, "/lg search range:10 after:1h", "was ist hier passiert?"),
					new Zeile("fischteich.heilung", 2, "/heilung jetzt", "Creeper-Löcher sofort heilen"),
					new Zeile("minecraft.command.function", 2, F + "projekte_hilfe", "Server-Projekte (alles zum Anklicken)"),
					new Zeile("minecraft.command.function", 2, F + "event_hier", "Event-Treffpunkt hier setzen"),
					new Zeile("minecraft.command.function", 2, F + "event_start {titel:\"Name\",text:\"Beschreibung\"}", "eigenes Event starten"),
					new Zeile("minecraft.command.function", 2, F + "event_ende", "Event beenden"),
					new Zeile("minecraft.command.function", 2, F + "angeln_start", "Angel-Wettbewerb (7 Tage) starten"))),
			new Abschnitt("Admin", ChatFormatting.RED, List.of(
					new Zeile("fischteich.durchsage", 2, "/durchsage <Text>", "Server-Nachricht an alle (&a grün, &6 gold, &l fett)"),
					new Zeile("fischteich.durchsage", 2, "/durchsage titel <Text>", "dazu groß auf dem Bildschirm"),
					new Zeile("minecraft.command.ban", 3, "/ban <Spieler> <Grund>", "sperren · /pardon <Spieler> entsperren"),
					new Zeile("minecraft.command.whitelist", 3, "/whitelist add <Name>", "Freund freischalten"),
					new Zeile("ledger.commands.rollback", 4, "/lg rollback player:<Name> range:30 after:2h", "Schaden rückgängig machen"),
					new Zeile("minecraft.command.gamemode", 2, "/gamemode spectator", "zuschauen · /gamemode survival zurück"),
					new Zeile("minecraft.command.time", 2, "/time set day", "Tag · /weather clear"),
					new Zeile("spark", 2, "/spark tps", "läuft der Server flüssig? (20 = perfekt)"))),
			new Abschnitt("Owner", ChatFormatting.GOLD, List.of(
					new Zeile("luckperms.user.parent.add", 4, "/lp user <Name> parent add moderator", "Rolle geben (moderator / admin / owner)"),
					new Zeile("luckperms.user.parent.remove", 4, "/lp user <Name> parent remove moderator", "Rolle wegnehmen"),
					new Zeile("luckperms.group.listmembers", 4, "/lp group admin listmembers", "wer hat welche Rolle?"))));

	static void registrieren(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"teamhilfe", "modhilfe", "adminhilfe"}) {
			d.register(Commands.literal(wort)
					.requires(q -> Permissions.check(q, "fischteich.schutz", 2))
					.executes(ctx -> zeigen(ctx.getSource())));
		}
	}

	private static int zeigen(CommandSourceStack q) {
		String rolle = Permissions.check(q, "group.owner", false) ? "Owner"
				: Permissions.check(q, "group.admin", false) ? "Admin"
				: Permissions.check(q, "group.moderator", false) ? "Moderator" : "Operator";
		q.sendSystemMessage(Component.empty()
				.append(Component.literal("━━━━━ ").withStyle(ChatFormatting.DARK_AQUA))
				.append(Component.literal("Team-Hilfe · " + rolle).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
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
				String vorschlag = z.befehl().contains("<") ? z.befehl().substring(0, z.befehl().indexOf('<')) : z.befehl();
				MutableComponent b = Component.literal(z.befehl()).withStyle(st -> st.withColor(ChatFormatting.GOLD)
						.withClickEvent(new ClickEvent.SuggestCommand(vorschlag))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal("Klicken: in den Chat schreiben"))));
				q.sendSystemMessage(Component.empty().append(Component.literal(" ▸ ").withStyle(ChatFormatting.DARK_AQUA)).append(b)
						.append(Component.literal("  " + z.text()).withStyle(ChatFormatting.GRAY)));
				n++;
			}
		}
		q.sendSystemMessage(Component.literal("Du wirst vom Spam-Schutz nicht gebremst. Für Spieler: /trigger hilfe")
				.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
		return n;
	}
}
