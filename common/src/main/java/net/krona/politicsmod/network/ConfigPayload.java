package net.krona.politicsmod.network;

import dev.architectury.networking.NetworkManager;
import io.netty.buffer.ByteBuf;
import net.krona.politicsmod.Politicsmod;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client: the server config for the settings screen.
 *
 * @param json    the values, as JSON
 * @param canEdit whether this player may change them
 * @param message translation key of the result of the last change ("" none); "!" + text for an error
 */
public record ConfigPayload(String json, boolean canEdit, String message) implements CustomPacketPayload {

    public static final int MAX_LENGTH = 262_144;

    public static final Type<ConfigPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Politicsmod.MODID, "config"));

    public static final StreamCodec<ByteBuf, ConfigPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_LENGTH), ConfigPayload::json,
            ByteBufCodecs.BOOL, ConfigPayload::canEdit,
            ByteBufCodecs.stringUtf8(1024), ConfigPayload::message,
            ConfigPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(final ConfigPayload payload, final NetworkManager.PacketContext context) {
        context.queue(() -> net.krona.politicsmod.client.config.ConfigScreen.receive(payload));
    }
}
