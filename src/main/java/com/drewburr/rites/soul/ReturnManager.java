package com.drewburr.rites.soul;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import com.drewburr.rites.enchant.Soulbound;
import com.drewburr.rites.rite.Checklist;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Relics;
import com.drewburr.rites.rite.RiteBook;
import com.drewburr.rites.rite.RiteManager;
import com.drewburr.rites.show.Stage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SculkBloomEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Finds the altars of the return, opens it on them, and keeps souls from doing what only the living can. */
public final class ReturnManager implements Listener {
    private static final int HELD_CLICK_TICKS = 8;
    /** How far from an altar its heart would still feed on a death. */
    private static final double BLOOM_REACH = 16;
    private static final int LIGHTEN_TICKS = 5;

    private record Click(Block block, int tick) {}

    private final JavaPlugin plugin;
    private final Relics relics;
    private final Stage stage;
    private final Map<Block, ReturnSession> sessions = new HashMap<>();
    private final Map<UUID, Click> clicks = new HashMap<>();
    /** Whoever the rite itself is moving at this moment. */
    private final Set<UUID> moving = new HashSet<>();
    private final Map<UUID, String> epitaphs = new HashMap<>();
    /** Whoever died while it was dark around them. */
    private final Set<UUID> dimmed = new HashSet<>();
    private Return rite;

    public ReturnManager(JavaPlugin plugin, Relics relics, Stage stage) {
        this.plugin = plugin;
        this.relics = relics;
        this.stage = stage;
        relics.keepGiftsWhere(block -> rite != null && (block.getType() == rite.altar().centre() || rite.altar().pedestals().contains(block.getType())));
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, ReturnSession.PERIOD);
    }

    /** Null if it is switched off. */
    public Return rite() {
        return rite;
    }

    public void setRite(Return loaded) {
        rite = loaded;
    }

    /** The performance under way at this altar, or null. */
    public ReturnSession session(Block centre) {
        return sessions.get(centre);
    }

    public void cancelAll() {
        sessions.values().forEach(ReturnSession::cancel);
        sessions.clear();
    }

    Stage stage() {
        return stage;
    }

    void whisper(Player player, String message) {
        player.sendActionBar(Component.text(message, NamedTextColor.GRAY, TextDecoration.ITALIC));
    }

    private void tick() {
        List.copyOf(sessions.values()).forEach(ReturnSession::tick);
        sessions.values().removeIf(ReturnSession::isOver);
    }

    void move(Player player, Location place) {
        moving.add(player.getUniqueId());
        player.teleport(place);
        moving.remove(player.getUniqueId());
    }

    /** A real death, where the body is. */
    void kill(Player player, Location home, String epitaph) {
        move(player, home);
        epitaphs.put(player.getUniqueId(), epitaph);
        player.setHealth(0);
        epitaphs.remove(player.getUniqueId());
    }

    /**
     * Makes sure that a player sees normally after the darkness is gone. Some client mods, such as BadOptimizations 3.0.2,
     * miss the end of it and keep the world dark until something else changes the light, which can take all night.
     * They do notice night vision, so switch that on for a moment, or off if they have it.
     */
    void lighten(Player player) {
        if (!plugin.isEnabled() || !player.isOnline()) {
            return;
        }
        if (player.isDead()) {
            dimmed.add(player.getUniqueId());
            return;
        }
        PotionEffect had = player.getPotionEffect(PotionEffectType.NIGHT_VISION);
        if (had == null) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, LIGHTEN_TICKS * 2, 0, true, false, false));
        } else {
            player.removePotionEffect(PotionEffectType.NIGHT_VISION);
        }
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            PotionEffect now = player.getPotionEffect(PotionEffectType.NIGHT_VISION);
            if (had == null && now != null && !now.isInfinite() && now.getDuration() <= LIGHTEN_TICKS * 2) {
                player.removePotionEffect(PotionEffectType.NIGHT_VISION);
            } else if (had != null && now == null && player.isOnline()) {
                player.addPotionEffect(had);
            }
        }, LIGHTEN_TICKS);
    }

    @EventHandler
    public void onRespawn(PlayerPostRespawnEvent event) {
        if (dimmed.remove(event.getPlayer().getUniqueId())) {
            lighten(event.getPlayer());
        }
    }

    private ReturnSession soul(Entity entity) {
        if (!(entity instanceof Player player)) {
            return null;
        }
        return sessions.values().stream().filter(session -> session.isSoul() && session.caller().equals(player)).findFirst().orElse(null);
    }

    // At the altar

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (soul(player) != null) {
            event.setCancelled(true);
            return;
        }
        Block block = event.getClickedBlock();
        if (rite == null || block == null || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.useInteractedBlock() == Event.Result.DENY
                || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        if (sessions.values().stream().anyMatch(session -> session.covers(block))) {
            event.setCancelled(true);
            return;
        }
        boolean mainHand = event.getHand() == EquipmentSlot.HAND;
        boolean used = block.getType() == rite.altar().centre() ? onCentre(player, block, mainHand)
                : rite.altar().pedestals().contains(block.getType()) && onPoint(player, block, mainHand);
        if (used) {
            event.setCancelled(true);
            // Clients assume that using armor swaps it with what they wear.
            plugin.getServer().getScheduler().runTask(plugin, player::updateInventory);
        }
    }

    /** Lays the piece on the centre, takes it back, or begins. Returns whether the click was used. */
    private boolean onCentre(Player player, Block centre, boolean mainHand) {
        ItemStack held = player.getInventory().getItemInMainHand();
        ItemDisplay piece = relics.giftOn(centre);
        boolean isBook = RiteBook.isBook(held) || RiteBook.isAbout(held, Return.ID, rite.name());
        boolean fits = !held.isEmpty() && held.getAmount() == 1 && Soulbound.get().canEnchantItem(held);
        if (!isBook && !fits && piece == null) {
            return false;
        }
        if (!mainHand || isHeld(player, centre)) {
            return true;
        }
        if (isBook) {
            if (RiteBook.isAbout(held, Return.ID, rite.name())) {
                begin(player, centre);
            } else {
                whisper(player, RiteManager.OTHER_BOOK);
            }
        } else if (piece != null) {
            if (held.isEmpty()) {
                relics.giveBack(piece, player);
                centre.getWorld().playSound(centre.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1, 1);
            } else {
                whisper(player, "The altar takes one piece at a time.");
            }
        } else {
            String problem = rite.altar().findProblem(centre);
            if (problem != null) {
                whisper(player, problem);
                return rite.altar().isBegun(centre);
            }
            if (Soulbound.isBoundTo(held, player.getUniqueId())) {
                whisper(player, "This piece already knows you.");
                return true;
            }
            relics.layGift(centre, held.clone());
            player.getInventory().setItemInMainHand(null);
            centre.getWorld().playSound(centre.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1, 0.7f);
            whisper(player, "It waits for its book.");
        }
        return true;
    }

    /** Lays an offering on a point of the altar, or takes it back. Returns whether the click was used. */
    private boolean onPoint(Player player, Block block, boolean mainHand) {
        Block centre = null;
        Point point = null;
        for (Point candidate : Point.values()) {
            Block from = candidate.from(block, -rite.altar().radius());
            if (from.getType() == rite.altar().centre()) {
                centre = from;
                point = candidate;
            }
        }
        if (centre == null) {
            return false;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        ItemDisplay lying = relics.giftOn(block);
        boolean isGift = !held.isEmpty() && rite.offerings().values().stream().anyMatch(gift -> gift.item() == held.getType());
        if (lying == null && !isGift) {
            return false;
        }
        if (!mainHand || isHeld(player, block)) {
            return true;
        }
        if (lying != null) {
            if (held.isEmpty()) {
                relics.giveBack(lying, player);
                block.getWorld().playSound(block.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1, 0.8f);
            } else {
                whisper(player, "The " + point.label() + " has its gift.");
            }
            return true;
        }
        Return.Gift wanted = rite.offerings().get(point);
        String problem = rite.altar().findProblem(centre);
        if (problem != null) {
            whisper(player, problem);
        } else if (held.getType() != wanted.item()) {
            whisper(player, "That gift belongs elsewhere.");
        } else if (held.getAmount() < wanted.amount()) {
            whisper(player, "It is not enough. The " + point.label() + " wants " + wanted.amount() + ".");
        } else {
            relics.layGift(block, held.asQuantity(wanted.amount()));
            player.getInventory().setItemInMainHand(held.getAmount() == wanted.amount() ? null : held.asQuantity(held.getAmount() - wanted.amount()));
            block.getWorld().playSound(block.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 0.6f);
        }
        return true;
    }

    /** Whether this click is only a repeat of the last one, from a button that is still down. */
    private boolean isHeld(Player player, Block block) {
        int now = plugin.getServer().getCurrentTick();
        Click last = clicks.put(player.getUniqueId(), new Click(block, now));
        return last != null && last.block().equals(block) && now - last.tick() < HELD_CLICK_TICKS;
    }

    /** Begins for someone who uses the book, or tells them everything that is missing. */
    private void begin(Player player, Block centre) {
        int radius = rite.altar().radius();
        String heart = RiteBook.name(rite.altar().centre());
        List<String> problems = new ArrayList<>(rite.altar().findProblems(centre));
        ItemDisplay piece = relics.giftOn(centre);
        if (piece == null) {
            problems.add("Nothing lies on the " + heart + ". Use the piece on it.");
        } else if (!Soulbound.get().canEnchantItem(piece.getItemStack()) || Soulbound.isBoundTo(piece.getItemStack(), player.getUniqueId())) {
            problems.add("The piece on the " + heart + " can't gain anything from this rite.");
        }
        rite.offerings().forEach((point, wanted) -> {
            ItemDisplay gift = relics.giftOn(point.from(centre, radius));
            if (gift == null) {
                problems.add("The " + point.label() + " waits for " + wanted.amount() + " " + RiteBook.name(wanted.item()) + ".");
            } else if (gift.getItemStack().getType() != wanted.item() || gift.getItemStack().getAmount() != wanted.amount()) {
                problems.add("The " + point.label() + " gift is wrong. Take it back.");
            }
        });
        rite.conditions().stream().filter(condition -> !condition.isMet(centre, rite.altar()))
                .forEach(condition -> problems.add("Still needed: " + condition.words() + "."));
        if (player.getGameMode() == GameMode.CREATIVE) {
            problems.add("Nobody dies in creative mode.");
        }
        if (problems.isEmpty() && Landing.each(centre, rite.distance()) == null) {
            problems.add("There is no ground for a soul in one of the four directions, " + rite.distance() + " blocks away.");
        }
        if (!problems.isEmpty()) {
            Checklist.tell(player, rite.name(), problems);
            return;
        }
        // Nothing is lost until here.
        List<ItemStack> gifts = new ArrayList<>();
        for (Point point : Point.values()) {
            ItemDisplay gift = relics.giftOn(point.from(centre, radius));
            gifts.add(gift.getItemStack());
            relics.remove(gift);
        }
        ReturnSession session = new ReturnSession(this, rite, centre, player, piece, gifts);
        sessions.put(centre, session);
        session.open();
    }

    private void guard(Block block, Cancellable event) {
        if (sessions.values().stream().anyMatch(session -> session.covers(block))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> sessions.values().stream().anyMatch(session -> session.covers(block)));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> sessions.values().stream().anyMatch(session -> session.covers(block)));
    }

    /** The heart of the altar would grow things all over it. */
    @EventHandler(ignoreCancelled = true)
    public void onBloom(SculkBloomEvent event) {
        if (sessions.keySet().stream().anyMatch(centre -> centre.getWorld().equals(event.getBlock().getWorld())
                && centre.getLocation().distance(event.getBlock().getLocation()) <= BLOOM_REACH)) {
            event.setCancelled(true);
        }
    }

    // What a soul can't do

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        guard(event.getBlock(), event);
        bar(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        guard(event.getBlock(), event);
        bar(event.getPlayer(), event);
    }

    private void bar(Entity entity, Cancellable event) {
        if (soul(entity) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        bar(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        bar(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        bar(event.getEntity(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.isGliding()) {
            bar(event.getEntity(), event);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        bar(event.getEntity(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent event) {
        bar(event.getEntity(), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!moving.contains(event.getPlayer().getUniqueId())) {
            bar(event.getPlayer(), event);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() != null) {
            bar(event.getTarget(), event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity damager = event instanceof EntityDamageByEntityEvent by ? by.getDamager() : null;
        Entity attacker = damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : damager;
        if (attacker != null && soul(attacker) != null) {
            event.setCancelled(true);
            return;
        }
        if (isSpirit(event.getEntity())) {
            // Only the living can hurt them.
            event.setCancelled(!(attacker instanceof Player) && event.getCause() != DamageCause.KILL);
            return;
        }
        ReturnSession session = soul(event.getEntity());
        if (session == null || event.getCause() == DamageCause.KILL) {
            return;
        }
        event.setCancelled(true);
        if (event.getCause() == DamageCause.VOID) {
            session.fail(session.caller().getName() + " fell out of the world.", true);
        }
    }

    private boolean isSpirit(Entity entity) {
        return sessions.values().stream().anyMatch(session -> session.isSpirit(entity));
    }

    @EventHandler
    public void onSpiritDeath(EntityDeathEvent event) {
        if (isSpirit(event.getEntity())) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent event) {
        String epitaph = epitaphs.get(event.getEntity().getUniqueId());
        if (epitaph != null) {
            event.deathMessage(Component.text(epitaph));
            return;
        }
        ReturnSession session = soul(event.getEntity());
        if (session != null) {
            session.lost();
        }
    }

    /** Leaving doesn't cheat death. */
    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent event) {
        clicks.remove(event.getPlayer().getUniqueId());
        for (ReturnSession session : List.copyOf(sessions.values())) {
            if (session.caller().equals(event.getPlayer()) && !session.isOver()) {
                session.fail(event.getPlayer().getName() + " could not find the way back.", session.isSoul());
            }
        }
    }
}
