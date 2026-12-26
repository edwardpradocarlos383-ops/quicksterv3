package br.quicksters.mixin;

import br.quicksters.power.PowerState;
import br.quicksters.power.Powers;
import br.quicksters.server.ServerPowers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Projéteis atravessam quem vibra e são esquivados por quem corre. */
@Mixin(Projectile.class)
public abstract class ProjectileMixin {
	@Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true, require = 1)
	private void quicksters$passThrough(Entity target, CallbackInfoReturnable<Boolean> cir) {
		PowerState state = Powers.get(target);

		if (state.phasing()) {
			cir.setReturnValue(false);
		} else if (state.speed > 0) {
			Projectile self = (Projectile) (Object) this;

			if (target instanceof ServerPlayer player && self.getOwner() != player) {
				ServerPowers.dodge(player, self);
			}

			if (self.getOwner() != target) {
				cir.setReturnValue(false);
			}
		}
	}
}
