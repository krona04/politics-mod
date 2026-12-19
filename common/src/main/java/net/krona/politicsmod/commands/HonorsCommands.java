package net.krona.politicsmod.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.honors.CountryHonors;
import net.krona.politicsmod.honors.HonorsService;
import net.krona.politicsmod.platform.Permissions;
import net.krona.politicsmod.politics.Country;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** /politicsmod order: found orders, award and revoke them (0.5.3). */
public final class HonorsCommands {

    private HonorsCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("politicsmod")
            .then(Commands.literal("order")
                .requires(src -> Permissions.command(src, "order"))
                .executes(HonorsCommands::list)
                .then(Commands.literal("list").executes(HonorsCommands::list))
                .then(Commands.literal("create")
                    .then(Commands.argument("color", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(HonorsService.COLORS.keySet(), b))
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                            .executes(ctx -> run(ctx, (mgr, p) -> HonorsService.create(mgr, p,
                                    StringArgumentType.getString(ctx, "color"), StringArgumentType.getString(ctx, "name")))))))
                .then(Commands.literal("award")
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("order", StringArgumentType.word()).suggests(HonorsCommands::orders)
                            .executes(ctx -> award(ctx, ""))
                            .then(Commands.argument("reason", StringArgumentType.greedyString())
                                .executes(ctx -> award(ctx, StringArgumentType.getString(ctx, "reason")))))))
                .then(Commands.literal("revoke")
                    .then(Commands.argument("player", StringArgumentType.word())
                        .then(Commands.argument("order", StringArgumentType.word()).suggests(HonorsCommands::orders)
                            .executes(ctx -> run(ctx, (mgr, p) -> HonorsService.revoke(mgr, p,
                                    StringArgumentType.getString(ctx, "player"), StringArgumentType.getString(ctx, "order")))))))
                .then(Commands.literal("disband")
                    .then(Commands.argument("order", StringArgumentType.word()).suggests(HonorsCommands::orders)
                        .executes(ctx -> run(ctx, (mgr, p) -> HonorsService.disband(mgr, p,
                                StringArgumentType.getString(ctx, "order")))))))
            .then(Commands.literal("expo")
                .requires(src -> Permissions.command(src, "expo"))
                .executes(ctx -> run(ctx, (mgr, p) -> {
                    net.krona.politicsmod.expo.ExpoService.status(mgr, p);
                    return 1;
                }))
                .then(Commands.literal("start").requires(src -> Permissions.command(src, "admin"))
                    .executes(ctx -> run(ctx, (mgr, p) -> net.krona.politicsmod.expo.ExpoService.force(mgr, p, true))))
                .then(Commands.literal("stop").requires(src -> Permissions.command(src, "admin"))
                    .executes(ctx -> run(ctx, (mgr, p) -> net.krona.politicsmod.expo.ExpoService.force(mgr, p, false))))
                .then(Commands.literal("vote")
                    .then(Commands.argument("country", StringArgumentType.greedyString())
                        .executes(ctx -> run(ctx, (mgr, p) -> net.krona.politicsmod.expo.ExpoService.vote(mgr, p,
                                StringArgumentType.getString(ctx, "country")))))))
            .then(Commands.literal("motto")
                .requires(src -> Permissions.command(src, "info"))
                .executes(ctx -> run(ctx, (mgr, p) -> {
                    net.krona.politicsmod.symbols.Symbols.show(mgr, p);
                    return 1;
                }))
                .then(Commands.literal("set")
                    .then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(ctx -> run(ctx, (mgr, p) -> net.krona.politicsmod.symbols.Symbols.setMotto(mgr, p,
                                StringArgumentType.getString(ctx, "text"))))))
                .then(Commands.literal("clear")
                    .executes(ctx -> run(ctx, (mgr, p) -> net.krona.politicsmod.symbols.Symbols.setMotto(mgr, p, ""))))));
    }

    private interface Action {
        int run(PoliticsManager mgr, ServerPlayer player);
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Action action) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        PoliticsManager mgr = PoliticsManager.get(p.level());
        return mgr == null ? 0 : action.run(mgr, p);
    }

    private static int award(CommandContext<CommandSourceStack> ctx, String reason) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        return run(ctx, (mgr, p) -> HonorsService.award(mgr, p, target, StringArgumentType.getString(ctx, "order"), reason));
    }

    private static Country country(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = ctx.getSource().getPlayer();
        PoliticsManager mgr = p == null ? null : PoliticsManager.get(p.level());
        String name = mgr == null ? null : mgr.getPlayerCountry(p.getUUID());
        return name == null ? null : mgr.getCountry(name);
    }

    private static CompletableFuture<Suggestions> orders(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder b) {
        Country c = country(ctx);
        return c == null ? b.buildFuture() : SharedSuggestionProvider.suggest(c.honors.orders.stream().map(CountryHonors.Order::id), b);
    }

    private static int list(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Country c = country(ctx);
        if (c == null) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.no_state").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (c.honors.orders.isEmpty()) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.order.none").withStyle(ChatFormatting.GRAY));
            return 1;
        }
        p.sendSystemMessage(Component.translatable("message.politicsmod.order.header", c.getName()).withStyle(ChatFormatting.GOLD));
        for (CountryHonors.Order o : c.honors.orders) {
            MutableComponent line = Component.literal("■ ").withStyle(s -> s.withColor(o.color()))
                    .append(Component.literal(o.name()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" [" + o.id() + "]").withStyle(ChatFormatting.DARK_GRAY));
            List<CountryHonors.Award> awards = c.honors.awards.stream().filter(a -> a.order().equals(o.id())).toList();
            if (awards.isEmpty()) {
                line.append(Component.literal("  ")).append(Component.translatable("message.politicsmod.order.no_holders")
                        .withStyle(ChatFormatting.GRAY));
            }
            for (CountryHonors.Award a : awards) {
                MutableComponent who = Component.literal("  " + a.playerName()).withStyle(ChatFormatting.AQUA);
                if (!a.reason().isEmpty()) {
                    who.withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(a.reason()))));
                }
                line.append(who);
            }
            p.sendSystemMessage(line);
        }
        return 1;
    }
}
