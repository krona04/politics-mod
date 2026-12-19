package net.krona.politicsmod.client;

import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.event.events.client.ClientPlayerEvent;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import dev.architectury.registry.client.rendering.BlockEntityRendererRegistry;
import net.krona.politicsmod.platform.RenderHooks;
import net.krona.politicsmod.registry.ModBlockEntities;
import net.krona.politicsmod.update.UpdateChecker;
import net.krona.politicsmod.update.UpdateNotifier;

/**
 * Common client entry point. Called from PoliticsmodFabricClient
 * and from PoliticsmodNeoForge (on Dist.CLIENT only).
 *
 * NeoForge -> Architectury mapping:
 *   RegisterKeyMappingsEvent            -> KeyMappingRegistry.register(...)
 *   RegisterGuiLayersEvent (HUD)        -> ClientGuiEvent.RENDER_HUD
 *   InputEvent.Key                      -> ClientTickEvent.CLIENT_POST + consumeClick()
 *   ClientPlayerNetworkEvent.LoggingIn  -> ClientPlayerEvent.CLIENT_PLAYER_JOIN
 *   ClientPlayerNetworkEvent.LoggingOut -> ClientPlayerEvent.CLIENT_PLAYER_QUIT
 *   RegisterClientCommandsEvent         -> none: /politicsmod borders is a server command (see BorderSettingsPayload)
 *   EntityRenderersEvent.RegisterRenderers -> BlockEntityRendererRegistry.register(...)
 *   RenderLevelStageEvent               -> no equivalent, see RenderHooks (@ExpectPlatform)
 */
public final class PoliticsmodClient {

    private static final PoliticsHudOverlay HUD = new PoliticsHudOverlay();

    private PoliticsmodClient() {
    }

    public static void init() {
        UpdateChecker.start();
        UpdateNotifier.init();
        net.krona.politicsmod.update.SupportNotifier.init();
        KeyMappingRegistry.register(ModKeyMappings.OPEN_COUNTRY_MENU);
        KeyMappingRegistry.register(ModKeyMappings.HUD_MODE);

        ClientGuiEvent.RENDER_HUD.register(HUD::render);

        ClientTickEvent.CLIENT_POST.register(ClientGameEvents::onClientTick);

        ClientPlayerEvent.CLIENT_PLAYER_JOIN.register(player -> ClientPoliticsData.clear());
        ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> ClientPoliticsData.clear());

        // On NeoForge the block entity type is registered later, so wait for it via listen()
        ModBlockEntities.FOUNDING_STONE_BE.listen(type ->
                BlockEntityRendererRegistry.register(type, context -> new FoundingStoneRenderer()));
        ModBlockEntities.FLAGPOLE_BE.listen(type ->
                BlockEntityRendererRegistry.register(type, FlagpoleRenderer::new));
        ModBlockEntities.PRINTING_PRESS_BE.listen(type ->
                BlockEntityRendererRegistry.register(type, PrintingPressRenderer::new));

        RenderHooks.registerWorldRenderer();

        // The monument's banner takes the colour of its country's ideology (0.5.2)
        dev.architectury.registry.client.rendering.ColorHandlerRegistry.registerBlockColors((state, level, pos, tint) -> {
            if (tint != 0 || level == null || pos == null) return 0xFFFFFFFF;
            return level.getBlockEntity(pos) instanceof net.krona.politicsmod.block.entity.MonumentEntity m
                    ? 0xFF000000 | m.color() : 0xFF000000 | net.krona.politicsmod.block.entity.MonumentEntity.NO_COLOR;
        }, net.krona.politicsmod.registry.ModBlocks.MONUMENT);
        dev.architectury.registry.client.rendering.ColorHandlerRegistry.registerItemColors(
                (stack, tint) -> tint == 0 ? 0xFFC9A227 : 0xFFFFFFFF, net.krona.politicsmod.registry.ModItems.MONUMENT);
        // The ribbon of a medal wears its order's colour
        dev.architectury.registry.client.rendering.ColorHandlerRegistry.registerItemColors(
                (stack, tint) -> tint == 0 ? 0xFF000000 | net.krona.politicsmod.honors.Medals.color(stack) : 0xFFFFFFFF,
                net.krona.politicsmod.registry.ModItems.MEDAL);
    }
}
