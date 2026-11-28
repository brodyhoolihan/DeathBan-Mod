package dev.deathbandynamic;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class DynamicDeathBanCommand {
    private DynamicDeathBanCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("ddb")
                // NOTE: the permission API changed in 1.21.9+. If this line fails to compile, tell me the error.
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reload").executes(c -> {
                    DynamicDeathBan.config = DynamicDeathBanConfig.load();
                    reply(c.getSource(), "DynamicDeathBan config reloaded.");
                    return 1;
                }))
                .then(Commands.literal("enchant")
                        .executes(c -> enchant(c.getSource(), DynamicDeathBan.config.banItem.defaultDuration))
                        .then(Commands.argument("duration", StringArgumentType.word())
                                .executes(c -> enchant(c.getSource(), StringArgumentType.getString(c, "duration")))))
                .then(Commands.literal("unenchant").executes(c -> unenchant(c.getSource())))
                .then(Commands.literal("check").then(player().executes(c -> {
                    var e = DynamicDeathBan.bans.findByName(StringArgumentType.getString(c, "player"));
                    if (e == null || e.expiry <= System.currentTimeMillis()) {
                        reply(c.getSource(), "Not deathbanned.");
                    } else {
                        reply(c.getSource(), e.name + ": " + DurationUtil.format(BanManager.remaining(e))
                                + " left (" + e.cause + ")");
                    }
                    return 1;
                })))
                .then(Commands.literal("pardon").then(player().executes(c -> {
                    var e = DynamicDeathBan.bans.findByName(StringArgumentType.getString(c, "player"));
                    if (e == null) { reply(c.getSource(), "Unknown player."); return 0; }
                    e.expiry = 0;
                    DynamicDeathBan.bans.save();
                    reply(c.getSource(), "Pardoned " + e.name + ".");
                    return 1;
                })))
                .then(Commands.literal("set").then(player()
                        .then(Commands.argument("duration", StringArgumentType.word()).executes(c -> {
                            String name = StringArgumentType.getString(c, "player");
                            long ms;
                            try {
                                ms = DurationUtil.parse(StringArgumentType.getString(c, "duration"));
                            } catch (IllegalArgumentException ex) {
                                reply(c.getSource(), ex.getMessage());
                                return 0;
                            }
                            var e = DynamicDeathBan.bans.findByName(name);
                            if (e == null) {
                                reply(c.getSource(), "No record for that player (they must have died once).");
                                return 0;
                            }
                            e.expiry = ms == 0 ? 0 : ms < 0 ? Long.MAX_VALUE : System.currentTimeMillis() + ms;
                            if (e.cause == null) e.cause = "an admin";
                            DynamicDeathBan.bans.save();
                            for (ServerPlayer p : DynamicDeathBan.server.getPlayerList().getPlayers()) {
                                if (p.getName().getString().equalsIgnoreCase(name)) DynamicDeathBan.kickIfBanned(p, null);
                            }
                            reply(c.getSource(), "Set " + e.name + " to " + DurationUtil.format(BanManager.remaining(e)) + ".");
                            return 1;
                        })))));
    }

    private static int enchant(CommandSourceStack src, String duration) {
        try {
            if (DurationUtil.parse(duration) == 0) {
                reply(src, "Duration can't be 0 (that means no ban).");
                return 0;
            }
        } catch (IllegalArgumentException ex) {
            reply(src, ex.getMessage());
            return 0;
        }
        ServerPlayer player;
        try {
            player = src.getPlayerOrException();
        } catch (CommandSyntaxException ex) {
            reply(src, "Only a player can run this - hold the item you want to enchant.");
            return 0;
        }
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            reply(src, "Hold an item in your main hand first.");
            return 0;
        }
        BanItem.apply(stack, duration);
        reply(src, "That item now deathbans for " + duration + " when it kills a player.");
        return 1;
    }

    private static int unenchant(CommandSourceStack src) {
        ServerPlayer player;
        try {
            player = src.getPlayerOrException();
        } catch (CommandSyntaxException ex) {
            reply(src, "Only a player can run this.");
            return 0;
        }
        ItemStack stack = player.getMainHandItem();
        if (BanItem.read(stack) == null) {
            reply(src, "The item in your hand has no deathban.");
            return 0;
        }
        BanItem.clear(stack);
        reply(src, "Removed the deathban from that item.");
        return 1;
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> player() {
        return Commands.argument("player", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(DynamicDeathBan.bans.names(), b));
    }

    private static void reply(CommandSourceStack src, String msg) {
        src.sendSuccess(() -> Component.literal(msg), true);
    }
}
