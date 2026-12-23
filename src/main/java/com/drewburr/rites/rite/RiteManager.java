package com.drewburr.rites.rite;

import com.destroystokyo.paper.entity.villager.Reputation;
import com.destroystokyo.paper.entity.villager.ReputationType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Finds altars in the world, opens rites on them, and passes players' actions to the rite they are in. */
public final class RiteManager implements Listener {
    private static final double POINT_REACH = 2.5;
    /** Says that the altar is fine and the world is not, without giving away what the rite waits for. */
    private static final String NOT_READY = "The ritual is not ready.";
    public static final String NO_BOOK = "Hold the book of this rite when you ring.";
    /** Clients repeat a click every 4 ticks while the button is held. Clicks closer than this are one click. */
    private static final int HELD_CLICK_TICKS = 8;

    private final JavaPlugin plugin;
    private final Relics relics;
    private final Map<Block, RiteSession> sessions = new HashMap<>();
    private final Set<UUID> strikes = new HashSet<>();
    private final Map<UUID, Integer> layClicks = new HashMap<>();
    private final Map<UUID, Integer> takeClicks = new HashMap<>();
    private final Map<UUID, Integer> bellClicks = new HashMap<>();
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
        // Keeps the configured order, which Map.copyOf would not.
        rites = Collections.unmodifiableMap(new LinkedHashMap<>(loaded));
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
                use(event);
                return;
            }
            for (Point point : Point.values()) {
                if (block.equals(point.from(entry.getKey(), session.rite().altar().radius()))) {
                    use(event);
                    if (mainHand) {
                        session.onPedestal(event.getPlayer(), point);
                    }
                    return;
                }
            }
        }
        if (mainHand && onCentre(event.getPlayer(), block)) {
            use(event);
        } else if (event.getItem() != null && isWaitingPedestal(block)) {
            // Otherwise the gift would be placed on the pedestal like any other block.
            use(event);
            whisper(event.getPlayer(), "The ritual has not begun.");
        }
    }

    /** Whether this is a pedestal of a complete altar that has gear on it, but no rite under way. */
    private boolean isWaitingPedestal(Block block) {
        for (Rite rite : rites.values()) {
            if (!rite.altar().pedestals().contains(block.getType())) {
                continue;
            }
            for (Point point : Point.values()) {
                Block centre = point.from(block, -rite.altar().radius());
                if (centre.getType() == rite.altar().centre() && rite.altar().isComplete(centre) && !relics.gearOn(centre).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Claims a click. Clients assume that using armor swaps it with what they wear, and show that until they
     * are told otherwise, so tell them what they really have.
     */
    private void use(PlayerInteractEvent event) {
        event.setCancelled(true);
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                player.updateInventory();
            }
        });
    }

    /** Lays gear on, or takes it off, an altar at rest. Returns whether the click was used. */
    private boolean onCentre(Player player, Block centre) {
        if (!isCentre(centre.getType())) {
            return false;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        List<ItemDisplay> gear = relics.gearOn(centre);
        // Laying gear empties the hand and taking it fills it, so without this a held button would undo itself.
        // Another piece in hand after laying one is a new click, however quick.
        int now = plugin.getServer().getCurrentTick();
        if (isHeld(takeClicks, player, now) || (held.isEmpty() && isHeld(layClicks, player, now))) {
            return true;
        }
        if (held.isEmpty()) {
            if (gear.isEmpty()) {
                return false;
            }
            takeClicks.put(player.getUniqueId(), now);
            relics.giveBack(gear.getLast(), player);
            centre.getWorld().playSound(centre.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1, 1);
            return true;
        }
        for (Rite rite : rites.values()) {
            if (rite.altar().centre() != centre.getType() || !rite.enchantment().canEnchantItem(held) || held.getAmount() != 1) {
                continue;
            }
            String problem = rite.altar().findProblem(centre);
            if (problem != null) {
                whisper(player, problem);
                if (!rite.altar().isBegun(centre)) {
                    // Most likely just a lodestone, so let the click do what it normally would.
                    continue;
                }
            } else if (held.getEnchantmentLevel(rite.enchantment()) >= rite.enchantment().getMaxLevel()) {
                whisper(player, "This piece is already at its full strength.");
            } else if (!gear.isEmpty()) {
                whisper(player, "The altar takes one piece at a time.");
            } else {
                layClicks.put(player.getUniqueId(), now);
                relics.layGear(centre, held.clone(), gear.size());
                player.getInventory().setItemInMainHand(null);
                if (!isReady(rite, centre)) {
                    whisper(player, NOT_READY);
                }
                centre.getWorld().playSound(centre.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1, 0.7f);
            }
            return true;
        }
        if (held.getType().getEquipmentSlot().isArmor() && rites.values().stream().anyMatch(rite -> rite.altar().isComplete(centre))) {
            whisper(player, "This altar has no use for that.");
            return true;
        }
        return false;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        layClicks.remove(event.getPlayer().getUniqueId());
        takeClicks.remove(event.getPlayer().getUniqueId());
        bellClicks.remove(event.getPlayer().getUniqueId());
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
        // A held button rings again and again, and a second ring would break the rite the first one opened.
        int now = plugin.getServer().getCurrentTick();
        if (isHeld(bellClicks, player, now)) {
            return;
        }
        bellClicks.put(player.getUniqueId(), now);
        List<Block> centres = findCentres(event.getBlock());
        for (Block centre : centres) {
            RiteSession session = sessions.get(centre);
            if (session != null && !session.isOver()) {
                if (player.equals(session.caller())) {
                    session.onBell();
                }
                return;
            }
        }
        for (Rite rite : rites.values()) {
            if (RiteBook.isHeldBy(player, rite.id(), rite.name())) {
                begin(rite, player, centres.stream().filter(centre -> centre.getType() == rite.altar().centre()).toList());
                return;
            }
        }
        for (Block centre : centres) {
            List<ItemDisplay> gear = relics.gearOn(centre);
            if (!gear.isEmpty() && rites.values().stream().anyMatch(rite -> rite.altar().isComplete(centre) && accepts(rite, gear.getFirst().getItemStack()))) {
                whisper(player, NO_BOOK);
                return;
            }
        }
    }

    /** Every block in reach of this bell that could be the centre of an altar. */
    private List<Block> findCentres(Block bell) {
        List<Block> centres = new ArrayList<>();
        int reach = AltarShape.BELL_REACH;
        for (int x = -reach; x <= reach; x++) {
            for (int y = -reach; y <= 1; y++) {
                for (int z = -reach; z <= reach; z++) {
                    if (isCentre(bell.getRelative(x, y, z).getType())) {
                        centres.add(bell.getRelative(x, y, z));
                    }
                }
            }
        }
        return centres;
    }

    /** Begins a rite for someone who holds its book, or tells them everything that is missing. */
    private void begin(Rite rite, Player caller, List<Block> centres) {
        String heart = RiteBook.name(rite.altar().centre());
        if (centres.isEmpty()) {
            Checklist.tell(caller, rite.name(), List.of("No " + heart + " within " + AltarShape.BELL_REACH + " blocks of the Bell."));
            return;
        }
        // Of several, the one that is in use.
        Block centre = centres.stream().filter(block -> !relics.gearOn(block).isEmpty()).findFirst().orElse(centres.getFirst());
        List<ItemDisplay> gear = relics.gearOn(centre);
        List<String> problems = new ArrayList<>(rite.altar().findProblems(centre));
        if (gear.isEmpty()) {
            problems.add("Nothing lies on the " + heart + ". Use the piece on it.");
        } else if (gear.size() > 1) {
            // Altars from before 0.2.0 may still hold several.
            problems.add("The altar takes one piece at a time.");
        } else if (!accepts(rite, gear.getFirst().getItemStack())) {
            problems.add("The piece on the " + heart + " can't gain anything from this rite.");
        }
        Stream.concat(rite.beginConditions().stream(), rite.throughoutConditions().stream())
                .filter(condition -> !condition.isMet(centre, rite.altar()))
                .forEach(condition -> problems.add("Still needed: " + condition.words() + "."));
        if (problems.isEmpty()) {
            open(rite, centre, caller, gear);
        } else {
            Checklist.tell(caller, rite.name(), problems);
        }
    }

    private static boolean accepts(Rite rite, ItemStack item) {
        return rite.enchantment().canEnchantItem(item)
                && item.getEnchantmentLevel(rite.enchantment()) < rite.enchantment().getMaxLevel();
    }

    /** Whether the world around a complete altar allows the rite to begin. */
    private static boolean isReady(Rite rite, Block centre) {
        return Stream.concat(rite.beginConditions().stream(), rite.throughoutConditions().stream())
                .allMatch(condition -> condition.isMet(centre, rite.altar()));
    }

    private void open(Rite rite, Block centre, Player caller, List<ItemDisplay> gear) {
        Map<Point, Bearer> bearers = findBearers(rite, centre, caller);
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

    /** Whether this click is only a repeat of the last one, from a button that is still down. */
    private static boolean isHeld(Map<UUID, Integer> clicks, Player player, int now) {
        Integer last = clicks.get(player.getUniqueId());
        if (last == null || now - last >= HELD_CLICK_TICKS) {
            return false;
        }
        clicks.put(player.getUniqueId(), now);
        return true;
    }

    void whisper(Player player, String message) {
        player.sendActionBar(Component.text(message, NamedTextColor.GRAY, TextDecoration.ITALIC));
    }
}
