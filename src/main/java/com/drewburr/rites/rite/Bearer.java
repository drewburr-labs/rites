package com.drewburr.rites.rite;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;

/** A helper standing at one point of the circle. */
public final class Bearer {
    private static final double GLIDE = 0.12 * RiteSession.PERIOD;

    private final Point point;
    private final LivingEntity entity;
    private Location destination;
    private boolean wandering;

    Bearer(Point point, LivingEntity entity) {
        this.point = point;
        this.entity = entity;
    }

    public Point point() {
        return point;
    }

    public LivingEntity entity() {
        return entity;
    }

    public Player player() {
        return entity instanceof Player player ? player : null;
    }

    public Villager villager() {
        return entity instanceof Villager villager ? villager : null;
    }

    public boolean isWandering() {
        return wandering;
    }

    void setWandering(boolean wandering) {
        this.wandering = wandering;
        this.destination = null;
    }

    /**
     * Sends a villager somewhere and keeps it there. Its own mind is switched off during a rite, and
     * without this it would be nudged out of place by anyone walking past.
     */
    public void sendTo(Location location) {
        destination = location;
    }

    void move() {
        if (destination == null || wandering || villager() == null) {
            return;
        }
        Location current = entity.getLocation();
        var path = destination.toVector().subtract(current.toVector()).setY(0);
        double distance = path.length();
        if (distance < 0.05) {
            return;
        }
        Location next = current.clone().add(path.clone().multiply(Math.min(GLIDE, distance) / distance));
        next.setDirection(path);
        entity.teleport(next);
    }
}
