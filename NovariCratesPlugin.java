package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NovariCratesPlugin extends JavaPlugin implements Listener, TabCompleter {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private final NamespacedKey keyCrateId = new NamespacedKey(this, "crate_id");

    private File cratesFile;
    private FileConfiguration cratesConfig;
    private File dataFile;
    private FileConfiguration dataConfig;

    private final Map<String, CrateEntry> crates = new LinkedHashMap<>();
    private final Map<String, String> blockToCrate = new HashMap<>();
    private final Map<UUID, String> pendingBindCrate = new HashMap<>();

    private HologramBridge hologramBridge;
    private BukkitTask particleTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadCratesFile();
        loadDataFile();
        loadAllCrates();

        this.hologramBridge = new HologramBridge();
        refreshAllHolograms();
        startParticleTask();

        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("kasa") != null) {
            getCommand("kasa").setExecutor(this);
            getCommand("kasa").setTabCompleter(this);
        }

        getLogger().info("NovariCrates aktif edildi! Yuklenen kasa sayisi: " + crates.size());
    }

    @Override
    public void onDisable() {
        if (particleTask != null) {
            particleTask.cancel();
        }
        saveDataFile();
        if (hologramBridge != null) {
            hologramBridge.removeAll();
        }
    }

    private void loadCratesFile() {
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        cratesFile = new File(getDataFolder(), "crates.yml");
        if (!cratesFile.exists()) {
            saveResource("crates.yml", false);
        }
        cratesConfig = YamlConfiguration.loadConfiguration(cratesFile);
    }

    private void saveCratesFile() {
        if (cratesConfig != null && cratesFile != null) {
            try {
                cratesConfig.save(cratesFile);
            } catch (IOException e) {
                getLogger().warning("crates.yml kaydedilemedi: " + e.getMessage());
            }
        }
    }

    private void loadDataFile() {
        dataFile = new File(getDataFolder(), "data.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().warning("data.yml olusturulamadi: " + e.getMessage());
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
    }

    private void saveDataFile() {
        if (dataConfig != null && dataFile != null) {
            try {
                dataConfig.save(dataFile);
            } catch (IOException e) {
                getLogger().warning("data.yml kaydedilemedi: " + e.getMessage());
            }
        }
    }

    private void reloadPluginAll() {
        reloadConfig();
        loadCratesFile();
        loadDataFile();
        if (hologramBridge != null) {
            hologramBridge.removeAll();
        }
        loadAllCrates();
        refreshAllHolograms();
    }

    private void loadAllCrates() {
        crates.clear();
        blockToCrate.clear();

        ConfigurationSection root = cratesConfig.getConfigurationSection("crates");
        if (root == null) {
            createDefaultCratesInConfig();
            root = cratesConfig.getConfigurationSection("crates");
        }
        if (root == null) return;

        for (String id : root.getKeys(false)) {
            ConfigurationSection sec = root.getConfigurationSection(id);
            if (sec == null) continue;

            String lowerId = id.toLowerCase(Locale.ROOT);
            String displayName = sec.getString("display-name", "&e" + id.toUpperCase(Locale.ROOT) + " KASASI");
            Material keyMaterial = parseMaterial(sec.getString("key.material"), Material.TRIPWIRE_HOOK);
            String keyName = sec.getString("key.name", displayName + " &7Anahtari");
            List<String> keyLore = sec.getStringList("key.lore");
            boolean keyGlow = sec.getBoolean("key.glow", true);

            List<String> holoLines = sec.getStringList("hologram.lines");
            if (holoLines.isEmpty()) {
                holoLines = Arrays.asList(
                        displayName,
                        "&fSag-Tik ile Kasayi Ac",
                        "&7Sol-Tik ile Kasayi Goruntule"
                );
            }
            double holoOffsetY = sec.getDouble("hologram.y-offset", 1.85);

            String particleType = sec.getString("particle.type", "FLAME");
            int particleCount = sec.getInt("particle.count", 4);

            List<CrateReward> rewards = new ArrayList<>();
            ConfigurationSection rewardSec = sec.getConfigurationSection("rewards");
            if (rewardSec != null) {
                for (String rKey : rewardSec.getKeys(false)) {
                    ConfigurationSection r = rewardSec.getConfigurationSection(rKey);
                    if (r == null) continue;

                    ItemStack storedItem = r.getItemStack("item");
                    Material rMat = parseMaterial(r.getString("material"), Material.DIAMOND);
                    int amount = Math.max(1, r.getInt("amount", 1));
                    double chance = Math.max(0.01, r.getDouble("chance", 10.0));
                    boolean glow = r.getBoolean("glow", false);
                    boolean giveItem = r.getBoolean("give-item", storedItem != null);
                    List<String> lore = r.getStringList("lore");
                    List<String> commands = r.getStringList("commands");

                    String defaultName = "&f" + rMat.name();
                    if (storedItem != null) {
                        rMat = storedItem.getType();
                        amount = Math.max(1, storedItem.getAmount());
                        if (storedItem.hasItemMeta() && storedItem.getItemMeta().hasDisplayName()) {
                            defaultName = storedItem.getItemMeta().getDisplayName();
                        }
                    }
                    String rName = r.getString("name", defaultName);

                    rewards.add(new CrateReward(rKey, rName, rMat, amount, chance, glow, giveItem, storedItem, lore, commands));
                }
            }

            Location blockLoc = parseLocation(dataConfig.getString("blocks." + lowerId));
            Location holoLoc = parseLocation(dataConfig.getString("holograms." + lowerId));

            CrateEntry entry = new CrateEntry(
                    lowerId, displayName, keyMaterial, keyName, keyLore, keyGlow,
                    holoLines, holoOffsetY, particleType, particleCount, rewards, blockLoc, holoLoc
            );
            crates.put(lowerId, entry);

            if (blockLoc != null) {
                blockToCrate.put(serializeBlockKey(blockLoc), lowerId);
            }
        }
    }

    private void addRewardFromHand(Player player, String crateId, double chance) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand == null || hand.getType() == Material.AIR || hand.getAmount() <= 0) {
            player.sendMessage(colorize("&cOdul olarak eklemek icin elinde bir esya tutmalisin!"));
            return;
        }

        String baseRewardsPath = "crates." + crateId + ".rewards";
        ConfigurationSection sec = cratesConfig.getConfigurationSection(baseRewardsPath);
        int nextIndex = 1;
        if (sec != null) {
            Set<String> keys = sec.getKeys(false);
            nextIndex = keys.size() + 1;
            while (keys.contains("odul" + nextIndex)) {
                nextIndex++;
            }
        }

        String rPath = baseRewardsPath + ".odul" + nextIndex;
        ItemStack clone = hand.clone();
        String itemTitle = "&f" + clone.getType().name();
        if (clone.hasItemMeta() && clone.getItemMeta().hasDisplayName()) {
            itemTitle = clone.getItemMeta().getDisplayName();
        }

        cratesConfig.set(rPath + ".name", itemTitle);
        cratesConfig.set(rPath + ".material", clone.getType().name());
        cratesConfig.set(rPath + ".amount", clone.getAmount());
        cratesConfig.set(rPath + ".chance", chance);
        cratesConfig.set(rPath + ".glow", clone.hasItemMeta() && clone.getItemMeta().hasEnchants());
        cratesConfig.set(rPath + ".give-item", true);
        cratesConfig.set(rPath + ".item", clone);
        cratesConfig.set(rPath + ".lore", Arrays.asList("&7Sans: &e%chance%%"));
        cratesConfig.set(rPath + ".commands", Collections.emptyList());

        saveCratesFile();
        loadAllCrates();

        player.sendMessage(colorize("&a" + crates.get(crateId).getDisplayName() + " &akabasina &f" + clone.getAmount() + "x " + itemTitle + " &aodulu &e%" + String.format(Locale.US, "%.1f", chance) + " &asansla eklendi!"));
    }

    private void removeRewardByIndex(Player player, String crateId, int indexOneBased) {
        String baseRewardsPath = "crates." + crateId + ".rewards";
        ConfigurationSection sec = cratesConfig.getConfigurationSection(baseRewardsPath);
        if (sec == null) {
            player.sendMessage(colorize("&cBu kasada silinecek odul bulunamadi."));
            return;
        }
        List<String> keys = new ArrayList<>(sec.getKeys(false));
        if (indexOneBased < 1 || indexOneBased > keys.size()) {
            player.sendMessage(colorize("&cGecersiz odul numarasi! Toplam odul sayisi: &f" + keys.size()));
            return;
        }
        String targetKey = keys.get(indexOneBased - 1);
        cratesConfig.set(baseRewardsPath + "." + targetKey, null);
        saveCratesFile();
        loadAllCrates();
        player.sendMessage(colorize("&a" + crates.get(crateId).getDisplayName() + " &akabasindan &f#" + indexOneBased + " &anumarali odul silindi."));
    }

    private void createDefaultCratesInConfig() {
        addDefaultCrateTemplate("afk", "&#FFB703&lAFK KASASI", Material.GOLD_BLOCK, "FLAME");
        addDefaultCrateTemplate("nova", "&#00B4D8&lNOVA KASASI", Material.DIAMOND_BLOCK, "END_ROD");
        addDefaultCrateTemplate("kit", "&#90BE6D&lKIT KASASI", Material.EMERALD_BLOCK, "HAPPY_VILLAGER");
        addDefaultCrateTemplate("event", "&#F94144&lEVENT KASASI", Material.REDSTONE_BLOCK, "DRAGON_BREATH");
        addDefaultCrateTemplate("gunluk", "&#E0FBFC&lGUNLUK KASASI", Material.IRON_BLOCK, "CLOUD");
        saveCratesFile();
    }

    private void addDefaultCrateTemplate(String id, String title, Material mat, String particle) {
        String base = "crates." + id;
        cratesConfig.set(base + ".display-name", title);
        cratesConfig.set(base + ".key.material", Material.TRIPWIRE_HOOK.name());
        cratesConfig.set(base + ".key.name", title + " &7Anahtari");
        cratesConfig.set(base + ".key.lore", Arrays.asList(
                "&7Bu anahtari kullanarak",
                title + " &7kutusunu acabilirsin!"
        ));
        cratesConfig.set(base + ".key.glow", true);
        cratesConfig.set(base + ".hologram.y-offset", 1.85);
        cratesConfig.set(base + ".hologram.lines", Arrays.asList(
                title,
                "&fSag-Tik ile Kasayi Ac",
                "&7Sol-Tik ile Kasayi Goruntule"
        ));
        cratesConfig.set(base + ".particle.type", particle);
        cratesConfig.set(base + ".particle.count", 4);

        String r1 = base + ".rewards.odul1";
        cratesConfig.set(r1 + ".name", "&bElmas");
        cratesConfig.set(r1 + ".material", mat.name());
        cratesConfig.set(r1 + ".amount", 4);
        cratesConfig.set(r1 + ".chance", 45.0);
        cratesConfig.set(r1 + ".glow", true);
        cratesConfig.set(r1 + ".give-item", false);
        cratesConfig.set(r1 + ".lore", Arrays.asList("&7Sans: &e%chance%%"));
        cratesConfig.set(r1 + ".commands", Arrays.asList("give %player% diamond 4"));

        String r2 = base + ".rewards.odul2";
        cratesConfig.set(r2 + ".name", "&#FFD166&lOzel Odul");
        cratesConfig.set(r2 + ".material", Material.NETHER_STAR.name());
        cratesConfig.set(r2 + ".amount", 1);
        cratesConfig.set(r2 + ".chance", 15.0);
        cratesConfig.set(r2 + ".glow", true);
        cratesConfig.set(r2 + ".give-item", false);
        cratesConfig.set(r2 + ".lore", Arrays.asList("&7Sans: &e%chance%%"));
        cratesConfig.set(r2 + ".commands", Arrays.asList("eco give %player% 5000"));
    }

    private void refreshAllHolograms() {
        if (hologramBridge == null || !hologramBridge.isAvailable()) return;
        for (CrateEntry crate : crates.values()) {
            Location target = crate.getHoloLocation() != null ? crate.getHoloLocation() :
                    (crate.getBlockLocation() != null ? crate.getBlockLocation().clone().add(0.5, crate.getHoloOffsetY(), 0.5) : null);
            if (target != null) {
                hologramBridge.createOrUpdate("novari_" + crate.getId(), target, crate.getHoloLines());
            }
        }
    }

    private void startParticleTask() {
        if (particleTask != null) {
            particleTask.cancel();
        }
        particleTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (CrateEntry crate : crates.values()) {
                Location blockLoc = crate.getBlockLocation();
                if (blockLoc == null || blockLoc.getWorld() == null) continue;
                if (!blockLoc.getChunk().isLoaded()) continue;

                Location center = blockLoc.clone().add(0.5, 0.55, 0.5);
                Particle p = parseParticle(crate.getParticleType());
                if (p == null) continue;

                double angle = (System.currentTimeMillis() % 3600L) / 3600.0 * Math.PI * 2.0;
                double rx = Math.cos(angle) * 0.65;
                double rz = Math.sin(angle) * 0.65;
                Location ringLoc = center.clone().add(rx, 0.0, rz);

                try {
                    if (p == Particle.DUST) {
                        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 180, 30), 1.15f);
                        blockLoc.getWorld().spawnParticle(p, ringLoc, Math.max(1, crate.getParticleCount()), 0.12, 0.25, 0.12, 0.01, dust);
                    } else {
                        blockLoc.getWorld().spawnParticle(p, ringLoc, Math.max(1, crate.getParticleCount()), 0.15, 0.25, 0.15, 0.01);
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }, 10L, 6L);
    }

    public ItemStack buildCrateKey(CrateEntry crate, int amount) {
        ItemStack item = new ItemStack(crate.getKeyMaterial(), Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(colorize(crate.getKeyName()));
            List<String> lore = new ArrayList<>();
            for (String line : crate.getKeyLore()) {
                lore.add(colorize(line.replace("%crate%", colorize(crate.getDisplayName()))));
            }
            meta.setLore(lore);
            if (crate.isKeyGlow()) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            meta.getPersistentDataContainer().set(keyCrateId, PersistentDataType.STRING, crate.getId());
            item.setItemMeta(meta);
        }
        return item;
    }

    private String getKeyCrateId(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(keyCrateId, PersistentDataType.STRING);
    }

    private void openPreviewMenu(Player player, CrateEntry crate) {
        int size = Math.min(54, Math.max(27, ((crate.getRewards().size() / 9) + 2) * 9));
        String title = colorize("&8" + ChatColor.stripColor(colorize(crate.getDisplayName())) + " &8- Oduller");
        Inventory inv = Bukkit.createInventory(null, size, title);

        int slot = 0;
        int idx = 1;
        for (CrateReward reward : crate.getRewards()) {
            if (slot >= size - 9) break;
            ItemStack icon = reward.getStoredItem() != null ? reward.getStoredItem().clone() : new ItemStack(reward.getMaterial(), reward.getAmount());
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(colorize(reward.getName()));
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                for (String line : reward.getLore()) {
                    lore.add(colorize(line.replace("%chance%", String.format(Locale.US, "%.1f", reward.getChance()))));
                }
                if (reward.getLore().isEmpty()) {
                    lore.add(colorize("&7Sans: &e" + String.format(Locale.US, "%.1f", reward.getChance()) + "%"));
                }
                lore.add(colorize("&8No: #" + idx));
                meta.setLore(lore);
                if (reward.isGlow()) {
                    meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                }
                icon.setItemMeta(meta);
            }
            inv.setItem(slot++, icon);
            idx++;
        }

        ItemStack info = new ItemStack(Material.TRIPWIRE_HOOK);
        ItemMeta infoMeta = info.getItemMeta();
        if (infoMeta != null) {
            infoMeta.setDisplayName(colorize(crate.getDisplayName()));
            infoMeta.setLore(Arrays.asList(
                    colorize("&7Kasayi acmak icin elinde anahtar"),
                    colorize("&7ile kasaya &fSag-Tik &7yapmalisin."),
                    colorize("&7Odul eklemek: &f/kasa oduleykle " + crate.getId() + " <sans>")
            ));
            info.setItemMeta(infoMeta);
        }
        inv.setItem(size - 5, info);

        player.openInventory(inv);
    }

    private void openMainCratesMenu(Player player) {
        int count = crates.size();
        int size = Math.min(54, Math.max(27, ((count / 7) + 3) * 9));
        Inventory inv = Bukkit.createInventory(null, size, colorize("&#FFB703&lNOVARIS KASALARI"));

        int slot = 10;
        for (CrateEntry crate : crates.values()) {
            while (slot % 9 == 0 || slot % 9 == 8) {
                slot++;
            }
            if (slot >= size - 9) break;

            ItemStack item = new ItemStack(crate.getKeyMaterial(), 1);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(colorize(crate.getDisplayName()));
                meta.setLore(Arrays.asList(
                        colorize("&7Bu kasanin icerigini incelemek"),
                        colorize("&7icin bu simgeye tikla."),
                        "",
                        colorize("&eSol-Tik: &fOdulleri Goruntule")
                ));
                if (crate.isKeyGlow()) {
                    meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                }
                meta.getPersistentDataContainer().set(keyCrateId, PersistentDataType.STRING, crate.getId());
                item.setItemMeta(meta);
            }
            inv.setItem(slot++, item);
        }

        player.openInventory(inv);
    }

    private void tryOpenCrate(Player player, CrateEntry crate, Location effectLoc) {
        if (crate.getRewards().isEmpty()) {
            player.sendMessage(colorize("&cBu kasada henuz odul tanimli degil! &7(/kasa oduleykle " + crate.getId() + " <sans>)"));
            return;
        }

        ItemStack hand = player.getInventory().getItemInMainHand();
        String handCrateId = getKeyCrateId(hand);
        if (handCrateId == null || !handCrateId.equalsIgnoreCase(crate.getId())) {
            player.sendMessage(colorize("&cBu kasayi acmak icin elinde " + crate.getDisplayName() + " &canahtari olmali!"));
            player.sendMessage(colorize("&7Odulleri gormek icin &fSol-Tik &7yapabilirsin."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            return;
        }

        if (hand.getAmount() > 1) {
            hand.setAmount(hand.getAmount() - 1);
        } else {
            player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        }

        CrateReward won = rollReward(crate.getRewards());
        if (won == null) {
            won = crate.getRewards().get(0);
        }

        if (won.isGiveItem() && won.getStoredItem() != null) {
            HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(won.getStoredItem().clone());
            for (ItemStack extra : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), extra);
            }
        }

        for (String rawCmd : won.getCommands()) {
            String cmd = rawCmd.replace("%player%", player.getName())
                    .replace("%crate%", ChatColor.stripColor(colorize(crate.getDisplayName())));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }

        player.sendMessage(colorize("&a" + ChatColor.stripColor(colorize(crate.getDisplayName())) + " &7acildi! Kazandigin odul: " + won.getName()));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.25f);

        if (effectLoc != null && effectLoc.getWorld() != null) {
            effectLoc.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, effectLoc.clone().add(0.5, 1.0, 0.5), 25, 0.35, 0.45, 0.35, 0.08);
        }
    }

    private CrateReward rollReward(List<CrateReward> rewards) {
        double totalWeight = 0.0;
        for (CrateReward r : rewards) {
            totalWeight += Math.max(0.0, r.getChance());
        }
        if (totalWeight <= 0.0) {
            return rewards.get(ThreadLocalRandom.current().nextInt(rewards.size()));
        }
        double pick = ThreadLocalRandom.current().nextDouble(totalWeight);
        double current = 0.0;
        for (CrateReward r : rewards) {
            current += Math.max(0.0, r.getChance());
            if (pick <= current) {
                return r;
            }
        }
        return rewards.get(rewards.size() - 1);
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;

        Player player = event.getPlayer();
        String pendingId = pendingBindCrate.remove(player.getUniqueId());
        if (pendingId != null) {
            event.setCancelled(true);
            CrateEntry crate = crates.get(pendingId);
            if (crate == null) return;

            Location loc = clicked.getLocation();
            String oldKey = serializeBlockKey(crate.getBlockLocation());
            if (oldKey != null) {
                blockToCrate.remove(oldKey);
            }
            crate.setBlockLocation(loc);
            blockToCrate.put(serializeBlockKey(loc), crate.getId());
            dataConfig.set("blocks." + crate.getId(), serializeLocation(loc));

            if (crate.getHoloLocation() == null) {
                Location holoLoc = loc.clone().add(0.5, crate.getHoloOffsetY(), 0.5);
                crate.setHoloLocation(holoLoc);
                dataConfig.set("holograms." + crate.getId(), serializeLocation(holoLoc));
            }
            saveDataFile();
            refreshAllHolograms();

            player.sendMessage(colorize("&a" + crate.getDisplayName() + " &akasa blogu basariyla ayarlandi!"));
            return;
        }

        String crateId = blockToCrate.get(serializeBlockKey(clicked.getLocation()));
        if (crateId == null) return;

        CrateEntry crate = crates.get(crateId);
        if (crate == null) return;

        event.setCancelled(true);
        Action action = event.getAction();

        if (action == Action.LEFT_CLICK_BLOCK) {
            openPreviewMenu(player, crate);
        } else if (action == Action.RIGHT_CLICK_BLOCK) {
            tryOpenCrate(player, crate, clicked.getLocation());
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        String plainTitle = ChatColor.stripColor(title);
        if (plainTitle.equals("NOVARIS KASALARI") || plainTitle.endsWith("- Oduller")) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            String id = getKeyCrateId(clicked);
            if (id != null && crates.containsKey(id)) {
                openPreviewMenu(player, crates.get(id));
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("kasa")) return false;

        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(colorize("&cBu komut sadece oyuncular icindir."));
                return true;
            }
            openMainCratesMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            if (!sender.hasPermission("novaricrates.admin")) {
                sender.sendMessage(colorize("&cYetkin yok."));
                return true;
            }
            reloadPluginAll();
            sender.sendMessage(colorize("&aNovariCrates yapilandirmasi ve hologramlari yenilendi!"));
            return true;
        }

        if (sub.equals("odulekle") || sub.equals("addreward")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(colorize("&cBu komut sadece oyuncular icindir."));
                return true;
            }
            if (!player.hasPermission("novaricrates.admin")) {
                player.sendMessage(colorize("&cYetkin yok."));
                return true;
            }
            if (args.length < 3) {
                player.sendMessage(colorize("&eKullanim: /kasa oduleykle <kasa> <sans>"));
                return true;
            }
            String id = args[1].toLowerCase(Locale.ROOT);
            if (!crates.containsKey(id)) {
                player.sendMessage(colorize("&cBoyle bir kasa bulunamadi: &f" + id));
                return true;
            }
            double chance;
            try {
                chance = Double.parseDouble(args[2].replace(',', '.'));
            } catch (NumberFormatException e) {
                player.sendMessage(colorize("&cSans degeri sayi olmali (ornek: 25 veya 12.5)."));
                return true;
            }
            if (chance <= 0) {
                player.sendMessage(colorize("&cSans degeri 0'dan buyuk olmali."));
                return true;
            }
            addRewardFromHand(player, id, chance);
            return true;
        }

        if (sub.equals("odulsil") || sub.equals("removereward")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(colorize("&cBu komut sadece oyuncular icindir."));
                return true;
            }
            if (!player.hasPermission("novaricrates.admin")) {
                player.sendMessage(colorize("&cYetkin yok."));
                return true;
            }
            if (args.length < 3) {
                player.sendMessage(colorize("&eKullanim: /kasa odulsil <kasa> <numara>"));
                return true;
            }
            String id = args[1].toLowerCase(Locale.ROOT);
            if (!crates.containsKey(id)) {
                player.sendMessage(colorize("&cBoyle bir kasa bulunamadi: &f" + id));
                return true;
            }
            int idx;
            try {
                idx = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                player.sendMessage(colorize("&cOdul numarasi tam sayi olmali."));
                return true;
            }
            removeRewardByIndex(player, id, idx);
            return true;
        }

        if (sub.equals("blokayarla") || sub.equals("setblock")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(colorize("&cBu komut sadece oyuncular icindir."));
                return true;
            }
            if (!player.hasPermission("novaricrates.admin")) {
                player.sendMessage(colorize("&cYetkin yok."));
                return true;
            }
            if (args.length < 2) {
                player.sendMessage(colorize("&eKullanim: /kasa blokayarla <kasa>"));
                return true;
            }
            String id = args[1].toLowerCase(Locale.ROOT);
            if (!crates.containsKey(id)) {
                player.sendMessage(colorize("&cBoyle bir kasa bulunamadi: &f" + id));
                return true;
            }
            pendingBindCrate.put(player.getUniqueId(), id);
            player.sendMessage(colorize("&eSimdi &f" + crates.get(id).getDisplayName() + " &eicin ayarlamak istedigin bloga tikla!"));
            return true;
        }

        if (sub.equals("holo") || sub.equals("hologram")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(colorize("&cBu komut sadece oyuncular icindir."));
                return true;
            }
            if (!player.hasPermission("novaricrates.admin")) {
                player.sendMessage(colorize("&cYetkin yok."));
                return true;
            }
            if (args.length < 2) {
                player.sendMessage(colorize("&eKullanim: /kasa holo <kasa>"));
                return true;
            }
            String id = args[1].toLowerCase(Locale.ROOT);
            CrateEntry crate = crates.get(id);
            if (crate == null) {
                player.sendMessage(colorize("&cBoyle bir kasa bulunamadi: &f" + id));
                return true;
            }
            Location loc = player.getLocation().clone().add(0, 1.4, 0);
            crate.setHoloLocation(loc);
            dataConfig.set("holograms." + id, serializeLocation(loc));
            saveDataFile();
            refreshAllHolograms();
            player.sendMessage(colorize("&a" + crate.getDisplayName() + " &ahologram konumu ayarlandi!"));
            return true;
        }

        if (sub.equals("anahtarver") || sub.equals("givekey")) {
            if (!sender.hasPermission("novaricrates.admin")) {
                sender.sendMessage(colorize("&cYetkin yok."));
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage(colorize("&eKullanim: /kasa anahtarver <oyuncu> <kasa> [miktar]"));
                return true;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(colorize("&cOyuncu bulunamadi: &f" + args[1]));
                return true;
            }
            String id = args[2].toLowerCase(Locale.ROOT);
            CrateEntry crate = crates.get(id);
            if (crate == null) {
                sender.sendMessage(colorize("&cBoyle bir kasa bulunamadi: &f" + id));
                return true;
            }
            int amount = 1;
            if (args.length >= 4) {
                try {
                    amount = Math.max(1, Integer.parseInt(args[3]));
                } catch (NumberFormatException ignored) {
                }
            }
            ItemStack keyItem = buildCrateKey(crate, amount);
            HashMap<Integer, ItemStack> leftover = target.getInventory().addItem(keyItem);
            for (ItemStack extra : leftover.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), extra);
            }
            sender.sendMessage(colorize("&a" + target.getName() + " &7adli oyuncuya &fx" + amount + " " + crate.getDisplayName() + " &7anahtari verildi."));
            target.sendMessage(colorize("&aSana &fx" + amount + " " + crate.getDisplayName() + " &aanahtari verildi!"));
            return true;
        }

        if (sub.equals("bak") || sub.equals("preview")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(colorize("&cBu komut sadece oyuncular icindir."));
                return true;
            }
            if (args.length < 2) {
                player.sendMessage(colorize("&eKullanim: /kasa bak <kasa>"));
                return true;
            }
            CrateEntry crate = crates.get(args[1].toLowerCase(Locale.ROOT));
            if (crate == null) {
                player.sendMessage(colorize("&cBoyle bir kasa bulunamadi."));
                return true;
            }
            openPreviewMenu(player, crate);
            return true;
        }

        sender.sendMessage(colorize("&eKomutlar: &f/kasa, /kasa bak <kasa>, /kasa oduleykle <kasa> <sans>, /kasa odulsil <kasa> <no>, /kasa blokayarla <kasa>, /kasa holo <kasa>, /kasa anahtarver <oyuncu> <kasa> [miktar], /kasa reload"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("kasa")) return Collections.emptyList();
        if (args.length == 1) {
            return filterPrefix(Arrays.asList("bak", "odulekle", "odulsil", "blokayarla", "holo", "anahtarver", "reload"), args[0]);
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("bak") || sub.equals("odulekle") || sub.equals("odulsil") || sub.equals("blokayarla") || sub.equals("holo")) {
                return filterPrefix(new ArrayList<>(crates.keySet()), args[1]);
            }
            if (sub.equals("anahtarver")) {
                List<String> names = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
                return filterPrefix(names, args[1]);
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("anahtarver")) {
            return filterPrefix(new ArrayList<>(crates.keySet()), args[2]);
        }
        return Collections.emptyList();
    }

    private List<String> filterPrefix(List<String> list, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String s : list) {
            if (s.toLowerCase(Locale.ROOT).startsWith(lower)) out.add(s);
        }
        return out;
    }

    public static String colorize(String text) {
        if (text == null) return "";
        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                replacement.append('§').append(c);
            }
            matcher.appendReplacement(buffer, replacement.toString());
        }
        matcher.appendTail(buffer);
        return ChatColor.translateAlternateColorCodes('&', buffer.toString());
    }

    private Material parseMaterial(String name, Material fallback) {
        if (name == null) return fallback;
        Material m = Material.matchMaterial(name.toUpperCase(Locale.ROOT));
        return m != null ? m : fallback;
    }

    private Particle parseParticle(String name) {
        if (name == null) return Particle.FLAME;
        try {
            return Particle.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Particle.FLAME;
        }
    }

    private String serializeBlockKey(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return loc.getWorld().getName() + ":" + loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
    }

    private String serializeLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return loc.getWorld().getName() + ";" + loc.getX() + ";" + loc.getY() + ";" + loc.getZ();
    }

    private Location parseLocation(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        String[] parts = raw.split(";");
        if (parts.length < 4) return null;
        var world = Bukkit.getWorld(parts[0]);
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

    private static class CrateEntry {
        private final String id;
        private final String displayName;
        private final Material keyMaterial;
        private final String keyName;
        private final List<String> keyLore;
        private final boolean keyGlow;
        private final List<String> holoLines;
        private final double holoOffsetY;
        private final String particleType;
        private final int particleCount;
        private final List<CrateReward> rewards;
        private Location blockLocation;
        private Location holoLocation;

        public CrateEntry(String id, String displayName, Material keyMaterial, String keyName,
                          List<String> keyLore, boolean keyGlow, List<String> holoLines, double holoOffsetY,
                          String particleType, int particleCount, List<CrateReward> rewards,
                          Location blockLocation, Location holoLocation) {
            this.id = id;
            this.displayName = displayName;
            this.keyMaterial = keyMaterial;
            this.keyName = keyName;
            this.keyLore = keyLore;
            this.keyGlow = keyGlow;
            this.holoLines = holoLines;
            this.holoOffsetY = holoOffsetY;
            this.particleType = particleType;
            this.particleCount = particleCount;
            this.rewards = rewards;
            this.blockLocation = blockLocation;
            this.holoLocation = holoLocation;
        }

        public String getId() { return id; }
        public String getDisplayName() { return displayName; }
        public Material getKeyMaterial() { return keyMaterial; }
        public String getKeyName() { return keyName; }
        public List<String> getKeyLore() { return keyLore; }
        public boolean isKeyGlow() { return keyGlow; }
        public List<String> getHoloLines() { return holoLines; }
        public double getHoloOffsetY() { return holoOffsetY; }
        public String getParticleType() { return particleType; }
        public int getParticleCount() { return particleCount; }
        public List<CrateReward> getRewards() { return rewards; }
        public Location getBlockLocation() { return blockLocation; }
        public void setBlockLocation(Location blockLocation) { this.blockLocation = blockLocation; }
        public Location getHoloLocation() { return holoLocation; }
        public void setHoloLocation(Location holoLocation) { this.holoLocation = holoLocation; }
    }

    private static class CrateReward {
        private final String id;
        private final String name;
        private final Material material;
        private final int amount;
        private final double chance;
        private final boolean glow;
        private final boolean giveItem;
        private final ItemStack storedItem;
        private final List<String> lore;
        private final List<String> commands;

        public CrateReward(String id, String name, Material material, int amount, double chance,
                           boolean glow, boolean giveItem, ItemStack storedItem,
                           List<String> lore, List<String> commands) {
            this.id = id;
            this.name = name;
            this.material = material;
            this.amount = amount;
            this.chance = chance;
            this.glow = glow;
            this.giveItem = giveItem;
            this.storedItem = storedItem;
            this.lore = lore;
            this.commands = commands;
        }

        public String getName() { return name; }
        public Material getMaterial() { return material; }
        public int getAmount() { return amount; }
        public double getChance() { return chance; }
        public boolean isGlow() { return glow; }
        public boolean isGiveItem() { return giveItem; }
        public ItemStack getStoredItem() { return storedItem; }
        public List<String> getLore() { return lore; }
        public List<String> getCommands() { return commands; }
    }

    private static class HologramBridge {
        private final boolean available;
        private Object apiInstance;
        private Method getHologramMethod;
        private Method removeHologramMethod;
        private Method createHologramMethod;
        private Method addLineMethod;
        private final Map<String, Object> createdHolograms = new HashMap<>();

        public HologramBridge() {
            boolean ok = false;
            try {
                if (Bukkit.getPluginManager().getPlugin("DecentHolograms") != null) {
                    Class<?> dhApiClass = Class.forName("eu.decentsoftware.holograms.api.DHAPI");
                    this.getHologramMethod = dhApiClass.getMethod("getHologram", String.class);
                    this.removeHologramMethod = dhApiClass.getMethod("removeHologram", String.class);
                    this.createHologramMethod = dhApiClass.getMethod("createHologram", String.class, Location.class);
                    this.addLineMethod = dhApiClass.getMethod("addHologramLine", Class.forName("eu.decentsoftware.holograms.api.holograms.Hologram"), String.class);
                    ok = true;
                }
            } catch (Throwable ignored) {
                ok = false;
            }
            this.available = ok;
        }

        public boolean isAvailable() {
            return available;
        }

        public void createOrUpdate(String name, Location loc, List<String> lines) {
            if (!available || loc == null || loc.getWorld() == null) return;
            try {
                Object existing = getHologramMethod.invoke(apiInstance, name);
                if (existing != null) {
                    removeHologramMethod.invoke(apiInstance, name);
                }
                Object holo = createHologramMethod.invoke(apiInstance, name, loc);
                if (holo != null) {
                    for (String line : lines) {
                        addLineMethod.invoke(apiInstance, holo, colorize(line));
                    }
                    createdHolograms.put(name, holo);
                }
            } catch (Throwable ignored) {
            }
        }

        public void removeAll() {
            if (!available) return;
            for (String name : new ArrayList<>(createdHolograms.keySet())) {
                try {
                    if (getHologramMethod.invoke(apiInstance, name) != null) {
                        removeHologramMethod.invoke(apiInstance, name);
                    }
                } catch (Throwable ignored) {
                }
            }
            createdHolograms.clear();
        }
    }
}
