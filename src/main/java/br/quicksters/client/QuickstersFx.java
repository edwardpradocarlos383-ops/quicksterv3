package br.quicksters.client;

import java.util.List;

import net.minecraft.world.phys.Vec3;

/** Efeitos de modelo de um jogador neste quadro. */
public record QuickstersFx(int vibration, List<Vec3> mirages, Vec3 dodge, boolean hidden) {
}
