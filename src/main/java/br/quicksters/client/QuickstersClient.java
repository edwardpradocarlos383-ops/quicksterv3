package br.quicksters.client;

import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import br.quicksters.Quicksters;
import br.quicksters.net.Payloads;
import br.quicksters.power.PowerState;
import br.quicksters.power.Powers;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class QuickstersClient implements ClientModInitializer {
	private static KeyMapping[] keys;
	private static final boolean[] WAS_DOWN = new boolean[2];
	private static final boolean[] SCROLLED = new boolean[2];
	private static final int[] HELD = new int[2];
	private static final Map<String, LoopSound> SOUNDS = new HashMap<>();

	public static KeyMapping[] keys() {
		return keys;
	}

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(Quicksters.id("powers"));
		keys = new KeyMapping[] {
				key("speed", InputConstants.KEY_R, category),
				key("vibrate", InputConstants.KEY_V, category),
				key("quickmind", InputConstants.KEY_H, category),
				key("rewind", InputConstants.KEY_J, category)};

		ClientLifecycleEvents.CLIENT_STARTED.register(client -> FxData.init());
		ClientTickEvents.END_CLIENT_TICK.register(QuickstersClient::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> FxData.update(context.levelState().cameraRenderState));
		HudElementRegistry.addLast(Quicksters.id("hud"), Hud::draw);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			Powers.CLIENT.clear();
			ClientState.clear();
			SOUNDS.clear();
		});
		receivers();
	}

	private static KeyMapping key(String name, int code, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.quicksters." + name, InputConstants.Type.KEYBOARD, code, category));
	}

	/** Chamado pelo mixin do scroll. Devolve true se o scroll foi usado por um poder. */
	public static boolean scroll(double amount) {
		Minecraft client = Minecraft.getInstance();

		if (keys == null || client.player == null || client.gui.screen() != null || amount == 0) {
			return false;
		}

		boolean used = false;

		for (int power = 0; power < 2; power++) {
			if (keys[power].isDown()) {
				SCROLLED[power] = true;
				ClientPlayNetworking.send(new Payloads.Input(power, amount > 0 ? 1 : -1));
				used = true;
			}
		}

		return used;
	}

	private static void receivers() {
		ClientPlayNetworking.registerGlobalReceiver(Payloads.State.TYPE, (p, context) -> {
			PowerState state = Powers.CLIENT.computeIfAbsent(p.entityId(), k -> new PowerState());
			int oldVibration = state.vibration;
			int oldSpeed = state.speed;
			state.speed = p.speed();
			state.overdrive = p.overdrive();
			state.vibration = p.vibration();
			state.lingering = p.lingering();
			Entity entity = context.client().level == null ? null : context.client().level.getEntity(p.entityId());

			if (entity != null && (state.vibration > oldVibration || state.speed > 0 && oldSpeed == 0)) {
				ClientState.shockwave(entity.position().add(0, 1, 0), 0.8F + state.vibration * 0.2F);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Quickmind.TYPE, (p, context) -> {
			boolean wasActive = ClientState.quickmindActive();
			ClientState.quickmind = p;

			if (!wasActive && p.phase() == 2) {
				ClientState.quickmindStart = System.currentTimeMillis();
				ClientState.lastStep = System.currentTimeMillis();
				sound("quickmind_start", 1F);
			} else if (wasActive && p.phase() != 2) {
				sound("quickmind_end", 1F);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Step.TYPE, (p, context) -> {
			ClientState.lastStep = System.currentTimeMillis();
			ClientState.stepInterval = p.interval();
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Rewind.TYPE, (p, context) -> {
			if (p.active() && !ClientState.rewinding()) {
				ClientState.rewindStart = System.currentTimeMillis();
				sound("quickmind_start", 1.4F);
			} else if (!p.active() && ClientState.rewinding()) {
				sound("quickmind_end", 1.2F);
			}

			ClientState.rewind = p;
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.RewindFrame.TYPE, (p, context) -> {
			if (context.client().level == null) {
				return;
			}

			ClientState.lastRewindFrame = System.currentTimeMillis();

			for (Payloads.Pose pose : p.poses()) {
				Entity entity = context.client().level.getEntity(pose.id());

				if (entity != null) {
					entity.setOldPosAndRot();
					entity.setPos(pose.x(), pose.y(), pose.z());
					entity.setYRot(pose.yRot());
					entity.setXRot(pose.xRot());
					entity.setYHeadRot(pose.headYaw());
				}
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Boom.TYPE, (p, context) -> {
			Vec3 at = new Vec3(p.x(), p.y(), p.z());
			ClientState.shockwave(at, p.size());

			if (p.size() > 2) {
				ClientState.shockwave(at, p.size() * 0.55F);
			}

			if (context.client().player != null) {
				float volume = (float) Math.max(0, 1 - context.client().player.position().distanceTo(at) / 80);
				Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
						SoundEvent.createVariableRangeEvent(Quicksters.id("boom")), p.size() > 2 ? 0.85F : 1.3F, volume));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Dodge.TYPE, (p, context) -> {
			ClientState.DODGES.put(p.entityId(), new ClientState.Dodge(p.side(), System.currentTimeMillis()));
			Entity entity = context.client().level == null ? null : context.client().level.getEntity(p.entityId());

			if (entity != null) {
				ClientState.shockwave(entity.position().add(0, 1, 0), 0.6F);

				if (entity == context.client().player) {
					sound("dodge", 1F);
				}
			}
		});
	}

	private static void sound(String name, float pitch) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(Quicksters.id(name)), pitch, 1F));
	}

	private static void tick(Minecraft client) {
		if (client.player == null || client.level == null) {
			return;
		}

		// Tecla de velocidade/vibração: toque liga e desliga; segurar + scroll ajusta.
		for (int power = 0; power < 2; power++) {
			boolean down = keys[power].isDown() && client.gui.screen() == null;

			if (down && !WAS_DOWN[power]) {
				SCROLLED[power] = false;
				HELD[power] = 0;
			}

			if (down) {
				HELD[power]++;
			} else if (WAS_DOWN[power] && !SCROLLED[power] && HELD[power] < 7 && client.gui.screen() == null) {
				ClientPlayNetworking.send(new Payloads.Input(power, 0));
			}

			WAS_DOWN[power] = down;

			while (keys[power].consumeClick()) {
				// consumido: o controle é feito por isDown
			}
		}

		while (keys[Powers.QUICKMIND].consumeClick()) {
			ClientPlayNetworking.send(new Payloads.Input(Powers.QUICKMIND, 0));
		}

		while (keys[Powers.REWIND].consumeClick()) {
			ClientPlayNetworking.send(new Payloads.Input(Powers.REWIND, 0));
		}

		ClientState.quickmindAmount = approach(ClientState.quickmindAmount, ClientState.quickmindActive() ? 1 : 0, 0.09F);
		ClientState.rewindAmount = approach(ClientState.rewindAmount, ClientState.rewinding() ? 1 : 0, 0.09F);

		movement(client);

		for (Player player : client.level.players()) {
			trail(player);
			loops(client, player);
		}

		ClientState.TRAILS.keySet().removeIf(id -> client.level.getEntity(id) == null);
		SOUNDS.values().removeIf(LoopSound::finished);
	}

	/** Impulso horizontal que se mantém no ar. */
	private static double momentum;

	private static void movement(Minecraft client) {
		var player = client.player;
		Vec3 velocity = player.getDeltaMovement();
		boolean free = client.gui.screen() == null;

		if (ClientState.rewinding() && ClientState.rewind.mine()) {
			// Viajando no tempo: o corpo fica no lugar; W e S movem o relógio.
			int direction = !free ? 0 : client.options.keyUp.isDown() ? 1 : client.options.keyDown.isDown() ? -1 : 0;
			ClientPlayNetworking.send(new Payloads.Input(Powers.SCRUB, direction));
			player.setDeltaMovement(0, Math.min(velocity.y, 0), 0);
			momentum = 0;
			return;
		}

		PowerState state = Powers.get(player);

		if (state.speed <= 0 || player.isPassenger() || player.getAbilities().flying || player.isFallFlying()
				|| player.isInWater() || player.isInLava()) {
			momentum = 0;
			return;
		}

		double moved = Math.hypot(player.getX() - player.xOld, player.getZ() - player.zOld);

		if (free && client.options.keyJump.isDown() && player.horizontalCollision && !state.phasing()) {
			// Correndo parede acima.
			player.setDeltaMovement(velocity.x, Math.min(1.2, 0.35 + state.speed * 0.085), velocity.z);
			momentum = 0;
			return;
		}

		if (player.onGround()) {
			momentum = Math.min(moved, 9.5);
			return;
		}

		if (player.horizontalCollision) {
			momentum = 0;
		}

		if (momentum < 0.3) {
			return;
		}

		int forward = (client.options.keyUp.isDown() ? 1 : 0) - (client.options.keyDown.isDown() ? 1 : 0);
		int left = (client.options.keyLeft.isDown() ? 1 : 0) - (client.options.keyRight.isDown() ? 1 : 0);
		Vec3 direction;

		if (free && (forward != 0 || left != 0)) {
			double yaw = Math.toRadians(player.getYRot());
			direction = new Vec3(-Math.sin(yaw) * forward + Math.cos(yaw) * left, 0, Math.cos(yaw) * forward + Math.sin(yaw) * left).normalize();
		} else {
			// Sem apertar nada o impulso vai se perdendo.
			momentum *= 0.85;
			direction = new Vec3(velocity.x, 0, velocity.z).normalize();
		}

		player.setDeltaMovement(direction.x * momentum, velocity.y, direction.z * momentum);
	}

	private static void trail(Player player) {
		PowerState state = Powers.get(player);
		Deque<Vec3> trail = ClientState.trail(player.getId());

		if (ClientState.vanishing(player.getId()) >= 0) {
			// Para os outros: o viajante dispara correndo antes de sumir.
			float t = ClientState.vanishing(player.getId());

			if (t < 1) {
				double yaw = Math.toRadians(player.getYRot());
				trail.addFirst(player.position().add(-Math.sin(yaw) * t * t * 30, 0, Math.cos(yaw) * t * t * 30));
			} else {
				trail.clear();
			}

			return;
		}

		double moved = Math.hypot(player.getX() - player.xOld, player.getZ() - player.zOld);

		if (state.speed > 0 && moved > 0.2) {
			trail.addFirst(player.position());

			while (trail.size() > 10) {
				trail.removeLast();
			}
		} else if (!trail.isEmpty()) {
			// O ar cortado se dissipa aos poucos.
			trail.removeLast();
		}
	}

	private static void loops(Minecraft client, Player player) {
		PowerState state = Powers.get(player);
		int id = player.getId();

		if (state.speed > 0) {
			loop(client, "speed" + id, "wind", player, () -> {
				double moved = Math.hypot(player.getX() - player.xOld, player.getZ() - player.zOld);
				float volume = Powers.get(player).speed > 0 ? (float) Math.min(1, moved / 3) : 0;
				return new LoopSound.Mix(volume, (float) Math.min(2, 0.7 + moved / 6));
			});
		}

		if (state.vibration > 0) {
			loop(client, "vib" + id, "vibration", player, () -> {
				int level = Powers.get(player).vibration;
				return new LoopSound.Mix(level == 0 ? 0 : 0.25F + level * 0.18F, 0.6F + level * 0.3F);
			});
		}

		if (player == client.player && (ClientState.quickmindActive() || ClientState.rewinding())) {
			loop(client, "time", ClientState.rewinding() ? "rewind" : "quickmind", player, () -> {
				boolean on = ClientState.quickmindActive() || ClientState.rewinding();
				float pitch = ClientState.rewinding() && ClientState.rewind.direction() > 0 ? 1.35F : 1F;
				return new LoopSound.Mix(on ? 0.7F : 0, pitch);
			});
		}
	}

	private static void loop(Minecraft client, String key, String sound, Entity entity, java.util.function.Supplier<LoopSound.Mix> mix) {
		LoopSound current = SOUNDS.get(key);

		if ((current == null || current.finished()) && mix.get().volume() > 0.01F) {
			LoopSound created = new LoopSound(sound, entity, mix);
			SOUNDS.put(key, created);
			client.getSoundManager().play(created);
		}
	}

	private static float approach(float value, float target, float step) {
		return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
	}
}
