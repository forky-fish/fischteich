package de.fischteich.schutz.mixin;

import de.fischteich.schutz.ShopShift;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Universal Shops, Kauf-Menue: verkauft ein Shop mehr Stueck, als auf ein Feld passen (z.B. 3 Traenke), wird der normale
 * Klick auf "Kaufen" zum Shift-Klick (Ware direkt ins Inventar) - sonst passt nur 1 Trank auf den Mauszeiger und der Kauf
 * scheitert. Laeuft auf dem Server-Thread, VOR sgui (das erst nach resetLastActionTime das Paket liest).
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ShopKaufMixin {
	@Shadow public ServerPlayer player;

	@ModifyVariable(method = "handleContainerClick", argsOnly = true,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"))
	private ServerboundContainerClickPacket fischteich$shopKauf(ServerboundContainerClickPacket paket) {
		return ShopShift.kaufKlick(player, paket);
	}
}
