package de.fischteich.schutz;

import me.lucko.fabric.api.permissions.v0.Permissions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Zaehlt pro Spieler Chat-Nachrichten und Befehle und bremst, wenn es zu viele werden. */
public final class Waechter {
	public static Einstellungen einstellungen = new Einstellungen();

	private static final class Konto {
		final ArrayDeque<Long> chat = new ArrayDeque<>();
		final ArrayDeque<Long> befehle = new ArrayDeque<>();
		final ArrayDeque<Long> verstoesse = new ArrayDeque<>();
		final Map<String, Long> langsam = new HashMap<>();
		String letzteNachricht = "";
		long letzteNachrichtZeit;
		long stummBis;
	}

	/** Bleibt auch nach dem Ausloggen erhalten, damit Neu-Einloggen die Sperre nicht aufhebt. */
	private static final Map<UUID, Konto> KONTEN = new HashMap<>();

	private Waechter() {}

	private static boolean ausgenommen(ServerPlayer p) {
		if (!einstellungen.aktiv) return true;
		// Recht fischteich.schutz.ausgenommen (z. B. fuer Moderatoren); ohne Rechte-Mod: Operatoren
		return einstellungen.opsAusgenommen && Permissions.check(p, "fischteich.schutz.ausgenommen", 2);
	}

	private static Konto konto(ServerPlayer p) {
		return KONTEN.computeIfAbsent(p.getUUID(), u -> new Konto());
	}

	public static boolean erlaubeChat(ServerPlayer p, String text) {
		if (ausgenommen(p)) return true;
		Konto k = konto(p);
		long jetzt = System.currentTimeMillis();
		if (stumm(p, k, jetzt)) return false;
		String norm = text.trim().toLowerCase(Locale.ROOT);
		if (einstellungen.gleicheNachrichtSekunden > 0 && norm.equals(k.letzteNachricht)
				&& jetzt - k.letzteNachrichtZeit < einstellungen.gleicheNachrichtSekunden * 1000L) {
			bremsen(p, k, jetzt, Sprache.t(p, "Bitte nicht dieselbe Nachricht mehrfach schicken.", "Please don't repeat the same message."));
			return false;
		}
		if (!imRahmen(k.chat, jetzt, einstellungen.chatMax, einstellungen.chatSekunden)) {
			bremsen(p, k, jetzt, Sprache.t(p, "Langsamer bitte – zu viele Nachrichten.", "Slow down – too many messages."));
			return false;
		}
		k.letzteNachricht = norm;
		k.letzteNachrichtZeit = jetzt;
		return true;
	}

	public static boolean erlaubeBefehl(ServerPlayer p, String befehl) {
		if (Selbsttest.an()) Schutz.LOG.info("[Selbsttest] Befehl von {}: {}", p.getName().getString(), befehl);
		String name = befehl.trim();
		if (name.startsWith("/")) name = name.substring(1);
		int leer = name.indexOf(' ');
		String argumente = leer >= 0 ? name.substring(leer + 1) : "";
		if (leer >= 0) name = name.substring(0, leer);
		name = name.toLowerCase(Locale.ROOT);
		int doppelpunkt = name.indexOf(':');
		if (doppelpunkt >= 0) name = name.substring(doppelpunkt + 1);  // minecraft:tp, essential_commands:home ...
		// TP-Sperre und TP-Limit gelten auch fuer das Team (nur der Owner ist frei) - darum vor "ausgenommen"
		if (einstellungen.aktiv && !Teleport.erlaubeBefehl(p, name, argumente)) return false;
		if (ausgenommen(p)) return true;
		if (einstellungen.freieBefehle.contains(name)) return true;
		Konto k = konto(p);
		long jetzt = System.currentTimeMillis();
		if (stumm(p, k, jetzt)) return false;

		Integer warte = einstellungen.langsameBefehle.get(name);
		if (warte != null && warte > 0) {
			Long zuletzt = k.langsam.get(name);
			if (zuletzt != null && jetzt - zuletzt < warte * 1000L) {
				long rest = (warte * 1000L - (jetzt - zuletzt) + 999) / 1000;
				bremsen(p, k, jetzt, Sprache.t(p, "/" + name + " geht erst in " + rest + " s wieder.", "/" + name + " available again in " + rest + " s."));
				return false;
			}
		}
		if (!imRahmen(k.befehle, jetzt, einstellungen.befehleMax, einstellungen.befehleSekunden)) {
			bremsen(p, k, jetzt, Sprache.t(p, "Langsamer bitte – zu viele Befehle.", "Slow down – too many commands."));
			return false;
		}
		if (warte != null) k.langsam.put(name, jetzt);
		return true;
	}

	/** Traegt den Zeitpunkt ein, wenn noch Platz im Zeitfenster ist. */
	private static boolean imRahmen(ArrayDeque<Long> liste, long jetzt, int max, int sekunden) {
		long grenze = jetzt - sekunden * 1000L;
		while (!liste.isEmpty() && liste.peekFirst() < grenze) liste.pollFirst();
		if (max > 0 && liste.size() >= max) return false;
		liste.addLast(jetzt);
		return true;
	}

	private static boolean stumm(ServerPlayer p, Konto k, long jetzt) {
		if (jetzt >= k.stummBis) return false;
		long rest = (k.stummBis - jetzt + 999) / 1000;
		p.sendSystemMessage(Component.literal(Sprache.t(p, "Du bist wegen Spam noch " + rest + " s stumm.", "Muted for spam: " + rest + " s left."))
				.withStyle(ChatFormatting.RED));
		return true;
	}

	private static void bremsen(ServerPlayer p, Konto k, long jetzt, String text) {
		p.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GOLD));
		if (Selbsttest.an()) Schutz.LOG.info("[Selbsttest] gebremst: {}", text);
		imRahmen(k.verstoesse, jetzt, Integer.MAX_VALUE, 60);
		if (einstellungen.verstoesseBisStumm > 0 && k.verstoesse.size() >= einstellungen.verstoesseBisStumm) {
			k.verstoesse.clear();
			k.stummBis = jetzt + einstellungen.stummSekunden * 1000L;
			p.sendSystemMessage(Component.literal(Sprache.t(p, "Wegen Spam für " + einstellungen.stummSekunden + " s stumm geschaltet.",
					"Muted for " + einstellungen.stummSekunden + " s because of spam.")).withStyle(ChatFormatting.RED));
			String name = p.getName().getString();
			Schutz.LOG.warn("{} wegen Spam für {} s stumm geschaltet", name, einstellungen.stummSekunden);
			MinecraftServer server = p.level().getServer();
			if (server != null) {
				for (ServerPlayer op : server.getPlayerList().getPlayers()) {
					if (op != p && Permissions.check(op, "fischteich.schutz", 2)) {
						op.sendSystemMessage(Component.literal(Sprache.t(op, "[Schutz] " + name + " wegen Spam " + einstellungen.stummSekunden + " s stumm.",
								"[Protection] " + name + " muted for " + einstellungen.stummSekunden + " s (spam).")).withStyle(ChatFormatting.GRAY));
					}
				}
			}
		}
	}

	/** Fuer /schutz stumm <Spieler> <Sekunden>. */
	public static void stummSchalten(ServerPlayer p, int sekunden) {
		konto(p).stummBis = System.currentTimeMillis() + sekunden * 1000L;
		p.sendSystemMessage(Component.literal(Sprache.t(p, "Du wurdest für " + sekunden + " s stumm geschaltet.", "You were muted for " + sekunden + " s."))
				.withStyle(ChatFormatting.RED));
	}

	/** Fuer /schutz frei <Spieler>. */
	public static boolean freigeben(UUID id) {
		Konto k = KONTEN.get(id);
		if (k == null) return false;
		k.stummBis = 0;
		k.verstoesse.clear();
		return true;
	}
}
