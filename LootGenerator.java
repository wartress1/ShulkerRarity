package ru.shulkerrarity;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public final class LootGenerator {
    private final ShulkerRarityPlugin plugin;
    private final Random random = new Random();

    public LootGenerator(ShulkerRarityPlugin plugin) { this.plugin = plugin; }

    public void fill(Inventory inventory, Rarity rarity) {
        inventory.clear();
        List<ItemStack> pool = createPool(rarity);
        int min = Math.max(1, Math.min(27, plugin.getConfig().getInt("min-filled-slots", 15)));
        int slots = min + random.nextInt(28 - min);
        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < 27; i++) positions.add(i);
        Collections.shuffle(positions, random);

        int occupied = 0;
        int totemBudget = rarity == Rarity.EPIC ? 1 : rarity == Rarity.MYTHIC ? 5 : Integer.MAX_VALUE;
        for (ItemStack template : pool) {
            if (occupied >= slots) break;
            if (template == null || template.getType().isAir()) continue;
            ItemStack item = template.clone();
            int max = item.getMaxStackSize();
            if (rarity == Rarity.COMMON) max = 1;
            if (rarity == Rarity.UNCOMMON && item.getType() == Material.COOKED_BEEF) max = 12;
            if (rarity == Rarity.RARE && item.getType() == Material.GOLDEN_APPLE) max = 32;
            if ((rarity == Rarity.EPIC || rarity == Rarity.MYTHIC) && item.getType() == Material.TOTEM_OF_UNDYING) {
                if (totemBudget <= 0) continue;
                max = 1;
                totemBudget--;
            }
            if (rarity == Rarity.MYTHIC &&
                    (item.getType() == Material.NETHERITE_INGOT || item.getType() == Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE)) max = 5;

            int amount = max <= 1 ? 1 : 1 + random.nextInt(Math.min(max, item.getMaxStackSize()));
            item.setAmount(amount);
            inventory.setItem(positions.get(occupied++), item);
        }

        // If a pool had fewer distinct items than the requested slot count, repeat valid rarity items.
        while (occupied < min && !pool.isEmpty()) {
            ItemStack item = pool.get(random.nextInt(pool.size())).clone();
            if (item.getType().isAir()) continue;
            int max = item.getMaxStackSize();
            if (rarity == Rarity.COMMON) max = 1;
            if (rarity == Rarity.UNCOMMON && item.getType() == Material.COOKED_BEEF) max = 12;
            if (rarity == Rarity.RARE && item.getType() == Material.GOLDEN_APPLE) max = 32;
            if (rarity == Rarity.EPIC && item.getType() == Material.TOTEM_OF_UNDYING) continue;
            if (rarity == Rarity.MYTHIC && item.getType() == Material.TOTEM_OF_UNDYING && totemBudget <= 0) continue;
            item.setAmount(max <= 1 ? 1 : 1 + random.nextInt(Math.min(max, item.getMaxStackSize())));
            inventory.setItem(positions.get(occupied++), item);
        }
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
                    EnchantmentStorageMeta meta = (EnchantmentStorageMeta) book.getItemMeta();
                    int level = Math.max(1, enchantment.getMaxLevel());
                    meta.addStoredEnchant(enchantment, level, true);
                    book.setItemMeta(meta);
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
        for (String part : List.of("HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS")) {
            list.add(new ItemStack(Material.valueOf(tier + "_" + part)));
        }
    }

    private void addTools(List<ItemStack> list, String tier) {
        for (String name : List.of("SWORD", "PICKAXE", "AXE", "SHOVEL", "HOE")) {
            list.add(new ItemStack(Material.valueOf(tier + "_" + name)));
        }
    }
}
