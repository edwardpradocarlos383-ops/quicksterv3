package br.quicksters.power;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Consulta de poderes que funciona dos dois lados (usada pelos mixins de física). */
public final class Powers {
	public static final int SPEED = 0;
	public static final int VIBRATE = 1;
	public static final int QUICKMIND = 2;
	public static final int REWIND = 3;
	/** Direção escolhida enquanto viaja no tempo (W = voltar, S = avançar). */
	public static final int SCRUB = 4;

	public static final Map<UUID, PowerState> SERVER = new ConcurrentHashMap<>();
	public static final Map<Integer, PowerState> CLIENT = new ConcurrentHashMap<>();

	private static final PowerState NONE = new PowerState();

	private Powers() {
	}

	/** Somente leitura: nunca altere o objeto retornado. */
	public static PowerState get(Entity entity) {
		if (!(entity instanceof Player player)) {
			return NONE;
		}

		PowerState state = player.level().isClientSide() ? CLIENT.get(player.getId()) : SERVER.get(player.getUUID());
		return state == null || player.isSpectator() ? NONE : state;
	}
}
