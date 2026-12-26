package br.quicksters.client;

import br.quicksters.power.PowerState;
import br.quicksters.power.Powers;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** HUD em pixels no canto inferior direito, mais os avisos do Quickmind e da viagem no tempo. */
public final class Hud {
	private static final String[][] ICONS = {
			{ // velocidade: raio
					".....XXXX..", "....XXXX...", "...XXXX....", "..XXXX.....", ".XXXXXXXX..", "....XXXX...", "...XXXX....",
					"...XXX.....", "..XXX......", "..XX.......", ".XX........"},
			{ // vibração: silhueta tremida
					".X..XXX..X.", "X...XXX...X", ".X..XXX..X.", "X.XXXXXXX.X", ".X.XXXXX.X.", "X..XXXXX..X", ".X.XXXXX.X.",
					"X...X.X...X", ".X..X.X..X.", "X...X.X...X", "...XX.XX..."},
			{ // quickmind: olho com relâmpago
					"...........", "...XXXXX...", ".XX.....XX.", "X....XX...X", "X...XX....X", "X..XXXXX..X", "X.....XX..X",
					"X....XX...X", ".XX.....XX.", "...XXXXX...", "..........."},
			{ // voltar no tempo: seta circular
					"...XXXXX...", ".XX.....XX.", ".X...X...X.", "X....X....X", "X....X....X", "X....XXX..X", "..........X",
					".X.......X.", "XXX.....XX.", ".XX.XXXXX..", "..X........"}};
	private static final int[] COLORS = {0xFFFFD83D, 0xFF46F0FF, 0xFF9DB8FF, 0xFFC792FF};

	private Hud() {
	}

	public static void draw(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();

		if (client.player == null || client.player.isSpectator()) {
			return;
		}

		PowerState state = Powers.get(client.player);
		Font font = client.font;
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		long now = System.currentTimeMillis();
		KeyMapping[] keys = QuickstersClient.keys();
		boolean[] on = {state.speed > 0, state.vibration > 0, ClientState.quickmindActive(), ClientState.rewinding()};

		int iconX = width - 22;
		int top = height - 4 * 20 - 8;

		for (int i = 0; i < 4; i++) {
			int y = top + i * 20;
			graphics.fill(iconX - 2, y - 2, iconX + 17, y + 17, on[i] ? (COLORS[i] & 0x00FFFFFF) | 0x66000000 : 0x66000000);
			graphics.fill(iconX - 2, y + 16, iconX + 17, y + 17, on[i] ? COLORS[i] : 0xFF333333);
			icon(graphics, ICONS[i], iconX + 2, y + 2, on[i] ? COLORS[i] : 0xFF8A8A8A);
			String key = keys[i].getTranslatedKeyMessage().getString();
			key = key.length() > 3 ? key.substring(0, 3) : key;
			graphics.text(font, Component.literal(key), iconX + 16 - font.width(key), y + 9, 0xFFFFFFFF);
		}

		int barX = iconX - 14;

		if (state.speed > 0 || keys[Powers.SPEED].isDown()) {
			speedBar(graphics, font, barX, height - 20, state, now);
			barX -= 16;
		}

		if (state.vibration > 0 || keys[Powers.VIBRATE].isDown()) {
			vibrationBar(graphics, font, barX, height - 20, state, now);
		}

		messages(graphics, font, width, height, now);
	}

	private static void icon(GuiGraphicsExtractor graphics, String[] rows, int x, int y, int color) {
		for (int row = 0; row < rows.length; row++) {
			for (int column = 0; column < rows[row].length(); column++) {
				if (rows[row].charAt(column) == 'X') {
					graphics.fill(x + column, y + row, x + column + 1, y + row + 1, color);
				}
			}
		}
	}

	private static void speedBar(GuiGraphicsExtractor graphics, Font font, int x, int bottom, PowerState state, long now) {
		graphics.fill(x - 1, bottom - 81, x + 9, bottom + 1, 0xAA000000);

		for (int i = 0; i < PowerState.MAX_SPEED; i++) {
			int y = bottom - (i + 1) * 8;
			float t = i / 9F;
			int color = 0xFF000000 | 255 << 16 | (int) (150 + 105 * t) << 8 | (int) (20 + 220 * t * t);
			graphics.fill(x, y + 1, x + 8, y + 8, i < state.speed ? color : 0x44FFFFFF);
		}

		// Sobrecarga: a barra cheia continua "transbordando" conforme acelera.
		if (state.overdrive > 0.1F) {
			int filled = (int) (80 * Math.min(1, state.overdrive / PowerState.MAX_OVERDRIVE));
			int flicker = (now / 60) % 2 == 0 ? 0xCC9FE8FF : 0xCCFFFFFF;
			graphics.fill(x + 2, bottom - filled, x + 6, bottom, flicker);

			for (int i = 0; i < 6; i++) {
				int offset = (int) ((now / 7 + i * 29) % 14);
				int px = x + (int) ((now / 45 + i * 5) % 9);
				graphics.fill(px, bottom - 81 - offset, px + 1, bottom - 78 - offset, flicker);
			}
		}

		Minecraft client = Minecraft.getInstance();
		double blocksPerTick = Math.hypot(client.player.getX() - client.player.xOld, client.player.getZ() - client.player.zOld);
		String kmh = Integer.toString((int) Math.round(blocksPerTick * 72));
		graphics.centeredText(font, Component.literal(kmh), x + 4, bottom + 3, 0xFFFFE680);
		graphics.centeredText(font, Component.literal("km/h"), x + 4, bottom + 12, 0xFFAAAAAA);
	}

	private static void vibrationBar(GuiGraphicsExtractor graphics, Font font, int x, int bottom, PowerState state, long now) {
		int shake = state.vibration > 0 ? (int) Math.round(Math.sin(now / (40.0 / state.vibration)) * (state.vibration > 2 ? 1 : 0.6)) : 0;
		x += shake;
		graphics.fill(x - 1, bottom - 81, x + 9, bottom + 1, 0xAA001018);

		for (int i = 0; i < PowerState.MAX_VIBRATION; i++) {
			int y = bottom - (i + 1) * 20;
			boolean lit = i < state.vibration;
			int color = lit ? new int[] {0xFF46F0FF, 0xFF5AA8FF, 0xFF9A7BFF, 0xFFFF5CF0}[i] : 0x33FFFFFF;

			// Segmentos em forma de onda, para diferenciar da barra de velocidade.
			for (int row = 1; row < 19; row++) {
				int wave = (int) Math.round(Math.sin(row * 0.9 + (lit ? now / (90.0 / (i + 1)) : 0)) * 2);
				graphics.fill(x + 2 + wave, y + row, x + 6 + wave, y + row + 1, color);
			}
		}

		graphics.centeredText(font, Component.literal(Integer.toString(state.vibration)), x + 4, bottom + 3, 0xFF9FF8FF);
	}

	private static void messages(GuiGraphicsExtractor graphics, Font font, int width, int height, long now) {
		KeyMapping quickmindKey = QuickstersClient.keys()[Powers.QUICKMIND];

		if (ClientState.quickmind != null && ClientState.quickmind.phase() == 1) {
			var vote = ClientState.quickmind;
			graphics.fill(width / 2 - 130, 28, width / 2 + 130, 66, 0xB0050A20);
			graphics.fill(width / 2 - 130, 28, width / 2 + 130, 29, 0xFF9DB8FF);
			graphics.centeredText(font, Component.literal(vote.requester() + " quer ativar: Quickmind"), width / 2, 34, 0xFF9DB8FF);
			String line = vote.mine() ? "Aguardando os outros..." : "Aperte [" + quickmindKey.getTranslatedKeyMessage().getString() + "] para aceitar";
			graphics.centeredText(font, Component.literal(line), width / 2, 45, 0xFFFFFFFF);
			graphics.centeredText(font, Component.literal(vote.accepted() + "/" + vote.total() + "  -  " + vote.ticksLeft() / 20 + "s"), width / 2, 55, 0xFFB0B0B0);
		} else if (ClientState.quickmindActive()) {
			int seconds = ClientState.quickmind.ticksLeft() / 20;
			graphics.centeredText(font, Component.literal(String.format("QUICKMIND  %d:%02d", seconds / 60, seconds % 60)), width / 2, 8, 0xFFBFD4FF);
		}

		if (ClientState.rewinding()) {
			long age = now - ClientState.rewindStart;

			if (age < 3500) {
				// Entra grande e "bate" no tamanho final.
				float scale = 4F + Math.max(0, 1 - age / 250F) * 6F;
				int shake = (int) (Math.sin(now / 25.0) * 1.5);
				graphics.pose().pushMatrix();
				graphics.pose().translate(width / 2F + shake, height / 3F);
				graphics.pose().scale(scale, scale);
				graphics.centeredText(font, Component.literal("CORRA!"), 1, -3, 0x99FF3030);
				graphics.centeredText(font, Component.literal("CORRA!"), -1, -4, 0x9930C8FF);
				graphics.centeredText(font, Component.literal("CORRA!"), 0, -4, 0xFFFFFFFF);
				graphics.pose().popMatrix();
			}

			int left = width / 2 - 90;
			float position = ClientState.rewind.position();
			graphics.fill(left, 20, left + 180, 23, 0x66000000);
			graphics.fill(left, 20, left + (int) (180 * position), 23, 0xFFC792FF);
			graphics.fill(left + (int) (180 * position) - 1, 17, left + (int) (180 * position) + 2, 26, 0xFFFFFFFF);
			String label = ClientState.rewind.direction() < 0 ? "<< voltando no tempo" : ClientState.rewind.direction() > 0 ? "avançando no tempo >>" : "tempo parado";
			int seconds = ClientState.rewind.secondsBack();
			String amount = String.format("  -%d:%02d (%.2f dias)", seconds / 60, seconds % 60, seconds / 1200.0);
			graphics.centeredText(font, Component.literal(label + amount), width / 2, 8, 0xFFE4CCFF);

			if (ClientState.rewind.mine()) {
				graphics.centeredText(font, Component.literal("W: voltar    S: avançar"), width / 2, 28, 0xFFB9A0E0);
			}
		}
	}
}
