package ritestest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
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
import org.bukkit.entity.Player;

/** A player with no client behind it. Its actions go through the same server code as a real player's. */
final class FakePlayer {
    final ServerPlayer handle;
    final Player bukkit;

    FakePlayer(String name, Location location) {
        MinecraftServer server = MinecraftServer.getServer();
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        handle = new ServerPlayer(server, ((CraftWorld) location.getWorld()).getHandle(), profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, handle, CommonListenerCookie.createInitial(profile, false));
        bukkit = handle.getBukkitEntity();
        bukkit.teleport(location);
    }

    void click(Block block) {
        BlockPos pos = new BlockPos(block.getX(), block.getY(), block.getZ());
        handle.gameMode.useItemOn(handle, handle.level(), handle.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    void leave() {
        MinecraftServer.getServer().getPlayerList().remove(handle);
    }

    /** A connected client would drive this. It is what picks up items. */
    void tick() {
        handle.doTick();
    }
}
