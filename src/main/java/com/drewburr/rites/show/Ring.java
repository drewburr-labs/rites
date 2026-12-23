package com.drewburr.rites.show;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

/** Letters of the enchanting table, circling a place. */
final class Ring {
    /** Clients glide between two places for this long, so moving them more often would gain nothing. */
    static final int TURN_TICKS = 10;
    private static final Key RUNES = Key.key("minecraft", "alt");

    private final Location middle;
    private final double radius;
    private final double height;
    private final float scale;
    private final double speed;
    private final List<TextDisplay> runes = new ArrayList<>();
    private int shown;
    private double angle;

    /** @param speed radians each turn, below zero to go the other way */
    Ring(Location middle, double radius, double height, int count, float scale, double speed, Style style, String words) {
        this.middle = middle;
        this.radius = radius;
        this.height = height;
        this.scale = scale;
        this.speed = speed;
        String letters = words.replaceAll("[^A-Za-z]", "").toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < count; i++) {
            String letter = letters.isEmpty() ? "x" : String.valueOf(letters.charAt(i % letters.length()));
            TextColor color = TextColor.color(i % 5 == 0 ? style.highlight : style.color);
            runes.add(text(place(i, count), Component.text(letter, color).font(RUNES)));
        }
    }

    /** Text that is lit without giving light, faces everyone, and has no size yet. */
    static TextDisplay text(Location place, Component text) {
        return place.getWorld().spawn(place, TextDisplay.class, display -> {
            Shapes.prepare(display);
            display.text(text);
            display.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            display.setBillboard(Display.Billboard.CENTER);
            display.setTeleportDuration(TURN_TICKS);
            display.setTransformation(Shapes.sized(0, 0, 0));
        });
    }

    private Location place(int index, int count) {
        double at = angle + 2 * Math.PI * index / count;
        // A slow wave, so that it never looks like a wheel.
        double wave = Math.sin(at * 3 + angle * 2) * scale * 0.25;
        return middle.clone().add(Math.cos(at) * radius, height + wave, Math.sin(at) * radius);
    }

    /** Moves everything on, and shows this share of the letters. */
    void turn(double share, double haste) {
        angle += speed * haste;
        int wanted = (int) Math.round(Math.clamp(share, 0, 1) * runes.size());
        for (int i = 0; i < runes.size(); i++) {
            TextDisplay rune = runes.get(i);
            if (!rune.isValid()) {
                continue;
            }
            rune.teleport(place(i, runes.size()));
            if ((i < wanted) != (i < shown)) {
                size(rune, i < wanted ? scale : 0, 20);
            }
        }
        shown = wanted;
    }

    static void size(Display display, float scale, int ticks) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(Shapes.sized(scale, scale, scale));
    }

    /** Sends every letter outward, or to one place, where it vanishes. */
    void leave(Location target, double spread, int ticks) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (TextDisplay rune : runes) {
            if (!rune.isValid()) {
                continue;
            }
            Location to = target != null ? target.clone() : rune.getLocation().add(
                    (rune.getX() - middle.getX()) * spread + random.nextDouble(-1, 1) * scale,
                    random.nextDouble(-1, 2) * scale, (rune.getZ() - middle.getZ()) * spread + random.nextDouble(-1, 1) * scale);
            rune.setTeleportDuration(Math.min(59, ticks));
            rune.teleport(to);
            size(rune, 0, ticks);
        }
    }

    void remove() {
        runes.forEach(TextDisplay::remove);
        runes.clear();
    }
}
