package de.fischteich.schutz.mixin;

import de.fischteich.schutz.Waechter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Umbenennen am Amboss kostet keine Level.
 * - Nur umbenennen (Minecraft merkt sich das als "onlyRenaming"): Kosten 0, Herausnehmen trotzdem erlaubt
 *   (Minecraft verlangt sonst Kosten > 0).
 * - Reparieren/Verzaubern/Kombinieren und dabei umbenennen: Minecraft rechnet fuer den Namen +1 Level dazu,
 *   das ziehen wir wieder ab - bezahlt wird nur das Reparieren usw.
 */
@Mixin(AnvilMenu.class)
public abstract class AmbossMixin {
	@Shadow @Final private DataSlot cost;
	@Shadow private boolean onlyRenaming;
	@Shadow private String itemName;

	@Inject(method = "createResult", at = @At("TAIL"))
	private void fischteich$umbenennenGratis(CallbackInfo ci) {
		if (!Waechter.einstellungen.ambossUmbenennenGratis) return;
		AnvilMenu menu = (AnvilMenu) (Object) this;
		if (menu.getSlot(AnvilMenu.RESULT_SLOT).getItem().isEmpty()) return;
		if (onlyRenaming) {
			cost.set(0);
		} else if (nameGeaendert(menu.getSlot(AnvilMenu.INPUT_SLOT).getItem()) && cost.get() > 1) {
			cost.set(cost.get() - 1);
		}
	}

	/** Genau Minecrafts Pruefung, ob der Name geaendert wird (neuer Name oder Name entfernt). */
	private boolean nameGeaendert(ItemStack links) {
		if (itemName == null || StringUtil.isBlank(itemName)) return links.has(DataComponents.CUSTOM_NAME);
		return !itemName.equals(links.getHoverName().getString());
	}

	@Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true)
	private void fischteich$umbenennenNehmen(Player spieler, boolean hatErgebnis, CallbackInfoReturnable<Boolean> cir) {
		if (Waechter.einstellungen.ambossUmbenennenGratis && onlyRenaming && hatErgebnis && cost.get() == 0) {
			cir.setReturnValue(true);
		}
	}
}
