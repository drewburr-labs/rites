package com.drewburr.rites.tithe;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * What a tithe leaves people with: life steal, or missing hearts. Both only run down while the player is online,
 * so nobody can wait out a punishment, and both survive a restart.
 */
public final class Fates implements Listener {
    private static final int SAVE_EVERY = 60;

    private static final class Fate {
        int blessed;
        int blessedFrom;
        int bereft;
        /** Set when a rite ended well while the player was offline. */
        boolean healed;
        BossBar bar;

        boolean isOver() {
            return blessed <= 0 && bereft <= 0 && !healed;
        }
    }

    private final JavaPlugin plugin;
    private final NamespacedKey lossKey;
    private final File file;
    private final Map<UUID, Fate> fates = new HashMap<>();
    private Tithe.LifeSteal lifeSteal = new Tithe.LifeSteal(0.2, 0.1);
    private double loss = 0.5;
    private int sinceSave;

    public Fates(JavaPlugin plugin) {
        this.plugin = plugin;
        this.lossKey = new NamespacedKey(plugin, "heart_loss");
        this.file = new File(plugin.getDataFolder(), "fates.yml");
        read();
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20, 20);
    }

    /** Keeps the current values if the tithe is switched off, so what it already gave runs out normally. */
    public void configure(Tithe tithe) {
        if (tithe != null) {
            lifeSteal = tithe.lifeSteal();
            loss = tithe.heartLoss();
        }
    }

    /** Starts the blessing again from the beginning. It never adds up. */
    void bless(UUID id, int seconds) {
        Fate fate = fates.computeIfAbsent(id, key -> new Fate());
        fate.blessed = seconds;
        fate.blessedFrom = seconds;
        Player player = plugin.getServer().getPlayer(id);
        if (player == null) {
            fate.healed = true;
        } else {
            heal(player);
            show(player, fate);
        }
        save();
    }

    /** Takes hearts for this long, or leaves a longer loss as it is. */
    void bereave(UUID id, int seconds) {
        Fate fate = fates.computeIfAbsent(id, key -> new Fate());
        fate.bereft = Math.max(fate.bereft, seconds);
        Player player = plugin.getServer().getPlayer(id);
        if (player != null) {
            lose(player);
        }
        save();
    }

    /** Gives back the hearts someone lost. Returns whether they had lost any. */
    public boolean forgive(Player player) {
        Fate fate = fates.get(player.getUniqueId());
        if (fate == null || fate.bereft <= 0) {
            return false;
        }
        fate.bereft = 0;
        restore(player);
        tell(player, "Your heart is whole again.");
        if (fate.isOver()) {
            fates.remove(player.getUniqueId());
        }
        save();
        return true;
    }

    public int blessedSeconds(UUID id) {
        return fates.containsKey(id) ? fates.get(id).blessed : 0;
    }

    public int bereftSeconds(UUID id) {
        return fates.containsKey(id) ? fates.get(id).bereft : 0;
    }

    private void tick() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            Fate fate = fates.get(player.getUniqueId());
            if (fate == null) {
                continue;
            }
            if (fate.blessed > 0) {
                fate.blessed--;
                if (fate.blessed == 60) {
                    tell(player, "The hunger fades. One minute is left.");
                }
                if (fate.blessed == 0) {
                    tell(player, "The hunger has left you.");
                }
                show(player, fate);
            }
            if (fate.bereft > 0) {
                fate.bereft--;
                if (fate.bereft == 0) {
                    restore(player);
                    tell(player, "Your heart is whole again.");
                } else {
                    // Dying gives players a new body, without the loss.
                    lose(player);
                }
            }
            if (fate.isOver()) {
                fates.remove(player.getUniqueId());
            }
        }
        if (++sinceSave >= SAVE_EVERY && !fates.isEmpty()) {
            save();
        }
    }

    private void show(Player player, Fate fate) {
        if (fate.blessed <= 0) {
            if (fate.bar != null) {
                player.hideBossBar(fate.bar);
                fate.bar = null;
            }
            return;
        }
        Component name = Component.text("Life steal " + fate.blessed / 60 + ":" + String.format("%02d", fate.blessed % 60), NamedTextColor.RED);
        float progress = Math.clamp((float) fate.blessed / fate.blessedFrom, 0f, 1f);
        if (fate.bar == null) {
            fate.bar = BossBar.bossBar(name, progress, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        }
        fate.bar.name(name).progress(progress);
        player.showBossBar(fate.bar);
    }

    private void lose(Player player) {
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health != null && health.getModifier(lossKey) == null) {
            // Not saved with the player, so removing the plugin gives everyone their hearts back.
            health.addTransientModifier(new AttributeModifier(lossKey, -loss, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            if (!player.isDead() && player.getHealth() > health.getValue()) {
                player.setHealth(health.getValue());
            }
        }
    }

    private void restore(Player player) {
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            health.removeModifier(lossKey);
        }
    }

    private static void heal(Player player) {
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health != null && !player.isDead()) {
            player.setHealth(health.getValue());
        }
    }

    private static void tell(Player player, String message) {
        player.sendMessage(Component.text(message, NamedTextColor.GRAY, TextDecoration.ITALIC));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        boolean isMelee = event.getCause() == DamageCause.ENTITY_ATTACK || event.getCause() == DamageCause.ENTITY_SWEEP_ATTACK;
        if (!isMelee || !(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof LivingEntity victim)
                || victim instanceof ArmorStand || victim.equals(player) || blessedSeconds(player.getUniqueId()) <= 0) {
            return;
        }
        double taken = Math.min(event.getFinalDamage(), victim.getHealth());
        double amount = taken * (victim instanceof Player ? lifeSteal.players() : lifeSteal.monsters());
        if (amount > 0 && !player.isDead()) {
            player.heal(amount, EntityRegainHealthEvent.RegainReason.MAGIC);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Fate fate = fates.get(event.getEntity().getUniqueId());
        if (fate != null && fate.blessed > 0) {
            fate.blessed = 0;
            show(event.getEntity(), fate);
            tell(event.getEntity(), "The hunger died with you.");
            save();
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Fate fate = fates.get(event.getPlayer().getUniqueId());
        if (fate == null) {
            return;
        }
        if (fate.bereft > 0) {
            lose(event.getPlayer());
        }
        if (fate.healed) {
            fate.healed = false;
            heal(event.getPlayer());
        }
        show(event.getPlayer(), fate);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Fate fate = fates.get(event.getPlayer().getUniqueId());
        if (fate != null) {
            fate.bar = null;
            save();
        }
    }

    public void close() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            Fate fate = fates.get(player.getUniqueId());
            if (fate != null && fate.bar != null) {
                player.hideBossBar(fate.bar);
            }
            restore(player);
        }
        save();
    }

    private void read() {
        YamlConfiguration saved = YamlConfiguration.loadConfiguration(file);
        for (String id : saved.getKeys(false)) {
            ConfigurationSection section = saved.getConfigurationSection(id);
            if (section == null) {
                continue;
            }
            try {
                Fate fate = new Fate();
                fate.blessed = section.getInt("blessed");
                fate.blessedFrom = Math.max(1, section.getInt("blessed-from"));
                fate.bereft = section.getInt("bereft");
                fate.healed = section.getBoolean("healed");
                fates.put(UUID.fromString(id), fate);
            } catch (IllegalArgumentException e) {
                plugin.getSLF4JLogger().warn("Ignoring '{}' in fates.yml", id);
            }
        }
    }

    private void save() {
        sinceSave = 0;
        YamlConfiguration saved = new YamlConfiguration();
        fates.forEach((id, fate) -> {
            if (!fate.isOver()) {
                saved.set(id + ".blessed", fate.blessed);
                saved.set(id + ".blessed-from", fate.blessedFrom);
                saved.set(id + ".bereft", fate.bereft);
                saved.set(id + ".healed", fate.healed);
            }
        });
        try {
            saved.save(file);
        } catch (IOException e) {
            plugin.getSLF4JLogger().error("Could not save fates.yml", e);
        }
    }
}
