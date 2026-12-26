package br.quicksters.mixin;

import br.quicksters.power.PowerState;
import br.quicksters.power.Powers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vibração atravessa paredes; supervelocidade corre sobre a água. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
			at = @At("HEAD"), cancellable = true, require = 1)
	private void quicksters$phase(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
		if (!(context instanceof EntityCollisionContext entityContext)) {
			return;
		}

		Entity entity = entityContext.getEntity();

		if (!(entity instanceof Player player)) {
			return;
		}

		PowerState powers = Powers.get(player);
		BlockBehaviour.BlockStateBase self = (BlockBehaviour.BlockStateBase) (Object) this;

		// Supervelocidade: correndo, a superfície da água sustenta.
		if (powers.speed > 0 && player.isSprinting() && !player.isShiftKeyDown() && !player.isInWater()
				&& self.getFluidState().is(FluidTags.WATER) && player.getY() >= pos.getY() + 0.89
				&& !level.getFluidState(pos.above()).is(FluidTags.WATER)
				&& self.getCollisionShape(level, pos).isEmpty()) {
			cir.setReturnValue(Shapes.box(0, 0, 0, 1, 0.9, 1));
			return;
		}

		if (!powers.phasing()) {
			return;
		}

		// Blocos inquebráveis (bedrock, barreira) continuam sólidos.
		if (self.getDestroySpeed(level, pos) < 0) {
			return;
		}

		// Formato sem contexto de entidade: não volta a entrar neste ramo.
		VoxelShape shape = self.getCollisionShape(level, pos);

		if (!shape.isEmpty() && pos.getY() + shape.max(Direction.Axis.Y) > player.getY() + 0.1) {
			cir.setReturnValue(Shapes.empty());
		}
	}
}
