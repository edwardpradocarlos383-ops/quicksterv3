package br.quicksters.server;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import br.quicksters.net.Payloads;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Quickmind: o mundo quase para. Em multiplayer todos precisam aceitar. */
public final class QuickmindServer {
	/** O mundo avança 1 tick a cada STEP_INTERVAL ticks (cerca de 3% da velocidade normal). */
	public static final int STEP_INTERVAL = 30;
	private static final int DURATION = 20 * 60 * 3;
	private static final int VOTE_TIMEOUT = 20 * 30;
	private static final int IDLE = 0;
	private static final int VOTING = 1;
	private static final int ACTIVE = 2;

	private static int phase = IDLE;
	private static UUID requester;
	private static String requesterName = "";
	private static final Set<UUID> ACCEPTED = new HashSet<>();
	private static int timer;
	private static int stepCounter;
	private static boolean wasFrozen;

	private QuickmindServer() {
	}

	public static boolean active() {
		return phase == ACTIVE;
	}

	public static void press(MinecraftServer server, ServerPlayer player) {
		if (phase == ACTIVE) {
			// Só quem pediu pode desativar.
			if (player.getUUID().equals(requester)) {
				end(server, "O Quickmind foi desativado.");
			} else {
				player.sendOverlayMessage(Component.literal("Só " + requesterName + " pode desativar o Quickmind."));
			}

			return;
		}

		if (RewindServer.active()) {
			player.sendOverlayMessage(Component.literal("O tempo está sendo rebobinado agora."));
			return;
		}

		if (phase == IDLE) {
			requester = player.getUUID();
			requesterName = player.getScoreboardName();
			ACCEPTED.clear();
			ACCEPTED.add(requester);

			if (server.getPlayerList().getPlayers().size() <= 1) {
				start(server);
				return;
			}

			phase = VOTING;
			timer = VOTE_TIMEOUT;
			Component message = Component.literal(requesterName + " quer ativar: Quickmind! ")
					.withStyle(ChatFormatting.AQUA)
					.append(Component.literal("Aperte [").withStyle(ChatFormatting.WHITE))
					.append(Component.keybind("key.quicksters.quickmind").withStyle(ChatFormatting.YELLOW))
					.append(Component.literal("] para aceitar.").withStyle(ChatFormatting.WHITE));

			for (ServerPlayer other : server.getPlayerList().getPlayers()) {
				other.sendSystemMessage(message);
			}

			checkVotes(server);
			return;
		}

		if (player.getUUID().equals(requester)) {
			cancel(server, requesterName + " cancelou o pedido de Quickmind.");
		} else if (ACCEPTED.add(player.getUUID())) {
			announce(server, player.getScoreboardName() + " aceitou o Quickmind.");
			checkVotes(server);
		}
	}

	private static void checkVotes(MinecraftServer server) {
		if (server.getPlayerList().getPlayers().stream().allMatch(p -> ACCEPTED.contains(p.getUUID()))) {
			start(server);
		} else {
			sync(server);
		}
	}

	private static void start(MinecraftServer server) {
		phase = ACTIVE;
		timer = DURATION;
		stepCounter = 0;
		wasFrozen = server.tickRateManager().isFrozen();
		server.tickRateManager().setFrozen(true);
		sync(server);
	}

	public static void tick(MinecraftServer server) {
		if (phase == VOTING) {
			if (--timer <= 0) {
				cancel(server, "O pedido de Quickmind expirou.");
			} else if (timer % 10 == 0) {
				sync(server);
			}
		} else if (phase == ACTIVE) {
			if (++stepCounter >= STEP_INTERVAL) {
				stepCounter = 0;
				server.tickRateManager().stepGameIfPaused(1);
				ServerPowers.broadcast(server, new Payloads.Step(STEP_INTERVAL));
			}

			if (--timer <= 0) {
				end(server, "O Quickmind acabou.");
			} else if (timer % 10 == 0) {
				sync(server);
			}
		}
	}

	public static void leave(MinecraftServer server, UUID id) {
		if (phase == IDLE) {
			return;
		}

		ACCEPTED.remove(id);

		if (id.equals(requester)) {
			end(server, requesterName + " saiu. Quickmind encerrado.");
		} else if (phase == VOTING) {
			// O jogador que saiu ainda pode estar na lista neste momento.
			List<ServerPlayer> players = server.getPlayerList().getPlayers();

			if (players.stream().filter(p -> !p.getUUID().equals(id)).allMatch(p -> ACCEPTED.contains(p.getUUID()))) {
				start(server);
			}
		}
	}

	public static void stop(MinecraftServer server) {
		if (phase == ACTIVE) {
			server.tickRateManager().setFrozen(wasFrozen);
		}

		phase = IDLE;
	}

	private static void end(MinecraftServer server, String message) {
		stop(server);
		announce(server, message);
		sync(server);
	}

	private static void cancel(MinecraftServer server, String message) {
		phase = IDLE;
		announce(server, message);
		sync(server);
	}

	private static void announce(MinecraftServer server, String message) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.AQUA));
		}
	}

	private static void sync(MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers();

		for (ServerPlayer player : players) {
			ServerPowers.send(player, new Payloads.Quickmind(phase, requesterName, player.getUUID().equals(requester),
					ACCEPTED.size(), players.size(), timer));
		}
	}
}
