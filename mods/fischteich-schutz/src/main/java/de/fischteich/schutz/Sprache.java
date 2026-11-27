package de.fischteich.schutz;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;

/** Sprache aus dem Fischteich-Datapack: /trigger language setzt ft_lang = 1 (Englisch), sonst Deutsch. */
public final class Sprache {
	private Sprache() {}

	public static boolean englisch(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		if (server == null) return false;
		Objective o = server.getScoreboard().getObjective("ft_lang");
		if (o == null) return false;
		ReadOnlyScoreInfo info = server.getScoreboard().getPlayerScoreInfo(p, o);
		return info != null && info.value() == 1;
	}

	public static boolean englisch(CommandSourceStack q) {
		return q.getEntity() instanceof ServerPlayer p && englisch(p);
	}

	public static String t(ServerPlayer p, String de, String en) {
		return englisch(p) ? en : de;
	}

	public static String t(CommandSourceStack q, String de, String en) {
		return englisch(q) ? en : de;
	}
}
