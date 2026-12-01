package net.krona.politicsmod.block;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.block.entity.MonumentEntity;
import net.krona.politicsmod.config.PoliticsConfig;
import net.krona.politicsmod.ideology.Ideologies;
import net.krona.politicsmod.ideology.Ideology;
import net.krona.politicsmod.ideology.Party;
import net.krona.politicsmod.ideology.PoliticalBlocks;
import net.krona.politicsmod.network.BorderSettingsPayload;
import net.krona.politicsmod.network.ModNetworking;
import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.politics.Election;
import net.krona.politicsmod.politics.Notify;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/** The four political blocks of 0.5.2. */
public final class PoliticalBlockTypes {

    private PoliticalBlockTypes() {
    }

    private static MutableComponent ideologyName(Ideology i) {
        return i == null ? Component.literal("—") : Component.translatable(i.name()).withStyle(s -> s.withColor(i.color()));
    }

    /** Party headquarters: the party's ideology spreads among the villagers of its city. */
    public static class PartyHeadquarters extends PoliticalBlock {
        public PartyHeadquarters(Properties p) {
            super(p, Block.box(1, 0, 1, 15, 14, 15));
        }

        @Override
        protected String kind() {
            return "hq";
        }

        @Override
        protected String accept(PoliticsManager mgr, ServerPlayer player, Country country, String city, BlockPos pos) {
            Party party = country.partyOf(player.getUUID());
            if (party == null) {
                player.displayClientMessage(error("message.politicsmod.hq.no_party"), true);
                return null;
            }
            if (PoliticalBlocks.hasHq(mgr, country, party.name, city)) {
                player.displayClientMessage(error("message.politicsmod.hq.one_per_city", party.name, city), true);
                return null;
            }
            return PoliticalBlocks.HQ + party.name;
        }

        @Override
        protected void use(PoliticsManager mgr, ServerPlayer player, Country country, String city, String stored, BlockPos pos) {
            Party party = country.party(stored.substring(PoliticalBlocks.HQ.length()));
            if (party == null) {
                tell(player, error("message.politicsmod.hq.disbanded", stored.substring(PoliticalBlocks.HQ.length())));
                return;
            }
            tell(player, Component.translatable("message.politicsmod.hq.info", Component.literal(party.name).withStyle(ChatFormatting.GOLD),
                    ideologyName(Ideologies.get(party.ideology)), Notify.nameOf(party.leader), party.members.size(), city)
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /** Printing press: paid propaganda for the country's ideology in its city. */
    public static class PrintingPress extends PoliticalBlock implements EntityBlock {
        public PrintingPress(Properties p) {
            super(p, Block.box(0, 0, 2, 16, 13, 14));
        }

        @Override
        protected String kind() {
            return PoliticalBlocks.PRESS;
        }

        @Override
        protected String accept(PoliticsManager mgr, ServerPlayer player, Country country, String city, BlockPos pos) {
            if (player.level() instanceof ServerLevel level) {
                // Working at once, not only from the next cycle (the block entity exists after placing)
                level.getServer().execute(() -> PoliticalBlocks.startPress(mgr, level, country, city, pos));
            }
            return PoliticalBlocks.PRESS;
        }

        @Override
        protected void use(PoliticsManager mgr, ServerPlayer player, Country country, String city, String stored, BlockPos pos) {
            boolean active = country.pressCities.contains(city);
            tell(player, Component.translatable(active ? "message.politicsmod.press.active" : "message.politicsmod.press.idle",
                    city, PoliticsConfig.get().printingPressCost).withStyle(active ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new net.krona.politicsmod.block.entity.PrintingPressEntity(pos, state);
        }
    }

    /** Tribune: vote in a running election, otherwise take the political test; tribunes add legitimacy. */
    public static class Tribune extends PoliticalBlock {
        public Tribune(Properties p) {
            super(p, Block.box(1, 0, 1, 15, 16, 15));
        }

        @Override
        protected String kind() {
            return PoliticalBlocks.TRIBUNE;
        }

        @Override
        protected void use(PoliticsManager mgr, ServerPlayer player, Country country, String city, String stored, BlockPos pos) {
            Election e = country.election;
            if (e != null && country.getMembers().containsKey(player.getUUID())) {
                tell(player, Component.translatable("message.politicsmod.tribune.election").withStyle(ChatFormatting.GOLD));
                for (Map.Entry<java.util.UUID, String> c : e.candidates.entrySet()) {
                    String command = "/politicsmod election vote " + c.getValue();
                    tell(player, Component.literal(" • " + c.getValue() + " ").withStyle(ChatFormatting.WHITE)
                            .append(Component.translatable("message.politicsmod.tribune.vote").withStyle(s -> s
                                    .withColor(ChatFormatting.AQUA).withUnderlined(true)
                                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)))));
                }
                return;
            }
            ModNetworking.toPlayer(player, new BorderSettingsPayload(BorderSettingsPayload.OPEN_TEST));
        }
    }

    /** Monument: one per city; prestige, the official ideology among the villagers, and the ideology's colour. */
    public static class Monument extends PoliticalBlock implements EntityBlock {
        public Monument(Properties p) {
            super(p, Block.box(3, 0, 3, 13, 16, 13));
        }

        @Override
        protected String kind() {
            return PoliticalBlocks.MONUMENT;
        }

        @Override
        protected String accept(PoliticsManager mgr, ServerPlayer player, Country country, String city, BlockPos pos) {
            if (PoliticalBlocks.cities(mgr, country, PoliticalBlocks.MONUMENT).contains(city)) {
                player.displayClientMessage(error("message.politicsmod.monument.one_per_city", city), true);
                return null;
            }
            if (player.level() instanceof ServerLevel level) {
                // Coloured at once, not only at the next cycle
                level.getServer().execute(() -> PoliticalBlocks.refreshMonuments(mgr, level, country));
            }
            return PoliticalBlocks.MONUMENT;
        }

        @Override
        protected void use(PoliticsManager mgr, ServerPlayer player, Country country, String city, String stored, BlockPos pos) {
            Ideology official = Ideologies.get(country.officialIdeology);
            tell(player, Component.translatable(official == null ? "message.politicsmod.monument.info" : "message.politicsmod.monument.info_official",
                    ideologyName(Ideologies.enabled() ? Ideologies.of(country) : null), city).withStyle(ChatFormatting.GRAY));
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new MonumentEntity(pos, state);
        }
    }
}
