package br.quicksters.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import br.quicksters.Quicksters;
import br.quicksters.net.Payloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

/** Grava os últimos 60 segundos e permite percorrê-los para trás e para frente. */
public final class RewindServer {
	/** Um quadro a cada INTERVAL ticks; 3 dias do Minecraft no total. */
	private static final int INTERVAL = 10;
	private static final int HISTORY = 3 * 24000 / INTERVAL;
	private static final double RADIUS = 64;

	private record Snap(Vec3 pos, float yRot, float xRot, float headYaw, Vec3 velocity, float health, CompoundTag nbt, boolean player) {
	}

	private record BlockChange(BlockPos pos, BlockState before, BlockState after, CompoundTag beforeData) {
	}

	private static final class Frame {
		final Map<UUID, Snap> entities = new HashMap<>();
		final List<BlockChange> blocks = new ArrayList<>();
	}

	/** Passado de uma dimensão. */
	private static final class History {
		final ArrayList<Frame> frames = new ArrayList<>();
		final Map<UUID, CompoundTag> nbt = new HashMap<>();
		Frame pending = new Frame();
		int ticks;
		int count;
	}

	private static final Map<ServerLevel, History> HISTORIES = new HashMap<>();
	/** Entidades removidas pela própria viagem (podem ser recriadas sem duplicar itens). */
	private static final Set<UUID> REMOVED = new HashSet<>();
	private static final Set<UUID> RECREATED = new HashSet<>();

	private static ServerLevel level;
	private static History history;
	private static UUID traveler;
	private static int travelerId;
	private static double cursor;
	private static double speed;
	private static int direction;
	private static int index;
	private static Vec3 anchor;
	private static boolean applying;
	private static boolean wasFrozen;
	private static long clock;

	private RewindServer() {
	}

	public static boolean active() {
		return traveler != null;
	}

	public static void press(MinecraftServer server, ServerPlayer player) {
		if (traveler != null) {
			if (player.getUUID().equals(traveler)) {
				finish(server);
			}

			return;
		}

		if (QuickmindServer.active()) {
			player.sendOverlayMessage(Component.literal("Desative o Quickmind antes de voltar no tempo."));
			return;
		}

		History found = HISTORIES.get(player.level());

		if (found != null) {
			record(player.level(), found);
		}

		if (found == null || found.frames.size() < 8) {
			player.sendOverlayMessage(Component.literal("Ainda não há passado suficiente para voltar."));
			return;
		}

		level = player.level();
		history = found;
		traveler = player.getUUID();
		travelerId = player.getId();
		cursor = history.frames.size() - 1;
		index = history.frames.size() - 1;
		clock = Math.round(cursor * INTERVAL);
		anchor = player.position();
		direction = 0;
		speed = 0;
		REMOVED.clear();
		RECREATED.clear();
		freezeBody(player, true);
		wasFrozen = server.tickRateManager().isFrozen();
		server.tickRateManager().setFrozen(true);
		broadcastState(server);
	}

	/** W = 1 (voltar), S = -1 (avançar). */
	public static void scrub(ServerPlayer player, int value) {
		if (player.getUUID().equals(traveler)) {
			direction = value;
		}
	}

	private static void freezeBody(ServerPlayer player, boolean freeze) {
		for (Holder<Attribute> attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
			AttributeInstance instance = player.getAttribute(attribute);

			if (instance == null) {
				continue;
			}

			if (freeze) {
				instance.addOrUpdateTransientModifier(new AttributeModifier(Quicksters.id("rewinding"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			} else {
				instance.removeModifier(Quicksters.id("rewinding"));
			}
		}
	}

	public static void beforeSetBlock(ServerLevel where, BlockPos pos, BlockState after) {
		if (applying || traveler != null) {
			return;
		}

		History target = HISTORIES.get(where);

		if (target == null) {
			return;
		}

		BlockState before = where.getBlockState(pos);

		if (before == after) {
			return;
		}

		BlockEntity blockEntity = where.getBlockEntity(pos);
		CompoundTag data = blockEntity == null ? null : blockEntity.saveWithFullMetadata(where.registryAccess());
		target.pending.blocks.add(new BlockChange(pos.immutable(), before, after, data));
	}

	public static void tick(MinecraftServer server) {
		if (traveler != null) {
			travel(server);
			return;
		}

		if (!server.tickRateManager().runsNormally()) {
			return;
		}

		Set<ServerLevel> occupied = new HashSet<>();

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			occupied.add(player.level());
		}

		for (ServerLevel current : occupied) {
			History target = HISTORIES.computeIfAbsent(current, k -> new History());

			if (++target.ticks >= INTERVAL) {
				record(current, target);
			}
		}
	}

	private static void record(ServerLevel where, History target) {
		target.ticks = 0;
		Frame frame = target.pending;
		target.pending = new Frame();
		boolean refresh = ++target.count % 60 == 0;

		for (ServerPlayer player : where.players()) {
			frame.entities.put(player.getUUID(), snap(player, null, true));

			for (Entity entity : where.getEntities(player, player.getBoundingBox().inflate(RADIUS), e -> !(e instanceof ServerPlayer) && e.isAlive())) {
				UUID id = entity.getUUID();

				if (frame.entities.containsKey(id)) {
					continue;
				}

				CompoundTag nbt = target.nbt.get(id);

				if (nbt == null || refresh) {
					nbt = save(entity);
					target.nbt.put(id, nbt);
				}

				frame.entities.put(id, snap(entity, nbt, false));
			}
		}

		target.frames.add(frame);

		if (target.frames.size() > HISTORY) {
			target.frames.removeFirst();
		}

		if (refresh) {
			target.nbt.keySet().retainAll(frame.entities.keySet());
		}
	}

	private static Snap snap(Entity entity, CompoundTag nbt, boolean player) {
		float health = entity instanceof LivingEntity living ? living.getHealth() : 0;
		return new Snap(entity.position(), entity.getYRot(), entity.getXRot(), entity.getYHeadRot(), entity.getDeltaMovement(), health, nbt, player);
	}

	private static CompoundTag save(Entity entity) {
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
		entity.saveWithoutId(output);
		CompoundTag tag = output.buildResult();
		tag.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
		return tag;
	}

	private static void travel(MinecraftServer server) {
		ServerPlayer player = server.getPlayerList().getPlayer(traveler);

		if (player == null || !player.isAlive() || player.level() != level) {
			finish(server);
			return;
		}

		if (player.position().distanceToSqr(anchor) > 2.25) {
			player.teleportTo(anchor.x, anchor.y, anchor.z);
		}

		// Quanto mais tempo segurando, mais rápido o tempo corre.
		speed = direction == 0 ? 0 : Math.min(12.0, Math.max(0.15, speed * 1.035 + 0.01));
		double before = cursor;
		cursor = Math.max(0, Math.min(history.frames.size() - 1, cursor - direction * speed));

		if (cursor != before) {
			apply(server, (int) Math.round(cursor));
			long now = Math.round(cursor * INTERVAL);
			addClock(server, now - clock);
			clock = now;
		}

		broadcastState(server);
	}

	private static void apply(MinecraftServer server, int target) {
		applying = true;

		try {
			while (index > target) {
				List<BlockChange> changes = history.frames.get(index).blocks;

				for (int i = changes.size() - 1; i >= 0; i--) {
					BlockChange change = changes.get(i);
					place(change.pos, change.before, change.beforeData);
				}

				index--;
			}

			while (index < target) {
				index++;

				for (BlockChange change : history.frames.get(index).blocks) {
					place(change.pos, change.after, null);
				}
			}

			applyEntities(server, history.frames.get(target));
		} finally {
			applying = false;
		}
	}

	private static void place(BlockPos pos, BlockState state, CompoundTag data) {
		// 2 = avisa os clientes, 16 = não recalcula o formato dos vizinhos.
		level.setBlock(pos, state, 2 | 16);

		if (data != null) {
			BlockEntity blockEntity = level.getBlockEntity(pos);

			if (blockEntity != null) {
				blockEntity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
				blockEntity.setChanged();
			}
		}
	}

	private static void applyEntities(MinecraftServer server, Frame frame) {
		List<Payloads.Pose> poses = new ArrayList<>();
		int age = (history.frames.size() - 1 - index) * INTERVAL;
		int low = (int) Math.floor(cursor);
		Frame older = history.frames.get(low);
		Frame newer = history.frames.get(Math.min(low + 1, history.frames.size() - 1));
		double blend = cursor - low;

		// Some com o que ainda não existia naquele instante.
		List<Entity> remove = new ArrayList<>();

		for (Entity entity : level.getAllEntities()) {
			if (entity instanceof ServerPlayer || frame.entities.containsKey(entity.getUUID())) {
				continue;
			}

			UUID id = entity.getUUID();
			boolean bornLater = entity.tickCount <= age && history.nbt.containsKey(id);

			if (bornLater || RECREATED.contains(id)) {
				remove.add(entity);
			}
		}

		for (Entity entity : remove) {
			REMOVED.add(entity.getUUID());
			RECREATED.remove(entity.getUUID());
			entity.discard();
		}

		for (Map.Entry<UUID, Snap> entry : frame.entities.entrySet()) {
			UUID id = entry.getKey();
			Snap snap = entry.getValue();

			if (id.equals(traveler)) {
				continue;
			}

			Snap from = older.entities.get(id);
			Snap to = newer.entities.get(id);
			Vec3 pos = from != null && to != null ? from.pos.lerp(to.pos, blend) : snap.pos;
			Entity entity = snap.player ? server.getPlayerList().getPlayer(id) : level.getEntity(id);

			if (entity == null) {
				// Itens apanhados não voltam ao chão: evitaria duplicar o inventário.
				if (snap.player || snap.nbt == null
						|| snap.nbt.getStringOr("id", "").equals("minecraft:item") && !REMOVED.contains(id)
						// Só recria perto do viajante, para não duplicar quem está em chunk descarregado.
						|| pos.distanceToSqr(anchor) > RADIUS * RADIUS) {
					continue;
				}

				EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), snap.nbt.copy()),
						level, new EntitySpawnRequest(EntitySpawnReason.LOAD, true)).ifPresent(created -> {
							created.snapTo(snap.pos.x, snap.pos.y, snap.pos.z, snap.yRot, snap.xRot);

							if (level.addFreshEntity(created)) {
								RECREATED.add(id);
								REMOVED.remove(id);
							}
						});
				continue;
			}

			if (entity.level() != level) {
				continue;
			}

			if (entity instanceof ServerPlayer other) {
				other.teleportTo(pos.x, pos.y, pos.z);
			} else {
				entity.snapTo(pos.x, pos.y, pos.z, snap.yRot, snap.xRot);
				entity.setYHeadRot(snap.headYaw);

				if (!(entity instanceof ItemEntity)) {
					entity.setDeltaMovement(snap.velocity);
				}

				poses.add(new Payloads.Pose(entity.getId(), pos.x, pos.y, pos.z, snap.yRot, snap.xRot, snap.headYaw));
			}

			if (entity instanceof LivingEntity living && snap.health > 0) {
				living.setHealth(snap.health);
			}
		}

		ServerPowers.broadcast(server, new Payloads.RewindFrame(poses));
	}

	private static void addClock(MinecraftServer server, long ticks) {
		if (level.dimension() == Level.OVERWORLD) {
			server.clockManager().addTicks(level.registryAccess().getOrThrow(WorldClocks.OVERWORLD), (int) ticks);
		}
	}

	private static void finish(MinecraftServer server) {
		if (traveler == null) {
			return;
		}

		ServerPlayer player = server.getPlayerList().getPlayer(traveler);

		if (player != null) {
			freezeBody(player, false);
		}

		traveler = null;
		server.tickRateManager().setFrozen(wasFrozen);

		// O que vinha depois deixa de existir: começa uma nova linha do tempo.
		while (history.frames.size() > index + 1) {
			history.frames.removeLast();
		}

		history.pending = new Frame();
		history.nbt.clear();
		broadcastState(server);
	}

	public static void leave(MinecraftServer server, UUID id) {
		if (id.equals(traveler)) {
			finish(server);
		}
	}

	public static void reset(MinecraftServer server) {
		finish(server);
		HISTORIES.clear();
		history = null;
		level = null;
	}

	private static void broadcastState(MinecraftServer server) {
		int last = history.frames.size() - 1;
		float position = last <= 0 ? 1F : (float) Math.min(1, cursor / last);
		int seconds = (int) Math.max(0, Math.round((last - cursor) * INTERVAL / 20.0));
		// direction: W volta (-1 na tela), S avança (+1).
		int shown = -direction;

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ServerPowers.send(player, new Payloads.Rewind(traveler != null, player.getUUID().equals(traveler), shown, position, travelerId, seconds));
		}
	}
}
