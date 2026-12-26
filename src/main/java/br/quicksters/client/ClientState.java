package br.quicksters.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.quicksters.net.Payloads;
import net.minecraft.world.phys.Vec3;

/** Tudo o que o cliente lembra para desenhar os efeitos. */
public final class ClientState {
	public record Shockwave(Vec3 center, long start, float size) {
	}

	public record Dodge(float side, long start) {
	}

	public static Payloads.Quickmind quickmind;
	public static Payloads.Rewind rewind;
	public static long quickmindStart;
	public static long rewindStart;
	public static long lastStep;
	public static int stepInterval = 30;
	public static long lastRewindFrame;
	/** Intensidades suavizadas (0 a 1) para entrar e sair sem "pulos". */
	public static float quickmindAmount;
	public static float rewindAmount;

	/** Últimas posições de cada velocista; o primeiro é o mais recente. */
	public static final Map<Integer, Deque<Vec3>> TRAILS = new HashMap<>();
	public static final List<Shockwave> SHOCKWAVES = new ArrayList<>();
	public static final Map<Integer, Dodge> DODGES = new HashMap<>();

	private ClientState() {
	}

	public static boolean quickmindActive() {
		return quickmind != null && quickmind.phase() == 2;
	}

	public static boolean rewinding() {
		return rewind != null && rewind.active();
	}

	/** Para os outros jogadores: 0 a 1 enquanto o viajante dispara, 1 depois de sumir, -1 se não é o caso. */
	public static float vanishing(int entityId) {
		if (!rewinding() || rewind.mine() || rewind.travelerId() != entityId) {
			return -1;
		}

		return Math.min(1F, (System.currentTimeMillis() - rewindStart) / 700F);
	}

	/** Progresso da esquiva (0 a 1), ou -1 se não houver. */
	public static float dodgeProgress(int entityId) {
		Dodge dodge = DODGES.get(entityId);

		if (dodge == null) {
			return -1;
		}

		float t = (System.currentTimeMillis() - dodge.start) / 350F;
		return t >= 1 ? -1 : t;
	}

	public static void shockwave(Vec3 center, float size) {
		SHOCKWAVES.add(new Shockwave(center, System.currentTimeMillis(), size));

		while (SHOCKWAVES.size() > 8) {
			SHOCKWAVES.removeFirst();
		}
	}

	public static Deque<Vec3> trail(int id) {
		return TRAILS.computeIfAbsent(id, k -> new ArrayDeque<>());
	}

	public static void clear() {
		quickmind = null;
		rewind = null;
		quickmindAmount = 0;
		rewindAmount = 0;
		TRAILS.clear();
		SHOCKWAVES.clear();
		DODGES.clear();
	}
}
