package ritestest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import io.papermc.paper.entity.LookAnchor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;

/** A player with no client behind it. Its actions go through the same server code as a real player's. */
final class FakePlayer {
    final ServerPlayer handle;
    final Player bukkit;
    private final EmbeddedChannel channel;
    private int sequence;

    FakePlayer(String name, Location location) {
        this(name, location, false);
    }

    /** @param returning whether to come back as they left, like a real player, instead of as someone new */
    FakePlayer(String name, Location location, boolean returning) {
        MinecraftServer server = MinecraftServer.getServer();
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        handle = new ServerPlayer(server, ((CraftWorld) location.getWorld()).getHandle(), profile, ClientInformation.createDefault());
        if (returning) {
            server.getPlayerList().loadPlayerData(new net.minecraft.server.players.NameAndId(profile))
                    .map(saved -> net.minecraft.world.level.storage.TagValueInput.create(
                            net.minecraft.util.ProblemReporter.DISCARDING, server.registryAccess(), saved))
                    .ifPresentOrElse(handle::load, () -> {
                        throw new IllegalStateException(name + " was never saved");
                    });
        }
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, handle, CommonListenerCookie.createInitial(profile, false));
        bukkit = handle.getBukkitEntity();
        handle.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        bukkit.teleport(location);
    }

    void click(Block block) {
        BlockPos pos = new BlockPos(block.getX(), block.getY(), block.getZ());
        handle.gameMode.useItemOn(handle, handle.level(), handle.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    /** The packets a client sends for one right-click on a block that has no use of its own. */
    void clickLikeAClient(Block block) {
        BlockPos pos = new BlockPos(block.getX(), block.getY(), block.getZ());
        confirmPosition();
        // The server checks what the player is looking at, so look at the block as a real player would.
        bukkit.lookAt(block.getLocation().toCenterLocation(), LookAnchor.EYES);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, -0.5), Direction.NORTH, pos, false);
        for (InteractionHand hand : InteractionHand.values()) {
            boolean empty = handle.getItemInHand(hand).isEmpty();
            handle.connection.handleUseItemOn(new ServerboundUseItemOnPacket(hand, hit, ++sequence));
            if (!empty) {
                handle.connection.handleUseItem(new ServerboundUseItemPacket(hand, ++sequence, handle.getYRot(), handle.getXRot()));
            }
        }
    }

    /** Right-clicks a player or a creature. */
    void clickEntity(Entity target) {
        // The server announces this before it does anything, and none of what is clicked here does anything by itself.
        new PlayerInteractEntityEvent(bukkit, target, EquipmentSlot.HAND).callEvent();
    }

    /** Forgets everything the server has sent so far. */
    void clearReceived() {
        channel.runPendingTasks();
        channel.outboundMessages().clear();
    }

    /** The messages shown above the hotbar since the last clear. */
    List<String> whispers() {
        channel.runPendingTasks();
        return channel.outboundMessages().stream()
                .filter(ClientboundSetActionBarTextPacket.class::isInstance)
                .map(message -> ((ClientboundSetActionBarTextPacket) message).text().getString()).toList();
    }

    /** Everything said to the player lately, in chat and above the hotbar, without repeats. */
    List<String> lately() {
        channel.runPendingTasks();
        List<String> said = new ArrayList<>();
        for (Object message : channel.outboundMessages()) {
            String text = switch (message) {
                case ClientboundSetActionBarTextPacket bar -> bar.text().getString();
                case ClientboundSystemChatPacket chat -> chat.content().getString();
                default -> null;
            };
            if (text != null && (said.isEmpty() || !said.getLast().equals(text))) {
                said.add(text);
            }
        }
        return said.subList(Math.max(0, said.size() - 15), said.size());
    }

    /** Whether the server has opened a book for the client since the last clear. */
    boolean wasShownBook() {
        channel.runPendingTasks();
        return channel.outboundMessages().stream().anyMatch(net.minecraft.network.protocol.game.ClientboundOpenBookPacket.class::isInstance);
    }

    /** Whether the server has told the client what is really in this inventory slot. */
    boolean wasToldAboutSlot(int slot) {
        channel.runPendingTasks();
        return channel.outboundMessages().stream().anyMatch(message -> switch (message) {
            case ClientboundContainerSetContentPacket all -> all.containerId() == 0;
            case ClientboundContainerSetSlotPacket one -> one.getContainerId() == 0 && one.getSlot() == slot;
            default -> false;
        });
    }

    /** The server ignores clicks until the client confirms where it was last teleported. */
    private void confirmPosition() {
        try {
            Field awaiting = handle.connection.getClass().getDeclaredField("awaitingPositionFromClient");
            awaiting.setAccessible(true);
            awaiting.set(handle.connection, null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What the client was told about these two effects since the last clear, in order, such as "+darkness" and "-darkness". */
    List<String> sight() {
        channel.runPendingTasks();
        List<String> told = new ArrayList<>();
        for (Object message : channel.outboundMessages()) {
            String change = switch (message) {
                case net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket on -> "+" + on.getEffect().getRegisteredName();
                case net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket off -> "-" + off.effect().getRegisteredName();
                default -> "";
            };
            change = change.replace("minecraft:", "");
            if ((change.endsWith("darkness") || change.endsWith("night_vision")) && (told.isEmpty() || !told.getLast().equals(change))) {
                told.add(change);
            }
        }
        return told;
    }

    /** Walks there, as far as the server can tell. */
    void walkTo(Location place) {
        handle.setPos(place.getX(), place.getY(), place.getZ());
    }

    void leave() {
        MinecraftServer.getServer().getPlayerList().remove(handle);
    }

    /** A connected client would drive this. It is what picks up items. */
    void tick() {
        handle.doTick();
    }
}
