package br.quicksters.client;

import java.util.function.Supplier;

import br.quicksters.Quicksters;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/** Som contínuo que segue um jogador; volume e tom vêm de fora. Volume 0 por um tempo encerra. */
public final class LoopSound extends AbstractTickableSoundInstance {
	public record Mix(float volume, float pitch) {
	}

	private final Entity entity;
	private final Supplier<Mix> mix;
	private int silent;

	public LoopSound(String name, Entity entity, Supplier<Mix> mix) {
		super(SoundEvent.createVariableRangeEvent(Quicksters.id(name)), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
		this.entity = entity;
		this.mix = mix;
		this.looping = true;
		this.delay = 0;
		apply(mix.get());
		follow();
	}

	private void apply(Mix value) {
		this.volume = Math.max(0.001F, value.volume());
		this.pitch = value.pitch();
	}

	private void follow() {
		this.x = entity.getX();
		this.y = entity.getY();
		this.z = entity.getZ();
	}

	public boolean finished() {
		return isStopped();
	}

	@Override
	public void tick() {
		Mix value = mix.get();
		silent = value.volume() <= 0.01F ? silent + 1 : 0;

		if (entity.isRemoved() || silent > 10) {
			stop();
			return;
		}

		apply(value);
		follow();
	}
}
