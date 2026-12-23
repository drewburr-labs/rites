package com.drewburr.rites;

import com.drewburr.rites.rite.Guide;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

final class RitesCommand {
    private static final int MOST_HEARTS = 100;

    private RitesCommand() {}

    static void register(RitesPlugin plugin) {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar().register(
                Commands.literal("rites")
                        .requires(source -> source.getSender().hasPermission("rites.about")
                                || source.getSender().hasPermission("rites.book")
                                || source.getSender().hasPermission("rites.reload")
                                || source.getSender().hasPermission("rites.hearts")
                                || source.getSender().hasPermission("rites.forgive"))
                        .executes(context -> list(plugin, context.getSource().getSender()))
                        .then(Commands.literal("reload")
                                .requires(source -> source.getSender().hasPermission("rites.reload"))
                                .executes(context -> {
                                    plugin.reload();
                                    context.getSource().getSender().sendMessage(
                                            Component.text("Loaded " + plugin.guides().size() + " rite(s).", NamedTextColor.GREEN));
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(Commands.literal("forgive")
                                .requires(source -> source.getSender().hasPermission("rites.forgive"))
                                .executes(context -> {
                                    if (context.getSource().getExecutor() instanceof Player player) {
                                        return forgive(plugin, context.getSource().getSender(), List.of(player));
                                    }
                                    context.getSource().getSender().sendMessage(
                                            Component.text("Say who: /rites forgive <players>", NamedTextColor.RED));
                                    return 0;
                                })
                                .then(Commands.argument("players", ArgumentTypes.players())
                                        .executes(context -> forgive(plugin, context.getSource().getSender(),
                                                context.getArgument("players", PlayerSelectorArgumentResolver.class)
                                                        .resolve(context.getSource())))))
                        .then(Commands.literal("hearts")
                                .requires(source -> source.getSender().hasPermission("rites.hearts"))
                                // A name and nothing else, because a careless @a would undo what everyone has earned.
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            plugin.getServer().getOnlinePlayers().stream().map(Player::getName)
                                                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase()))
                                                    .forEach(builder::suggest);
                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("extra", IntegerArgumentType.integer(0, MOST_HEARTS))
                                                .executes(context -> setHearts(plugin, context.getSource().getSender(),
                                                        StringArgumentType.getString(context, "player"),
                                                        IntegerArgumentType.getInteger(context, "extra"))))))
                        .then(Commands.literal("about")
                                .requires(source -> source.getSender().hasPermission("rites.about"))
                                .executes(context -> list(plugin, context.getSource().getSender()))
                                .then(Commands.argument("rite", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            plugin.guides().keySet().stream()
                                                    .filter(id -> id.startsWith(builder.getRemainingLowerCase()))
                                                    .forEach(builder::suggest);
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> {
                                            var sender = context.getSource().getSender();
                                            Guide rite = plugin.guides().get(StringArgumentType.getString(context, "rite"));
                                            if (rite == null) {
                                                sender.sendMessage(Component.text("There is no such rite.", NamedTextColor.RED));
                                                return 0;
                                            }
                                            sender.sendMessage(Component.text(rite.name(), NamedTextColor.GOLD));
                                            rite.describe().forEach(line ->
                                                    sender.sendMessage(Component.text("- " + line, NamedTextColor.GRAY)));
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("page")
                                .requires(source -> source.getSender().hasPermission("rites.book"))
                                .then(Commands.argument("rite", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            plugin.readings().pages().keySet().stream()
                                                    .filter(id -> id.startsWith(builder.getRemainingLowerCase()))
                                                    .forEach(builder::suggest);
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> give(context.getSource(),
                                                plugin.readings().page(StringArgumentType.getString(context, "rite")), "There is no page about that."))))
                        .then(Commands.literal("book")
                                .requires(source -> source.getSender().hasPermission("rites.book"))
                                .executes(context -> {
                                    int given = 0;
                                    for (Guide rite : plugin.guides().values()) {
                                        given += giveBook(context.getSource(), rite);
                                    }
                                    return given;
                                })
                                .then(Commands.argument("rite", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            plugin.guides().keySet().stream()
                                                    .filter(id -> id.startsWith(builder.getRemainingLowerCase()))
                                                    .forEach(builder::suggest);
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> giveBook(context.getSource(),
                                                plugin.guides().get(StringArgumentType.getString(context, "rite"))))))
                        .build(),
                "Rites administration"));
    }

    private static int setHearts(RitesPlugin plugin, CommandSender sender, String name, int extra) {
        Player player = plugin.getServer().getPlayerExact(name);
        if (player == null) {
            sender.sendMessage(Component.text("No player called " + name + " is online.", NamedTextColor.RED));
            return 0;
        }
        plugin.fates().setHearts(player, extra);
        sender.sendMessage(Component.text(player.getName() + " now has " + extra + " extra heart" + (extra == 1 ? "" : "s") + ".",
                NamedTextColor.GREEN));
        return Command.SINGLE_SUCCESS;
    }

    private static int forgive(RitesPlugin plugin, CommandSender sender, List<Player> players) {
        int forgiven = 0;
        for (Player player : players) {
            boolean hadLost = plugin.fates().forgive(player);
            forgiven += hadLost ? 1 : 0;
            sender.sendMessage(Component.text(player.getName() + (hadLost ? " has their hearts back." : " has lost no hearts."),
                    hadLost ? NamedTextColor.GREEN : NamedTextColor.GRAY));
        }
        return forgiven;
    }

    private static int giveBook(CommandSourceStack source, Guide rite) {
        return give(source, rite == null ? null : rite.book(), "There is no such rite.");
    }

    private static int give(CommandSourceStack source, ItemStack item, String missing) {
        if (item == null) {
            source.getSender().sendMessage(Component.text(missing, NamedTextColor.RED));
            return 0;
        }
        if (!(source.getExecutor() instanceof Player player)) {
            source.getSender().sendMessage(Component.text("Only a player can hold a book.", NamedTextColor.RED));
            return 0;
        }
        player.getInventory().addItem(item).values()
                .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
        return Command.SINGLE_SUCCESS;
    }

    private static int list(RitesPlugin plugin, CommandSender sender) {
        if (plugin.guides().isEmpty()) {
            sender.sendMessage(Component.text("No rites are loaded. Check the server log for errors in config.yml.", NamedTextColor.RED));
            return 0;
        }
        sender.sendMessage(Component.text("Rites (click one to read it):", NamedTextColor.GOLD));
        plugin.guides().forEach((id, rite) -> sender.sendMessage(
                Component.text("- " + rite.name() + ": /rites about " + id, NamedTextColor.GRAY)
                        .clickEvent(ClickEvent.runCommand("/rites about " + id))));
        return Command.SINGLE_SUCCESS;
    }
}
