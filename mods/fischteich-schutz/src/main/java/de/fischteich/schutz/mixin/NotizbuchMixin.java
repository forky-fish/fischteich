package de.fischteich.schutz.mixin;

import de.fischteich.schutz.Notizbuch;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Buch mit Feder bearbeitet / signiert: beim Notizbuch Inhalt fuer alle uebernehmen, Signieren verhindern. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class NotizbuchMixin {
	@Shadow public ServerPlayer player;

	@Inject(method = "updateBookContents", at = @At("TAIL"))
	private void fischteich$notizbuchGeschrieben(List<FilteredText> seiten, int slot, CallbackInfo ci) {
		Notizbuch.bearbeitet(player, player.getInventory().getItem(slot));
	}

	@Inject(method = "signBook", at = @At("HEAD"), cancellable = true)
	private void fischteich$notizbuchSignieren(FilteredText titel, List<FilteredText> seiten, int slot, CallbackInfo ci) {
		if (Notizbuch.istNotizbuch(player.getInventory().getItem(slot))) {
			ci.cancel();
			Notizbuch.signierenAbgelehnt(player);
		}
	}
}
