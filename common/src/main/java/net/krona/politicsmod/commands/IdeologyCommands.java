package net.krona.politicsmod.commands;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.ideology.Ideologies;
import net.krona.politicsmod.ideology.Ideology;
import net.krona.politicsmod.ideology.IdeologyService;
import net.krona.politicsmod.ideology.Party;
import net.krona.politicsmod.ideology.PersonViews;
import net.krona.politicsmod.platform.Permissions;
import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.politics.Notify;
import net.krona.politicsmod.realm.Realm;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;

/** Ideologies and parties in chat (0.5.2). The dashboard runs the same commands. */
public final class IdeologyCommands {

    private IdeologyCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("politicsmod")
            .then(Commands.literal("ideology")
                .requires(src -> Permissions.command(src, "ideology"))
                .executes(IdeologyCommands::mine)
                .then(Commands.literal("list").executes(IdeologyCommands::list))
                .then(Commands.literal("choose")
                    .then(Commands.argument("id", ResourceLocationArgument.id()).suggests((c, b) -> ids(b, false))
                        .executes(ctx -> run(ctx, (mgr, p) -> IdeologyService.choose(mgr, p, id(ctx))))))
                .then(Commands.literal("test")
                    .then(Commands.argument("answers", StringArgumentType.word())
                        .executes(ctx -> run(ctx, (mgr, p) ->
                                IdeologyService.test(mgr, p, StringArgumentType.getString(ctx, "answers"))))))
                .then(Commands.literal("proclaim")
                    .then(Commands.argument("id", ResourceLocationArgument.id()).suggests((c, b) -> ids(b, true))
                        .executes(ctx -> run(ctx, (mgr, p) -> {
                            String country = mgr.getPlayerCountry(p.getUUID());
                            if (country == null) return noCountry();
                            String id = id(ctx).equals("politicsmod:none") ? "none" : id(ctx);
                            return IdeologyService.proclaim(mgr, p, mgr.getCountry(country), id);
                        })))))
            .then(Commands.literal("party")
                .requires(src -> Permissions.command(src, "party"))
                .executes(IdeologyCommands::parties)
                .then(Commands.literal("list").executes(IdeologyCommands::parties))
                .then(Commands.literal("create")
                    .then(Commands.argument("ideology", ResourceLocationArgument.id()).suggests((c, b) -> ids(b, false))
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                            .executes(ctx -> run(ctx, (mgr, p) -> IdeologyService.createParty(mgr, p,
                                    namespaced(ResourceLocationArgument.getId(ctx, "ideology").toString()),
                                    StringArgumentType.getString(ctx, "name")))))))
                .then(Commands.literal("join")
                    .then(Commands.argument("name", StringArgumentType.greedyString()).suggests(IdeologyCommands::partyNames)
                        .executes(ctx -> run(ctx, (mgr, p) ->
                                IdeologyService.joinParty(mgr, p, StringArgumentType.getString(ctx, "name"))))))
                .then(Commands.literal("leave")
                    .executes(ctx -> run(ctx, IdeologyService::leaveParty)))
                .then(Commands.literal("disband")
                    .executes(ctx -> run(ctx, (mgr, p) -> IdeologyService.disbandParty(mgr, p, null)))
                    .then(Commands.argument("name", StringArgumentType.greedyString()).suggests(IdeologyCommands::partyNames)
                        .executes(ctx -> run(ctx, (mgr, p) ->
                                IdeologyService.disbandParty(mgr, p, StringArgumentType.getString(ctx, "name"))))))
                .then(Commands.literal("kick")
                    .then(Commands.argument("player", StringArgumentType.word()).suggests(IdeologyCommands::partyMembers)
                        .executes(ctx -> run(ctx, (mgr, p) -> kick(mgr, p, StringArgumentType.getString(ctx, "player"))))))));
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    /** "liberalism" arrives from the id argument as minecraft:liberalism. */
    private static String namespaced(String id) {
        return id.startsWith("minecraft:") ? "politicsmod:" + id.substring("minecraft:".length()) : id;
    }

    private static String id(CommandContext<CommandSourceStack> ctx) {
        return namespaced(ResourceLocationArgument.getId(ctx, "id").toString());
    }

    private static Realm.Result noCountry() {
        return new Realm.Result(false, Component.translatable("message.politicsmod.party.no_country").withStyle(ChatFormatting.RED));
    }

    private static int run(CommandContext<CommandSourceStack> ctx,
                           BiFunction<PoliticsManager, ServerPlayer, Realm.Result> action) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        PoliticsManager mgr = PoliticsManager.get(p.level());
        if (mgr == null) return 0;
        Realm.Result r = action.apply(mgr, p);
        p.sendSystemMessage(r.message());
        return r.ok() ? 1 : 0;
    }

    private static Realm.Result kick(PoliticsManager mgr, ServerPlayer player, String name) {
        String country = mgr.getPlayerCountry(player.getUUID());
        Country c = country == null ? null : mgr.getCountry(country);
        Party party = c == null ? null : c.partyOf(player.getUUID());
        UUID target = player.getUUID();
        if (party != null) {
            for (UUID id : party.members) if (Notify.nameOf(id).equalsIgnoreCase(name)) target = id;
        }
        return IdeologyService.kickFromParty(mgr, player, target, name);
    }

    private static Country countryOf(CommandSourceStack source) {
        ServerPlayer p = source.getPlayer();
        PoliticsManager mgr = p == null ? null : PoliticsManager.get(p.level());
        String name = mgr == null ? null : mgr.getPlayerCountry(p.getUUID());
        return name == null ? null : mgr.getCountry(name);
    }

    private static CompletableFuture<Suggestions> ids(SuggestionsBuilder b, boolean none) {
        List<String> ids = new ArrayList<>();
        for (Ideology i : Ideologies.all()) ids.add(i.id());
        if (none) ids.add("politicsmod:none");
        return SharedSuggestionProvider.suggest(ids, b);
    }

    private static CompletableFuture<Suggestions> partyNames(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder b) {
        Country c = countryOf(ctx.getSource());
        return c == null ? b.buildFuture() : SharedSuggestionProvider.suggest(c.parties.stream().map(p -> p.name), b);
    }

    private static CompletableFuture<Suggestions> partyMembers(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder b) {
        Country c = countryOf(ctx.getSource());
        ServerPlayer p = ctx.getSource().getPlayer();
        Party party = c == null || p == null ? null : c.partyOf(p.getUUID());
        if (party == null) return b.buildFuture();
        return SharedSuggestionProvider.suggest(party.members.stream().filter(id -> !id.equals(p.getUUID())).map(Notify::nameOf), b);
    }

    // ── Views ────────────────────────────────────────────────────────────

    private static boolean off(ServerPlayer p) {
        if (Ideologies.enabled()) return false;
        p.sendSystemMessage(Component.translatable("message.politicsmod.ideology.disabled").withStyle(ChatFormatting.RED));
        return true;
    }

    private static MutableComponent name(Ideology i) {
        MutableComponent hover = i.desc().isEmpty() ? Component.empty() : Component.translatable(i.desc());
        boolean first = i.desc().isEmpty();
        for (Component line : net.krona.politicsmod.ideology.Zones.describe(i.min(), i.max())) {
            if (!first) hover.append("\n");
            hover.append(line);
            first = false;
        }
        return Component.translatable(i.name()).withStyle(s -> s.withColor(i.color())
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
    }

    private static int mine(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        PoliticsManager mgr = PoliticsManager.get(p.level());
        if (mgr == null || off(p)) return 0;
        PersonViews views = mgr.getViews(p.getUUID());
        Ideology own = views == null ? null : views.ideology();
        p.sendSystemMessage(own == null
                ? Component.translatable("message.politicsmod.ideology.none_yet").withStyle(ChatFormatting.GRAY)
                : Component.translatable("message.politicsmod.ideology.yours", name(own)));
        Country c = countryOf(ctx.getSource());
        Ideology state = c == null ? null : Ideologies.of(c);
        if (state != null) {
            p.sendSystemMessage(Component.translatable(c.officialIdeology.isEmpty()
                    ? "message.politicsmod.ideology.country" : "message.politicsmod.ideology.country_official", c.getName(), name(state)));
        }
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        if (off(p)) return 0;
        List<Ideology> shown = Ideologies.all();
        if (Ideologies.dynamic()) {
            // Too many zones for the chat: the ones in this country, and how to reach the rest
            PoliticsManager mgr = PoliticsManager.get(p.level());
            Country c = countryOf(ctx.getSource());
            java.util.Set<Ideology> held = new java.util.LinkedHashSet<>();
            if (c != null && mgr != null) {
                Ideology own = Ideologies.of(c);
                if (own != null) held.add(own);
                held.addAll(net.krona.politicsmod.ideology.IdeologyService.popularity(mgr, c).keySet());
            }
            PersonViews mine = mgr == null ? null : mgr.getViews(p.getUUID());
            if (mine != null && mine.ideology() != null) held.add(mine.ideology());
            shown = new ArrayList<>(held);
            p.sendSystemMessage(Component.translatable("message.politicsmod.ideology.dynamic_list", Ideologies.all().size())
                    .withStyle(ChatFormatting.GRAY));
        }
        for (Ideology i : shown) {
            String command = "/politicsmod ideology choose " + i.id();
            p.sendSystemMessage(Component.literal("• ").withStyle(s -> s.withColor(i.color()))
                    .append(name(i))
                    .append(" ")
                    .append(Component.translatable("message.politicsmod.ideology.choose_button").withStyle(s -> s
                            .withColor(ChatFormatting.AQUA).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command)))));
        }
        return 1;
    }

    private static int parties(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        PoliticsManager mgr = PoliticsManager.get(p.level());
        if (mgr == null || off(p)) return 0;
        Country c = countryOf(ctx.getSource());
        if (c == null) {
            p.sendSystemMessage(noCountry().message());
            return 0;
        }
        if (c.parties.isEmpty()) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.party.none").withStyle(ChatFormatting.GRAY));
            return 1;
        }
        for (Party party : c.parties) {
            Ideology i = Ideologies.get(party.ideology);
            p.sendSystemMessage(Component.translatable("message.politicsmod.party.line",
                    Component.literal(party.name).withStyle(ChatFormatting.WHITE),
                    i == null ? Component.literal("?") : name(i),
                    Notify.nameOf(party.leader), party.members.size(), party.lastVotes).withStyle(ChatFormatting.GRAY));
        }
        return 1;
    }
}
