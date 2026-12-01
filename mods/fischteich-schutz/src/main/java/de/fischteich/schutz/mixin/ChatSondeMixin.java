package de.fischteich.schutz.mixin;

import de.fischteich.schutz.Schutz;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Nur im Selbsttest (-Dfischteich.schutz.selbsttest=true): schreibt ins Log, was ein Spieler als Chat bekommt.
 * "SONDE system an <Name>: <Text>" - mit "[client-uebersetzt] " davor, wenn der Text Uebersetzungs-Schluessel enthaelt
 * (die zeigt der Client in seiner eigenen Sprache an, das Log aber auf Englisch).
 */
@Mixin(ServerPlayer.class)
public abstract class ChatSondeMixin {
	@Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"))
	private void fischteich$sondeSystem(Component text, boolean ueberHotbar, CallbackInfo ci) {
		if (!Boolean.getBoolean("fischteich.schutz.selbsttest")) return;
		Schutz.LOG.info("SONDE system an {}: {}{}", ((ServerPlayer) (Object) this).getScoreboardName(),
				fischteich$uebersetzt(text) ? "[client-uebersetzt] " : "", text.getString().replace('\n', ' '));
	}

	@Inject(method = "sendChatMessage", at = @At("HEAD"))
	private void fischteich$sondeChat(OutgoingChatMessage nachricht, boolean gefiltert, ChatType.Bound art, CallbackInfo ci) {
		if (Boolean.getBoolean("fischteich.schutz.selbsttest"))
			Schutz.LOG.info("SONDE chat an {}: {} [art={}]", ((ServerPlayer) (Object) this).getScoreboardName(), nachricht.content(),
					art.chatType().unwrapKey().map(k -> k.identifier().toString()).orElse("?"));
	}

	private static boolean fischteich$uebersetzt(Component c) {
		if (c.getContents() instanceof TranslatableContents) return true;
		for (Component k : c.getSiblings()) if (fischteich$uebersetzt(k)) return true;
		return false;
	}
}
