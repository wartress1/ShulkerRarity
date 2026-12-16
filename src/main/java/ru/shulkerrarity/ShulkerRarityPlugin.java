
package ru.shulkerrarity;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

public final class ShulkerRarityPlugin extends JavaPlugin implements Listener, CommandExecutor {
    private final Map<String, ManagedShulker> managed = new HashMap<>();
    private final Map<String, ArmorStand> holograms = new HashMap<>();
    private final Map<UUID, Boolean> oldGlow = new HashMap<>();
    private final Map<UUID, String> glowingViewers = new HashMap<>();
    private final Map<String, BukkitTask> countdownTasks = new HashMap<>();
    private LootGenerator loot;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loot = new LootGenerator(this);
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("shulkerrarity")).setExecutor(this);
        loadSavedData();
        getLogger().info("ShulkerRarity включён. Используй /shulkerrarity scan для поиска шалкеров.");
        Bukkit.getScheduler().runTaskLater(this, this::scanRegion, 20L);
        Bukkit.getScheduler().runTaskTimer(this, this::updateHolograms, 20L, 20L);
    }

    @Override
    public void onDisable() {
        for (BukkitTask task : countdownTasks.values()) {
            task.cancel();
        }

        for (ArmorStand stand : holograms.values()) {
            if (stand.isValid()) stand.remove();
        }

        for (UUID id : new HashSet<>(oldGlow.keySet())) {
            restoreGlow(id);
        }

        saveSavedData();
    }

    private String key(Location l) {
        return l.getWorld().getName() + ";"
                + l.getBlockX() + ";"
                + l.getBlockY() + ";"
                + l.getBlockZ();
    }

    private boolean isShulker(Material m) {
        return m.name().endsWith("SHULKER_BOX");
    }

    private ProtectedRegion targetRegion(World world) {
        RegionManager manager = WorldGuard.getInstance()
                .getPlatform()
                .getRegionContainer()
                .get(BukkitAdapter.adapt(world));

        return manager == null
                ? null
                : manager.getRegion(getConfig().getString("region", "zamok"));
    }

    private boolean inTargetRegion(Location location) {
        ProtectedRegion region = targetRegion(location.getWorld());
        return region != null
                && region.contains(BukkitAdapter.asBlockVector(location));
    }

    private void scanRegion() {
        String regionName = getConfig().getString("region", "zamok");

        for (World world : Bukkit.getWorlds()) {
            ProtectedRegion region = targetRegion(world);
            if (region == null) continue;

            var min = region.getMinimumPoint();
            var max = region.getMaximumPoint();

            for (int x = min.getBlockX(); x <= max.getBlockX(); x++) {
                for (int y = Math.max(world.getMinHeight(), min.getBlockY());
                     y <= Math.min(world.getMaxHeight() - 1, max.getBlockY()); y++) {

                    for (int z = min.getBlockZ(); z <= max.getBlockZ(); z++) {
                        Block block = world.getBlockAt(x, y, z);

                        if (!isShulker(block.getType())) continue;

                        registerShulker(block);
                    }
                }
            }
        }

        saveSavedData();

        getLogger().info("Сканирование региона " + regionName
                + " завершено. Найдено шалкеров: " + managed.size());
    }

    private void registerShulker(Block block) {
        String k = key(block.getLocation());

        if (managed.containsKey(k)) return;

        Rarity rarity = Rarity.fromBlock(block.getType());

        if (rarity == null) {
            rarity = Rarity.choose(null, this::weight);
        }

        ManagedShulker data = new ManagedShulker(
                block.getLocation(),
                rarity,
                0
        );

        managed.put(k, data);

        if (block.getType() != rarity.block) {
            block.setType(rarity.block, false);
        }

        if (data.readyAtMillis <= System.currentTimeMillis()) {
            setBlockRarityAndLoot(data, rarity, true);
        }
    }

    private int weight(Rarity rarity) {
        return getConfig().getInt(
                "rarity-weights." + rarity.name(),
                rarity.defaultWeight
        );
    }

    private void setBlockRarityAndLoot(
            ManagedShulker data,
            Rarity rarity,
            boolean fill
    ) {
        Block block = data.location.getBlock();

        if (!isShulker(block.getType())) return;

        if (block.getType() != rarity.block) {
            block.setType(rarity.block, false);
        }

        data.rarity = rarity;

        ShulkerBox state = (ShulkerBox) block.getState();

        if (fill) {
            loot.fill(state.getInventory(), rarity);
        }

        state.update(true, false);
    }

    private void beginCooldown(ManagedShulker data) {
        String k = key(data.location);

        Rarity next = Rarity.choose(data.rarity, this::weight);

        data.rarity = next;
        data.readyAtMillis = System.currentTimeMillis()
                + getConfig().getLong("cooldown-seconds", 300) * 1000L;

        closeAllViewers(data.location);

        setBlockRarityAndLoot(data, next, false);

        ArmorStand old = holograms.remove(k);

        if (old != null && old.isValid()) {
            old.remove();
        }

        spawnOrUpdateHologram(data);
        saveSavedData();

        BukkitTask oldTask = countdownTasks.remove(k);

        if (oldTask != null) {
            oldTask.cancel();
        }

        countdownTasks.put(k, Bukkit.getScheduler().runTaskLater(this, () -> {
            Block block = data.location.getBlock();

            if (isShulker(block.getType()) && inTargetRegion(data.location)) {
                setBlockRarityAndLoot(data, next, true);
            }

            data.readyAtMillis = 0;

            ArmorStand stand = holograms.remove(k);

            if (stand != null && stand.isValid()) {
                stand.remove();
            }

            countdownTasks.remove(k);
            saveSavedData();

        }, getConfig().getLong("cooldown-seconds", 300) * 20L));
    }

    private void closeAllViewers(Location location) {
        Block block = location.getBlock();

        if (!(block.getState() instanceof ShulkerBox box)) return;

        Inventory inventory = box.getInventory();

        for (HumanEntity viewer : new ArrayList<>(inventory.getViewers())) {
            viewer.closeInventory();
        }
    }

    // ИСПРАВЛЕНО: больше нет неоднозначного вызова runTask.
    @EventHandler(
            priority = EventPriority.HIGHEST,
            ignoreCancelled = true
    )
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;

        Location location = holderLocation(event.getInventory().getHolder());

        if (location == null) return;

        String k = key(location);
        ManagedShulker data = managed.get(k);

        if (data == null) return;

        if (data.readyAtMillis > System.currentTimeMillis()) {
            event.setCancelled(true);
            return;
        }

        oldGlow.putIfAbsent(
                player.getUniqueId(),
                player.isGlowing()
        );

        player.setGlowing(true);

        glowingViewers.put(player.getUniqueId(), k);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;

        UUID id = player.getUniqueId();
        String k = glowingViewers.get(id);

        if (k != null) {
            glowingViewers.remove(id);
            restoreGlow(id);

            ManagedShulker data = managed.get(k);

            if (data != null) {
                scheduleEmptyCheck(data);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent event) {
        Location location = holderLocation(event.getInventory().getHolder());

        if (location == null) return;

        ManagedShulker data = managed.get(key(location));

        if (data != null) {
            scheduleEmptyCheck(data);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDrag(InventoryDragEvent event) {
        Location location = holderLocation(event.getInventory().getHolder());

        if (location == null) return;

        ManagedShulker data = managed.get(key(location));

        if (data != null) {
            scheduleEmptyCheck(data);
        }
    }

    @EventHandler(
            priority = EventPriority.HIGHEST,
            ignoreCancelled = true
    )
    public void blockUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock() == null) {
            return;
        }

        Block block = event.getClickedBlock();

        ManagedShulker data = managed.get(key(block.getLocation()));

        if (data != null
                && data.readyAtMillis > System.currentTimeMillis()) {
            event.setCancelled(true);
        }
    }

    private void scheduleEmptyCheck(ManagedShulker data) {
        Bukkit.getScheduler().runTask(this, () -> {
            if (data.readyAtMillis > System.currentTimeMillis()) return;

            Block block = data.location.getBlock();

            if (!(block.getState() instanceof ShulkerBox box)) return;

            boolean empty = Arrays.stream(box.getInventory().getContents())
                    .allMatch(item ->
                            item == null || item.getType().isAir()
                    );

            if (empty) {
                beginCooldown(data);
            }
        });
    }

    private Location holderLocation(InventoryHolder holder) {
        if (holder instanceof ShulkerBox box) {
            return box.getBlock().getLocation();
        }

        return null;
    }

    private void restoreGlow(UUID id) {
        Boolean previous = oldGlow.remove(id);
        Player player = Bukkit.getPlayer(id);

        if (player != null && previous != null) {
            player.setGlowing(previous);
        }
    }

    private void spawnOrUpdateHologram(ManagedShulker data) {
        String k = key(data.location);

        ArmorStand stand = holograms.get(k);

        if (stand == null || !stand.isValid()) {
            stand = data.location.getWorld().spawn(
                    data.location.clone().add(0.5, 1.25, 0.5),
                    ArmorStand.class,
                    a -> {
                        a.setInvisible(true);
                        a.setMarker(true);
                        a.setGravity(false);
                        a.setSmall(true);
                        a.setCustomNameVisible(true);
                        a.setPersistent(false);
                    }
            );

            holograms.put(k, stand);
        }

        long seconds = Math.max(
                0,
                (data.readyAtMillis - System.currentTimeMillis() + 999) / 1000
        );

        stand.setCustomName(ChatColor.YELLOW + formatTime(seconds));
    }

    private void updateHolograms() {
        for (ManagedShulker data : managed.values()) {
            if (data.readyAtMillis <= 0) continue;

            if (data.readyAtMillis <= System.currentTimeMillis()) continue;

            spawnOrUpdateHologram(data);
        }
    }

    private String formatTime(long seconds) {
        return String.format(
                "%02d:%02d",
                seconds / 60,
                seconds % 60
        );
    }

    private void loadSavedData() {
        if (!getConfig().isConfigurationSection("managed")) return;

        for (String k : getConfig()
                .getConfigurationSection("managed")
                .getKeys(false)) {

            String[] p = k.split(";");

            if (p.length != 4) continue;

            World world = Bukkit.getWorld(p[0]);

            if (world == null) continue;

            try {
                Location loc = new Location(
                        world,
                        Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]),
                        Integer.parseInt(p[3])
                );

                String path = "managed." + k;

                Rarity rarity = Rarity.valueOf(
                        getConfig().getString(path + ".rarity", "COMMON")
                );

                long ready = getConfig().getLong(path + ".ready-at", 0);

                managed.put(
                        k,
                        new ManagedShulker(loc, rarity, ready)
                );

                if (ready > System.currentTimeMillis()) {
                    Bukkit.getScheduler().runTaskLater(this, () -> {
                        ManagedShulker data = managed.get(k);

                        if (data != null) {
                            Block block = data.location.getBlock();

                            if (isShulker(block.getType())) {
                                setBlockRarityAndLoot(
                                        data,
                                        data.rarity,
                                        true
                                );
                            }

                            data.readyAtMillis = 0;

                            ArmorStand stand = holograms.remove(k);

                            if (stand != null && stand.isValid()) {
                                stand.remove();
                            }

                            saveSavedData();
                        }

                    }, Math.max(
                            1,
                            (ready - System.currentTimeMillis()) / 50L
                    ));
                }

            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void saveSavedData() {
        getConfig().set("managed", null);

        for (Map.Entry<String, ManagedShulker> entry : managed.entrySet()) {
            String path = "managed." + entry.getKey();

            getConfig().set(
                    path + ".rarity",
                    entry.getValue().rarity.name()
            );

            getConfig().set(
                    path + ".ready-at",
                    entry.getValue().readyAtMillis
            );
        }

        saveConfig();
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (!sender.hasPermission("shulkerrarity.admin")) {
            sender.sendMessage(ChatColor.RED + "Нет прав.");
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("scan")) {
            scanRegion();
            sender.sendMessage(
                    ChatColor.GREEN + "Сканирование региона завершено."
            );
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            reloadConfig();

            sender.sendMessage(
                    ChatColor.GREEN
                            + "Конфиг перезагружен. Для повторного поиска используй /shulkerrarity scan."
            );

            return true;
        }

        sender.sendMessage(
                ChatColor.YELLOW
                        + "Использование: /shulkerrarity <scan|reload>"
        );

        return true;
    }
}
