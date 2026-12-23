package com.drewburr.rites;

import com.drewburr.rites.rite.Rite;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

final class RitesCommand {
    private RitesCommand() {}

    static void register(RitesPlugin plugin) {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar().register(
                Commands.literal("rites")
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
                        .build(),
                "Rites administration"));
    }
}
