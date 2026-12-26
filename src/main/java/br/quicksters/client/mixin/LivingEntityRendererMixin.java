package br.quicksters.client.mixin;

import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import br.quicksters.client.ClientState;
import br.quicksters.client.QuickstersFx;
import br.quicksters.power.PowerState;
import br.quicksters.power.Powers;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vibração realista, quase-invisibilidade, miragens de velocidade e esquiva no modelo do jogador. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@Unique
	private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";
	@Unique
	private static final RenderStateDataKey<QuickstersFx> FX = RenderStateDataKey.create(() -> "quicksters fx");
	@Unique
	private static boolean quicksters$ghost;

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"), require = 1)
	private void quicksters$extract(LivingEntity entity, LivingEntityRenderState state, float partialTicks, CallbackInfo ci) {
		state.setData(FX, null);

		if (!(entity instanceof Player)) {
			return;
		}

		PowerState powers = Powers.get(entity);
		float progress = ClientState.dodgeProgress(entity.getId());

		float vanish = ClientState.vanishing(entity.getId());

		if (vanish >= 0) {
			double yaw = Math.toRadians(entity.getYRot());
			Vec3 run = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)).scale(vanish * vanish * 30);
			state.setData(FX, new QuickstersFx(0, List.of(run.scale(-0.15), run.scale(-0.7)), run, vanish >= 1));
			state.nameTag = null;

			if (vanish >= 1) {
				// Invisível também não projeta sombra.
				state.isInvisible = true;
				state.isInvisibleToPlayer = true;
			}

			return;
		}

		if (powers.idle() && progress < 0) {
			return;
		}

		Vec3 now = entity.getPosition(partialTicks);
		List<Vec3> mirages = new ArrayList<>();
		Deque<Vec3> trail = ClientState.TRAILS.get(entity.getId());

		if (powers.speed > 0 && trail != null && trail.size() > 2) {
			var samples = trail.iterator();
			samples.next();
			Vec3 first = samples.next().subtract(now);
			Vec3 second = samples.next().subtract(now);

			// Só há miragens quando o jogador está realmente correndo.
			if (first.lengthSqr() > 0.2) {
				mirages.add(first.scale(0.35));
				mirages.add(first.scale(0.7));
				mirages.add(first);
				mirages.add(first.add(second).scale(0.5));
			}
		}

		Vec3 dodge = Vec3.ZERO;

		if (progress >= 0) {
			float side = ClientState.DODGES.get(entity.getId()).side();
			float yaw = entity.getYRot() * (float) (Math.PI / 180);
			double amount = Math.sin(progress * Math.PI) * 1.3 * side;
			dodge = new Vec3(Math.cos(yaw) * amount, 0, Math.sin(yaw) * amount);
		}

		state.setData(FX, new QuickstersFx(powers.vibration, mirages, dodge, false));

		if (powers.vibration >= PowerState.MAX_VIBRATION) {
			// Quase invisível: corpo translúcido, sem armadura nem nome.
			state.isInvisible = true;
			state.isInvisibleToPlayer = false;
			state.nameTag = null;
			quicksters$stripArmor(state);
		}
	}

	@Unique
	private static void quicksters$stripArmor(LivingEntityRenderState state) {
		if (state instanceof HumanoidRenderState humanoid) {
			humanoid.headEquipment = ItemStack.EMPTY;
			humanoid.chestEquipment = ItemStack.EMPTY;
			humanoid.legsEquipment = ItemStack.EMPTY;
			humanoid.feetEquipment = ItemStack.EMPTY;
		}
	}

	@Inject(method = SUBMIT, at = @At("HEAD"), cancellable = true, require = 1)
	private void quicksters$before(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		QuickstersFx fx = state.getData(FX);

		if (quicksters$ghost || fx == null) {
			return;
		}

		if (fx.hidden()) {
			ci.cancel();
			return;
		}

		poseStack.pushPose();
		poseStack.translate(fx.dodge().x, fx.dodge().y, fx.dodge().z);

		if (fx.vibration() > 0) {
			// Tremor do corpo: mais rápido e mais amplo a cada nível.
			double t = System.nanoTime() / 1.0E9 * (38 + fx.vibration() * 26);
			double amplitude = 0.012 + fx.vibration() * 0.011;
			poseStack.translate(Math.sin(t * 2.3) * amplitude, Math.sin(t * 3.7) * amplitude * 0.25, Math.cos(t * 1.9) * amplitude);
		}
	}

	@Inject(method = SUBMIT, at = @At("TAIL"), require = 1)
	@SuppressWarnings({"unchecked", "rawtypes"})
	private void quicksters$after(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		QuickstersFx fx = state.getData(FX);

		if (quicksters$ghost || fx == null || fx.hidden()) {
			return;
		}

		boolean invisible = state.isInvisible;
		boolean invisibleToPlayer = state.isInvisibleToPlayer;
		Component name = state.nameTag;
		ItemStack head = ItemStack.EMPTY;
		ItemStack chest = ItemStack.EMPTY;
		ItemStack legs = ItemStack.EMPTY;
		ItemStack feet = ItemStack.EMPTY;

		if (state instanceof HumanoidRenderState humanoid) {
			head = humanoid.headEquipment;
			chest = humanoid.chestEquipment;
			legs = humanoid.legsEquipment;
			feet = humanoid.feetEquipment;
		}

		// As cópias usam a translucidez que o jogo já aplica a aliados invisíveis.
		state.isInvisible = true;
		state.isInvisibleToPlayer = false;
		state.nameTag = null;
		quicksters$stripArmor(state);
		quicksters$ghost = true;
		LivingEntityRenderer renderer = (LivingEntityRenderer) (Object) this;

		try {
			List<Vec3> copies = new ArrayList<>(fx.mirages());

			if (fx.vibration() > 0) {
				double t = System.nanoTime() / 1.0E9 * (21 + fx.vibration() * 17);
				int count = fx.vibration() + 1;

				for (int i = 0; i < count; i++) {
					double angle = t + i * Math.PI * 2 / count;
					double radius = (0.035 + fx.vibration() * 0.028) * (0.6 + 0.4 * Math.sin(t * 2.7 + i * 1.7));
					copies.add(new Vec3(Math.cos(angle) * radius, 0, Math.sin(angle * 1.3) * radius));
				}
			}

			if (fx.dodge().lengthSqr() > 0.01) {
				copies.add(fx.dodge().scale(-0.45));
				copies.add(fx.dodge().scale(-1));
			}

			for (Vec3 offset : copies) {
				poseStack.pushPose();
				poseStack.translate(offset.x, offset.y, offset.z);
				renderer.submit(state, poseStack, collector, camera);
				poseStack.popPose();
			}
		} finally {
			quicksters$ghost = false;
			state.isInvisible = invisible;
			state.isInvisibleToPlayer = invisibleToPlayer;
			state.nameTag = name;

			if (state instanceof HumanoidRenderState humanoid) {
				humanoid.headEquipment = head;
				humanoid.chestEquipment = chest;
				humanoid.legsEquipment = legs;
				humanoid.feetEquipment = feet;
			}

			poseStack.popPose();
		}
	}
}
