package com.drewburr.rites.tithe;

import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.RiteBook;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** One performance of the tithe, from the opening bell until it is answered or broken. */
public final class TitheSession {
    static final int PERIOD = 2;
    private static final double WARN_DISTANCE = 3;
    private static final double NEARBY = 64;
    /** How far and how long someone knocked over the edge can be outside without having left. */
    private static final double LEAVE_DISTANCE = 4;
    private static final int LEAVE_TICKS = 60;
    /** Seconds an outsider can live inside. */
    private static final int DEADLY = 5;
    private static final int QUIET = 40;

    private enum Act { OFFER, CUT, WAVE, CLOSE }

    private final TitheManager manager;
    private final Tithe tithe;
    private final Tithe.Size size;
    private final Block centre;
    private final UUID caller;
    private final boolean fullMoon;
    private final Map<UUID, Giver> givers = new LinkedHashMap<>();
    private final Map<UUID, Integer> trespassers = new HashMap<>();
    private final Map<Player, Integer> quietUntil = new HashMap<>();
    private final Map<Point, ItemDisplay> offered = new EnumMap<>(Point.class);
    private final List<BlockDisplay> blood = new ArrayList<>();
    private final List<Mob> monsters = new ArrayList<>();
    private final BossBar bar;
    private BlockDisplay glow;

    private Act act = Act.OFFER;
    /** Which cauldron this is about, from 0. */
    private int index;
    private int ticks;
    private int actTicks;
    private boolean over;

    TitheSession(TitheManager manager, Tithe tithe, Tithe.Size size, Block centre, Player caller, List<Player> players) {
        this.manager = manager;
        this.tithe = tithe;
        this.size = size;
        this.centre = centre;
        this.caller = caller.getUniqueId();
        this.fullMoon = centre.getWorld().getMoonPhase() == io.papermc.paper.world.MoonPhase.FULL_MOON;
        players.forEach(player -> givers.put(player.getUniqueId(), new Giver(player, manager.cutKey(), manager.downKey())));
        this.bar = BossBar.bossBar(Component.text(tithe.name(), NamedTextColor.DARK_RED), 1, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
    }

    void open() {
        for (Player player : online()) {
            player.showBossBar(bar);
            say(player, "The circle is closed. Nobody may join, and nobody may leave.", NamedTextColor.GRAY);
        }
        glow(point());
        sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.7f);
    }

    // What the manager needs to know

    Block centre() {
        return centre;
    }

    int radius() {
        return size.radius();
    }

    boolean isOver() {
        return over;
    }

    Giver giver(Player player) {
        return givers.get(player.getUniqueId());
    }

    boolean isMonster(Entity entity) {
        return entity instanceof Mob && monsters.contains(entity);
    }

    /** Whether this block is a cauldron of the altar, and which. */
    Point pointAt(Block block) {
        for (Point point : Point.values()) {
            if (block.equals(cauldron(point))) {
                return point;
            }
        }
        return null;
    }

    private Point point() {
        return Point.values()[index];
    }

    private Block cauldron(Point point) {
        return point.from(centre, size.radius());
    }

    private List<Player> online() {
        return givers.values().stream().filter(giver -> giver.player != null).map(giver -> giver.player).toList();
    }

    private Collection<Giver> standing() {
        return givers.values().stream().filter(Giver::isStanding).toList();
    }

    // What players do

    void onCauldron(Giver giver, Point clicked) {
        ItemStack held = giver.player.getInventory().getItemInMainHand();
        switch (act) {
            case OFFER -> offer(giver, clicked, held);
            case CUT -> {
                if (clicked != point()) {
                    whisper(giver.player, "Not this one.");
                } else if (giver.cuts > index) {
                    whisper(giver.player, "You have given enough here.");
                } else if (!isBlade(held.getType())) {
                    whisper(giver.player, "Only a sword or an axe will do.");
                } else {
                    cut(giver);
                }
            }
            case WAVE -> whisper(giver.player, "They are not dead yet.");
            case CLOSE -> whisper(giver.player, "Ring the bell.");
        }
    }

    private void offer(Giver giver, Point clicked, ItemStack held) {
        if (held.isEmpty()) {
            return;
        }
        boolean isGift = tithe.offerings().values().stream().anyMatch(offering -> offering.item() == held.getType());
        if (!isGift) {
            whisper(giver.player, "That is no gift for this rite.");
            return;
        }
        if (clicked.ordinal() < index && held.getType() == tithe.offerings().get(clicked).item()) {
            // Clients repeat a click while the button is held, so the same gift twice is no mistake.
            return;
        }
        Tithe.Offering offering = tithe.offerings().get(point());
        if (clicked != point() || held.getType() != offering.item()) {
            fail("The gift was wrong.", null);
            return;
        }
        int amount = offering.amounts().get(size.index());
        if (held.getAmount() < amount) {
            whisper(giver.player, "It is not enough. The " + point().label() + " wants " + amount + ".");
            return;
        }
        Location place = cauldron(clicked).getLocation().add(0.5, 1.35, 0.5);
        offered.put(clicked, place.getWorld().spawn(place, ItemDisplay.class, display -> {
            display.setItemStack(held.asQuantity(amount));
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
            display.setPersistent(false);
        }));
        giver.player.getInventory().setItemInMainHand(held.getAmount() == amount ? null : held.asQuantity(held.getAmount() - amount));
        sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f + 0.1f * index);
        index++;
        actTicks = 0;
        if (index == Point.values().length) {
            index = 0;
            act = Act.CUT;
            offered.values().forEach(Entity::remove);
            offered.clear();
        }
        glow(point());
        hintAll();
    }

    static boolean isBlade(Material material) {
        return Tag.ITEMS_SWORDS.isTagged(material) || Tag.ITEMS_AXES.isTagged(material);
    }

    private void cut(Giver giver) {
        Player player = giver.player;
        World world = player.getWorld();
        world.spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 25, 0.25, 0.4, 0.25, new Particle.DustOptions(Color.RED, 1.2f));
        world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH, 1, 0.8f);
        player.playHurtAnimation(0);
        if (giver.cut(index + 1, tithe.cut(), tithe.leastCut())) {
            whisper(player, "Your blood is taken.");
        } else {
            down(giver);
        }
        checkCuts();
    }

    /** The wave comes once everyone who can has made the cut. */
    private void checkCuts() {
        if (over || act != Act.CUT || standing().stream().anyMatch(giver -> giver.cuts <= index)) {
            return;
        }
        act = Act.WAVE;
        actTicks = 0;
        glow(null);
        fill(cauldron(point()));
        sound(Sound.ENTITY_WITHER_SPAWN, 1.4f);
        for (Map.Entry<EntityType, Integer> entry : size.waves().get(index).entrySet()) {
            for (int i = 0; i < entry.getValue(); i++) {
                summon(entry.getKey(), false);
            }
        }
        if (index == Point.values().length - 1 && size.leader() != null) {
            summon(size.leader(), true);
        }
        hintAll();
    }

    private void summon(EntityType type, boolean leader) {
        Location place = spawnPlace();
        Class<? extends Entity> kind = type.getEntityClass();
        if (kind == null) {
            return;
        }
        Entity entity = centre.getWorld().spawn(place, kind, spawned -> arm(spawned, leader));
        // Another plugin may not allow monsters here.
        if (entity instanceof Mob mob && mob.isValid()) {
            monsters.add(mob);
            place.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, place.clone().add(0, 1, 0), 15, 0.3, 0.6, 0.3, 0.02);
        }
    }

    private void arm(Entity entity, boolean leader) {
        if (!(entity instanceof Mob mob)) {
            return;
        }
        mob.setPersistent(false);
        mob.setPersistenceRequired(true);
        mob.setCanPickupItems(false);
        if (mob instanceof Ageable ageable) {
            ageable.setAdult();
        }
        if (mob instanceof Zombie zombie) {
            zombie.setShouldBurnInDay(false);
        } else if (mob instanceof AbstractSkeleton skeleton) {
            skeleton.setShouldBurnInDay(false);
        }
        if (mob.isInsideVehicle()) {
            mob.leaveVehicle();
        }
        // The game may hand out armor and weapons by chance, which would make some waves much worse than others.
        EntityEquipment equipment = mob.getEquipment();
        equipment.setArmorContents(null);
        if (mob instanceof Zombie) {
            equipment.setItemInMainHand(null);
        } else if (mob.getType() == EntityType.WITHER_SKELETON) {
            equipment.setItemInMainHand(new ItemStack(Material.STONE_SWORD));
        } else if (mob instanceof AbstractSkeleton) {
            equipment.setItemInMainHand(new ItemStack(Material.BOW));
        }
        AttributeInstance health = mob.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(health.getBaseValue() * (leader ? 3 : 1) * (fullMoon ? tithe.fullMoon().health() : 1));
            mob.setHealth(health.getValue());
        }
        if (leader) {
            AttributeInstance scale = mob.getAttribute(Attribute.SCALE);
            if (scale != null) {
                scale.setBaseValue(1.3);
            }
            mob.customName(Component.text("The Collector", NamedTextColor.DARK_RED));
            mob.setCustomNameVisible(true);
        }
    }

    /** A free spot on the floor, away from people if there is one. */
    private Location spawnPlace() {
        List<Location> free = new ArrayList<>();
        DiamondAltar.floor(size.radius()).forEach(tile -> {
            Block feet = centre.getRelative(tile.x(), 0, tile.z());
            if (feet.isPassable() && feet.getRelative(0, 1, 0).isPassable()) {
                free.add(feet.getLocation().add(0.5, 0, 0.5));
            }
        });
        if (free.isEmpty()) {
            return centre.getLocation().add(0.5, 1, 0.5);
        }
        List<Location> away = free.stream()
                .filter(place -> online().stream().noneMatch(player -> player.getWorld().equals(place.getWorld())
                        && player.getLocation().distanceSquared(place) < 9)).toList();
        List<Location> choice = away.isEmpty() ? free : away;
        return choice.get(ThreadLocalRandom.current().nextInt(choice.size()));
    }

    void onBell(Giver giver) {
        if (act != Act.CLOSE) {
            whisper(giver.player, "It is not over.");
            return;
        }
        succeed();
    }

    /** Lets someone fall instead of dying. */
    void down(Giver giver) {
        if (over || giver.down) {
            return;
        }
        giver.fall();
        if (giver.player != null) {
            bringBack(giver.player);
            sound(Sound.ENTITY_PLAYER_DEATH, 0.7f);
        }
        for (Mob monster : monsters) {
            if (giver.player != null && giver.player.equals(monster.getTarget())) {
                monster.setTarget(null);
            }
        }
        online().forEach(player -> say(player, player.equals(giver.player) ? "You are down. Someone has to raise you."
                : giver.name + (giver.player == null ? " is gone. Hold on without them." : " is down."), NamedTextColor.RED));
        if (standing().isEmpty()) {
            fail("Nobody is left standing.", null);
        } else {
            checkCuts();
        }
    }

    /** Someone who fell after being knocked over the edge can't walk back, so the circle takes them back itself. */
    private void bringBack(Player player) {
        Location place = player.getLocation();
        double beyond = DiamondAltar.beyond(centre, size.radius(), place);
        if (beyond <= 0 || beyond > LEAVE_DISTANCE) {
            return;
        }
        Location middle = centre.getLocation().add(0.5, 0, 0.5);
        double across = Math.abs(place.getX() - middle.getX()) + Math.abs(place.getZ() - middle.getZ());
        double share = across == 0 ? 0 : Math.min(1, (size.radius() - 0.5) / across);
        place.setX(middle.getX() + (place.getX() - middle.getX()) * share);
        place.setZ(middle.getZ() + (place.getZ() - middle.getZ()) * share);
        place.setY(centre.getY());
        player.teleport(place);
    }

    void raise(Giver helper, Giver fallen) {
        double cost = 2;
        if (!helper.isStanding() || !fallen.down || fallen.player == null) {
            return;
        }
        if (helper.player.getHealth() <= cost) {
            whisper(helper.player, "You have too little left to give.");
            return;
        }
        helper.player.setHealth(helper.player.getHealth() - cost);
        helper.player.playHurtAnimation(0);
        fallen.rise(act == Act.OFFER ? 0 : index + 1, tithe.cut());
        Location heart = fallen.player.getLocation().add(0, 1, 0);
        heart.getWorld().spawnParticle(Particle.HEART, heart, 6, 0.4, 0.4, 0.4);
        sound(Sound.BLOCK_BEACON_POWER_SELECT, 1.2f);
        online().forEach(player -> say(player, helper.name + " raised " + fallen.name + ".", NamedTextColor.GRAY));
    }

    /** Counts as going down, so that one lost connection doesn't cost everyone the rite. */
    void onQuit(Giver giver) {
        giver.release();
        quietUntil.remove(giver.player);
        giver.player = null;
        if (giver.down) {
            return;
        }
        down(giver);
    }

    void onReturn(Player player) {
        Giver giver = giver(player);
        giver.player = player;
        giver.ticksOutside = 0;
        giver.fall();
        player.showBossBar(bar);
        say(player, "You are down. Someone has to raise you.", NamedTextColor.RED);
    }

    /** Someone in the rite fought with something other than a sword or an axe. */
    void forbidden(Giver giver) {
        fail(giver.name + " used a forbidden weapon.", null);
    }

    /** An outsider meddled. */
    void interfere(Player outsider) {
        if (!over) {
            fail(outsider.getName() + " broke the circle.", outsider);
        }
    }

    // Time passing

    void tick() {
        if (over) {
            return;
        }
        ticks += PERIOD;
        actTicks += PERIOD;
        monsters.removeIf(monster -> !monster.isValid());
        String broken = findBreak();
        if (broken != null) {
            fail(broken, null);
            return;
        }
        if (findMissiles()) {
            return;
        }
        if (act == Act.WAVE && monsters.isEmpty()) {
            endWave();
        }
        int limit = limit();
        if (actTicks > limit) {
            fail("The moment has passed.", null);
            return;
        }
        if (ticks % 10 == 0) {
            drawEdge();
        }
        if (ticks % 20 == 0) {
            everySecond();
        }
        if (!over) {
            bar.progress(Math.clamp(1f - (float) actTicks / limit, 0f, 1f));
            bar.name(Component.text(title(), NamedTextColor.DARK_RED));
        }
    }

    private int limit() {
        return 20 * switch (act) {
            case OFFER -> tithe.seconds().offer();
            case CUT -> tithe.seconds().cut();
            case WAVE -> tithe.seconds().wave();
            case CLOSE -> tithe.seconds().close();
        };
    }

    private String title() {
        return switch (act) {
            case OFFER -> tithe.name();
            case CUT -> tithe.name() + ": cut " + (index + 1) + " of 4";
            case WAVE -> tithe.name() + ": wave " + (index + 1) + " of 4, " + monsters.size() + " left";
            case CLOSE -> tithe.name() + ": the bell";
        };
    }

    private void endWave() {
        actTicks = 0;
        if (index == Point.values().length - 1) {
            act = Act.CLOSE;
            sound(Sound.BLOCK_BEACON_ACTIVATE, 0.6f);
        } else {
            index++;
            act = Act.CUT;
            glow(point());
            sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.7f);
        }
        hintAll();
    }

    private String findBreak() {
        for (Giver giver : givers.values()) {
            Player player = giver.player;
            if (player == null) {
                continue;
            }
            if (player.isDead() || (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE)) {
                return giver.name + " has left the circle.";
            }
            double beyond = DiamondAltar.beyond(centre, size.radius(), player.getLocation());
            giver.ticksOutside = beyond > 0 && !giver.down ? giver.ticksOutside + PERIOD : 0;
            if (beyond > LEAVE_DISTANCE || giver.ticksOutside > LEAVE_TICKS) {
                return giver.name + " has left the circle.";
            }
            if (giver.ticksOutside == PERIOD) {
                whisper(player, "Get back inside!");
            }
            if (isArmored(player)) {
                return giver.name + " is hiding behind armor.";
            }
            // Golden apples would be a way around the cuts.
            if (player.getAbsorptionAmount() > 0) {
                player.setAbsorptionAmount(0);
            }
        }
        if (ticks % 20 == 0 && tithe.altar().findProblem(centre, size.radius()) != null) {
            return "The circle is broken.";
        }
        return null;
    }

    static boolean isArmored(Player player) {
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            if (piece != null && !piece.isEmpty()) {
                return true;
            }
        }
        return player.getInventory().getItemInMainHand().getType() == Material.SHIELD
                || player.getInventory().getItemInOffHand().getType() == Material.SHIELD;
    }

    /** Looks for anything an outsider shot or threw in. */
    private boolean findMissiles() {
        double reach = size.radius() + 1;
        for (Entity entity : centre.getWorld().getNearbyEntities(centre.getLocation().toCenterLocation(), reach, 10, reach)) {
            if (entity.getTicksLived() > ticks || DiamondAltar.beyond(centre, size.radius(), entity.getLocation()) > 0) {
                continue;
            }
            Player thrower = switch (entity) {
                case AbstractArrow arrow when arrow.isInBlock() -> null;
                case Projectile projectile -> projectile.getShooter() instanceof Player shooter ? shooter : null;
                case Item item -> item.getThrower() == null ? null : centre.getWorld().getPlayers().stream()
                        .filter(player -> player.getUniqueId().equals(item.getThrower())).findFirst().orElse(null);
                default -> null;
            };
            if (thrower != null && giver(thrower) == null) {
                if (entity instanceof Projectile) {
                    entity.remove();
                }
                interfere(thrower);
                return true;
            }
        }
        return false;
    }

    private void everySecond() {
        for (Giver giver : givers.values()) {
            if (giver.player == null) {
                continue;
            }
            if (giver.down) {
                Location place = giver.player.getLocation().add(0, 0.8, 0);
                place.getWorld().spawnParticle(Particle.DUST, place, 12, 0.3, 0.3, 0.3, new Particle.DustOptions(Color.MAROON, 1.3f));
            }
            hint(giver);
        }
        for (Mob monster : monsters) {
            // The last few glow, so nobody has to go looking for them.
            monster.setGlowing(monsters.size() <= 2);
            if (DiamondAltar.beyond(centre, size.radius(), monster.getLocation()) > LEAVE_DISTANCE) {
                monster.teleport(spawnPlace());
            }
            if (!(monster.getTarget() instanceof Player target) || giver(target) == null || !giver(target).isStanding()) {
                monster.setTarget(closest(monster.getLocation()));
            }
        }
        watchOutsiders();
    }

    private LivingEntity closest(Location place) {
        Player closest = null;
        for (Giver giver : standing()) {
            if (closest == null || giver.player.getLocation().distanceSquared(place) < closest.getLocation().distanceSquared(place)) {
                closest = giver.player;
            }
        }
        return closest;
    }

    private void watchOutsiders() {
        for (Player player : centre.getWorld().getPlayers()) {
            if (giver(player) != null || player.isDead()
                    || (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE)) {
                trespassers.remove(player.getUniqueId());
                continue;
            }
            double beyond = DiamondAltar.beyond(centre, size.radius(), player.getLocation());
            if (beyond > 0) {
                // Stepping out and in again doesn't start it over.
                trespassers.computeIfPresent(player.getUniqueId(), (id, seconds) -> seconds > 1 ? seconds - 1 : null);
                if (beyond <= WARN_DISTANCE) {
                    manager.whisper(player, "Blood is being given here. Come no closer.");
                }
                continue;
            }
            int seconds = trespassers.merge(player.getUniqueId(), 1, Integer::sum);
            manager.whisper(player, "Get out!");
            player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4,
                    new Particle.DustOptions(Color.RED, 2));
            player.playHurtAnimation(0);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT, 1, 0.8f);
            AttributeInstance most = player.getAttribute(Attribute.MAX_HEALTH);
            // A share of their health rather than damage, because armor should not help. It adds up to all of it.
            double share = seconds / (DEADLY * (DEADLY + 1) / 2.0) * (most == null ? 20 : most.getValue());
            player.setHealth(seconds >= DEADLY ? 0 : Math.max(0, player.getHealth() - share));
        }
    }

    /** A red line around the floor that thickens with every cut. */
    private void drawEdge() {
        int given = act == Act.OFFER ? 0 : act == Act.CUT ? index : index + 1;
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(180 + 15 * given, 0, 0), 0.8f + 0.3f * given);
        double reach = size.radius() + 0.5;
        Location middle = centre.getLocation().add(0.5, 0.15, 0.5);
        int points = size.radius() * 3;
        for (int i = 0; i < points; i++) {
            double along = reach * i / points;
            double across = reach - along;
            double[][] sides = {{along, -across}, {across, along}, {-along, across}, {-across, -along}};
            for (double[] side : sides) {
                middle.getWorld().spawnParticle(Particle.DUST, middle.clone().add(side[0], 0, side[1]), 1 + given / 2, 0.05, 0.05 + 0.1 * given, 0.05, dust);
            }
        }
    }

    private void hintAll() {
        quietUntil.clear();
        givers.values().stream().filter(giver -> giver.player != null).forEach(this::hint);
    }

    private void hint(Giver giver) {
        if (ticks < quietUntil.getOrDefault(giver.player, 0)) {
            return;
        }
        String label = point().label();
        manager.whisper(giver.player, giver.down ? "You are down." : switch (act) {
            case OFFER -> "The " + label + " waits for its gift.";
            case CUT -> giver.cuts > index ? "Others have yet to give." : "The " + label + " wants your blood.";
            case WAVE -> "Take their lives.";
            case CLOSE -> "End it as it began.";
        });
    }

    // Endings

    private void succeed() {
        int minutes = minutes();
        Giver first = givers.get(caller);
        int seconds = minutes * 60 / (first.isStanding() ? 1 : 2);
        List<Player> players = online();
        close();
        players.forEach(player -> {
            say(player, "What you gave comes back to you, and it is hungry.", NamedTextColor.DARK_RED);
            if (!first.isStanding()) {
                say(player, first.name + " fell, and half of it is lost.", NamedTextColor.GRAY);
            }
        });
        givers.keySet().forEach(id -> manager.fates().bless(id, seconds));
        for (Point point : Point.values()) {
            Location place = cauldron(point).getLocation().add(0.5, 1, 0.5);
            place.getWorld().spawnParticle(Particle.DUST, place, 60, 0.3, 1, 0.3, new Particle.DustOptions(Color.RED, 2));
        }
        Location heart = centre.getLocation().add(0.5, 1.5, 0.5);
        heart.getWorld().spawnParticle(Particle.HEART, heart, 30, 1.5, 1, 1.5);
        sound(Sound.ITEM_TOTEM_USE, 0.7f);
        monsters.forEach(Entity::remove);
        monsters.clear();
    }

    private int minutes() {
        return size.minutes() + (fullMoon ? tithe.fullMoon().minutes() : 0);
    }

    private void fail(String reason, Player intruder) {
        if (over) {
            return;
        }
        List<Player> players = online();
        close();
        Component message = Component.text(reason + " The rite is broken.", NamedTextColor.RED);
        if (intruder == null) {
            players.forEach(player -> player.sendMessage(message));
        } else {
            // Everyone around should know who did it.
            Location middle = centre.getLocation().toCenterLocation();
            middle.getWorld().getPlayers().stream()
                    .filter(player -> players.contains(player) || player.equals(intruder) || player.getLocation().distance(middle) <= NEARBY)
                    .forEach(player -> player.sendMessage(message));
            manager.fates().bereave(intruder.getUniqueId(), minutes() * 60);
        }
        givers.keySet().forEach(id -> manager.fates().bereave(id, minutes() * 60 / 2));
        sound(Sound.ENTITY_WITHER_DEATH, 0.8f);
        if (intruder == null) {
            monsters.forEach(Entity::remove);
        } else {
            manager.avenge(monsters, intruder);
        }
        monsters.clear();
    }

    /** Ends without a blessing or a penalty, as when the server stops. */
    void cancel() {
        if (over) {
            return;
        }
        offered.values().forEach(display -> display.getWorld().dropItem(display.getLocation(), display.getItemStack()));
        close();
        monsters.forEach(Entity::remove);
        monsters.clear();
    }

    private void close() {
        over = true;
        online().forEach(player -> player.hideBossBar(bar));
        givers.values().forEach(Giver::release);
        offered.values().forEach(Entity::remove);
        offered.clear();
        blood.forEach(Entity::remove);
        blood.clear();
        glow(null);
    }

    // Showing things

    /** Outlines a cauldron, or none. */
    private void glow(Point point) {
        if (glow != null) {
            glow.remove();
            glow = null;
        }
        if (point != null) {
            Block cauldron = cauldron(point);
            glow = cauldron.getWorld().spawn(cauldron.getLocation(), BlockDisplay.class, display -> {
                display.setBlock(cauldron.getBlockData());
                display.setGlowing(true);
                display.setGlowColorOverride(Color.RED);
                display.setPersistent(false);
            });
        }
    }

    private void fill(Block cauldron) {
        blood.add(cauldron.getWorld().spawn(cauldron.getLocation(), BlockDisplay.class, display -> {
            display.setBlock(Material.RED_CONCRETE.createBlockData());
            display.setTransformation(new Transformation(new Vector3f(0.13f, 0.3f, 0.13f), new AxisAngle4f(),
                    new Vector3f(0.74f, 0.62f, 0.74f), new AxisAngle4f()));
            display.setPersistent(false);
        }));
    }

    void whisper(Player player, String message) {
        quietUntil.put(player, ticks + QUIET);
        manager.whisper(player, message);
    }

    private static void say(Player player, String message, NamedTextColor color) {
        player.sendMessage(Component.text(message, color, TextDecoration.ITALIC));
    }

    private void sound(Sound sound, float pitch) {
        centre.getWorld().playSound(centre.getLocation().toCenterLocation(), sound, 1.5f, pitch);
    }
}
