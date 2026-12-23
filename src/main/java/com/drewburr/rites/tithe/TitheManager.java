package com.drewburr.rites.tithe;

import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.Checklist;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Relics;
import com.drewburr.rites.rite.RiteBook;
import com.drewburr.rites.rite.RiteManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BellRingEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.projectiles.ProjectileSource;

/** Finds diamond altars, opens the tithe on them, and decides who may do what while it lasts. */
public final class TitheManager implements Listener {
    /** How long monsters hunt whoever broke the rite. */
    private static final int REVENGE_TICKS = 1200;
    private static final int NO_SPAWN_MARGIN = 10;
    private static final int HELD_CLICK_TICKS = 8;

    private record Revenge(UUID target, int until) {}

    private record Click(Block block, int tick) {}

    /** Where a cauldron belongs. */
    private record Place(Block centre, Tithe.Size size, Point point) {}

    private final JavaPlugin plugin;
    private final Fates fates;
    private final Relics relics;
    private final NamespacedKey cutKey;
    private final NamespacedKey downKey;
    private final NamespacedKey damageKey;
    private final Map<Block, TitheSession> sessions = new HashMap<>();
    private final Map<Mob, Revenge> avengers = new HashMap<>();
    private final Map<UUID, Integer> bellClicks = new HashMap<>();
    private final Map<UUID, Click> giftClicks = new HashMap<>();
    private Tithe tithe;

    public TitheManager(JavaPlugin plugin, Fates fates, Relics relics) {
        this.plugin = plugin;
        this.fates = fates;
        this.relics = relics;
        relics.keepGiftsWhere(block -> tithe != null && DiamondAltar.isCauldron(block));
        this.cutKey = new NamespacedKey(plugin, "tithe_cut");
        this.damageKey = new NamespacedKey(plugin, "tithe_damage");
        this.downKey = new NamespacedKey(plugin, "tithe_down");
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, TitheSession.PERIOD);
    }

    /** Null if it is switched off. */
    public Tithe tithe() {
        return tithe;
    }

    public void setTithe(Tithe loaded) {
        tithe = loaded;
    }

    public void cancelAll() {
        sessions.values().forEach(TitheSession::cancel);
        sessions.clear();
        avengers.keySet().forEach(Entity::remove);
        avengers.clear();
    }

    NamespacedKey damageKey() {
        return damageKey;
    }

    NamespacedKey cutKey() {
        return cutKey;
    }

    NamespacedKey downKey() {
        return downKey;
    }

    public Fates fates() {
        return fates;
    }

    void whisper(Player player, String message) {
        player.sendActionBar(Component.text(message, NamedTextColor.GRAY, TextDecoration.ITALIC));
    }

    /** Sets what is left of a broken rite on whoever broke it. */
    void avenge(List<Mob> monsters, Player target) {
        int until = plugin.getServer().getCurrentTick() + REVENGE_TICKS;
        for (Mob monster : monsters) {
            avengers.put(monster, new Revenge(target.getUniqueId(), until));
            monster.setTarget(target);
        }
    }

    private void tick() {
        for (TitheSession session : List.copyOf(sessions.values())) {
            session.tick();
        }
        sessions.values().removeIf(TitheSession::isOver);
        int now = plugin.getServer().getCurrentTick();
        avengers.entrySet().removeIf(entry -> {
            Mob monster = entry.getKey();
            Player target = plugin.getServer().getPlayer(entry.getValue().target());
            boolean isDone = !monster.isValid() || now > entry.getValue().until() || target == null || target.isDead()
                    || !target.getWorld().equals(monster.getWorld());
            if (isDone) {
                monster.remove();
            } else if (!target.equals(monster.getTarget())) {
                monster.setTarget(target);
            }
            return isDone;
        });
    }

    // Finding out who and where

    private List<TitheSession> active() {
        return sessions.values().stream().filter(session -> !session.isOver()).toList();
    }

    private TitheSession sessionOf(Player player) {
        return active().stream().filter(session -> session.giver(player) != null).findFirst().orElse(null);
    }

    private TitheSession sessionOf(Entity monster) {
        return active().stream().filter(session -> session.isMonster(monster)).findFirst().orElse(null);
    }

    private TitheSession sessionAt(Block block) {
        return active().stream().filter(session -> DiamondAltar.covers(session.centre(), session.radius(), block)).findFirst().orElse(null);
    }

    /** The player behind an attack, through arrows, explosives, potions and pets. */
    private static Player culprit(Entity entity) {
        return switch (entity) {
            case null -> null;
            case Player player -> player;
            case Projectile projectile -> culprit(projectile.getShooter());
            case TNTPrimed tnt -> culprit(tnt.getSource());
            case AreaEffectCloud cloud -> culprit(cloud.getSource());
            case Tameable pet -> pet.getOwner() instanceof Player owner ? owner : null;
            default -> null;
        };
    }

    private static Player culprit(ProjectileSource source) {
        return source instanceof Entity entity ? culprit(entity) : null;
    }

    /** The creature behind an attack, through its arrows. */
    private static Entity attacker(Entity damager) {
        return damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : damager;
    }

    // Beginning

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBell(BellRingEvent event) {
        if (tithe == null || !(event.getEntity() instanceof Player player)) {
            return;
        }
        // A held button rings again and again.
        int now = plugin.getServer().getCurrentTick();
        Integer last = bellClicks.put(player.getUniqueId(), now);
        if (last != null && now - last < HELD_CLICK_TICKS) {
            return;
        }
        List<Block> centres = findCentres(event.getBlock());
        for (Block centre : centres) {
            TitheSession session = sessions.get(centre);
            if (session != null && !session.isOver()) {
                Giver giver = session.giver(player);
                if (giver == null) {
                    session.interfere(player);
                } else if (giver.isStanding()) {
                    session.onBell(giver);
                }
                return;
            }
        }
        if (RiteBook.isHeldBy(player, Tithe.ID, tithe.name())) {
            if (centres.isEmpty()) {
                Checklist.tell(player, tithe.name(), List.of("No " + RiteBook.name(tithe.altar().centre()) + " within " + AltarShape.BELL_REACH + " blocks of the Bell."));
            } else {
                begin(player, centres.getFirst());
            }
        } else if (centres.stream().anyMatch(centre -> tithe.sizes().stream().anyMatch(size -> tithe.altar().findProblem(centre, size.radius()) == null))) {
            whisper(player, RiteManager.NO_BOOK);
        }
    }

    private List<Block> findCentres(Block bell) {
        List<Block> centres = new ArrayList<>();
        int reach = AltarShape.BELL_REACH;
        for (int x = -reach; x <= reach; x++) {
            for (int y = -reach; y <= 1; y++) {
                for (int z = -reach; z <= reach; z++) {
                    if (bell.getRelative(x, y, z).getType() == tithe.altar().centre()) {
                        centres.add(bell.getRelative(x, y, z));
                    }
                }
            }
        }
        return centres;
    }

    /** Begins the tithe for someone who holds its book, or tells them everything that is missing. */
    private void begin(Player caller, Block centre) {
        Tithe.Size size = findSize(centre);
        if (size == null) {
            String misplaced = findMisplaced(centre);
            Checklist.tell(caller, tithe.name(), List.of(misplaced != null ? misplaced
                    : "No Cauldrons around the " + RiteBook.name(tithe.altar().centre()) + ". They belong " + distances() + " blocks from it."));
            return;
        }
        List<Player> inside = centre.getWorld().getPlayers().stream()
                .filter(player -> !player.isDead() && player.getGameMode() != GameMode.SPECTATOR
                        && DiamondAltar.beyond(centre, size.radius(), player.getLocation()) <= 0).toList();
        List<String> problems = new ArrayList<>(tithe.altar().findProblems(centre, size.radius()));
        problems.addAll(findMissingGifts(centre, size));
        if (!inside.contains(caller)) {
            problems.add("Step inside first.");
        }
        for (Player player : inside) {
            String refusal = refusal(player, player.equals(caller));
            if (refusal != null) {
                problems.add(refusal);
                if (!player.equals(caller)) {
                    whisper(player, refusal);
                }
            }
        }
        if (inside.size() > size.people()) {
            problems.add("There is only room for " + size.people() + ".");
        }
        if (!inside.isEmpty() && inside.stream().allMatch(player -> fates.hearts(player.getUniqueId()) >= size.hearts())) {
            problems.add("This circle has nothing left to give you.");
        }
        if (centre.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
            problems.add("Still needed: a world that is not peaceful.");
        }
        tithe.conditions().stream().filter(condition -> !condition.isMet(centre, tithe.shape(size)))
                .forEach(condition -> problems.add("Still needed: " + condition.words() + "."));
        if (!problems.isEmpty()) {
            Checklist.tell(caller, tithe.name(), problems);
            return;
        }
        // Nothing is lost until here, where everything needed to begin is known to be right.
        TitheSession session = new TitheSession(this, tithe, size, centre, inside, takeGifts(centre, size));
        sessions.put(centre, session);
        session.open();
    }

    /** The largest complete altar around this block, or else the one with the most cauldrons. Null if there is not even one. */
    private Tithe.Size findSize(Block centre) {
        Tithe.Size best = null;
        int most = 0;
        for (Tithe.Size size : tithe.sizes()) {
            int count = tithe.altar().findProblem(centre, size.radius()) == null ? Integer.MAX_VALUE : tithe.altar().countCauldrons(centre, size.radius());
            if (count > 0 && (count > most || (count == most && size.radius() > best.radius()))) {
                best = size;
                most = count;
            }
        }
        return best;
    }

    /** "7, 10, 13 or 16" */
    private String distances() {
        List<String> sizes = tithe.sizes().stream().map(size -> String.valueOf(size.radius())).toList();
        return sizes.size() == 1 ? sizes.getFirst() : String.join(", ", sizes.subList(0, sizes.size() - 1)) + " or " + sizes.getLast();
    }

    /** Notices cauldrons at a distance that is none of the sizes. */
    private String findMisplaced(Block centre) {
        int furthest = tithe.sizes().stream().mapToInt(Tithe.Size::radius).max().orElse(0) + 2;
        for (int distance = 2; distance <= furthest; distance++) {
            for (Point point : Point.values()) {
                if (DiamondAltar.isCauldron(point.from(centre, distance))) {
                    return "The " + point.label() + " cauldron is " + distance + " blocks from the centre. It belongs at " + distances() + ".";
                }
            }
        }
        return null;
    }

    // Gifts, before the bell

    /** The altar this cauldron is part of, the largest if it could be several, or null. */
    private Place findPlace(Block cauldron) {
        if (tithe == null || !DiamondAltar.isCauldron(cauldron)) {
            return null;
        }
        Place place = null;
        for (Tithe.Size size : tithe.sizes()) {
            for (Point point : Point.values()) {
                Block centre = point.from(cauldron, -size.radius());
                if (centre.getType() == tithe.altar().centre() && (place == null || size.radius() > place.size().radius())) {
                    place = new Place(centre, size, point);
                }
            }
        }
        return place;
    }

    private boolean isOffering(ItemStack item) {
        return tithe.offerings().values().stream().anyMatch(offering -> offering.item() == item.getType());
    }

    /** Lays a gift on a cauldron at rest, or takes it back. Returns whether the click was used. */
    private boolean onRestingCauldron(Player player, Block cauldron, boolean mainHand) {
        Place place = findPlace(cauldron);
        if (place == null) {
            return false;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        ItemDisplay gift = relics.giftOn(cauldron);
        // Laying a gift can empty the hand, so without this a held button would take it straight back.
        int now = plugin.getServer().getCurrentTick();
        Click last = giftClicks.get(player.getUniqueId());
        if (last != null && last.block().equals(cauldron) && now - last.tick() < HELD_CLICK_TICKS) {
            giftClicks.put(player.getUniqueId(), new Click(cauldron, now));
            return true;
        }
        if (!mainHand) {
            // Whatever is in the other hand would be placed instead.
            return gift != null || isOffering(held);
        }
        if (gift != null) {
            if (!held.isEmpty()) {
                whisper(player, "The " + place.point().label() + " has its gift.");
                return true;
            }
            relics.giveBack(gift, player);
            cauldron.getWorld().playSound(cauldron.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1, 0.8f);
        } else if (held.isEmpty() || !isOffering(held)) {
            // Just a cauldron, as far as this item is concerned.
            return false;
        } else {
            Tithe.Offering wanted = tithe.offerings().get(place.point());
            int amount = wanted.amounts().get(place.size().index());
            String problem = tithe.altar().findProblem(place.centre(), place.size().radius());
            if (problem != null) {
                whisper(player, problem);
                return true;
            }
            if (held.getType() != wanted.item()) {
                whisper(player, "That gift belongs elsewhere.");
                return true;
            }
            if (held.getAmount() < amount) {
                whisper(player, "It is not enough. The " + place.point().label() + " wants " + amount + ".");
                return true;
            }
            relics.layGift(cauldron, held.asQuantity(amount));
            player.getInventory().setItemInMainHand(held.getAmount() == amount ? null : held.asQuantity(held.getAmount() - amount));
            cauldron.getWorld().playSound(cauldron.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 0.8f);
            if (findMissingGifts(place.centre(), place.size()).isEmpty()) {
                whisper(player, "All is given. Ring the bell, holding the book.");
            }
        }
        giftClicks.put(player.getUniqueId(), new Click(cauldron, now));
        return true;
    }

    /** Says which gifts are missing. */
    private List<String> findMissingGifts(Block centre, Tithe.Size size) {
        List<String> missing = new ArrayList<>();
        for (Point point : Point.values()) {
            Tithe.Offering wanted = tithe.offerings().get(point);
            int amount = wanted.amounts().get(size.index());
            ItemDisplay gift = relics.giftOn(point.from(centre, size.radius()));
            if (gift == null) {
                missing.add("The " + point.label() + " Cauldron waits for " + amount + " " + RiteBook.name(wanted.item()) + ".");
            } else if (gift.getItemStack().getType() != wanted.item() || gift.getItemStack().getAmount() != amount) {
                // Laid before the settings changed, perhaps.
                missing.add("The " + point.label() + " gift is wrong. Take it back.");
            }
        }
        return missing;
    }

    /** Takes the gifts off the altar for good. */
    private List<ItemStack> takeGifts(Block centre, Tithe.Size size) {
        List<ItemStack> gifts = new ArrayList<>();
        for (Point point : Point.values()) {
            ItemDisplay gift = relics.giftOn(point.from(centre, size.radius()));
            gifts.add(gift.getItemStack());
            relics.remove(gift);
        }
        return gifts;
    }

    private String refusal(Player player, boolean isCaller) {
        String who = isCaller ? "" : player.getName() + ": ";
        if (player.getGameMode() == GameMode.CREATIVE) {
            return who + "There is no blood to give in creative mode.";
        }
        if (TitheSession.isArmored(player)) {
            return who + "Take off your armor and put away your shield.";
        }
        return sessionOf(player) == null ? null : who + "One rite at a time.";
    }

    // Acting on the altar

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        TitheSession own = sessionOf(player);
        if (own != null && own.giver(player).down) {
            event.setCancelled(true);
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.useInteractedBlock() == Event.Result.DENY
                || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        for (TitheSession session : active()) {
            Point point = session.pointAt(block);
            if (point == null && !block.equals(session.centre())) {
                continue;
            }
            event.setCancelled(true);
            Giver giver = session.giver(player);
            if (giver == null) {
                session.interfere(player);
            } else if (point != null && event.getHand() == EquipmentSlot.HAND) {
                session.onCauldron(giver, point);
            }
            return;
        }
        if (onRestingCauldron(player, block, event.getHand() == EquipmentSlot.HAND)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Player other)) {
            return;
        }
        TitheSession session = sessionOf(other);
        if (session == null || !session.giver(other).down) {
            return;
        }
        event.setCancelled(true);
        Giver helper = session.giver(event.getPlayer());
        if (helper == null) {
            session.interfere(event.getPlayer());
        } else if (event.getHand() == EquipmentSlot.HAND) {
            session.raise(helper, session.giver(other));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEmpty(PlayerBucketEmptyEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFill(PlayerBucketFillEvent event) {
        guard(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlaceEntity(EntityPlaceEvent event) {
        if (event.getPlayer() != null) {
            guard(event.getPlayer(), event.getBlock(), event);
        }
    }

    /** Nothing in the circle changes while a rite lasts. Those in it can't change it, and others break the rite by trying. */
    private void guard(Player player, Block block, Cancellable event) {
        TitheSession session = sessionAt(block);
        if (session != null) {
            event.setCancelled(true);
            if (session.giver(player) == null) {
                session.interfere(player);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> sessionAt(block) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> sessionAt(block) != null);
    }

    /** The night brings enough of its own. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL && active().stream().anyMatch(session ->
                DiamondAltar.beyond(session.centre(), session.radius(), event.getLocation()) <= NO_SPAWN_MARGIN)) {
            event.setCancelled(true);
        }
    }

    // Fighting

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity damager = event instanceof EntityDamageByEntityEvent by ? by.getDamager() : null;
        TitheSession hunt = sessionOf(event.getEntity());
        if (hunt != null) {
            onMonsterHurt(hunt, event, damager);
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        TitheSession session = sessionOf(victim);
        if (session == null) {
            spareOutsider(event, victim, damager);
            return;
        }
        Giver giver = session.giver(victim);
        Player culprit = culprit(damager);
        if (culprit != null && session.giver(culprit) == null) {
            event.setCancelled(true);
            session.interfere(culprit);
        } else if (giver.down || culprit != null) {
            event.setCancelled(true);
        } else if (event.getFinalDamage() >= victim.getHealth() - 0.01 && event.getCause() != DamageCause.KILL && event.getCause() != DamageCause.VOID) {
            event.setCancelled(true);
            session.strikeDown(giver, damager == null ? null : attacker(damager), event.getFinalDamage());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        TitheSession session = event.getEntity().getShooter() instanceof Mob shooter ? sessionOf(shooter) : null;
        if (session == null) {
            return;
        }
        session.onShot(event.getEntity());
        if (event.getEntity() instanceof AbstractArrow arrow) {
            // An arrow's own number is not what it deals. From a skeleton that is about 4.
            arrow.setDamage(arrow.getDamage() * session.strength(4));
        }
    }

    private void onMonsterHurt(TitheSession session, EntityDamageEvent event, Entity damager) {
        Player culprit = culprit(damager);
        if (culprit == null) {
            boolean isAllowed = damager == null && (event.getCause() == DamageCause.FIRE_TICK
                    || event.getCause() == DamageCause.KILL || event.getCause() == DamageCause.VOID);
            event.setCancelled(!isAllowed);
            return;
        }
        Giver giver = session.giver(culprit);
        if (giver == null) {
            event.setCancelled(true);
            session.interfere(culprit);
        } else if (giver.down || damager instanceof Tameable) {
            event.setCancelled(true);
        } else if (damager != culprit || isOtherWeapon(culprit.getInventory().getItemInMainHand().getType())) {
            event.setCancelled(true);
            session.forbidden(giver);
        } else if (!TitheSession.isBlade(culprit.getInventory().getItemInMainHand().getType())) {
            event.setCancelled(true);
            session.whisper(culprit, "Only a sword or an axe will do.");
        }
    }

    private static boolean isOtherWeapon(Material material) {
        String name = material.getKey().getKey();
        return material == Material.MACE || material == Material.TRIDENT || material == Material.BOW || material == Material.CROSSBOW
                || name.endsWith("_spear");
    }

    /** The monsters have no quarrel with anyone outside the rite, until someone breaks it. */
    private void spareOutsider(EntityDamageEvent event, Player victim, Entity damager) {
        if (damager == null) {
            return;
        }
        Entity attacker = attacker(damager);
        Revenge revenge = attacker instanceof Mob mob ? avengers.get(mob) : null;
        if (sessionOf(attacker) != null || (revenge != null && !revenge.target().equals(victim.getUniqueId()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        Entity target = event.getTarget();
        if (target == null) {
            return;
        }
        TitheSession session = sessionOf(event.getEntity());
        if (session != null) {
            if (!(target instanceof Player player) || session.giver(player) == null || !session.giver(player).isStanding()) {
                event.setCancelled(true);
            }
            return;
        }
        Revenge revenge = event.getEntity() instanceof Mob mob ? avengers.get(mob) : null;
        if (revenge != null) {
            event.setCancelled(!target.getUniqueId().equals(revenge.target()));
        } else if (target instanceof Player player && sessionOf(player) != null && sessionOf(player).giver(player).down) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (sessionOf(event.getEntity()) != null || (event.getEntity() instanceof Mob mob && avengers.containsKey(mob))) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent event) {
        if (event.getEntity() instanceof Player player && sessionOf(player) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        List<Entity> affected = new ArrayList<>(event.getAffectedEntities());
        onPotion(culprit(event.getEntity()), affected, event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCloud(AreaEffectCloudApplyEvent event) {
        onPotion(culprit(event.getEntity()), new ArrayList<>(event.getAffectedEntities()), event);
    }

    private void onPotion(Player culprit, List<Entity> affected, Cancellable event) {
        for (Entity entity : affected) {
            TitheSession session = entity instanceof Player player ? sessionOf(player) : sessionOf(entity);
            if (session == null) {
                continue;
            }
            event.setCancelled(true);
            Giver giver = culprit == null ? null : session.giver(culprit);
            if (giver != null) {
                session.forbidden(giver);
            } else if (culprit != null) {
                session.interfere(culprit);
            }
            return;
        }
    }

    // Coming and going

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        bellClicks.remove(event.getPlayer().getUniqueId());
        giftClicks.remove(event.getPlayer().getUniqueId());
        TitheSession session = sessionOf(event.getPlayer());
        if (session != null) {
            session.onQuit(session.giver(event.getPlayer()));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        TitheSession session = sessionOf(event.getPlayer());
        if (session != null) {
            session.onReturn(event.getPlayer());
        }
    }
}
