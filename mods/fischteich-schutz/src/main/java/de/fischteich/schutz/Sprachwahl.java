package de.fischteich.schutz;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;

import java.util.Locale;

/**
 * Stellt die Chat-Sprache des Datapacks (ft_lang: 0 = Deutsch, 1 = Englisch) EINMAL pro Spieler
 * passend zur Sprache seines Minecraft ein. Danach entscheidet nur noch /trigger sprache bzw. language.
 * Merker: Entity-Tag ft_lang_auto (bleibt in der Spielerdatei gespeichert).
 * Es wird nur von Deutsch (Standard) auf Englisch umgestellt, nie umgekehrt - wer schon Englisch gewaehlt hat, bleibt dabei.
 */
final class Sprachwahl {
	private Sprachwahl() {}

	static final String TAG = "ft_lang_auto";

	static void registrieren() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> pruefen(handler.player)));
	}

	static void pruefen(ServerPlayer p) {
		if (p.entityTags().contains(TAG)) return;
		Scoreboard sb = p.level().getServer().getScoreboard();
		Objective o = sb.getObjective("ft_lang");
		if (o == null) return; // Datapack (noch) nicht geladen - beim naechsten Beitreten erneut
		String sprache = p.clientInformation().language();
		boolean deutsch = sprache != null && sprache.toLowerCase(Locale.ROOT).startsWith("de");
		p.addTag(TAG);
		if (deutsch || Sprache.englisch(p)) return;
		sb.getOrCreatePlayerScore(p, o).set(1);
		Schutz.LOG.info("Sprache fuer {} automatisch auf Englisch gestellt (Minecraft-Sprache {})", p.getName().getString(), sprache);
		p.sendSystemMessage(Component.literal("Chat language set to English, like your Minecraft. ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("[Deutsch]").withStyle(st -> st.withColor(ChatFormatting.GREEN)
						.withClickEvent(new ClickEvent.RunCommand("/trigger sprache")))));
	}
}
