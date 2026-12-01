package de.fischteich.schutz;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * /durchsage <Text>        Server-Nachricht an alle im Chat (mit Glocke)
 * /durchsage titel <Text>  zusaetzlich gross auf dem Bildschirm
 * Farben mit &-Codes, z. B. "&aGrün &lfett &rnormal". Recht: fischteich.durchsage (ohne Rechte-Mod: Operator-Stufe 2+).
 */
final class Durchsage {
	private Durchsage() {}

	static void registrieren(CommandDispatcher<CommandSourceStack> d) {
		for (String wort : new String[]{"durchsage", "ansage", "broadcast", "announce"}) {
			d.register(Commands.literal(wort)
					.requires(Permissions.require("fischteich.durchsage", 2))
					.then(Commands.literal(wort.equals("durchsage") || wort.equals("ansage") ? "titel" : "title").then(Commands.argument("text", StringArgumentType.greedyString())
							.executes(ctx -> senden(ctx, true))))
					.then(Commands.argument("text", StringArgumentType.greedyString())
							.executes(ctx -> senden(ctx, false))));
		}
	}

	private static int senden(CommandContext<CommandSourceStack> ctx, boolean titel) {
		CommandSourceStack q = ctx.getSource();
		String text = StringArgumentType.getString(ctx, "text");
		MutableComponent inhalt = farben(text);
		MutableComponent zeile = Component.empty()
				.append(Component.literal("[Server] ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
				.append(inhalt);
		q.getServer().getPlayerList().broadcastSystemMessage(zeile, false);
		for (ServerPlayer p : q.getServer().getPlayerList().getPlayers()) {
			if (titel) {
				p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
				p.connection.send(new ClientboundSetSubtitleTextPacket(inhalt));
				p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(Sprache.t(p, "Durchsage", "Announcement")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
			}
			p.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_BELL, SoundSource.MASTER,
					p.getX(), p.getY(), p.getZ(), 0.8f, 1.2f, p.getRandom().nextLong()));
		}
		ChatVerlauf.durchsage(q.getTextName(), inhalt.getString());
		Schutz.LOG.info("Durchsage von {}: {}", q.getTextName(), text);
		return 1;
	}

	/** "&a" usw. wie bei Schildern/Servern ueblich; "&&" bleibt ein "&". */
	static MutableComponent farben(String text) {
		MutableComponent ergebnis = Component.empty();
		StringBuilder stueck = new StringBuilder();
		java.util.List<ChatFormatting> stil = new java.util.ArrayList<>();
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '&' && i + 1 < text.length()) {
				char code = text.charAt(i + 1);
				if (code == '&') {
					stueck.append('&');
					i++;
					continue;
				}
				ChatFormatting f = ChatFormatting.getByCode(code);
				if (f != null) {
					if (!stueck.isEmpty()) {
						ergebnis.append(Component.literal(stueck.toString()).withStyle(stil.toArray(ChatFormatting[]::new)));
						stueck.setLength(0);
					}
					if (f == ChatFormatting.RESET) stil.clear();
					else if (f.ordinal() <= ChatFormatting.WHITE.ordinal()) {   // Farbe ersetzt alles Vorige
						stil.clear();
						stil.add(f);
					} else stil.add(f);
					i++;
					continue;
				}
			}
			stueck.append(c);
		}
		if (!stueck.isEmpty()) ergebnis.append(Component.literal(stueck.toString()).withStyle(stil.toArray(ChatFormatting[]::new)));
		return ergebnis;
	}
}
