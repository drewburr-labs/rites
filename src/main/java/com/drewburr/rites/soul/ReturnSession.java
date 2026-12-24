package com.drewburr.rites.soul;

import com.drewburr.rites.enchant.Soulbound;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.Toll;
import com.drewburr.rites.rite.step.BowStep;
import com.drewburr.rites.show.Show;
import com.drewburr.rites.show.Style;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.EntityEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** One performance of the return: a bow, a death, and the way back. */
public final class ReturnSession {
    static final int PERIOD = 2;
    private static final double BOW_REACH = 2.8;
    private static final double LEAVE = 7;
    private static final double BODY_REACH = 1.6;
    /** How far a touch throws a soul, and for how long it can't be touched again. */
    private static final double THROW = 15;
    private static final int GRACE = 40;
    private static final double PIECE_REACH = 1.9;
    /** Once the soul is whole they wait around the body, and rush out at whoever comes this close. */
    private static final double AMBUSH = 20;
    private static final String[] MEMORIES = {"You remember your name.", "You remember what held you.", "You remember the way.",
            "You are whole. Go home."};

    private enum Phase { BOW, SOUL }

    private final ReturnManager manager;
    private final Return rite;
    private final Block centre;
    private final Player caller;
    private final ItemDisplay piece;
    private final List<ItemStack> gifts;
    private final BossBar bar;
    private final Show show;
    private final List<Spirit> spirits = new ArrayList<>();
    /** Those of the soul that are still out there. */
    private final Map<Point, ItemDisplay> pieces = new EnumMap<>(Point.class);

    private Phase phase = Phase.BOW;
    private int ticks;
    private int bowed;
    private int touches;
    private int grace;
    /** Where the body is. */
    private Location home;
    private Mannequin body;
    private boolean over;

    ReturnSession(ReturnManager manager, Return rite, Block centre, Player caller, ItemDisplay piece, List<ItemStack> gifts) {
        this.manager = manager;
        this.rite = rite;
        this.centre = centre;
        this.caller = caller;
        this.piece = piece;
        this.gifts = gifts;
        this.bar = BossBar.bossBar(Component.text(rite.name(), NamedTextColor.DARK_AQUA), 1, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
        this.show = manager.stage().begin(Style.SOUL, Return.ID, rite.name(), centre, rite.altar().radius());
    }

    void open() {
        Toll.ring(centre);
        show.lift(piece);
        caller.showBossBar(bar);
    }

    boolean isOver() {
        return over;
    }

    Player caller() {
        return caller;
    }

    Block centre() {
        return centre;
    }

    /** Whether the caller is out of their body. */
    public boolean isSoul() {
        return !over && phase == Phase.SOUL;
    }

    /** Where the soul has to go. */
    public Location home() {
        return home;
    }

    /** Where the thread leads: to the nearest piece of the soul, or home if there are none left. */
    public Location goal() {
        Location soul = caller.getLocation();
        return pieces.values().stream().map(Entity::getLocation).min(Comparator.comparingDouble(place -> across(soul, place))).orElse(home);
    }

    /** How many pieces the soul has found. */
    public int found() {
        return Point.values().length - pieces.size();
    }

    boolean isSpirit(Entity entity) {
        return !over && spirits.stream().anyMatch(spirit -> spirit.is(entity));
    }

    void tick() {
        if (over) {
            return;
        }
        ticks += PERIOD;
        if (phase == Phase.BOW) {
            bow();
        } else {
            roam();
        }
    }

    // The death

    private void bow() {
        double away = caller.getWorld().equals(centre.getWorld()) ? across(caller.getLocation(), centre.getLocation().add(0.5, 0, 0.5)) : Double.MAX_VALUE;
        if (caller.isDead() || away > rite.altar().radius() + LEAVE) {
            fail(caller.getName() + " has left the circle.", false);
            return;
        }
        if (!piece.isValid() || !rite.altar().isComplete(centre)) {
            fail("The circle is broken.", false);
            return;
        }
        boolean isBowing = caller.isSneaking() && away <= BOW_REACH && BowStep.isLookingDown(caller, centre, bowed > 0);
        bowed = isBowing ? bowed + PERIOD : 0;
        show.level(0.15 + 0.35 * bowed / (rite.bow() * 20));
        if (isBowing && bowed % 20 == 0) {
            // Slower and slower
            double done = (double) bowed / (rite.bow() * 20);
            if (done < 0.5 || bowed % 40 == 0) {
                centre.getWorld().playSound(caller.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 2, (float) (0.9 - 0.4 * done));
            }
        }
        if (bowed >= rite.bow() * 20) {
            die();
            return;
        }
        if (ticks % 20 == 0) {
            manager.whisper(caller, isBowing ? "Let go." : "Bow to what you would keep.");
        }
        countDown(rite.bowSeconds());
    }

    private void die() {
        Map<Point, Location> places = Landing.each(centre, rite.distance());
        if (places == null) {
            fail("There is nowhere for a soul to go.", false);
            return;
        }
        phase = Phase.SOUL;
        ticks = 0;
        home = caller.getLocation();
        body = home.getWorld().spawn(home, Mannequin.class, this::shape);
        home.getWorld().playSound(home, Sound.ENTITY_PLAYER_DEATH, 2, 0.6f);
        home.getWorld().playSound(home, Sound.PARTICLE_SOUL_ESCAPE, 4, 0.7f);
        home.getWorld().spawnParticle(Particle.SCULK_SOUL, home.clone().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.08);
        caller.leaveVehicle();
        caller.setGliding(false);
        caller.setFireTicks(0);
        places.forEach((point, place) -> pieces.put(point, scatter(place, rite.offerings().get(point).item())));
        // Beside any of them, but not on it
        Location start = places.get(Point.values()[ThreadLocalRandom.current().nextInt(Point.values().length)]);
        Location beside = Landing.around(start, 6);
        cast(beside == null ? start : beside);
        for (int i = 0; i < rite.spirits().first(); i++) {
            wake(between(home, 0.3 + 0.3 * i));
        }
        say("Your heart has stopped, and your soul is in pieces. Find all four, then your body.", NamedTextColor.DARK_AQUA);
    }

    /** A piece of the soul, in the shape of what was given for it. */
    private ItemDisplay scatter(Location place, Material shape) {
        return place.getWorld().spawn(place.clone().add(0, 1.2, 0), ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.setItemStack(new ItemStack(shape));
            display.setBillboard(Display.Billboard.VERTICAL);
            display.setBrightness(new Display.Brightness(15, 15));
            // The outline shows even through the dark.
            display.setGlowing(true);
            display.setGlowColorOverride(Color.fromRGB(0x1FC8C0));
            display.setViewRange(8);
        });
    }

    private void wake(Location place) {
        spirits.add(new Spirit(place, rite.spirits().speed(found()) * PERIOD / 20));
    }

    /** Takes a piece of the soul back, if there is one here. */
    private void gather(Location place) {
        for (Map.Entry<Point, ItemDisplay> piece : pieces.entrySet()) {
            Location there = piece.getValue().getLocation();
            if (across(place, there) > PIECE_REACH || Math.abs(place.getY() - there.getY()) > 5) {
                continue;
            }
            piece.getValue().remove();
            pieces.remove(piece.getKey());
            there.getWorld().spawnParticle(Particle.SCULK_SOUL, there, 40, 0.3, 0.3, 0.3, 0.1);
            there.getWorld().playSound(there, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 2, 0.7f + 0.2f * found());
            say(MEMORIES[found() - 1], NamedTextColor.DARK_AQUA);
            wake(between(goal(), 0.5));
            spirits.forEach(spirit -> spirit.hasten(rite.spirits().speed(found()) * PERIOD / 20));
            if (pieces.isEmpty()) {
                there.getWorld().playSound(home, Sound.ENTITY_WARDEN_ROAR, 4, 0.6f);
                for (int i = 0; i < spirits.size(); i++) {
                    double angle = 2 * Math.PI * i / spirits.size();
                    spirits.get(i).lurk(home.clone().add(Math.cos(angle) * 5, 1.5, Math.sin(angle) * 5), AMBUSH);
                }
            }
            return;
        }
    }

    private void shape(Mannequin shape) {
        shape.setPersistent(false);
        shape.setProfile(ResolvableProfile.resolvableProfile(caller.getPlayerProfile()));
        shape.setDescription(null);
        shape.setInvulnerable(true);
        shape.setImmovable(true);
        shape.setSilent(true);
        shape.setCollidable(false);
        shape.getEquipment().setArmorContents(caller.getInventory().getArmorContents());
        shape.setPose(Pose.SNEAKING, true);
    }

    /** Puts the soul down somewhere, facing any way but the right one. */
    private void cast(Location place) {
        Location facing = place.clone();
        facing.setYaw(ThreadLocalRandom.current().nextFloat() * 360 - 180);
        manager.move(caller, facing);
        caller.setVelocity(new Vector());
        caller.setFallDistance(0);
        grace = GRACE;
    }

    // The way back

    private void roam() {
        if (!caller.getWorld().equals(home.getWorld())) {
            fail(caller.getName() + " was lost.", true);
            return;
        }
        caller.setFallDistance(0);
        caller.setFireTicks(0);
        if (ticks % 20 == PERIOD) {
            // Short, so that nothing of it is left if the server should crash.
            caller.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0, false, false, false));
            caller.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 60, 0, false, false, false));
        }
        Location place = caller.getLocation();
        gather(place);
        Location goal = goal();
        double away = across(place, goal);
        if (across(place, home) <= BODY_REACH && Math.abs(place.getY() - home.getY()) < 3) {
            if (pieces.isEmpty()) {
                rise();
                return;
            }
            manager.whisper(caller, "You are not whole yet.");
        }
        show.level(0.3 + 0.7 * found() / Point.values().length);
        thread(place, goal, away);
        for (ItemDisplay piece : pieces.values()) {
            piece.getWorld().spawnParticle(Particle.SOUL, piece.getLocation(), 2, 0.2, 1.5, 0.2, 0.02);
        }
        place.getWorld().spawnParticle(Particle.SCULK_SOUL, place.clone().add(0, 0.8, 0), 1, 0.2, 0.4, 0.2, 0.01);
        spirits.removeIf(Spirit::isGone);
        grace = Math.max(0, grace - PERIOD);
        for (Spirit spirit : spirits) {
            if (spirit.hunt(caller) && grace == 0) {
                touched(spirit);
                break;
            }
        }
        if (over) {
            return;
        }
        if (ticks % 40 == 0) {
            caller.playSound(caller.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1, (float) (0.5 + 0.8 * (1 - Math.min(1, away / rite.distance()))));
            manager.whisper(caller, (int) Math.ceil(away) + (pieces.isEmpty() ? " blocks to your body." : " blocks to the next piece of you, " + found() + " of 4 found."));
        }
        countDown(rite.seconds());
    }

    /** A line of light at the soul's feet that only it can see. It points the way without showing how far. */
    private void thread(Location from, Location goal, double away) {
        if (ticks % 4 != 0) {
            return;
        }
        Vector way = goal.toVector().subtract(from.toVector()).setY(0).normalize();
        double rise = (goal.getY() - from.getY()) / Math.max(1, away);
        for (double at = 1; at < Math.min(away, 9); at += 0.5) {
            caller.spawnParticle(Particle.SOUL_FIRE_FLAME, from.clone().add(way.getX() * at, 0.5 + rise * at, way.getZ() * at), 1, 0.02, 0.02, 0.02, 0);
        }
    }

    private void touched(Spirit by) {
        touches++;
        Location place = caller.getLocation();
        place.getWorld().spawnParticle(Particle.SONIC_BOOM, place.clone().add(0, 1, 0), 1);
        place.getWorld().playSound(place, Sound.ENTITY_VEX_CHARGE, 2, 0.5f);
        int left = rite.spirits().touches() - touches;
        if (left <= 0) {
            fail(caller.getName() + " was taken.", true);
            return;
        }
        say(left == 1 ? "It had you. One more touch and you are lost." : "It had you. " + left + " more and you are lost.", NamedTextColor.RED);
        // Straight away from where it was going
        Location goal = goal();
        Vector out = place.toVector().subtract(goal.toVector()).setY(0);
        double far = out.length() + THROW;
        if (out.lengthSquared() < 0.01) {
            out = new Vector(1, 0, 0);
        }
        out.normalize().multiply(far);
        Location thrown = Landing.at(home.getWorld(), goal.getX() + out.getX(), goal.getZ() + out.getZ());
        if (thrown == null) {
            thrown = Landing.around(goal, far);
        }
        if (thrown != null) {
            cast(thrown);
        }
        grace = GRACE;
        by.move(between(goal, 0.5));
    }

    /** Somewhere on the way to a place, off to one side. 0 is at the soul and 1 is there. */
    private Location between(Location goal, double share) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location soul = caller.getLocation();
        double x = soul.getX() + (goal.getX() - soul.getX()) * share + random.nextDouble(-9, 9);
        double z = soul.getZ() + (goal.getZ() - soul.getZ()) * share + random.nextDouble(-9, 9);
        Location ground = Landing.at(home.getWorld(), x, z);
        return ground == null ? new Location(home.getWorld(), x, home.getY() + 2, z) : ground.add(0, 1.5, 0);
    }

    private static double across(Location from, Location to) {
        return Math.hypot(from.getX() - to.getX(), from.getZ() - to.getZ());
    }

    private void countDown(int seconds) {
        if (ticks > seconds * 20) {
            fail(phase == Phase.BOW ? "The moment has passed." : caller.getName() + " could not find the way back.", phase == Phase.SOUL);
        } else {
            bar.progress(Math.clamp(1f - ticks / (seconds * 20f), 0f, 1f));
        }
    }

    // Endings

    private void rise() {
        close();
        caller.setNoDamageTicks(80);
        caller.playEffect(EntityEffect.PROTECTED_FROM_DEATH);
        if (piece.isValid()) {
            ItemStack item = piece.getItemStack();
            Soulbound.bind(item, caller);
            piece.setItemStack(item);
        }
        show.rise(home.clone().add(0, 1.2, 0));
        say("Death let go of you. What you held onto will hold onto you.", NamedTextColor.AQUA);
    }

    /** @param isDeath whether the soul stays lost, and its body with it */
    void fail(String reason, boolean isDeath) {
        if (over) {
            return;
        }
        if (isDeath) {
            // Before closing, so that the heart of the altar doesn't feed on it.
            manager.kill(caller, home, reason);
        } else {
            caller.sendMessage(Component.text(reason + " The rite is broken.", NamedTextColor.RED));
        }
        close();
        show.scatter();
        centre.getWorld().playSound(centre.getLocation(), Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 2, 0.6f);
    }

    /** Someone who is a soul died in another way, or left the server. */
    void lost() {
        if (!over) {
            close();
            show.scatter();
        }
    }

    /** Ends without a result, as when the server stops, and gives everything back. */
    void cancel() {
        if (over) {
            return;
        }
        if (phase == Phase.SOUL) {
            manager.move(caller, home);
        }
        close();
        show.clear();
        gifts.forEach(gift -> centre.getWorld().dropItem(centre.getLocation().add(0.5, 1.2, 0.5), gift));
    }

    private void close() {
        over = true;
        caller.hideBossBar(bar);
        spirits.forEach(Spirit::remove);
        spirits.clear();
        pieces.values().forEach(Entity::remove);
        pieces.clear();
        if (body != null) {
            body.remove();
        }
        if (phase == Phase.SOUL) {
            caller.removePotionEffect(PotionEffectType.DARKNESS);
            caller.removePotionEffect(PotionEffectType.INVISIBILITY);
            manager.lighten(caller);
            caller.setFallDistance(0);
        }
    }

    private void say(String message, NamedTextColor color) {
        caller.sendMessage(Component.text(message, color, TextDecoration.ITALIC));
    }

    /** The altar's points, which nobody may touch while this lasts. */
    boolean covers(Block block) {
        int height = block.getY() - centre.getY();
        int reach = rite.altar().radius();
        return !over && block.getWorld().equals(centre.getWorld()) && height >= -1 && height <= 2
                && Math.abs(block.getX() - centre.getX()) <= reach && Math.abs(block.getZ() - centre.getZ()) <= reach;
    }
}
