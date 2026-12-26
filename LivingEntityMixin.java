package br.quicksters.mixin;

import br.quicksters.power.PowerState;
import br.quicksters.power.Powers;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vibração nível 4: nenhum mob detecta o jogador. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "canBeSeenByAnyone", at = @At("HEAD"), cancellable = true)
	private void quicksters$undetectable(CallbackInfoReturnable<Boolean> cir) {
		if (Powers.get((LivingEntity) (Object) this).vibration >= PowerState.MAX_VIBRATION) {
			cir.setReturnValue(false);
		}
	}
}
