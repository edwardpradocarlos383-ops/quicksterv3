package br.quicksters.client.mixin;

import br.quicksters.Quicksters;
import br.quicksters.client.ClientState;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Dentro do Quickmind (e ao voltar no tempo) os sons do jogo ficam lentos e graves. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
	@Inject(method = "calculatePitch", at = @At("RETURN"), cancellable = true)
	private void quicksters$slowSounds(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
		if ((ClientState.quickmindActive() || ClientState.rewinding())
				&& !sound.getIdentifier().getNamespace().equals(Quicksters.MOD_ID)) {
			cir.setReturnValue(cir.getReturnValueF() * 0.4F);
		}
	}
}
