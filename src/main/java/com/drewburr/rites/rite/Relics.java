package com.drewburr.rites.rite;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Items resting on an altar. Each is an item display holding the real item, saved with its chunk, so gear
 * survives a restart. Anything left without its altar or its rite drops as a normal item.
 */
public final class Relics implements Listener {
    private static final int GEAR = 0;
    private static final int OFFERING = 1;
    /** Waits on a cauldron for the tithe to begin, or on a lectern to be read. */
    private static final int GIFT = 2;

    private final JavaPlugin plugin;
    private final NamespacedKey kindKey;
    private final NamespacedKey blockKey;
    private final NamespacedKey heldKey;
    private final Set<ItemDisplay> known = new HashSet<>();
    private RiteManager rites;
    private final List<Predicate<Block>> giftHolders = new ArrayList<>();

    public Relics(JavaPlugin plugin) {
        this.plugin = plugin;
        this.kindKey = new NamespacedKey(plugin, "relic");
        this.blockKey = new NamespacedKey(plugin, "relic_block");
        this.heldKey = new NamespacedKey(plugin, "held_villager");
    }

    public void start(RiteManager manager) {
        rites = manager;
        for (World world : plugin.getServer().getWorlds()) {
            world.getEntities().forEach(this::adopt);
        }
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::sweep, 20, 20);
    }

    public ItemDisplay layGear(Block centre, ItemStack item, int index) {
        return place(centre, item, GEAR, 1.15 + index * 0.3);
    }

    public ItemDisplay layOffering(Block pedestal, ItemStack item) {
        return place(pedestal, item, OFFERING, 1.35);
    }

    public ItemDisplay layGift(Block block, ItemStack item) {
        return place(block, item, GIFT, 1.35);
    }

    /** The gift waiting here, or null. */
    public ItemDisplay giftOn(Block block) {
        return known.stream().filter(display -> display.isValid() && kind(display) == GIFT && block.equals(blockOf(display)))
                .findFirst().orElse(null);
    }

    /** Gifts drop once nothing given here is true of the block they wait on. */
    public void keepGiftsWhere(Predicate<Block> condition) {
        giftHolders.add(condition);
    }

    private ItemDisplay place(Block block, ItemStack item, int kind, double height) {
        Location location = block.getLocation().add(0.5, height, 0.5);
        ItemDisplay display = block.getWorld().spawn(location, ItemDisplay.class, spawned -> {
            spawned.setItemStack(item);
            spawned.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
            spawned.setTeleportDuration(RiteSession.PERIOD);
            spawned.getPersistentDataContainer().set(kindKey, PersistentDataType.INTEGER, kind);
            spawned.getPersistentDataContainer().set(blockKey, PersistentDataType.INTEGER_ARRAY,
                    new int[] {block.getX(), block.getY(), block.getZ()});
        });
        known.add(display);
        return display;
    }

    /** Gear on this altar, oldest at the bottom. */
    public List<ItemDisplay> gearOn(Block centre) {
        List<ItemDisplay> gear = new ArrayList<>();
        for (ItemDisplay display : known) {
            if (display.isValid() && kind(display) == GEAR && centre.equals(blockOf(display))) {
                gear.add(display);
            }
        }
        gear.sort(Comparator.comparingDouble(display -> display.getLocation().getY()));
        return gear;
    }

    public void giveBack(ItemDisplay display, Player player) {
        ItemStack item = display.getItemStack();
        remove(display);
        player.getInventory().addItem(item).values()
                .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
    }

    public void remove(ItemDisplay display) {
        known.remove(display);
        display.remove();
    }

    public void drop(ItemDisplay display) {
        if (!display.isValid()) {
            known.remove(display);
            return;
        }
        ItemStack item = display.getItemStack();
        Location location = display.getLocation();
        remove(display);
        location.getWorld().dropItem(location, item);
    }

    /** Villagers in a rite stand still. Marked, so a crash can't leave one frozen forever. */
    public void hold(Villager villager) {
        villager.setAware(false);
        villager.getPersistentDataContainer().set(heldKey, PersistentDataType.BOOLEAN, true);
    }

    public void release(Villager villager) {
        villager.setAware(true);
        villager.getPersistentDataContainer().remove(heldKey);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        event.getEntities().forEach(this::adopt);
    }

    private void adopt(Entity entity) {
        if (entity instanceof ItemDisplay display && display.getPersistentDataContainer().has(kindKey)) {
            known.add(display);
        } else if (entity instanceof Villager villager && villager.getPersistentDataContainer().has(heldKey)
                && !rites.isHolding(villager)) {
            release(villager);
        }
    }

    private void sweep() {
        for (ItemDisplay display : List.copyOf(known)) {
            if (!display.isValid()) {
                known.remove(display);
                continue;
            }
            boolean belongs = switch (kind(display)) {
                case GEAR -> rites.rites().isEmpty() || rites.isCentre(blockOf(display).getType());
                case GIFT -> giftHolders.stream().anyMatch(holder -> holder.test(blockOf(display)));
                default -> rites.isOffered(display);
            };
            if (!belongs) {
                drop(display);
            }
        }
    }

    private int kind(ItemDisplay display) {
        return display.getPersistentDataContainer().getOrDefault(kindKey, PersistentDataType.INTEGER, GEAR);
    }

    private Block blockOf(ItemDisplay display) {
        int[] position = display.getPersistentDataContainer().get(blockKey, PersistentDataType.INTEGER_ARRAY);
        return position == null || position.length != 3 ? display.getLocation().getBlock()
                : display.getWorld().getBlockAt(position[0], position[1], position[2]);
    }
}
