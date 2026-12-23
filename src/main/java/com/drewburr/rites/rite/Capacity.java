package com.drewburr.rites.rite;

/** How many items a circle can enhance at once, and what the extra ones cost. */
public record Capacity(int helpersPerExtraItem, int maxItems, double extraItemCost) {
    public Capacity {
        if (helpersPerExtraItem < 1 || maxItems < 1 || extraItemCost < 0) {
            throw new IllegalArgumentException("capacity values are out of range");
        }
    }

    public int items(int helpers) {
        return Math.min(maxItems, 1 + helpers / helpersPerExtraItem);
    }

    public int cost(int baseAmount, int items) {
        return (int) Math.ceil(baseAmount * (1 + (items - 1) * extraItemCost));
    }
}
