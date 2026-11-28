package de.fischteich.schutz.mixin;

import de.fischteich.schutz.Waechter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.DataSlot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Nur Umbenennen am Amboss kostet keine Level.
 * Minecraft merkt sich selbst, ob nur umbenannt wird ("onlyRenaming": rechts leer, nur der Name geaendert).
 * Dann setzen wir die Kosten auf 0 und erlauben das Herausnehmen trotzdem (Minecraft verlangt sonst Kosten > 0).
 * Reparieren, Verzaubern und Kombinieren kosten weiter normal - auch wenn dabei gleichzeitig umbenannt wird.
 */
@Mixin(AnvilMenu.class)
public abstract class AmbossMixin {
	@Shadow @Final private DataSlot cost;
	@Shadow private boolean onlyRenaming;

	@Inject(method = "createResult", at = @At("TAIL"))
	private void fischteich$umbenennenGratis(CallbackInfo ci) {
		if (Waechter.einstellungen.ambossUmbenennenGratis && onlyRenaming
				&& !((AnvilMenu) (Object) this).getSlot(AnvilMenu.RESULT_SLOT).getItem().isEmpty()) {
			cost.set(0);
		}
	}

	@Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true)
	private void fischteich$umbenennenNehmen(Player spieler, boolean hatErgebnis, CallbackInfoReturnable<Boolean> cir) {
		if (Waechter.einstellungen.ambossUmbenennenGratis && onlyRenaming && hatErgebnis && cost.get() == 0) {
			cir.setReturnValue(true);
		}
	}
}
