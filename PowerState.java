package br.quicksters.power;

/** Estado dos poderes de um jogador. Existe no servidor (autoridade) e é espelhado no cliente. */
public final class PowerState {
	public static final int MAX_SPEED = 10;
	public static final int MAX_VIBRATION = 4;
	/** Bônus extra máximo depois da barra cheia (limitado para o servidor não puxar o jogador de volta). */
	public static final float MAX_OVERDRIVE = 18.0F;

	public int speed;
	public float overdrive;
	public int vibration;
	/** Desligou a vibração dentro de uma parede: continua atravessando até sair. */
	public boolean lingering;

	public boolean phasing() {
		return vibration > 0 || lingering;
	}

	public boolean idle() {
		return speed == 0 && !phasing();
	}
}
