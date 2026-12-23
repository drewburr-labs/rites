package com.drewburr.rites.enchant;

import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

/** Keeps night vision on players wearing Night Sight. */
public final class NightSightTask extends BukkitRunnable {
    public static final int PERIOD = 20;
    /** Below 200 ticks the client makes the screen flicker, as a warning that night vision is ending. */
    private static final int DURATION = 300;

    private final JavaPlugin plugin;
    private final Enchantment nightSight = NightSight.get();

    public NightSightTask(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            ItemStack helmet = player.getInventory().getHelmet();
            boolean isWorn = helmet != null && helmet.getEnchantmentLevel(nightSight) > 0;
            PotionEffect current = player.getPotionEffect(PotionEffectType.NIGHT_VISION);
            if (isWorn && (current == null || isOurs(current))) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, DURATION, 0, true, false, false));
            } else if (!isWorn && current != null && isOurs(current)) {
                player.removePotionEffect(PotionEffectType.NIGHT_VISION);
            }
        }
    }

    /** Potions and beacons show particles, so they are never mistaken for the helmet's effect. */
    private static boolean isOurs(PotionEffect effect) {
        return effect.isAmbient() && !effect.hasParticles() && !effect.hasIcon()
                && !effect.isInfinite() && effect.getDuration() <= DURATION;
    }
}
