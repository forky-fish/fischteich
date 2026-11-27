package de.fischteich.heilung.mixin;

import de.fischteich.heilung.Heiler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Greift genau dort ein, wo eine Explosion Bloecke zerstoert.
 * Bei Creepern merken wir uns die Bloecke, entfernen sie ohne Drops und bauen sie spaeter wieder auf.
 * Alles andere (TNT, Betten, ...) laeuft ganz normal weiter.
 */
@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {
	@Shadow @Final private ServerLevel level;
	@Shadow @Final private Entity source;

	@Inject(method = "interactWithBlocks", at = @At("HEAD"), cancellable = true)
	private void fischteich$heilen(List<BlockPos> positionen, CallbackInfo ci) {
		if (Heiler.sollHeilen(source)) {
			Heiler.aufnehmen(level, positionen);
			ci.cancel();
		}
	}
}
