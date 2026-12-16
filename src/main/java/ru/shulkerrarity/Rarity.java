package ru.shulkerrarity;

import org.bukkit.Material;

import java.util.concurrent.ThreadLocalRandom;

public enum Rarity {
    COMMON("Серый", Material.GRAY_SHULKER_BOX, 50),
    UNCOMMON("Зелёный", Material.GREEN_SHULKER_BOX, 40),
    RARE("Голубой", Material.LIGHT_BLUE_SHULKER_BOX, 30),
    EPIC("Фиолетовый", Material.PURPLE_SHULKER_BOX, 20),
    MYTHIC("Красный", Material.RED_SHULKER_BOX, 10),
    LEGENDARY("Жёлтый", Material.YELLOW_SHULKER_BOX, 5);

    public final String display;
    public final Material block;
    public final int defaultWeight;

    Rarity(String display, Material block, int defaultWeight) {
        this.display = display;
        this.block = block;
        this.defaultWeight = defaultWeight;
    }

    public static Rarity fromBlock(Material material) {
        for (Rarity rarity : values()) if (rarity.block == material) return rarity;
        return null;
    }

    public static Rarity choose(Rarity previous, java.util.function.ToIntFunction<Rarity> weights) {
        int total = 0;
        for (Rarity r : values()) if (r != previous) total += Math.max(0, weights.applyAsInt(r));
        if (total <= 0) {
            for (Rarity r : values()) if (r != previous) return r;
        }
        int roll = ThreadLocalRandom.current().nextInt(total);
        for (Rarity r : values()) {
            if (r == previous) continue;
            roll -= Math.max(0, weights.applyAsInt(r));
            if (roll < 0) return r;
        }
        return values()[0] == previous ? values()[1] : values()[0];
    }
}
