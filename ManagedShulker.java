package ru.shulkerrarity;

import org.bukkit.Location;

public final class ManagedShulker {
    public final Location location;
    public Rarity rarity;
    public long readyAtMillis;

    public ManagedShulker(Location location, Rarity rarity, long readyAtMillis) {
        this.location = location.getBlock().getLocation();
        this.rarity = rarity;
        this.readyAtMillis = readyAtMillis;
    }
}
