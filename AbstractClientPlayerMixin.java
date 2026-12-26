package br.quicksters.client.mixin;

import br.quicksters.client.ClientState;
import br.quicksters.power.Powers;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Limita o campo de visão para a supervelocidade não distorcer a tela inteira. */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
	@Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
	private void quicksters$limitFov(CallbackInfoReturnable<Float> cir) {
		if (ClientState.rewinding() && ClientState.rewind.mine()) {
			cir.setReturnValue(1.12F);
		} else if (Powers.get((AbstractClientPlayer) (Object) this).speed > 0) {
			cir.setReturnValue(Math.min(cir.getReturnValueF(), 1.3F));
		}
	}
}
