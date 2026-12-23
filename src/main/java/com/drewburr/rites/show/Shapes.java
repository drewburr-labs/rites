package com.drewburr.rites.show;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Blocks and text that are only there to be seen. */
final class Shapes {
    private Shapes() {}

    /** Never saved, bright in the dark without lighting anything, and seen from as far as the server allows. */
    static void prepare(Display display) {
        display.setPersistent(false);
        display.setBrightness(new Display.Brightness(15, 15));
        display.setViewRange(8);
        display.setShadowRadius(0);
    }

    static Transformation sized(float x, float y, float z) {
        return new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(x, y, z), new AxisAngle4f());
    }

    /** A box by its lowest corner and its size, counted from where the display stands. */
    static Transformation box(double x, double y, double z, double width, double height, double depth) {
        return new Transformation(new Vector3f((float) x, (float) y, (float) z), new AxisAngle4f(),
                new Vector3f((float) width, (float) height, (float) depth), new AxisAngle4f());
    }

    static BlockDisplay block(Location place, Material material, Transformation shape) {
        return place.getWorld().spawn(place, BlockDisplay.class, display -> {
            prepare(display);
            display.setBlock(material.createBlockData());
            display.setTransformation(shape);
        });
    }

    static void change(Display display, Transformation shape, int ticks) {
        if (display.isValid()) {
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(ticks);
            display.setTransformation(shape);
        }
    }
}
