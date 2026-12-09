package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class CrateManager {

    private final NovariCratesPlugin plugin;
    private File cratesFile;
    private FileConfiguration cratesConfig;
    private File keysFile;
    private FileConfiguration keysConfig;

    private final Map<String, CrateData> crates = new LinkedHashMap<>();
    private final Map<UUID, Map<String, Integer>> playerKeys = new HashMap<>();

    public CrateManager(NovariCratesPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        plugin.getHologramManager().removeAll();
        crates.clear();
        playerKeys.clear();

        cratesFile = new File(plugin.getDataFolder(), "crates.yml");
        if (!cratesFile.exists()) {
            plugin.saveResource("crates.yml", false);
        }
        cratesConfig = YamlConfiguration.loadConfiguration(cratesFile);

        keysFile = new File(plugin.getDataFolder(), "keys.yml");
        if (!keysFile.exists()) {
            try {
                keysFile.createNewFile();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        keysConfig = YamlConfiguration.loadConfiguration(keysFile);

        loadKeys();
        loadCrates();
    }

    private void loadKeys() {
        ConfigurationSection playersSec = keysConfig.getConfigurationSection("players");
        if (playersSec == null) return;

        for (String uuidStr : playersSec.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                Map<String, Integer> map = new HashMap<>();
                ConfigurationSection cSec = playersSec.getConfigurationSection(uuidStr);
                if (cSec != null) {
                    for (String crateId : cSec.getKeys(false)) {
                        map.put(crateId.toLowerCase(), Math.max(0, cSec.getInt(crateId, 0)));
                    }
                }
                playerKeys.put(uuid, map);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void saveKeys() {
        if (keysConfig == null || keysFile == null) return;
        keysConfig.set("players", null);
        for (Map.Entry<UUID, Map<String, Integer>> entry : playerKeys.entrySet()) {
            String base = "players." + entry.getKey();
            for (Map.Entry<String, Integer> cEntry : entry.getValue().entrySet()) {
                keysConfig.set(base + "." + cEntry.getKey(), Math.max(0, cEntry.getValue()));
            }
        }
        try {
            keysConfig.save(keysFile);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void loadCrates() {
        ConfigurationSection cratesSec = cratesConfig.getConfigurationSection("crates");
        if (cratesSec == null) return;

        for (String id : cratesSec.getKeys(false)) {
            ConfigurationSection sec = cratesSec.getConfigurationSection(id);
            if (sec == null) continue;

            String displayName = sec.getString("display-name", "&6&l" + id.toUpperCase());
            Material mat = Material.matchMaterial(sec.getString("gui-material", "CHEST"));
            if (mat == null) mat = Material.CHEST;
            int slot = sec.getInt("gui-slot", 10);
            List<String> holoLines = sec.getStringList("hologram-lines");
            Location holoLoc = parseLocation(sec.getString("hologram-location", ""));

            List<RewardItem> rewards = new ArrayList<>();
            ConfigurationSection rewSec = sec.getConfigurationSection("rewards");
            if (rewSec != null) {
                for (String rId : rewSec.getKeys(false)) {
                    ConfigurationSection r = rewSec.getConfigurationSection(rId);
                    if (r == null) continue;
                    String rName = r.getString("name", "&fÖdül");
                    Material rMat = Material.matchMaterial(r.getString("material", "DIAMOND"));
                    if (rMat == null) rMat = Material.DIAMOND;
                    int amount = r.getInt("amount", 1);
                    double chance = r.getDouble("chance", 10.0);
                    List<String> cmds = r.getStringList("commands");
                    rewards.add(new RewardItem(rId, rName, rMat, amount, chance, cmds));
                }
            }

            CrateData data = new CrateData(id, displayName, mat, slot, holoLines, holoLoc, rewards);
            crates.put(id.toLowerCase(), data);
            if (holoLoc != null) {
                plugin.getHologramManager().createOrUpdate(data);
            }
        }
    }

    public void setCrateHologram(String crateId, Location loc) {
        CrateData crate = getCrate(crateId);
        if (crate == null) return;
        crate.setHologramLocation(loc);
        cratesConfig.set("crates." + crate.getId() + ".hologram-location", serializeLocation(loc));
        try {
            cratesConfig.save(cratesFile);
        } catch (IOException e) {
            e.printStackTrace();
        }
        plugin.getHologramManager().createOrUpdate(crate);
    }

    private String serializeLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return "";
        return loc.getWorld().getName() + ":" + loc.getX() + ":" + loc.getY() + ":" + loc.getZ();
    }

    private Location parseLocation(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.split(":");
        if (parts.length < 4) return null;
        World world = Bukkit.getWorld(parts[0]);
        if (world == null) return null;
        try {
            double x = Double.parseDouble(parts[1]);
            double y = Double.parseDouble(parts[2]);
            double z = Double.parseDouble(parts[3]);
            return new Location(world, x, y, z);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public CrateData getCrate(String id) {
        if (id == null) return null;
        return crates.get(id.toLowerCase());
    }

    public Collection<CrateData> getAllCrates() {
        return crates.values();
    }

    public int getKeys(UUID uuid, String crateId) {
        return playerKeys.getOrDefault(uuid, Collections.emptyMap()).getOrDefault(crateId.toLowerCase(), 0);
    }

    public void addKeys(UUID uuid, String crateId, int amount) {
        String key = crateId.toLowerCase();
        Map<String, Integer> map = playerKeys.computeIfAbsent(uuid, k -> new HashMap<>());
        int next = Math.max(0, map.getOrDefault(key, 0) + amount);
        map.put(key, next);
        saveKeys();

        Player p = Bukkit.getPlayer(uuid);
        CrateData crate = getCrate(key);
        if (p != null && crate != null) {
            plugin.getHologramManager().updatePlayerLines(p, crate);
        }
    }

    public boolean consumeKey(UUID uuid, String crateId) {
        if (getKeys(uuid, crateId) <= 0) return false;
        addKeys(uuid, crateId, -1);
        return true;
    }

    public RewardItem rollReward(CrateData crate) {
        List<RewardItem> list = crate.getRewards();
        if (list.isEmpty()) return null;

        double total = 0.0;
        for (RewardItem item : list) {
            total += item.getChance();
        }
        double roll = ThreadLocalRandom.current().nextDouble(total);
        double current = 0.0;
        for (RewardItem item : list) {
            current += item.getChance();
            if (roll <= current) {
                return item;
            }
        }
        return list.get(list.size() - 1);
    }

    public void openMainMenu(Player player) {
        int size = plugin.getConfig().getInt("main-menu-size", 27);
        String title = plugin.color(plugin.getConfig().getString("main-menu-title", "&8&lKasalar"));
        Inventory inv = Bukkit.createInventory(null, size, title);

        for (CrateData crate : crates.values()) {
            int keys = getKeys(player.getUniqueId(), crate.getId());
            int slot = Math.min(size - 1, Math.max(0, crate.getGuiSlot()));
            inv.setItem(slot, crate.toMenuIcon(plugin, keys));
        }

        player.openInventory(inv);
    }

    public void openPreviewMenu(Player player, CrateData crate) {
        int size = plugin.getConfig().getInt("preview-menu-size", 54);
        String title = plugin.color("&8İçerik: " + crate.getDisplayName());
        Inventory inv = Bukkit.createInventory(null, size, title);

        int slot = 0;
        for (RewardItem reward : crate.getRewards()) {
            if (slot >= size) break;
            inv.setItem(slot++, reward.toMenuItem(plugin));
        }

        player.openInventory(inv);
    }

    public void giveReward(Player player, RewardItem reward) {
        if (reward == null) return;
        for (String cmd : reward.getCommands()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
        }
        if (reward.getCommands().isEmpty()) {
            ItemStack item = reward.toRewardItem(plugin);
            HashMap<Integer, ItemStack> left = player.getInventory().addItem(item);
            for (ItemStack drop : left.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
            }
        }
        player.sendMessage(plugin.getPrefix() + "&aKazanılan ödül: " + plugin.color(reward.getDisplayName()) + " &7(x" + reward.getAmount() + ")");
    }
}
