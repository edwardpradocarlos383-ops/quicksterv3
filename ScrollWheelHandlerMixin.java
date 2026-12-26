package br.quicksters.client.mixin;

import br.quicksters.client.QuickstersClient;
import net.minecraft.client.ScrollWheelHandler;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Scroll com a tecla de um poder apertada ajusta o poder em vez de trocar de item. */
@Mixin(ScrollWheelHandler.class)
public abstract class ScrollWheelHandlerMixin {
	@Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true, require = 1)
	private void quicksters$scroll(double x, double y, CallbackInfoReturnable<Vector2i> cir) {
		if (QuickstersClient.scroll(y != 0 ? y : -x)) {
			cir.setReturnValue(new Vector2i(0, 0));
		}
	}
}
