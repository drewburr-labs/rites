package com.drewburr.rites;

import com.drewburr.rites.rite.Rite;
import com.drewburr.rites.rite.RiteBook;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

final class RitesCommand {
    private RitesCommand() {}

    static void register(RitesPlugin plugin) {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar().register(
                Commands.literal("rites")
                        .requires(source -> source.getSender().hasPermission("rites.about")
                                || source.getSender().hasPermission("rites.book")
                                || source.getSender().hasPermission("rites.reload"))
                        .executes(context -> list(plugin, context.getSource().getSender()))
                        .then(Commands.literal("reload")
                                .requires(source -> source.getSender().hasPermission("rites.reload"))
                                .executes(context -> {
                                    plugin.reload();
                                    context.getSource().getSender().sendMessage(
                                            Component.text("Loaded " + plugin.rites().size() + " rite(s).", NamedTextColor.GREEN));
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(Commands.literal("about")
                                .requires(source -> source.getSender().hasPermission("rites.about"))
                                .executes(context -> list(plugin, context.getSource().getSender()))
                                .then(Commands.argument("rite", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            plugin.rites().keySet().stream()
                                                    .filter(id -> id.startsWith(builder.getRemainingLowerCase()))
                                                    .forEach(builder::suggest);
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> {
                                            var sender = context.getSource().getSender();
                                            Rite rite = plugin.rites().get(StringArgumentType.getString(context, "rite"));
                                            if (rite == null) {
                                                sender.sendMessage(Component.text("There is no such rite.", NamedTextColor.RED));
                                                return 0;
                                            }
                                            sender.sendMessage(Component.text(rite.name(), NamedTextColor.GOLD));
                                            rite.describe().forEach(line ->
                                                    sender.sendMessage(Component.text("- " + line, NamedTextColor.GRAY)));
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("book")
                                .requires(source -> source.getSender().hasPermission("rites.book"))
                                .executes(context -> {
                                    int given = 0;
                                    for (Rite rite : plugin.rites().values()) {
                                        given += giveBook(context.getSource(), rite);
                                    }
                                    return given;
                                })
                                .then(Commands.argument("rite", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            plugin.rites().keySet().stream()
                                                    .filter(id -> id.startsWith(builder.getRemainingLowerCase()))
                                                    .forEach(builder::suggest);
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> giveBook(context.getSource(),
                                                plugin.rites().get(StringArgumentType.getString(context, "rite"))))))
                        .build(),
                "Rites administration"));
    }

    private static int giveBook(CommandSourceStack source, Rite rite) {
        if (rite == null) {
            source.getSender().sendMessage(Component.text("There is no such rite.", NamedTextColor.RED));
            return 0;
        }
        if (!(source.getExecutor() instanceof Player player)) {
            source.getSender().sendMessage(Component.text("Only a player can hold a book.", NamedTextColor.RED));
            return 0;
        }
        player.getInventory().addItem(RiteBook.write(rite)).values()
                .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
        return Command.SINGLE_SUCCESS;
    }

    private static int list(RitesPlugin plugin, CommandSender sender) {
        if (plugin.rites().isEmpty()) {
            sender.sendMessage(Component.text("No rites are loaded. Check the server log for errors in config.yml.", NamedTextColor.RED));
            return 0;
        }
        sender.sendMessage(Component.text("Rites (click one to read it):", NamedTextColor.GOLD));
        plugin.rites().forEach((id, rite) -> sender.sendMessage(
                Component.text("- " + rite.name() + ": /rites about " + id, NamedTextColor.GRAY)
                        .clickEvent(ClickEvent.runCommand("/rites about " + id))));
        return Command.SINGLE_SUCCESS;
    }
}
