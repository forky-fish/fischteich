package de.fischteich.schutz.mixin;

import de.fischteich.schutz.ShopShift;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shift-Klick im eigenen Inventar, waehrend die Universal-Shops-Einstellungen offen sind -> ShopShift. */
@Mixin(AbstractContainerMenu.class)
public abstract class ShopKlickMixin {
	@Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
	private void fischteich$shopShift(int slot, int knopf, ContainerInput art, Player spieler, CallbackInfo ci) {
		if (art == ContainerInput.QUICK_MOVE && spieler instanceof ServerPlayer p
				&& ShopShift.klick((AbstractContainerMenu) (Object) this, slot, knopf, p)) {
			ci.cancel();
		}
	}
}
