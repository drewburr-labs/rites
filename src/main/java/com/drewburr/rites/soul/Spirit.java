package com.drewburr.rites.soul;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vex;
import org.bukkit.util.Vector;

/** Something hungry between a soul and its body. It turns slowly, so it can be dodged. */
final class Spirit {
    private static final double TOUCH = 1.1;
    /** How much of its course it can change each time it moves. */
    private static final double TURN = 0.09;

    private final Vex vex;
    private final double speed;
    private Vector course = new Vector();

    /** @param speed blocks each time it moves */
    Spirit(Location place, double speed) {
        this.speed = speed;
        vex = place.getWorld().spawn(place, Vex.class, spawned -> {
            spawned.setPersistent(false);
            spawned.setPersistenceRequired(true);
            spawned.setAI(false);
            spawned.setGravity(false);
            spawned.setGlowing(true);
            spawned.setCharging(true);
            spawned.getEquipment().clear();
        });
    }

    boolean isGone() {
        return !vex.isValid();
    }

    boolean is(Entity entity) {
        return vex.equals(entity);
    }

    /** Moves towards a soul. Returns whether it got it. */
    boolean hunt(Player soul) {
        Vector wanted = middle(soul).subtract(middle(vex));
        double distance = wanted.length();
        if (distance > 0.01) {
            wanted.multiply(speed / distance);
        }
        course.multiply(1 - TURN).add(wanted.multiply(TURN));
        Location next = vex.getLocation().add(course);
        next.setDirection(middle(soul).subtract(next.toVector()));
        vex.teleport(next);
        vex.getWorld().spawnParticle(Particle.SOUL, next.clone().add(0, 0.4, 0), 1, 0.1, 0.1, 0.1, 0.01);
        return distance < TOUCH;
    }

    private static Vector middle(Entity entity) {
        return entity.getLocation().toVector().add(new Vector(0, entity.getHeight() / 2, 0));
    }

    void move(Location place) {
        course = new Vector();
        vex.teleport(place);
    }

    void remove() {
        vex.remove();
    }
}
