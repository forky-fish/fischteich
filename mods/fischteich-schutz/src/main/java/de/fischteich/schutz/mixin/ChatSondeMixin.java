package de.fischteich.schutz.mixin;

import de.fischteich.schutz.Schutz;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nur im Selbsttest (-Dfischteich.schutz.selbsttest=true): schreibt ins Log, was ein Spieler als Chat bekommt. */
@Mixin(ServerPlayer.class)
public abstract class ChatSondeMixin {
	@Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"))
	private void fischteich$sondeSystem(Component text, boolean ueberHotbar, CallbackInfo ci) {
		if (Boolean.getBoolean("fischteich.schutz.selbsttest")) Schutz.LOG.info("SONDE system: {}", text);
	}

	@Inject(method = "sendChatMessage", at = @At("HEAD"))
	private void fischteich$sondeChat(OutgoingChatMessage nachricht, boolean gefiltert, ChatType.Bound art, CallbackInfo ci) {
		if (Boolean.getBoolean("fischteich.schutz.selbsttest")) Schutz.LOG.info("SONDE chat: {}", nachricht.content());
	}
}
