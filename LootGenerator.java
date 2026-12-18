
package ru.shulkerrarity;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

import java.util.*;

public final class LootGenerator {
    private final ShulkerRarityPlugin plugin;
    private final Random random = new Random();

    public LootGenerator(ShulkerRarityPlugin plugin) {
        this.plugin = plugin;
    }

    public void fill(Inventory inventory, Rarity rarity) {
        inventory.clear();

        List<ItemStack> pool = createPool(rarity);
        if (pool.isEmpty()) return;

        int inventorySize = Math.min(27, inventory.getSize());
        int min = Math.max(1, Math.min(inventorySize,
                plugin.getConfig().getInt("min-filled-slots", 15)));

        int slots = min + random.nextInt(inventorySize - min + 1);

        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < inventorySize; i++) {
            positions.add(i);
        }
        Collections.shuffle(positions, random);

        List<ItemStack> shuffledPool = new ArrayList<>(pool);
        Collections.shuffle(shuffledPool, random);

        int totemBudget = switch (rarity) {
            case EPIC -> 1;
            case MYTHIC -> 5;
            default -> Integer.MAX_VALUE;
        };

        int occupied = 0;

        // Сначала используем все уникальные предметы редкости.
        for (ItemStack template : shuffledPool) {
            if (occupied >= slots) break;

            ItemStack item = createRandomItem(template, rarity);

            if (item == null) {
                if (template.getType() == Material.TOTEM_OF_UNDYING) {
                    continue;
                }
                continue;
            }

            if (item.getType() == Material.TOTEM_OF_UNDYING) {
                if (totemBudget <= 0) continue;
                totemBudget--;
            }

            inventory.setItem(positions.get(occupied), item);
            occupied++;
        }

        // Если уникальных предметов недостаточно — повторяем предметы
        // той же редкости, соблюдая все ограничения.
        int attempts = 0;
        while (occupied < slots && attempts < 1000) {
            attempts++;

            ItemStack template = pool.get(random.nextInt(pool.size()));

            if (template.getType() == Material.TOTEM_OF_UNDYING
                    && totemBudget <= 0) {
                continue;
            }

            ItemStack item = createRandomItem(template, rarity);
            if (item == null) continue;

            if (item.getType() == Material.TOTEM_OF_UNDYING) {
                if (totemBudget <= 0) continue;
                totemBudget--;
            }

            inventory.setItem(positions.get(occupied), item);
            occupied++;
        }
    }

    private ItemStack createRandomItem(ItemStack template, Rarity rarity) {
        if (template == null || template.getType().isAir()) return null;

        Material type = template.getType();

        int max = template.getMaxStackSize();

        if (rarity == Rarity.COMMON) {
            max = 1;
        }

        if (rarity == Rarity.UNCOMMON
                && type == Material.COOKED_BEEF) {
            max = 12;
        }

        if (rarity == Rarity.RARE
                && type == Material.GOLDEN_APPLE) {
            max = 32;
        }

        if ((rarity == Rarity.EPIC || rarity == Rarity.MYTHIC)
                && type == Material.TOTEM_OF_UNDYING) {
            max = 1;
        }

        if (rarity == Rarity.MYTHIC
                && (type == Material.NETHERITE_INGOT
                || type == Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE)) {
            max = 5;
        }

        max = Math.min(max, template.getMaxStackSize());

        ItemStack item = template.clone();
        item.setAmount(max <= 1 ? 1 : 1 + random.nextInt(max));

        return item;
    }

    private List<ItemStack> createPool(Rarity rarity) {
        List<ItemStack> items = new ArrayList<>();

        switch (rarity) {
            case COMMON -> {
                items.add(new ItemStack(Material.DIRT));
                items.add(new ItemStack(Material.STICK));
                items.add(new ItemStack(Material.OAK_LOG));
            }

            case UNCOMMON -> {
                addArmor(items, "IRON");
                addTools(items, "IRON");
                items.add(new ItemStack(Material.COOKED_BEEF));
            }

            case RARE -> {
                items.add(new ItemStack(Material.GOLDEN_APPLE));
                addArmor(items, "DIAMOND");
                addTools(items, "DIAMOND");
                items.add(new ItemStack(Material.DIAMOND));
                items.add(new ItemStack(Material.IRON_INGOT));
                items.add(new ItemStack(Material.COPPER_INGOT));
            }

            case EPIC -> {
                for (Enchantment enchantment : Enchantment.values()) {
                    ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);

                    EnchantmentStorageMeta meta =
                            (EnchantmentStorageMeta) book.getItemMeta();

                    if (meta != null) {
                        meta.addStoredEnchant(
                                enchantment,
                                enchantment.getMaxLevel(),
                                true
                        );
                        book.setItemMeta(meta);
                    }

                    items.add(book);
                }

                items.add(new ItemStack(Material.GUNPOWDER));
                items.add(new ItemStack(Material.TOTEM_OF_UNDYING));
            }

            case MYTHIC -> {
                items.add(new ItemStack(Material.TOTEM_OF_UNDYING));
                items.add(new ItemStack(Material.NETHERITE_INGOT));
                items.add(new ItemStack(Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
                addTools(items, "NETHERITE");
            }

            case LEGENDARY -> {
                addArmor(items, "NETHERITE");
                items.add(new ItemStack(Material.NETHERITE_INGOT));
                items.add(new ItemStack(Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
                items.add(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE));
            }
        }

        return items;
    }

    private void addArmor(List<ItemStack> list, String tier) {
        for (String part : List.of(
                "HELMET",
                "CHESTPLATE",
                "LEGGINGS",
                "BOOTS"
        )) {
            list.add(new ItemStack(Material.valueOf(tier + "_" + part)));
        }
    }

    private void addTools(List<ItemStack> list, String tier) {
        for (String name : List.of(
                "SWORD",
                "PICKAXE",
                "AXE",
                "SHOVEL",
                "HOE"
        )) {
            list.add(new ItemStack(Material.valueOf(tier + "_" + name)));
        }
    }
}
