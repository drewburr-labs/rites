package com.drewburr.rites.rite;

import java.util.List;
import org.bukkit.inventory.ItemStack;

/** Something with instructions that can be listed, described and written down. */
public interface Guide {
    String name();

    /** Plain instructions, for administrators. Players are meant to work it out. */
    List<String> describe();

    ItemStack book();
}
