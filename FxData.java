package br.quicksters.client;

import java.util.Deque;
import java.util.Map;

import br.quicksters.Quicksters;
import br.quicksters.power.PowerState;
import br.quicksters.power.Powers;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Envia dados em tempo real para o shader através de uma textura 64x4:
 * linha 0 = intensidades, 1 = rastros, 2 = ondas de choque, 3 = jogadores vibrando.
 */
public final class FxData {
	private static final int WIDTH = 64;
	private static final int HEIGHT = 4;
	private static NativeImage image;
	private static DynamicTexture texture;

	private FxData() {
	}

	public static void init() {
		image = new NativeImage(WIDTH, HEIGHT, true);
		texture = new DynamicTexture(() -> "quicksters fx data", image);
		Minecraft.getInstance().getTextureManager().register(Quicksters.id("textures/effect/data.png"), texture);
	}

	public static void update(CameraRenderState camera) {
		Minecraft client = Minecraft.getInstance();

		if (image == null || client.player == null || client.level == null) {
			return;
		}

		for (int x = 0; x < WIDTH; x++) {
			for (int y = 0; y < HEIGHT; y++) {
				image.setPixel(x, y, 0);
			}
		}

		long now = System.currentTimeMillis();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Matrix4f matrix = new Matrix4f(camera.projectionMatrix).mul(new Matrix4f(camera.viewRotationMatrix));
		float focal = Math.abs(camera.projectionMatrix.m11());

		PowerState self = Powers.get(client.player);
		boolean firstPerson = client.options.getCameraType().isFirstPerson();
		Vec3 motion = client.player.position().subtract(client.player.xOld, client.player.yOld, client.player.zOld);
		float tunnel = self.speed > 0 ? clamp((float) (Math.hypot(motion.x, motion.z) - 0.25) / 4F) : 0;

		if (ClientState.rewinding() && ClientState.rewind.mine()) {
			// Sensação de correr pela força de aceleração, mesmo parado.
			tunnel = ClientState.rewind.direction() != 0 ? 1F : 0.45F;
		}

		float dodge = 0;
		float progress = ClientState.dodgeProgress(client.player.getId());

		if (progress >= 0) {
			dodge = ClientState.DODGES.get(client.player.getId()).side() * (float) Math.sin(progress * Math.PI);
		}

		float pulse = ClientState.quickmindActive() ? clamp((now - ClientState.quickmindStart) / 1200F) : 1F;
		int direction = ClientState.rewinding() ? ClientState.rewind.direction() : 0;

		put(0, 0, self.vibration / 4F, ClientState.quickmindAmount, ClientState.rewindAmount, 1);
		put(1, 0, tunnel, 0.5F + dodge * 0.5F, 0.5F + direction * 0.5F, pulse);
		put16(2, 0, (int) ((now / 10) % 65536), firstPerson ? 65535 : 0);

		int points = 0;

		for (Map.Entry<Integer, Deque<Vec3>> entry : ClientState.TRAILS.entrySet()) {
			Entity entity = client.level.getEntity(entry.getKey());

			if (entity == null || entry.getValue().isEmpty()) {
				continue;
			}

			boolean own = entity == client.player && firstPerson;
			Vec3 head = entity.getPosition(partial);
			int age = 0;
			boolean start = true;

			for (Vec3 sample : entry.getValue()) {
				if (points >= 32 || age > 9) {
					break;
				}

				// A primeira amostra é a posição interpolada atual, para o rastro "colar" no jogador.
				Vec3 world = (age == 0 ? head : sample).add(0, entity.getBbHeight() * 0.55, 0);
				float strength = 1F - age / 10F;
				age++;

				if (own && age < 3) {
					continue;
				}

				Vector4f clip = project(matrix, camera.pos, world);

				if (clip.w < 0.3F || occluded(client, camera.pos, world)) {
					start = true;
					continue;
				}

				float u = clip.x / clip.w * 0.5F + 0.5F;
				float v = clip.y / clip.w * 0.5F + 0.5F;

				if (u < -0.5F || u > 1.5F || v < -0.5F || v > 1.5F) {
					start = true;
					continue;
				}

				put16(points * 2, 1, encode(u), encode(v));
				put(points * 2 + 1, 1, clamp(0.55F * focal / clip.w * 2F), clamp(strength), start ? 1 : 0, 1);
				start = false;
				points++;
			}
		}

		ClientState.SHOCKWAVES.removeIf(s -> now - s.start() > 900);
		int waves = 0;

		for (ClientState.Shockwave wave : ClientState.SHOCKWAVES) {
			Vector4f clip = project(matrix, camera.pos, wave.center());

			if (clip.w < 0.3F || waves >= 8) {
				continue;
			}

			float life = (now - wave.start()) / 900F;
			float radius = wave.size() * (0.2F + 2.8F * (1 - (1 - life) * (1 - life))) * focal / clip.w * 0.5F;
			put16(waves * 2, 2, encode(clip.x / clip.w * 0.5F + 0.5F), encode(clip.y / clip.w * 0.5F + 0.5F));
			put(waves * 2 + 1, 2, clamp(radius / 2F), 1 - life, 0, 1);
			waves++;
		}

		int haze = 0;

		for (Entity entity : client.level.players()) {
			PowerState state = Powers.get(entity);

			if (state.vibration <= 0 || entity == client.player && firstPerson || haze >= 16) {
				continue;
			}

			Vec3 center = entity.getPosition(partial).add(0, entity.getBbHeight() * 0.5, 0);
			Vector4f clip = project(matrix, camera.pos, center);

			if (clip.w < 0.3F || occluded(client, camera.pos, center)) {
				continue;
			}

			float scale = focal / clip.w * 0.5F;
			put16(haze * 2, 3, encode(clip.x / clip.w * 0.5F + 0.5F), encode(clip.y / clip.w * 0.5F + 0.5F));
			put(haze * 2 + 1, 3, clamp(0.8F * scale), clamp(1.4F * scale), state.vibration / 4F, 1);
			haze++;
		}

		put(3, 0, points / 255F, waves / 255F, haze / 255F, 1);
		texture.upload();
	}

	private static Vector4f project(Matrix4f matrix, Vec3 camera, Vec3 world) {
		return new Vector4f((float) (world.x - camera.x), (float) (world.y - camera.y), (float) (world.z - camera.z), 1F).mul(matrix);
	}

	private static boolean occluded(Minecraft client, Vec3 from, Vec3 to) {
		return client.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player))
				.getType() != HitResult.Type.MISS;
	}

	/** Coordenada de tela de -0.5 a 1.5 em 16 bits. */
	private static int encode(float value) {
		return Math.round(clamp((value + 0.5F) / 2F) * 65535F);
	}

	private static float clamp(float value) {
		return Math.max(0, Math.min(1, value));
	}

	private static void put(int x, int y, float r, float g, float b, float a) {
		image.setPixel(x, y, argb(Math.round(clamp(r) * 255), Math.round(clamp(g) * 255), Math.round(clamp(b) * 255), Math.round(clamp(a) * 255)));
	}

	private static void put16(int x, int y, int first, int second) {
		image.setPixel(x, y, argb(first >> 8, first & 255, second >> 8, second & 255));
	}

	private static int argb(int r, int g, int b, int a) {
		return a << 24 | r << 16 | g << 8 | b;
	}
}
