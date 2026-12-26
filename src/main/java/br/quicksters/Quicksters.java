package br.quicksters;

import br.quicksters.net.Payloads;
import br.quicksters.server.ServerPowers;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

public final class Quicksters implements ModInitializer {
	public static final String MOD_ID = "quicksters";

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		Payloads.register();
		ServerPowers.register();
	}
}
