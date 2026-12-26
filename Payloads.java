package br.quicksters.net;

import java.util.ArrayList;
import java.util.List;

import br.quicksters.Quicksters;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Pacotes do mod. */
public final class Payloads {
	/** Cliente -> servidor: scroll (delta != 0) ou toque na tecla (delta == 0). */
	public record Input(int power, int delta) implements CustomPacketPayload {
		public static final Type<Input> TYPE = new Type<>(Quicksters.id("input"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.power);
					buf.writeVarInt(p.delta);
				},
				buf -> new Input(buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<Input> type() {
			return TYPE;
		}
	}

	public record State(int entityId, int speed, float overdrive, int vibration, boolean lingering) implements CustomPacketPayload {
		public static final Type<State> TYPE = new Type<>(Quicksters.id("state"));
		public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.entityId);
					buf.writeVarInt(p.speed);
					buf.writeFloat(p.overdrive);
					buf.writeVarInt(p.vibration);
					buf.writeBoolean(p.lingering);
				},
				buf -> new State(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readBoolean()));

		@Override
		public Type<State> type() {
			return TYPE;
		}
	}

	/** phase: 0 = desligado, 1 = votação, 2 = ativo. */
	public record Quickmind(int phase, String requester, boolean mine, int accepted, int total, int ticksLeft) implements CustomPacketPayload {
		public static final Type<Quickmind> TYPE = new Type<>(Quicksters.id("quickmind"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Quickmind> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.phase);
					buf.writeUtf(p.requester);
					buf.writeBoolean(p.mine);
					buf.writeVarInt(p.accepted);
					buf.writeVarInt(p.total);
					buf.writeVarInt(p.ticksLeft);
				},
				buf -> new Quickmind(buf.readVarInt(), buf.readUtf(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<Quickmind> type() {
			return TYPE;
		}
	}

	/** Um "quadro" do mundo quase parado avançou. */
	public record Step(int interval) implements CustomPacketPayload {
		public static final Type<Step> TYPE = new Type<>(Quicksters.id("step"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Step> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeVarInt(p.interval),
				buf -> new Step(buf.readVarInt()));

		@Override
		public Type<Step> type() {
			return TYPE;
		}
	}

	/** direction: -1 voltando, 0 parado, 1 avançando. position: 0 = passado mais antigo, 1 = presente. */
	public record Rewind(boolean active, boolean mine, int direction, float position, int travelerId, int secondsBack) implements CustomPacketPayload {
		public static final Type<Rewind> TYPE = new Type<>(Quicksters.id("rewind"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Rewind> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeBoolean(p.active);
					buf.writeBoolean(p.mine);
					buf.writeVarInt(p.direction + 1);
					buf.writeFloat(p.position);
					buf.writeVarInt(p.travelerId);
					buf.writeVarInt(p.secondsBack);
				},
				buf -> new Rewind(buf.readBoolean(), buf.readBoolean(), buf.readVarInt() - 1, buf.readFloat(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<Rewind> type() {
			return TYPE;
		}
	}

	/** Estrondo sônico ou soco de massa infinita. */
	public record Boom(double x, double y, double z, float size) implements CustomPacketPayload {
		public static final Type<Boom> TYPE = new Type<>(Quicksters.id("boom"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Boom> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeDouble(p.x);
					buf.writeDouble(p.y);
					buf.writeDouble(p.z);
					buf.writeFloat(p.size);
				},
				buf -> new Boom(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat()));

		@Override
		public Type<Boom> type() {
			return TYPE;
		}
	}

	public record Pose(int id, double x, double y, double z, float yRot, float xRot, float headYaw) {
	}

	/** Posições das entidades no instante rebobinado. */
	public record RewindFrame(List<Pose> poses) implements CustomPacketPayload {
		public static final Type<RewindFrame> TYPE = new Type<>(Quicksters.id("rewind_frame"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RewindFrame> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.poses.size());

					for (Pose e : p.poses) {
						buf.writeVarInt(e.id);
						buf.writeDouble(e.x);
						buf.writeDouble(e.y);
						buf.writeDouble(e.z);
						buf.writeFloat(e.yRot);
						buf.writeFloat(e.xRot);
						buf.writeFloat(e.headYaw);
					}
				},
				buf -> {
					int size = buf.readVarInt();
					List<Pose> list = new ArrayList<>(Math.min(size, 4096));

					for (int i = 0; i < size; i++) {
						list.add(new Pose(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
								buf.readFloat(), buf.readFloat(), buf.readFloat()));
					}

					return new RewindFrame(list);
				});

		@Override
		public Type<RewindFrame> type() {
			return TYPE;
		}
	}

	/** Esquiva de projétil em supervelocidade. */
	public record Dodge(int entityId, float side) implements CustomPacketPayload {
		public static final Type<Dodge> TYPE = new Type<>(Quicksters.id("dodge"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Dodge> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.entityId);
					buf.writeFloat(p.side);
				},
				buf -> new Dodge(buf.readVarInt(), buf.readFloat()));

		@Override
		public Type<Dodge> type() {
			return TYPE;
		}
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Input.TYPE, Input.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Quickmind.TYPE, Quickmind.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Step.TYPE, Step.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Rewind.TYPE, Rewind.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RewindFrame.TYPE, RewindFrame.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Dodge.TYPE, Dodge.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Boom.TYPE, Boom.CODEC);
	}
}
