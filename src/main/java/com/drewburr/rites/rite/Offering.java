package com.drewburr.rites.rite;

import java.util.Set;
import org.bukkit.Material;
import org.bukkit.entity.Villager;

public record Offering(Material item, int amount, Set<Villager.Profession> professions) {
    public boolean canBeBorneBy(Villager villager) {
        return villager.getProfession() == Villager.Profession.NITWIT || professions.contains(villager.getProfession());
    }
}
