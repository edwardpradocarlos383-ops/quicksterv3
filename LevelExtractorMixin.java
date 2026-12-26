package br.quicksters.client.mixin;

import br.quicksters.client.ClientState;
import br.quicksters.power.Powers;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Câmera lenta suave no Quickmind/rebobinar e sem textura de "dentro do bloco" ao atravessar. */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
	@ModifyVariable(method = "extractEntity", at = @At("HEAD"), argsOnly = true)
	private float quicksters$slowMotion(float value, Entity entity, float partialTick) {
		boolean quickmind = ClientState.quickmindActive();

		if (!(quickmind || ClientState.rewinding()) || !entity.level().tickRateManager().isEntityFrozen(entity)) {
			return value;
		}

		long since = System.currentTimeMillis() - (quickmind ? ClientState.lastStep : ClientState.lastRewindFrame);
		float duration = quickmind ? ClientState.stepInterval * 50F : 50F;
		return Math.min(1F, since / duration);
	}

	@Inject(method = "getViewBlockingState", at = @At("HEAD"), cancellable = true)
	private static void quicksters$noOverlay(CallbackInfoReturnable<BlockState> cir) {
		net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
		LocalPlayer player = client.player;

		if (player != null && Powers.get(player).phasing()) {
			cir.setReturnValue(null);
		}
	}
}
