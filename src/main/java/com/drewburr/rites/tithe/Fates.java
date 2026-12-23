package com.drewburr.rites.tithe;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * What a tithe leaves people with: more hearts for good, or fewer for a while. A loss only runs down while the
 * player is online, so nobody can wait it out. Both survive a restart.
 */
public final class Fates implements Listener {
    private static final int SAVE_EVERY = 60;

    private static final class Fate {
        /** How many more hearts than usual they have. */
        int hearts;
        int bereft;
        /** Set when a rite ended well while the player was offline. */
        boolean healed;

        boolean isOver() {
            return hearts <= 0 && bereft <= 0 && !healed;
        }
    }

    private final JavaPlugin plugin;
    private final NamespacedKey lossKey;
    private final NamespacedKey heartsKey;
    private final File file;
    private final Map<UUID, Fate> fates = new HashMap<>();
    private final Set<UUID> dead = new HashSet<>();
    private double loss = 0.5;
    private int sinceSave;

    public Fates(JavaPlugin plugin) {
        this.plugin = plugin;
        this.lossKey = new NamespacedKey(plugin, "heart_loss");
        this.heartsKey = new NamespacedKey(plugin, "tithe_hearts");
        this.file = new File(plugin.getDataFolder(), "fates.yml");
        read();
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20, 20);
    }

    /** Keeps the current values if the tithe is switched off, so what it already gave runs out normally. */
    public void configure(Tithe tithe) {
        if (tithe != null) {
            loss = tithe.heartLoss();
        }
    }

    /** Raises someone's hearts to this many more than usual, and heals them. They keep what they have if it is more. */
    void bless(UUID id, int hearts) {
        Fate fate = fates.computeIfAbsent(id, key -> new Fate());
        boolean grew = hearts > fate.hearts;
        fate.hearts = Math.max(fate.hearts, hearts);
        Player player = plugin.getServer().getPlayer(id);
        if (player == null) {
            fate.healed = true;
        } else {
            grow(player, fate.hearts);
            heal(player);
            tell(player, grew ? describe(fate.hearts) : "You already had all that this circle can give.");
        }
        save();
    }

    private static String describe(int hearts) {
        return "Your heart has grown. You now have " + hearts + (hearts == 1 ? " heart" : " hearts") + " more than you were born with.";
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

    /** Sets how many more hearts than usual someone has, whatever they have earned. */
    public void setHearts(Player player, int hearts) {
        fates.computeIfAbsent(player.getUniqueId(), key -> new Fate()).hearts = hearts;
        grow(player, hearts);
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health != null && !player.isDead() && player.getHealth() > health.getValue()) {
            player.setHealth(health.getValue());
        }
        tell(player, hearts == 0 ? "Your heart is as it was when you were born." : describe(hearts));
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

    /** How many more hearts than usual this player has earned. */
    public int hearts(UUID id) {
        return fates.containsKey(id) ? fates.get(id).hearts : 0;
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
            // Dying gives players a new body, without any of this.
            grow(player, fate.hearts);
            if (fate.bereft > 0) {
                fate.bereft--;
                if (fate.bereft == 0) {
                    restore(player);
                    tell(player, "Your heart is whole again.");
                } else {
                    lose(player);
                }
            }
            if (fate.isOver()) {
                fates.remove(player.getUniqueId());
            }
        }
        if (++sinceSave >= SAVE_EVERY && fates.values().stream().anyMatch(fate -> fate.bereft > 0)) {
            save();
        }
    }

    /** Unlike a loss this is saved with the player. Otherwise they would come back with no more health than usual. */
    private void grow(Player player, int hearts) {
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health == null) {
            return;
        }
        AttributeModifier current = health.getModifier(heartsKey);
        if ((current == null ? 0 : current.getAmount()) != hearts * 2) {
            health.removeModifier(heartsKey);
            if (hearts > 0) {
                health.addModifier(new AttributeModifier(heartsKey, hearts * 2, AttributeModifier.Operation.ADD_NUMBER));
            }
        }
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
    public void onDeath(PlayerDeathEvent event) {
        dead.add(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerPostRespawnEvent event) {
        Player player = event.getPlayer();
        Fate fate = fates.get(player.getUniqueId());
        // Coming back from the End is a respawn as well, and should not heal.
        boolean died = dead.remove(player.getUniqueId());
        if (fate == null) {
            return;
        }
        grow(player, fate.hearts);
        if (fate.bereft > 0) {
            lose(player);
        }
        if (died) {
            heal(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Fate fate = fates.get(player.getUniqueId());
        grow(player, fate == null ? 0 : fate.hearts);
        if (fate == null) {
            return;
        }
        if (fate.bereft > 0) {
            lose(player);
        }
        if (fate.healed) {
            fate.healed = false;
            heal(player);
            tell(player, describe(fate.hearts));
            save();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (fates.containsKey(event.getPlayer().getUniqueId())) {
            save();
        }
    }

    public void close() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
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
                fate.hearts = Math.max(0, section.getInt("hearts"));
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
                saved.set(id + ".hearts", fate.hearts);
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
