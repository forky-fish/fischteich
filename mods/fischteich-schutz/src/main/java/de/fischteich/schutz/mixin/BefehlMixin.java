package de.fischteich.schutz.mixin;

import de.fischteich.schutz.ChatVerlauf;
import de.fischteich.schutz.Waechter;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Jeder Befehl, den ein Spieler eintippt (oder anklickt), laeuft hier durch - mit und ohne Signatur. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class BefehlMixin {
	@Shadow public ServerPlayer player;

	@Inject(method = "performUnsignedChatCommand", at = @At("HEAD"), cancellable = true)
	private void fischteich$befehl(String befehl, CallbackInfo ci) {
		if (!Waechter.erlaubeBefehl(player, befehl)) ci.cancel();
		else ChatVerlauf.befehl(player, befehl);
	}

	@Inject(method = "performSignedChatCommand", at = @At("HEAD"), cancellable = true)
	private void fischteich$befehlSigniert(ServerboundChatCommandSignedPacket paket, LastSeenMessages gesehen, CallbackInfo ci) {
		if (!Waechter.erlaubeBefehl(player, paket.command())) ci.cancel();
		else ChatVerlauf.befehl(player, paket.command());
	}
}
