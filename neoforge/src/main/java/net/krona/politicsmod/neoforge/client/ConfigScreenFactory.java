package net.krona.politicsmod.neoforge.client;

import net.krona.politicsmod.client.config.ConfigScreen;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Opens the mod's settings from the Config button of the NeoForge mods list (client only). */
public final class ConfigScreenFactory {

    private ConfigScreenFactory() {
    }

    public static void register(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new ConfigScreen(parent));
    }
}
