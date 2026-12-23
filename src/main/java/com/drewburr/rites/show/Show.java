package com.drewburr.rites.show;

import com.drewburr.rites.rite.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** What one rite looks like: runes around the altar and in the sky, a column of light, and an ending of its own. */
public final class Show {
    private static final int BEAM_FROM = 4;
    private static final int BEAM_HEIGHT = 90;
    private static final int TILE_TICKS = 2;

    /** Something to do at a certain moment. */
    private record Cue(int at, Runnable act) {}

    private final Stage.Detail detail;
    private final Style style;
    private final World world;
    private final Block centre;
    private final Location middle;
    private final int radius;
    private final List<Ring> rings = new ArrayList<>();
    private final List<Entity> props = new ArrayList<>();
    private final List<Cue> cues = new ArrayList<>();
    private BlockDisplay beam;
    private BlockDisplay core;
    /** What lies on the altar. It belongs to the rite, and is only borrowed. */
    private ItemDisplay lifted;
    private float turned;

    private int ticks;
    private double level;
    private boolean still;
    /** Whether there has been anything to see that could fade. */
    private boolean shone;
    private boolean ending;
    private int endAt;
    private boolean over;

    Show(Stage.Detail detail, Style style, String words, Block centre, int radius) {
        this.detail = detail;
        this.style = style;
        this.world = centre.getWorld();
        this.centre = centre;
        this.middle = centre.getLocation().add(0.5, 0, 0.5);
        this.radius = radius;
        if (detail == Stage.Detail.OFF) {
            return;
        }
        boolean full = detail == Stage.Detail.FULL;
        double edge = radius + 1.5;
        rings.add(new Ring(middle, edge, 0.4, Math.min(full ? 48 : 16, (int) (edge * 5)), 1.6f, 0.05, style, words));
        if (full) {
            rings.add(new Ring(middle, edge, 2.6, Math.min(32, (int) (edge * 3)), 1.2f, -0.035, style, words));
            // The seal in the sky, for everyone who isn't there.
            double wide = Math.max(9, radius * 1.4);
            rings.add(new Ring(middle, wide, 20, 26, 7, 0.03, style, words));
            rings.add(new Ring(middle, wide * 0.6, 24, 16, 5, -0.045, style, words));
            rings.add(new Ring(middle, wide * 0.25, 28, 6, 4, 0.07, style, words));
        }
        if (full && style.beam != null) {
            Location foot = middle.clone().add(0, BEAM_FROM, 0);
            beam = Shapes.block(foot, style.beam, column(0, 0));
            core = Shapes.block(foot, Material.WHITE_STAINED_GLASS, column(0, 0));
            props.add(beam);
            props.add(core);
        }
        ripple();
    }

    /** How far the rite has come, from 0 to 1. The runes and the light follow it. */
    public void level(double level) {
        this.level = Math.clamp(level, 0, 1);
        shone |= level > 0.5;
    }

    /** Lets what lies on the altar rise and turn with the level. */
    public void lift(ItemDisplay item) {
        if (detail != Stage.Detail.OFF) {
            lifted = item;
        }
    }

    private void settle(int time) {
        if (lifted != null) {
            Shapes.change(lifted, Shapes.sized(1, 1, 1), time);
            lifted = null;
        }
    }

    /** Stops everything where it is, for the breath before the end. */
    public void hold() {
        still = true;
    }

    boolean isOver() {
        return over;
    }

    void tick() {
        ticks += Stage.PERIOD;
        for (Cue cue : List.copyOf(cues)) {
            if (cue.at <= ticks) {
                cues.remove(cue);
                cue.act.run();
            }
        }
        if (ending) {
            if (ticks >= endAt) {
                clear();
            }
            return;
        }
        if (style == Style.BLOOD && detail != Stage.Detail.OFF && ticks % (Stage.PERIOD * (int) (20 - 12 * level)) == 0) {
            world.playSound(middle, Sound.ENTITY_WARDEN_HEARTBEAT, 2, (float) (0.6 + 0.3 * level));
        }
        if (style == Style.DARK && detail != Stage.Detail.OFF && shone && level <= 0 && ticks % 40 == 0) {
            // All that is left in the dark
            world.playSound(middle, Sound.ENTITY_WARDEN_HEARTBEAT, 1, 0.5f);
        }
        if (detail == Stage.Detail.OFF || still || ticks % Ring.TURN_TICKS != 0) {
            return;
        }
        for (int i = 0; i < rings.size(); i++) {
            // Those on the ground come first, then the sky fills from the outside in.
            double from = i < 2 ? -0.35 : (i - 2) * 0.25;
            rings.get(i).turn(level <= 0 && style == Style.DARK ? 0 : (level - from) / (i < 2 ? 1.35 : 0.5), 1 + 1.5 * level);
        }
        if (lifted != null) {
            turned = (float) ((turned + 0.2 + 1.6 * level) % (2 * Math.PI));
            Shapes.change(lifted, new Transformation(new Vector3f(0, (float) level, 0), new AxisAngle4f(turned, 0, 1, 0),
                    new Vector3f(1, 1, 1), new AxisAngle4f()), Ring.TURN_TICKS);
        }
        if (ticks % 20 == 0) {
            float width = (float) (0.15 + 0.9 * level);
            shine(width, 20);
        }
        if (ticks % 80 == 0 && level > 0) {
            world.playSound(middle, Sound.BLOCK_BEACON_AMBIENT, (float) (1 + 2 * level), (float) (0.5 + 0.7 * level));
        }
    }

    private Transformation column(float width, float turn) {
        // Turned around its middle, which is not where a block's corner is.
        Vector3f corner = new Vector3f(-width / 2, 0, -width / 2).rotateY(turn);
        return new Transformation(corner, new AxisAngle4f(turn, 0, 1, 0), new Vector3f(width, BEAM_HEIGHT, width), new AxisAngle4f());
    }

    private void shine(float width, int time) {
        if (beam != null) {
            float turn = (float) (ticks / 20 * 0.35 % (2 * Math.PI));
            Shapes.change(beam, column(width, turn), time);
            Shapes.change(core, column(width * 0.4f, -turn), time);
        }
    }

    /** Light running outward over the floor as the rite begins. */
    private void ripple() {
        for (int i = 1; i <= radius + 2; i++) {
            double at = i;
            later(i * 3, () -> circle(at, 0.15, Particle.DUST, new Particle.DustOptions(style.dust(), 1.6f), 10));
        }
    }

    private <T> void circle(double at, double height, Particle particle, T data, int perBlock) {
        int points = (int) (at * perBlock / 2) + 6;
        for (int i = 0; i < points; i++) {
            double angle = 2 * Math.PI * i / points;
            world.spawnParticle(particle, middle.clone().add(Math.cos(angle) * at, height, Math.sin(angle) * at), 1, 0.05, 0.05, 0.05, 0, data);
        }
    }

    private void later(int delay, Runnable act) {
        cues.add(new Cue(ticks + delay, act));
    }

    private void endIn(int delay) {
        settle(20);
        ending = true;
        endAt = ticks + delay;
    }

    // Moments along the way

    /** A letter drifts from one place to another. */
    public void send(Location from, Location to) {
        if (detail == Stage.Detail.OFF) {
            return;
        }
        char letter = (char) ('a' + ThreadLocalRandom.current().nextInt(26));
        TextDisplay rune = Ring.text(from, Component.text(letter, TextColor.color(style.highlight)).font(net.kyori.adventure.key.Key.key("minecraft", "alt")));
        props.add(rune);
        later(Stage.PERIOD, () -> {
            Ring.size(rune, 1.4f, 4);
            rune.teleport(to);
        });
        later(20, () -> Ring.size(rune, 0, 10));
        later(32, rune::remove);
    }

    /** Wind around someone who walks the circle, drawn to the middle. */
    public void stir(Player walker) {
        if (detail == Stage.Detail.OFF) {
            return;
        }
        Location place = walker.getLocation().add(0, 0.6, 0);
        world.spawnParticle(Particle.CLOUD, place, 2, 0.2, 0.3, 0.2, 0.02);
        world.spawnParticle(Particle.TRAIL, place, 3, 0.4, 0.8, 0.4, 0,
                new Particle.Trail(middle.clone().add(0, 1.8 + 2 * level, 0), style.dust(), 25));
    }

    /** Blood runs from a cauldron to the middle, and stays until the end. */
    public void bleed(Point point) {
        if (detail == Stage.Detail.OFF) {
            return;
        }
        Location start = point.from(centre, radius).getLocation().add(0.5, 0.02, 0.5);
        double length = radius - 1;
        // From the inner side of the cauldron towards the centre.
        double dx = Math.signum(middle.getX() - start.getX());
        double dz = Math.signum(middle.getZ() - start.getZ());
        BlockDisplay stream = Shapes.block(start, Material.RED_CONCRETE, channel(dx, dz, 0));
        props.add(stream);
        later(Stage.PERIOD, () -> Shapes.change(stream, channel(dx, dz, length), 59));
    }

    private static Transformation channel(double dx, double dz, double length) {
        double width = 0.45;
        double x = dx == 0 ? -width / 2 : dx > 0 ? 0.5 : -0.5 - length;
        double z = dz == 0 ? -width / 2 : dz > 0 ? 0.5 : -0.5 - length;
        return Shapes.box(x, 0, z, dx == 0 ? width : length, 0.05, dz == 0 ? width : length);
    }

    // Endings

    /** The runes fly apart and burn out. */
    public void scatter() {
        if (ending) {
            return;
        }
        rings.forEach(ring -> ring.leave(null, 0.4, 30));
        shine(0, 10);
        if (detail != Stage.Detail.OFF) {
            world.spawnParticle(Particle.LARGE_SMOKE, middle.clone().add(0, 1, 0), 60, radius / 2.0, 0.6, radius / 2.0, 0.03);
        }
        endIn(34);
    }

    /** Lightning at every point, and the sky opens. */
    public void storm() {
        rings.forEach(ring -> ring.leave(null, 1.6, 40));
        if (detail != Stage.Detail.OFF) {
            shine(3, 4);
            later(8, () -> shine(0, 20));
            for (Point point : Point.values()) {
                later(6 + 5 * point.ordinal(), () -> world.strikeLightningEffect(point.from(centre, radius).getLocation().add(0.5, 1, 0.5)));
            }
            for (int i = 1; i <= radius * 3; i++) {
                double at = i;
                later(i * 2, () -> circle(at, 0.3, Particle.ELECTRIC_SPARK, null, 8));
            }
        }
        endIn(60);
    }

    /** Eyes open all around, look, and close. */
    public void eyes() {
        if (detail != Stage.Detail.OFF) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            int count = detail == Stage.Detail.FULL ? 36 : 10;
            for (int i = 0; i < count; i++) {
                double angle = 2 * Math.PI * i / count + random.nextDouble(-0.1, 0.1);
                double far = radius + random.nextDouble(2, 7);
                float size = random.nextFloat(2, 6);
                Location place = middle.clone().add(Math.cos(angle) * far, random.nextDouble(0.5, 9), Math.sin(angle) * far);
                TextDisplay eye = Ring.text(place, Component.text("\u25C9", TextColor.color(i % 3 == 0 ? style.highlight : style.color)));
                eye.setTransformation(Shapes.sized(size, 0, size));
                props.add(eye);
                int opens = 2 + random.nextInt(25);
                later(opens, () -> Shapes.change(eye, Shapes.sized(size, size, size), 12));
                later(75 + random.nextInt(20), () -> Shapes.change(eye, Shapes.sized(size, 0, size), 8));
            }
            // Now that they can be seen, the runes were there all along.
            for (int i = 1; i <= 6; i++) {
                later(i * 10, () -> rings.forEach(ring -> ring.turn(1, 1.5)));
            }
            world.playSound(middle, Sound.ENTITY_WARDEN_EMERGE, 1, 1.8f);
        }
        later(80, () -> rings.forEach(ring -> ring.leave(null, 0.5, 30)));
        endIn(114);
    }

    /** Every rune pours into one place. */
    public void gather(Location target) {
        rings.forEach(ring -> ring.leave(target, 0, 30));
        if (detail != Stage.Detail.OFF) {
            shine(1.5f, 6);
            later(20, () -> shine(0, 14));
            later(28, () -> world.spawnParticle(Particle.END_ROD, target, 60, 0.1, 0.1, 0.1, 0.15));
        }
        endIn(40);
    }

    /** Every rune rushes into one place, and out of it something rises. */
    public void rise(Location target) {
        rings.forEach(ring -> ring.leave(target, 0, 20));
        if (detail != Stage.Detail.OFF) {
            shine(0.1f, 16);
            later(20, () -> {
                shine(4, 6);
                world.spawnParticle(Particle.SCULK_SOUL, target, 150, 0.4, 0.8, 0.4, 0.2);
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, target, 80, 0.2, 0.4, 0.2, 0.25);
                world.playSound(target, Sound.ITEM_TOTEM_USE, 2, 0.6f);
            });
            for (int i = 1; i <= radius * 3; i++) {
                double at = i;
                later(20 + i * 2, () -> circle(at, 0.2, Particle.SCULK_SOUL, null, 6));
            }
            later(34, () -> shine(0, 28));
        }
        endIn(66);
    }

    /** The cauldrons overflow and flood the floor. Then it drains, from the cauldrons outward, as if someone had taken the source away. */
    public void spill(List<Player> blessed) {
        rings.forEach(ring -> ring.leave(null, 0.8, 59));
        if (detail == Stage.Detail.OFF) {
            endIn(0);
            return;
        }
        List<Block> cauldrons = new ArrayList<>();
        for (Point point : Point.values()) {
            cauldrons.add(point.from(centre, radius));
        }
        cauldrons.forEach(this::pour);
        int furthest = 0;
        if (detail == Stage.Detail.FULL) {
            Map<Block, Integer> flood = Flood.from(centre, radius, cauldrons);
            for (Map.Entry<Block, Integer> wet : flood.entrySet()) {
                furthest = Math.max(furthest, wet.getValue());
                // Where the space below is wet too, it is falling.
                flood(wet.getKey(), wet.getValue(), flood.containsKey(wet.getKey().getRelative(0, -1, 0)));
            }
        }
        shine(2.5f, 10);
        int high = 70 + furthest * TILE_TICKS;
        later(high - 20, () -> shine(0, 30));
        for (int at = 10; at < high; at += 4) {
            later(at, () -> blessed.forEach(this::feed));
        }
        for (int at = 0; at < 60; at += 12) {
            float pitch = 0.5f + at / 200f;
            later(at, () -> cauldrons.forEach(cauldron -> world.playSound(cauldron.getLocation(), Sound.ENTITY_GENERIC_SPLASH, 1.2f, pitch)));
        }
        endIn(high + furthest * TILE_TICKS + 24);
    }

    /** One tile of the flood, lower the further it has run. */
    private void flood(Block floor, int far, boolean isFalling) {
        double depth = isFalling ? 1 : Math.max(0.06, 0.55 - 0.45 * far / radius);
        int comes = 10 + far * TILE_TICKS;
        int goes = 60 + radius * TILE_TICKS + far * TILE_TICKS;
        later(comes, () -> {
            // Something may have been put there since.
            if (!floor.isPassable()) {
                return;
            }
            BlockDisplay tile = Shapes.block(floor.getLocation().add(0, 0.03, 0), Material.RED_CONCRETE, Shapes.box(0, 0, 0, 1, 0, 1));
            props.add(tile);
            later(Stage.PERIOD, () -> Shapes.change(tile, Shapes.box(0, 0, 0, 1, depth, 1), 8));
            later(goes - comes, () -> Shapes.change(tile, Shapes.box(0, 0, 0, 1, 0, 1), 14));
            later(goes - comes + 16, tile::remove);
        });
    }

    /** Sheets of blood over all four sides of a cauldron. */
    private void pour(Block cauldron) {
        Location place = cauldron.getLocation();
        double[][] sides = {{0.12, -0.05, 0.76, 0.06}, {0.12, 0.99, 0.76, 0.06}, {-0.05, 0.12, 0.06, 0.76}, {0.99, 0.12, 0.06, 0.76}};
        BlockDisplay top = Shapes.block(place, Material.RED_CONCRETE, Shapes.box(0.05, 0.9, 0.05, 0.9, 0, 0.9));
        props.add(top);
        later(Stage.PERIOD, () -> Shapes.change(top, Shapes.box(-0.05, 0.9, -0.05, 1.1, 0.25, 1.1), 8));
        later(56, () -> Shapes.change(top, Shapes.box(0.05, 0.9, 0.05, 0.9, 0, 0.9), 10));
        for (double[] side : sides) {
            BlockDisplay sheet = Shapes.block(place, Material.RED_CONCRETE, Shapes.box(side[0], 1.05, side[1], side[2], 0, side[3]));
            props.add(sheet);
            later(6, () -> Shapes.change(sheet, Shapes.box(side[0], 0, side[1], side[2], 1.05, side[3]), 8));
            // What is left falls after the rest.
            later(60, () -> Shapes.change(sheet, Shapes.box(side[0], 0, side[1], side[2], 0, side[3]), 10));
        }
        Location above = place.clone().add(0.5, 1.2, 0.5);
        for (int at = 2; at < 56; at += 4) {
            later(at, () -> world.spawnParticle(Particle.BLOCK, above, 25, 0.35, 0.2, 0.35, 0.3, Material.RED_CONCRETE.createBlockData()));
        }
    }

    /** Blood rises from the floor into someone. */
    private void feed(Player player) {
        if (!player.isOnline() || !player.getWorld().equals(world) || player.getLocation().distanceSquared(middle) > 64 * 64) {
            return;
        }
        for (int i = 0; i < 5; i++) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            Location from = player.getLocation().add(random.nextDouble(-4, 4), 0.2, random.nextDouble(-4, 4));
            world.spawnParticle(Particle.TRAIL, from, 2, 0.1, 0, 0.1, 0, new Particle.Trail(player.getLocation().add(0, 1.1, 0), style.dust(), 18));
        }
    }

    /** Ends at once and leaves nothing behind. */
    public void clear() {
        over = true;
        settle(0);
        cues.clear();
        rings.forEach(Ring::remove);
        rings.clear();
        props.forEach(Entity::remove);
        props.clear();
    }
}
