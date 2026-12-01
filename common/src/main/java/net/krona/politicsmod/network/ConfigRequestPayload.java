package net.krona.politicsmod.network;

import dev.architectury.networking.NetworkManager;
import io.netty.buffer.ByteBuf;
import net.krona.politicsmod.Politicsmod;
import net.krona.politicsmod.config.PoliticsConfig;
import net.krona.politicsmod.platform.Permissions;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client -> server, from the settings screen: "" asks for the server config, otherwise a JSON object of changed
 * values to apply. Only operators (the politicsmod.command.reload node) and the owner of a singleplayer world may
 * change it; everyone else gets the values to read.
 */
public record ConfigRequestPayload(String changes) implements CustomPacketPayload {

    public static final Type<ConfigRequestPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Politicsmod.MODID, "config_request"));

    public static final StreamCodec<ByteBuf, ConfigRequestPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(ConfigPayload.MAX_LENGTH), ConfigRequestPayload::changes,
            ConfigRequestPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static boolean canEdit(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server != null && server.isSingleplayerOwner(player.getGameProfile())) return true;
        return Permissions.command(player.createCommandSourceStack(), "reload");
    }

    public static void handle(final ConfigRequestPayload payload, final NetworkManager.PacketContext context) {
        context.queue(() -> {
            if (!(context.getPlayer() instanceof ServerPlayer player)) return;
            boolean edit = canEdit(player);
            String message = "";
            if (!payload.changes().isEmpty()) {
                if (!edit) {
                    message = "gui.politicsmod.config.denied";
                } else {
                    String error = PoliticsConfig.apply(payload.changes());
                    if (error == null) {
                        message = "gui.politicsmod.config.saved";
                        Politicsmod.LOGGER.info("{} changed the config in game: {}", player.getGameProfile().getName(), payload.changes());
                    } else {
                        message = "!" + error;
                    }
                }
            }
            NetworkManager.sendToPlayer(player, new ConfigPayload(PoliticsConfig.toJson(), edit, message));
        });
    }
}
