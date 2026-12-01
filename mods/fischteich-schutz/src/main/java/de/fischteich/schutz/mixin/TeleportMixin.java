package de.fischteich.schutz.mixin;

import de.fischteich.schutz.Teleport;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** TP-Limit und TP-Sperre: jeder Teleport eines Spielers laeuft durch eine dieser beiden Methoden. */
@Mixin(ServerPlayer.class)
public abstract class TeleportMixin {
	@Inject(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;",
			at = @At("HEAD"), cancellable = true)
	private void fischteich$teleport(TeleportTransition ziel, CallbackInfoReturnable<ServerPlayer> cir) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		if (!Teleport.vorTeleport(self)) cir.setReturnValue(self);
	}

	@Inject(method = "teleportTo(DDD)V", at = @At("HEAD"), cancellable = true)
	private void fischteich$teleportTo(double x, double y, double z, CallbackInfo ci) {
		if (!Teleport.vorTeleport((ServerPlayer) (Object) this)) ci.cancel();
	}
}
