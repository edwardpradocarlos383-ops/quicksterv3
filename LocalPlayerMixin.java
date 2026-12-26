package br.quicksters.client.mixin;

import br.quicksters.power.Powers;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Não empurra para fora dos blocos quem está vibrando. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
	private void quicksters$stayInside(CallbackInfo ci) {
		if (Powers.get((LocalPlayer) (Object) this).phasing()) {
			ci.cancel();
		}
	}
}
