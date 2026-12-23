package com.drewburr.rites.show;

import org.bukkit.Color;
import org.bukkit.Material;

/** The look of a rite. */
public enum Style {
    WORDS(0xFFD97A, 0xFFF3C4, Material.YELLOW_STAINED_GLASS),
    STORM(0x7FDBFF, 0xEAFBFF, Material.LIGHT_BLUE_STAINED_GLASS),
    /** Has no light of its own to send up. */
    DARK(0x9A6BFF, 0xD9C8FF, null),
    SOUL(0x1FC8C0, 0xC8FFF6, Material.CYAN_STAINED_GLASS),
    BLOOD(0xD0101C, 0xFF5A4A, Material.RED_STAINED_GLASS);

    final int color;
    final int highlight;
    final Material beam;

    Style(int color, int highlight, Material beam) {
        this.color = color;
        this.highlight = highlight;
        this.beam = beam;
    }

    Color dust() {
        return Color.fromRGB(color);
    }
}
