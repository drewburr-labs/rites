package com.drewburr.rites.rite;

import com.destroystokyo.paper.entity.villager.Reputation;
import com.destroystokyo.paper.entity.villager.ReputationType;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BellRingEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Finds altars in the world, opens rites on them, and passes players' actions to the rite they are in. */
public final class RiteManager implements Listener {
    private static final double POINT_REACH = 2.5;

    private final JavaPlugin plugin;
    private final Relics relics;
    private final Map<Block, RiteSession> sessions = new HashMap<>();
    private final Set<UUID> strikes = new HashSet<>();
    private Map<String, Rite> rites = Map.of();

    public RiteManager(JavaPlugin plugin, Relics relics) {
        this.plugin = plugin;
        this.relics = relics;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, RiteSession.PERIOD);
    }

    public Map<String, Rite> rites() {
        return rites;
    }

    public void setRites(Map<String, Rite> loaded) {
        rites = Map.copyOf(loaded);
    }

    public void cancelAll() {
        sessions.values().forEach(RiteSession::cancel);
        sessions.clear();
    }

    Relics relics() {
        return relics;
    }

    boolean isCentre(Material material) {
        return rites.values().stream().anyMatch(rite -> rite.altar().centre() == material);
    }

    boolean isOffered(ItemDisplay display) {
        return sessions.values().stream().anyMatch(session -> session.isOffered(display));
    }

    boolean isHolding(Villager villager) {
        return sessions.values().stream().anyMatch(session -> session.isHolding(villager));
    }

    /** A real strike that hurts and can turn villagers into witches, but never starts a fire. */
    void strike(Location location) {
        UUID id = location.getWorld().strikeLightning(location).getUniqueId();
        strikes.add(id);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> strikes.remove(id), 100);
    }

    private void tick() {
        for (RiteSession session : List.copyOf(sessions.values())) {
            session.tick();
        }
        sessions.values().removeIf(RiteSession::isOver);
    }

    @EventHandler
    public void onIgnite(BlockIgniteEvent event) {
        Entity cause = event.getIgnitingEntity();
        if (cause != null && strikes.contains(cause.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null
                || event.useInteractedBlock() == Event.Result.DENY || event.getPlayer().getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        boolean mainHand = event.getHand() == EquipmentSlot.HAND;
        for (Map.Entry<Block, RiteSession> entry : sessions.entrySet()) {
            RiteSession session = entry.getValue();
            if (session.isOver()) {
                continue;
            }
            if (block.equals(entry.getKey())) {
                event.setCancelled(true);
                return;
            }
            for (Point point : Point.values()) {
                if (block.equals(point.from(entry.getKey(), session.rite().altar().radius()))) {
                    event.setCancelled(true);
                    if (mainHand) {
                        session.onPedestal(event.getPlayer(), point);
                    }
                    return;
                }
            }
        }
        if (mainHand && onCentre(event.getPlayer(), block)) {
            event.setCancelled(true);
        }
    }

    /** Lays gear on, or takes it off, an altar at rest. Returns whether the click was used. */
    private boolean onCentre(Player player, Block centre) {
        if (!isCentre(centre.getType())) {
            return false;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        List<ItemDisplay> gear = relics.gearOn(centre);
        if (held.isEmpty()) {
            if (gear.isEmpty()) {
                return false;
            }
            relics.giveBack(gear.getLast(), player);
            centre.getWorld().playSound(centre.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1, 1);
            return true;
        }
        for (Rite rite : rites.values()) {
            if (!rite.enchantment().canEnchantItem(held) || held.getAmount() != 1 || !rite.altar().isBegun(centre)) {
                continue;
            }
            if (!rite.altar().isComplete(centre)) {
                whisper(player, "Something is missing from the circle.");
            } else if (held.getEnchantmentLevel(rite.enchantment()) >= rite.enchantment().getMaxLevel()) {
                whisper(player, "It can hold no more.");
            } else if (gear.size() >= rite.capacity().maxItems()) {
                whisper(player, "The altar is full.");
            } else {
                relics.layGear(centre, held.clone(), gear.size());
                player.getInventory().setItemInMainHand(null);
                centre.getWorld().playSound(centre.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1, 0.7f);
            }
            return true;
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractVillager(PlayerInteractEntityEvent event) {
        if (event.getRightClicked() instanceof Villager villager) {
            for (RiteSession session : sessions.values()) {
                if (event.getHand() == EquipmentSlot.HAND && !session.isOver() && session.onVillager(event.getPlayer(), villager)) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBell(BellRingEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        int reach = AltarShape.BELL_REACH;
        for (int x = -reach; x <= reach; x++) {
            for (int y = -reach; y <= 1; y++) {
                for (int z = -reach; z <= reach; z++) {
                    Block centre = event.getBlock().getRelative(x, y, z);
                    if (isCentre(centre.getType()) && onBell(player, centre)) {
                        return;
                    }
                }
            }
        }
    }

    private boolean onBell(Player player, Block centre) {
        RiteSession session = sessions.get(centre);
        if (session != null && !session.isOver()) {
            if (player.equals(session.caller())) {
                session.onBell();
            }
            return true;
        }
        List<ItemDisplay> gear = relics.gearOn(centre);
        if (gear.isEmpty()) {
            return false;
        }
        for (Rite rite : rites.values()) {
            if (rite.altar().isComplete(centre) && gear.stream().allMatch(display -> accepts(rite, display.getItemStack()))) {
                open(rite, centre, player, gear);
                return true;
            }
        }
        return false;
    }

    private static boolean accepts(Rite rite, ItemStack item) {
        return rite.enchantment().canEnchantItem(item)
                && item.getEnchantmentLevel(rite.enchantment()) < rite.enchantment().getMaxLevel();
    }

    private void open(Rite rite, Block centre, Player caller, List<ItemDisplay> gear) {
        for (Condition condition : Stream.concat(rite.beginConditions().stream(), rite.throughoutConditions().stream()).toList()) {
            if (!condition.isMet(centre, rite.altar())) {
                whisper(caller, condition.refusal());
                return;
            }
        }
        Map<Point, Bearer> bearers = findBearers(rite, centre, caller);
        if (gear.size() > rite.capacity().items(bearers.size())) {
            whisper(caller, "The circle is too small for so much.");
            return;
        }
        RiteSession session = new RiteSession(this, rite, centre, caller, bearers, gear);
        sessions.put(centre, session);
        session.open();
    }

    /** Whoever stands by a pedestal at the opening bell bears that point. Players come before villagers. */
    private Map<Point, Bearer> findBearers(Rite rite, Block centre, Player caller) {
        Map<Point, Bearer> bearers = new EnumMap<>(Point.class);
        Set<LivingEntity> taken = new HashSet<>();
        for (Point point : Point.values()) {
            Location place = point.standing(centre, rite.altar().radius());
            LivingEntity closest = null;
            for (LivingEntity candidate : centre.getWorld().getNearbyEntitiesByType(LivingEntity.class, place, POINT_REACH)) {
                boolean willing = switch (candidate) {
                    case Player player -> !player.equals(caller) && player.getGameMode() != GameMode.SPECTATOR;
                    case Villager villager -> villager.isAdult() && !isHolding(villager) && trusts(villager, caller)
                            && rite.offerings().get(point).canBeBorneBy(villager);
                    default -> false;
                };
                if (willing && !taken.contains(candidate) && isBetter(candidate, closest, place)) {
                    closest = candidate;
                }
            }
            if (closest != null) {
                taken.add(closest);
                bearers.put(point, new Bearer(point, closest));
            }
        }
        return bearers;
    }

    private static boolean isBetter(LivingEntity candidate, LivingEntity current, Location place) {
        if (current == null || (candidate instanceof Player) != (current instanceof Player)) {
            return current == null || candidate instanceof Player;
        }
        return candidate.getLocation().distanceSquared(place) < current.getLocation().distanceSquared(place);
    }

    /** Villagers follow people they have traded with, or whom they owe a cure. */
    private static boolean trusts(Villager villager, Player player) {
        Reputation reputation = villager.getReputation(player.getUniqueId());
        return reputation != null && (reputation.getReputation(ReputationType.TRADING) > 0
                || reputation.getReputation(ReputationType.MAJOR_POSITIVE) > 0);
    }

    private static void whisper(Player player, String message) {
        player.sendActionBar(Component.text(message, NamedTextColor.GRAY, TextDecoration.ITALIC));
    }
}
