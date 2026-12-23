package com.drewburr.rites.enchant;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.GameMode;
import org.bukkit.configuration.Configuration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/** Pulls dropped items towards players wearing Magnet. Sneaking switches it off. */
public final class MagnetTask extends BukkitRunnable {
    public static final int PERIOD = 2;

    private final JavaPlugin plugin;
    private final Enchantment magnet = Magnet.get();
    private double[] ranges = {4, 7, 10};
    private double speed = 0.45;

    public MagnetTask(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void configure(Configuration config) {
        List<Double> configured = config.getDoubleList("magnet.range");
        if (configured.isEmpty()) {
            plugin.getSLF4JLogger().warn("magnet.range is empty, keeping the current ranges");
        } else {
            ranges = configured.stream().mapToDouble(range -> Math.clamp(range, 0, 32)).toArray();
        }
        speed = Math.clamp(config.getDouble("magnet.speed", 0.45), 0.05, 2);
    }

    @Override
    public void run() {
        // When two magnets reach the same item, the closer player wins.
        Map<Item, Player> pulls = new HashMap<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            int level = level(player);
            if (level == 0 || player.isSneaking() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            double range = ranges[Math.min(level, ranges.length) - 1];
            for (Item item : player.getWorld().getNearbyEntitiesByType(Item.class, player.getLocation(), range)) {
                if (canPull(player, item)) {
                    pulls.merge(item, player, (a, b) -> distance(a, item) <= distance(b, item) ? a : b);
                }
            }
        }
        pulls.forEach((item, player) -> {
            Vector path = player.getLocation().add(0, 0.5, 0).toVector().subtract(item.getLocation().toVector());
            double distance = path.length();
            if (distance > 0.3) {
                item.setVelocity(path.multiply(Math.min(speed, distance) / distance));
            }
        });
    }

    private int level(Player player) {
        int level = 0;
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (armor != null) {
                level = Math.max(level, armor.getEnchantmentLevel(magnet));
            }
        }
        return level;
    }

    private static boolean canPull(Player player, Item item) {
        return item.getPickupDelay() <= 0
                && item.canPlayerPickup()
                && (item.getOwner() == null || item.getOwner().equals(player.getUniqueId()))
                && hasRoom(player.getInventory(), item.getItemStack());
    }

    private static boolean hasRoom(PlayerInventory inventory, ItemStack stack) {
        for (ItemStack slot : inventory.getStorageContents()) {
            if (slot == null || slot.isEmpty() || (slot.getAmount() < slot.getMaxStackSize() && slot.isSimilar(stack))) {
                return true;
            }
        }
        return false;
    }

    private static double distance(Player player, Item item) {
        return player.getLocation().distanceSquared(item.getLocation());
    }
}
