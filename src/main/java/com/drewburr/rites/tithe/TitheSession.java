package com.drewburr.rites.tithe;

import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.RiteBook;
import com.drewburr.rites.rite.Toll;
import com.drewburr.rites.show.Show;
import com.drewburr.rites.show.Style;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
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
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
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
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** One performance of the tithe, from its beginning until it is answered or broken. */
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
    /** Between the last cut and the wave, so that nobody is caught standing where it rises. */
    private static final int RISE_TICKS = 60;

    private enum Act { CUT, WAVE }

    private final TitheManager manager;
    private final Tithe tithe;
    private final Tithe.Size size;
    private final Block centre;
    private final Map<UUID, Giver> givers = new LinkedHashMap<>();
    private final Map<UUID, Integer> trespassers = new HashMap<>();
    private final Map<Player, Integer> quietUntil = new HashMap<>();
    private final List<ItemStack> gifts;
    /** Hangs above the centre until the end. Null if the rite needs none. */
    private final ItemDisplay life;
    private final List<BlockDisplay> blood = new ArrayList<>();
    private final List<Mob> monsters = new ArrayList<>();
    private final List<Projectile> missiles = new ArrayList<>();
    private final BossBar bar;
    private BlockDisplay glow;
    private Show show;

    private Act act = Act.CUT;
    /** Which cauldron this is about, from 0. */
    private int index;
    private int ticks;
    private int actTicks;
    /** Whether the monsters of this wave have come. */
    private boolean risen;
    private boolean over;

    TitheSession(TitheManager manager, Tithe tithe, Tithe.Size size, Block centre, List<Player> players, List<ItemStack> gifts, ItemDisplay life) {
        this.life = life;
        this.manager = manager;
        this.tithe = tithe;
        this.size = size;
        this.centre = centre;
        this.gifts = gifts;
        players.forEach(player -> givers.put(player.getUniqueId(), new Giver(player, manager.cutKey(), manager.downKey())));
        this.bar = BossBar.bossBar(Component.text(tithe.name(), NamedTextColor.DARK_RED), 1, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
    }

    void open() {
        Toll.ring(centre);
        show = manager.stage().begin(Style.BLOOD, Tithe.ID, tithe.name(), centre, size.radius());
        if (life != null) {
            show.lift(life);
        }
        for (Player player : online()) {
            player.showBossBar(bar);
            say(player, "The circle is closed. Nobody may join, and nobody may leave.", NamedTextColor.GRAY);
        }
        for (Point point : Point.values()) {
            Location flame = cauldron(point).getLocation().add(0.5, 1.2, 0.5);
            flame.getWorld().spawnParticle(Particle.FLAME, flame, 30, 0.2, 0.2, 0.2, 0.05);
        }
        glow(point());
        sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.7f);
        hintAll();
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
        }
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
            say(player, "You had too little left for the cut.", NamedTextColor.GRAY);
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
        risen = false;
        glow(null);
        fill(cauldron(point()));
        show.bleed(point());
        sound(Sound.ENTITY_WARDEN_EMERGE, 1.2f);
        hintAll();
    }

    private void rise() {
        risen = true;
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
        // On higher difficulties some zombies get extra health, and call others that the rite knows nothing about.
        clear(mob.getAttribute(Attribute.MAX_HEALTH));
        AttributeInstance reinforcements = mob.getAttribute(Attribute.SPAWN_REINFORCEMENTS);
        if (reinforcements != null) {
            clear(reinforcements);
            reinforcements.setBaseValue(0);
        }
        temper(mob);
        AttributeInstance sight = mob.getAttribute(Attribute.FOLLOW_RANGE);
        if (sight != null) {
            // Some would lose their way to the far side of the larger arenas.
            sight.setBaseValue(Math.max(sight.getBaseValue(), size.radius() * 2 + 8));
        }
        AttributeInstance health = mob.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(health.getBaseValue() * (leader ? 3 : 1));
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

    private static void clear(AttributeInstance attribute) {
        if (attribute != null) {
            List.copyOf(attribute.getModifiers()).forEach(attribute::removeModifier);
        }
    }

    /** Makes a monster hit as hard as configured. Its weapon only counts a moment after it is given. */
    private void temper(Mob mob) {
        AttributeInstance damage = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        if (damage != null) {
            damage.removeModifier(manager.damageKey());
            damage.addTransientModifier(new AttributeModifier(manager.damageKey(), strength(damage.getValue()) - 1,
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    /** Remembers what the monsters shoot, because it can outlast the rite. */
    void onShot(Projectile missile) {
        missiles.add(missile);
    }

    /** What to multiply this much damage by, so that the game's own change for the difficulty cancels out. */
    double strength(double damage) {
        double wanted = damage * tithe.monsterDamage();
        Difficulty difficulty = centre.getWorld().getDifficulty();
        double needed = switch (difficulty) {
            case HARD -> wanted / 1.5;
            // The game halves it and adds 1, unless it was less than 2.
            case EASY -> wanted > 2 ? (wanted - 1) * 2 : wanted;
            default -> wanted;
        };
        return damage <= 0 ? 1 : needed / damage;
    }

    /** A free spot on the floor around the cauldron of this wave, away from people if there is one. */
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
        int count = size.waves().get(index).values().stream().mapToInt(Integer::intValue).sum();
        Location mouth = cauldron(point()).getLocation().add(0.5, 0, 0.5);
        free.sort(Comparator.comparingDouble(mouth::distanceSquared));
        List<Location> away = free.stream()
                .filter(place -> online().stream().noneMatch(player -> player.getWorld().equals(place.getWorld())
                        && player.getLocation().distanceSquared(place) < 9)).toList();
        List<Location> choice = away.isEmpty() ? free : away;
        return choice.get(ThreadLocalRandom.current().nextInt(Math.min(choice.size(), Math.max(8, count * 2))));
    }

    /** Lets someone fall to a blow that would have killed them, and tells them what it was. */
    void strikeDown(Giver giver, Entity attacker, double damage) {
        if (over || giver.down) {
            return;
        }
        String who = attacker == null ? "You were hurt" : isMonster(attacker) && attacker.customName() != null ? "The Collector hit you"
                : "A " + attacker.getType().getKey().getKey().replace('_', ' ') + " hit you";
        say(giver.player, who + " for " + hearts(damage) + ", and you had " + hearts(giver.player.getHealth()) + " left.", NamedTextColor.GRAY);
        down(giver);
    }

    private static String hearts(double health) {
        String number = new java.text.DecimalFormat("0.##", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT)).format(health / 2);
        return number + (number.equals("1") ? " heart" : " hearts");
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
        pullIn(place, size.radius() - 0.5);
        place.setY(centre.getY());
        player.teleport(place);
    }

    /** Moves a place towards the centre until it is no further than this from it, counted along the floor. */
    private void pullIn(Location place, double reach) {
        Location middle = centre.getLocation().add(0.5, 0, 0.5);
        double across = Math.abs(place.getX() - middle.getX()) + Math.abs(place.getZ() - middle.getZ());
        double share = across == 0 ? 0 : Math.min(1, reach / across);
        place.setX(middle.getX() + (place.getX() - middle.getX()) * share);
        place.setZ(middle.getZ() + (place.getZ() - middle.getZ()) * share);
    }

    /** The edge is a wall to the monsters. Nobody in the rite could follow them out, and skeletons like to back away. */
    private void confine() {
        for (Mob monster : monsters) {
            Location place = monster.getLocation();
            if (DiamondAltar.beyond(centre, size.radius(), place) <= 0) {
                continue;
            }
            pullIn(place, size.radius() + 0.4);
            boolean fits = place.getBlock().isPassable() && place.getBlock().getRelative(0, 1, 0).isPassable();
            // Still outside means too high or too low.
            if (!fits || DiamondAltar.beyond(centre, size.radius(), place) > 0) {
                place = spawnPlace();
            }
            Vector speed = monster.getVelocity();
            monster.teleport(place);
            monster.setVelocity(new Vector(0, Math.min(0, speed.getY()), 0));
        }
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
        fallen.rise(index + 1, tithe.cut());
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
        show.level((index + (act == Act.WAVE ? 1 : 0.25)) / 4);
        monsters.removeIf(monster -> !monster.isValid());
        missiles.removeIf(missile -> !missile.isValid());
        confine();
        String broken = findBreak();
        if (broken != null) {
            fail(broken, null);
            return;
        }
        if (findMissiles()) {
            return;
        }
        if (act == Act.WAVE && !risen) {
            if (actTicks >= RISE_TICKS) {
                rise();
            } else {
                Location mouth = cauldron(point()).getLocation().add(0.5, 0.3, 0.5);
                mouth.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, mouth, 6, 1.2, 0.2, 1.2, 0.02);
            }
        } else if (act == Act.WAVE && monsters.isEmpty()) {
            endWave();
            if (over) {
                return;
            }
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
            case CUT -> tithe.seconds().cut();
            case WAVE -> tithe.seconds().wave();
        };
    }

    private String title() {
        return switch (act) {
            case CUT -> tithe.name() + ": cut " + (index + 1) + " of 4";
            case WAVE -> tithe.name() + ": wave " + (index + 1) + " of 4, " + (risen ? monsters.size() + " left" : "they are coming");
        };
    }

    private void endWave() {
        if (index == Point.values().length - 1) {
            succeed();
            return;
        }
        actTicks = 0;
        index++;
        act = Act.CUT;
        glow(point());
        sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.7f);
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
            temper(monster);
            // The last few glow, so nobody has to go looking for them.
            monster.setGlowing(monsters.size() <= 2);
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

    /** A red wall around the floor that rises with every cut. */
    private void drawEdge() {
        int given = act == Act.CUT ? index : index + 1;
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(180 + 15 * given, 0, 0), 0.8f + 0.2f * given);
        double reach = size.radius() + 0.5;
        Location middle = centre.getLocation().add(0.5, 0.15 + 0.35 * given, 0.5);
        int points = size.radius() * 3;
        for (int i = 0; i < points; i++) {
            double along = reach * i / points;
            double across = reach - along;
            double[][] sides = {{along, -across}, {across, along}, {-along, across}, {-across, -along}};
            for (double[] side : sides) {
                middle.getWorld().spawnParticle(Particle.DUST, middle.clone().add(side[0], 0, side[1]), 1 + given, 0.05, 0.05 + 0.25 * given, 0.05, dust);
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
            case CUT -> giver.cuts > index ? "Others have yet to give." : "The " + label + " wants your blood.";
            case WAVE -> risen ? "Take their lives." : "They are coming. Step back.";
        });
    }

    // Endings

    private void succeed() {
        List<Player> players = online();
        close();
        players.forEach(player -> say(player, "What you gave comes back to you, and more.", NamedTextColor.DARK_RED));
        givers.keySet().forEach(id -> manager.fates().bless(id, size.hearts()));
        spend(Particle.TOTEM_OF_UNDYING);
        show.spill(players);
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

    private void spend(Particle particle) {
        if (life != null && life.isValid()) {
            // It hangs higher than the display itself, by as much as the show has raised it.
            life.getWorld().spawnParticle(particle, life.getLocation().add(0, 1, 0), 80, 0.3, 0.4, 0.3, 0.35);
            manager.relics().remove(life);
        }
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
            manager.fates().bereave(intruder.getUniqueId(), size.minutes() * 60);
        }
        spend(Particle.LARGE_SMOKE);
        show.scatter();
        givers.keySet().forEach(id -> manager.fates().bereave(id, size.minutes() * 60 / 2));
        sound(Sound.ENTITY_WITHER_DEATH, 0.8f);
        if (intruder == null) {
            monsters.forEach(Entity::remove);
        } else {
            manager.avenge(monsters, intruder);
        }
        monsters.clear();
    }

    /** Ends without a reward or a penalty, as when the server stops. */
    void cancel() {
        if (over) {
            return;
        }
        // Nobody in the rite is to blame, so the gifts come back even though they were taken. The life was only borrowed.
        show.clear();
        gifts.forEach(gift -> centre.getWorld().dropItem(centre.getLocation().add(0.5, 1.2, 0.5), gift));
        close();
        monsters.forEach(Entity::remove);
        monsters.clear();
    }

    private void close() {
        over = true;
        online().forEach(player -> player.hideBossBar(bar));
        missiles.forEach(Entity::remove);
        missiles.clear();
        givers.values().forEach(Giver::release);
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
