package br.quicksters.mixin;

import br.quicksters.power.Powers;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Quem vibra não sufoca dentro de blocos. */
@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
	private void quicksters$noSuffocation(CallbackInfoReturnable<Boolean> cir) {
		if (Powers.get((Entity) (Object) this).phasing()) {
			cir.setReturnValue(false);
		}
	}
}
