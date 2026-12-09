package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

public class NovariCratesPlugin extends JavaPlugin implements Listener, TabCompleter {

    private static final String TITLE_MAIN = "Novaris Crates > Editor";
    private static final String TITLE_CRATES = "Editor > Crates";
    private static final String TITLE_CRATE_PREFIX = "Editor > ... > Crate: ";
    private static final String TITLE_REWARDS_PREFIX = "Editor > Oduller: ";
    private static final String TITLE_KEY_PREFIX = "Editor > Anahtar: ";
    private static final String TITLE_PREVIEW_PREFIX = "Onizle: ";
    private static final int KEY_DROP_SLOT = 13;

    private File cratesFile;
    private FileConfiguration cratesConfig;
    private NamespacedKey crateItemKey;
    private NamespacedKey keyIdTag;
    private NamespacedKey holoCrateKey;

    private final Map<String, List<ItemStack>> crateRewards = new LinkedHashMap<>();
    private final Map<String, ItemStack> crateKeyItems = new LinkedHashMap<>();
    private final Map<String, Material> crateIcons = new LinkedHashMap<>();
    private final Map<String, String> crateDisplayNames = new LinkedHashMap<>();
    private final Map<String, Boolean> crateEnabled = new LinkedHashMap<>();
    private final Map<String, Boolean> cratePreviewReward = new LinkedHashMap<>();
    private final Map<String, Boolean> crateHologramEnabled = new LinkedHashMap<>();
    private final Map<String, String> crateRewardMode = new LinkedHashMap<>();
    private final Map<String, String> crateEngineMode = new LinkedHashMap<>();
    private final Map<String, String> cratePreviewMenu = new LinkedHashMap<>();
    private final Map<String, Location> crateBlocks = new LinkedHashMap<>();

    private final Map<UUID, String> chatPromptMode = new HashMap<>();
    private final Map<UUID, String> chatPromptCrate = new HashMap<>();
    private final Map<UUID, String> awaitingBlockAttach = new HashMap<>();
    private final Map<UUID, Long> lastInteractTime = new HashMap<>();

    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "oluştur", "sil", "edit", "kasaver", "anahtarver", "ödül", "ödülver", "önizle", "reload", "yenile"
    );

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.cratesFile = new File(getDataFolder(), "crates.yml");
        this.crateItemKey = new NamespacedKey(this, "crate_id");
        this.keyIdTag = new NamespacedKey(this, "custom_key_crate_id");
        this.holoCrateKey = new NamespacedKey(this, "holo_crate_id");

        loadCrates();
        refreshAllHolograms();

        if (getCommand("kasa") != null) {
            getCommand("kasa").setExecutor(this);
            getCommand("kasa").setTabCompleter(this);
        }

        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("NovariCrates aktif edildi!");
    }

    @Override
    public void onDisable() {
        saveCrates();
        removeAllSpawnedHolograms();
        getLogger().info("NovariCrates kapatildi.");
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    private String strip(String text) {
        return ChatColor.stripColor(text == null ? "" : text);
    }

    private String getPrefix() {
        return color(getConfig().getString("prefix", "&6&lNOVARIS KASA &8»&7 "));
    }

    private String msg(String path, String def) {
        String raw = getConfig().getString("messages." + path);
        if (raw == null || raw.isBlank()) {
            raw = def;
        }
        return getPrefix() + color(raw);
    }

    private void reloadAll() {
        reloadConfig();
        removeAllSpawnedHolograms();
        loadCrates();
        refreshAllHolograms();
    }

    private void loadCrates() {
        if (!cratesFile.exists()) {
            saveResource("crates.yml", false);
        }
        cratesConfig = YamlConfiguration.loadConfiguration(cratesFile);
        crateRewards.clear();
        crateKeyItems.clear();
        crateIcons.clear();
        crateDisplayNames.clear();
        crateEnabled.clear();
        cratePreviewReward.clear();
        crateHologramEnabled.clear();
        crateRewardMode.clear();
        crateEngineMode.clear();
        cratePreviewMenu.clear();
        crateBlocks.clear();

        ConfigurationSection section = cratesConfig.getConfigurationSection("crates");
        if (section == null) return;

        for (String crateName : section.getKeys(false)) {
            String key = crateName.toLowerCase(Locale.ROOT);
            String matName = section.getString(crateName + ".icon", "CHEST");
            Material icon = Material.matchMaterial(matName);
            crateIcons.put(key, icon != null ? icon : Material.CHEST);

            String defaultDisplay = "&3&l" + key.toUpperCase(Locale.ROOT);
            crateDisplayNames.put(key, section.getString(crateName + ".display-name", defaultDisplay));
            crateEnabled.put(key, section.getBoolean(crateName + ".enabled", true));
            cratePreviewReward.put(key, section.getBoolean(crateName + ".preview-reward", false));
            crateHologramEnabled.put(key, section.getBoolean(crateName + ".hologram", false));
            crateRewardMode.put(key, section.getString(crateName + ".reward-mode", "Random"));
            crateEngineMode.put(key, section.getString(crateName + ".engine-mode", "Vanilla Block"));
            cratePreviewMenu.put(key, section.getString(crateName + ".preview-menu", "default_rewards_preview"));

            ItemStack savedKey = section.getItemStack(crateName + ".key-item");
            if (savedKey != null && !savedKey.getType().isAir()) {
                crateKeyItems.put(key, tagKeyItem(key, savedKey));
            } else {
                crateKeyItems.put(key, buildDefaultKeyItem(key, 1));
            }

            Object locObj = section.get(crateName + ".block");
            if (locObj instanceof Location loc) {
                crateBlocks.put(key, loc);
            }

            List<ItemStack> items = new ArrayList<>();
            List<?> rawList = section.getList(crateName + ".rewards");
            if (rawList != null) {
                for (Object obj : rawList) {
                    if (obj instanceof ItemStack stack) {
                        items.add(stack.clone());
                    }
                }
            }
            crateRewards.put(key, items);
        }
    }

    private void saveCrates() {
        if (cratesConfig == null) return;
        cratesConfig.set("crates", null);
        for (Map.Entry<String, List<ItemStack>> entry : crateRewards.entrySet()) {
            String crate = entry.getKey();
            String base = "crates." + crate;
            cratesConfig.set(base + ".icon", crateIcons.getOrDefault(crate, Material.CHEST).name());
            cratesConfig.set(base + ".display-name", crateDisplayNames.getOrDefault(crate, crate));
            cratesConfig.set(base + ".enabled", crateEnabled.getOrDefault(crate, true));
            cratesConfig.set(base + ".preview-reward", cratePreviewReward.getOrDefault(crate, false));
            cratesConfig.set(base + ".hologram", crateHologramEnabled.getOrDefault(crate, false));
            cratesConfig.set(base + ".reward-mode", crateRewardMode.getOrDefault(crate, "Random"));
            cratesConfig.set(base + ".engine-mode", crateEngineMode.getOrDefault(crate, "Vanilla Block"));
            cratesConfig.set(base + ".preview-menu", cratePreviewMenu.getOrDefault(crate, "default_rewards_preview"));
            cratesConfig.set(base + ".key-item", getKeyTemplate(crate, 1));
            if (crateBlocks.containsKey(crate)) {
                cratesConfig.set(base + ".block", crateBlocks.get(crate));
            }
            cratesConfig.set(base + ".rewards", entry.getValue());
        }
        try {
            cratesConfig.save(cratesFile);
        } catch (IOException e) {
            getLogger().severe("crates.yml kaydedilemedi: " + e.getMessage());
        }
    }

    // --- HOLOGRAM YONETIMI (3 SATIR + %name% + TURKUAZ RENK) ---
    private void removeCrateHologram(String crateId) {
        String key = crateId.toLowerCase(Locale.ROOT);
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof ArmorStand stand) {
                    String tag = stand.getPersistentDataContainer().get(holoCrateKey, PersistentDataType.STRING);
                    if (key.equals(tag)) {
                        stand.remove();
                    }
                }
            }
        }
    }

    private void removeAllSpawnedHolograms() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof ArmorStand stand) {
                    if (stand.getPersistentDataContainer().has(holoCrateKey, PersistentDataType.STRING)) {
                        stand.remove();
                    }
                }
            }
        }
    }

    private String formatHologramTitle(String crateId) {
        String key = crateId.toLowerCase(Locale.ROOT);
        String rawName = crateDisplayNames.getOrDefault(key, key.toUpperCase(Locale.ROOT));
        String cleanedName = strip(color(rawName));
        if (cleanedName == null || cleanedName.isBlank()) {
            cleanedName = key.toUpperCase(Locale.ROOT);
        }
        String template = getConfig().getString("hologram.title-format", "&3&l%name% KASASI");
        return color(template.replace("%name%", cleanedName));
    }

    private void spawnHoloLine(World world, Location loc, String text, String crateKey) {
        world.spawn(loc, ArmorStand.class, as -> {
            as.setVisible(false);
            as.setGravity(false);
            as.setMarker(true);
            as.setInvulnerable(true);
            as.setSmall(true);
            as.setCustomNameVisible(true);
            as.setCustomName(text);
            as.getPersistentDataContainer().set(holoCrateKey, PersistentDataType.STRING, crateKey);
        });
    }

    private void refreshCrateHologram(String crateId) {
        String key = crateId.toLowerCase(Locale.ROOT);
        removeCrateHologram(key);

        if (!crateHologramEnabled.getOrDefault(key, false)) return;
        Location blockLoc = crateBlocks.get(key);
        if (blockLoc == null || blockLoc.getWorld() == null) return;

        World world = blockLoc.getWorld();
        double baseX = blockLoc.getBlockX() + 0.5;
        double baseY = blockLoc.getBlockY() + 1.05;
        double baseZ = blockLoc.getBlockZ() + 0.5;

        String line1 = color(getConfig().getString("hologram.line-2", "&3Açmak İçin &3&nSağ Tıkla!"));
        String line2 = color(getConfig().getString("hologram.line-3", "&3İncelemek İçin &3&nSol Tıkla"));
        String line3 = formatHologramTitle(key);

        spawnHoloLine(world, new Location(world, baseX, baseY, baseZ), line2, key);
        spawnHoloLine(world, new Location(world, baseX, baseY + 0.28, baseZ), line1, key);
        spawnHoloLine(world, new Location(world, baseX, baseY + 0.58, baseZ), line3, key);
    }

    private void refreshAllHolograms() {
        for (String key : crateRewards.keySet()) {
            refreshCrateHologram(key);
        }
    }

    private boolean crateExists(String name) {
        return crateRewards.containsKey(name.toLowerCase(Locale.ROOT));
    }

    private boolean createCrate(String name, Material icon) {
        String key = name.toLowerCase(Locale.ROOT);
        if (crateRewards.containsKey(key)) return false;
        crateIcons.put(key, icon == null ? Material.CHEST : icon);
        crateDisplayNames.put(key, "&3&l" + key.toUpperCase(Locale.ROOT));
        crateKeyItems.put(key, buildDefaultKeyItem(key, 1));
        crateEnabled.put(key, true);
        cratePreviewReward.put(key, false);
        crateHologramEnabled.put(key, false);
        crateRewardMode.put(key, "Random");
        crateEngineMode.put(key, "Vanilla Block");
        cratePreviewMenu.put(key, "default_rewards_preview");
        crateRewards.put(key, new ArrayList<>());
        saveCrates();
        return true;
    }

    private boolean renameCrateIdentifier(String oldName, String newName) {
        String oldKey = oldName.toLowerCase(Locale.ROOT);
        String newKey = newName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        if (newKey.isEmpty() || !crateRewards.containsKey(oldKey) || crateRewards.containsKey(newKey)) {
            return false;
        }
        removeCrateHologram(oldKey);

        List<ItemStack> rewards = crateRewards.remove(oldKey);
        ItemStack keyItem = crateKeyItems.remove(oldKey);
        Material icon = crateIcons.remove(oldKey);
        String disp = crateDisplayNames.remove(oldKey);
        Boolean en = crateEnabled.remove(oldKey);
        Boolean pr = cratePreviewReward.remove(oldKey);
        Boolean he = crateHologramEnabled.remove(oldKey);
        String rm = crateRewardMode.remove(oldKey);
        String em = crateEngineMode.remove(oldKey);
        String pm = cratePreviewMenu.remove(oldKey);
        Location bl = crateBlocks.remove(oldKey);

        crateRewards.put(newKey, rewards != null ? rewards : new ArrayList<>());
        crateKeyItems.put(newKey, keyItem != null ? tagKeyItem(newKey, keyItem) : buildDefaultKeyItem(newKey, 1));
        crateIcons.put(newKey, icon != null ? icon : Material.CHEST);
        crateDisplayNames.put(newKey, disp != null ? disp : "&3&l" + newKey.toUpperCase(Locale.ROOT));
        crateEnabled.put(newKey, en != null ? en : true);
        cratePreviewReward.put(newKey, pr != null ? pr : false);
        crateHologramEnabled.put(newKey, he != null ? he : false);
        crateRewardMode.put(newKey, rm != null ? rm : "Random");
        crateEngineMode.put(newKey, em != null ? em : "Vanilla Block");
        cratePreviewMenu.put(newKey, pm != null ? pm : "default_rewards_preview");
        if (bl != null) crateBlocks.put(newKey, bl);
        saveCrates();
        refreshCrateHologram(newKey);
        return true;
    }

    private boolean deleteCrate(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (!crateRewards.containsKey(key)) return false;
        removeCrateHologram(key);
        crateRewards.remove(key);
        crateKeyItems.remove(key);
        crateIcons.remove(key);
        crateDisplayNames.remove(key);
        crateEnabled.remove(key);
        cratePreviewReward.remove(key);
        crateHologramEnabled.remove(key);
        crateRewardMode.remove(key);
        crateEngineMode.remove(key);
        cratePreviewMenu.remove(key);
        crateBlocks.remove(key);
        saveCrates();
        return true;
    }

    private List<ItemStack> getRewards(String crateName) {
        return crateRewards.computeIfAbsent(crateName.toLowerCase(Locale.ROOT), k -> new ArrayList<>());
    }

    private ItemStack makeButton(Material mat, String name, String... loreLines) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(name));
            List<String> lore = new ArrayList<>();
            for (String line : loreLines) {
                lore.add(color(line));
            }
            meta.setLore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack buildCrateItem(String crateName, int amount) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Material icon = crateIcons.getOrDefault(key, Material.CHEST);
        ItemStack stack = new ItemStack(icon, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&3&l" + key.toUpperCase(Locale.ROOT) + " &bKasasi"));
            meta.setLore(Arrays.asList(
                    color("&7Yerlestirilebilir kasa blogu"),
                    color("&8Novaris Craft Kasa Sistemi")
            ));
            meta.getPersistentDataContainer().set(crateItemKey, PersistentDataType.STRING, key);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack buildDefaultKeyItem(String crateName, int amount) {
        String key = crateName.toLowerCase(Locale.ROOT);
        ItemStack stack = new ItemStack(Material.FEATHER, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&3&l" + key.toUpperCase(Locale.ROOT) + " &bAnahtari"));
            meta.setLore(Arrays.asList(
                    color("&7" + key.toUpperCase(Locale.ROOT) + " kasasini acmak icin kullanilir"),
                    color("&8Novaris Craft Kasa Anahtari")
            ));
            stack.setItemMeta(meta);
        }
        return tagKeyItem(key, stack);
    }

    private ItemStack tagKeyItem(String crateId, ItemStack original) {
        String key = crateId.toLowerCase(Locale.ROOT);
        ItemStack copy = original.clone();
        copy.setAmount(1);
        ItemMeta meta = copy.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(keyIdTag, PersistentDataType.STRING, key);
            copy.setItemMeta(meta);
        }
        return copy;
    }

    private ItemStack getKeyTemplate(String crateId, int amount) {
        String key = crateId.toLowerCase(Locale.ROOT);
        ItemStack base = crateKeyItems.getOrDefault(key, buildDefaultKeyItem(key, 1)).clone();
        base.setAmount(Math.max(1, amount));
        return tagKeyItem(key, base);
    }

    private void setCustomKeyItem(String crateId, ItemStack newItem) {
        String key = crateId.toLowerCase(Locale.ROOT);
        if (newItem == null || newItem.getType().isAir()) {
            crateKeyItems.put(key, buildDefaultKeyItem(key, 1));
        } else {
            crateKeyItems.put(key, tagKeyItem(key, newItem));
        }
        saveCrates();
    }

    private boolean isKeyForCrate(ItemStack stack, String crateId) {
        if (stack == null || stack.getType().isAir()) return false;
        String key = crateId.toLowerCase(Locale.ROOT);
        if (stack.hasItemMeta()) {
            String tagged = stack.getItemMeta().getPersistentDataContainer().get(keyIdTag, PersistentDataType.STRING);
            if (key.equals(tagged)) return true;
        }
        ItemStack template = getKeyTemplate(key, 1);
        ItemStack single = stack.clone();
        single.setAmount(1);
        return single.isSimilar(template);
    }

    private String getCrateIdFromItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(crateItemKey, PersistentDataType.STRING);
    }

    private String getCrateAtBlock(Location loc) {
        if (loc == null) return null;
        for (Map.Entry<String, Location> entry : crateBlocks.entrySet()) {
            Location b = entry.getValue();
            if (b != null && b.getWorld() != null && b.getWorld().equals(loc.getWorld())
                    && b.getBlockX() == loc.getBlockX()
                    && b.getBlockY() == loc.getBlockY()
                    && b.getBlockZ() == loc.getBlockZ()) {
                return entry.getKey();
            }
        }
        return null;
    }

    private boolean isDebounced(Player player) {
        long now = System.currentTimeMillis();
        Long prev = lastInteractTime.get(player.getUniqueId());
        if (prev != null && (now - prev) < 250L) {
            return true;
        }
        lastInteractTime.put(player.getUniqueId(), now);
        return false;
    }

    // --- GUI MENULER ---
    private void openMainEditor(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_MAIN);
        inv.setItem(10, makeButton(Material.CHEST, "&aCrates",
                "&7By clicking here, you will be able",
                "&7to explore and manage all available crates.",
                "&6Left-Click: &eGezin."));
        inv.setItem(12, makeButton(Material.PAPER, "&aMigrations",
                "&7Explore options for migrating from other crate plugins",
                "&7and manage the migration process by clicking here.",
                "&6Left-Click: &eGezin."));
        inv.setItem(13, makeButton(Material.FIREWORK_ROCKET, "&aSettings",
                "&7By clicking here, you will be able",
                "&7to explore and customize plugin settings.",
                "&6Left-Click: &eGezin."));
        inv.setItem(14, makeButton(Material.COMPARATOR, "&aAddons",
                "&7Explore additional features and enhancements",
                "&7by clicking here to access the addons menu.",
                "&6Left-Click: &eGezin."));
        inv.setItem(16, makeButton(Material.EMERALD, "&aReload Config",
                "&7By clicking here, you will initiate",
                "&7a reload of all plugin configs.",
                "&6Left-Click: &eYeniden Yukle."));
        player.openInventory(inv);
    }

    private void openCratesListGui(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_CRATES);
        int slot = 10;
        for (String crateName : crateRewards.keySet()) {
            if (slot == 17 || slot == 26 || slot == 35) slot += 2;
            if (slot >= 44) break;
            Material icon = crateIcons.getOrDefault(crateName, Material.CHEST);
            String disp = crateDisplayNames.getOrDefault(crateName, crateName);
            inv.setItem(slot++, makeButton(icon, disp + " &7(Id: &f" + crateName + "&7)",
                    "&7By clicking here you will be",
                    "&7able to configure this crate.",
                    "&6Left-Click: &eGezin.",
                    "&6Shift + Left-Click: &eYerlestirilebilir kasa al.",
                    "&6Shift + Right-Click: &eKasa anahtari al."));
        }
        inv.setItem(49, makeButton(Material.FEATHER, "&6Geri Don", "&7Onceki menuye don."));
        inv.setItem(51, makeButton(Material.LIME_STAINED_GLASS_PANE, "&aAdd Crate",
                "&7By clicking here you will be",
                "&7able to create a new crate.",
                "&6Left-Click: &eOlustur."));
        player.openInventory(inv);
    }

    private void openSingleCrateEditor(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_CRATE_PREFIX + key);

        inv.setItem(10, makeButton(Material.NAME_TAG, "&eIdentifier",
                "&7By clicking here you will be able",
                "&7to rename your crate identifier.",
                "&7This identifier need to be unique.",
                "&7Identifier: &f" + key,
                "&6Left-Click: &eChange identifier."));
        inv.setItem(11, makeButton(Material.PAPER, "&eDisplay name",
                "&7By clicking here you will be able",
                "&7to rename your crate name.",
                "&7Gorunen Isim: " + crateDisplayNames.getOrDefault(key, key),
                "&6Left-Click: &eChange gorunen isim."));
        inv.setItem(13, makeButton(Material.FEATHER, "&eKey",
                "&7By clicking here you will be able",
                "&7to configure the key of this crate.",
                "&7Mevcut Anahtar: &f" + getKeyTemplate(key, 1).getType().name(),
                "&6Left-Click: &eAnahtar esyasi sec/birak.",
                "&6Right-Click: &e1 adet anahtar al."));
        inv.setItem(15, makeButton(Material.BLUE_DYE, "&eBlock Material",
                "&7By clicking here you will be",
                "&7able to change the material that",
                "&7is used for the crate block.",
                "&7Materyal: &f" + crateIcons.getOrDefault(key, Material.CHEST).name(),
                "&6Left-Click: &eChoose materyal.",
                "&6Right-Click: &eBlogu Guncelle."));
        inv.setItem(16, makeButton(Material.NAUTILUS_SHELL, "&ePreview Reward",
                "&7By clicking here you will enable",
                "&7a preview reward above each crate.",
                "&7Is Aktif: " + (cratePreviewReward.getOrDefault(key, false) ? "&aEvet" : "&cHayir"),
                "&6Left-Click: &eDurumu Degistir."));

        inv.setItem(19, makeButton(crateIcons.getOrDefault(key, Material.CHEST), "&eEngine Mode",
                "&7By clicking here you will be able",
                "&7change engine that this crate will use.",
                "&7Mevcut: &f" + crateEngineMode.getOrDefault(key, "Vanilla Block"),
                "&6Left-Click: &eMotoru degistir."));
        inv.setItem(20, makeButton(Material.BREWING_STAND, "&eRewards",
                "&7By clicking here you will be able to",
                "&7configure all the rewards that a player",
                "&7can earn by opening this crate.",
                "&7Odul Sayisi: &e" + getRewards(key).size(),
                "&6Left-Click: &eGezin."));
        inv.setItem(22, makeButton(Material.DIAMOND, "&eRewards Mode",
                "&7By clicking here, you can change",
                "&7the mode this reward system will use.",
                "&7Mod: &f" + crateRewardMode.getOrDefault(key, "Random"),
                "&6Left/Right-Click: &eSecenegi degistir."));
        inv.setItem(24, makeButton(Material.GOLDEN_APPLE, "&eMilestones",
                "&7By clicking here you will be able",
                "&7to define the milestones of this crate.",
                "&7Current Milestone: &fNotset",
                "&6Left-Click: &eGezin."));
        inv.setItem(25, makeButton(Material.ENDER_EYE, "&ePreview Menu",
                "&7By clicking here you will be able to configure",
                "&7what preview menu this crate will have.",
                "&7Menu: &f" + cratePreviewMenu.getOrDefault(key, "default_rewards_preview"),
                "&6Left-Click: &eChoose menu.",
                "&6Right-Click: &eRemove menu."));

        inv.setItem(28, makeButton(Material.NETHER_STAR, "&eHologram",
                "&7By clicking here you will be able to",
                "&7configure the hologram above this crate.",
                "&7Durum: " + (crateHologramEnabled.getOrDefault(key, false) ? "&aAktif" : "&cKapali"),
                "&6Left-Click: &eAc/Kapat &7| &6Right-Click: &eYenile."));
        inv.setItem(29, makeButton(Material.BOOK, "&eOthers",
                "&7By clicking here you will be able",
                "&7to set some other attributes.",
                "&6Left-Click: &eGezin."));
        inv.setItem(31, makeButton(Material.AMETHYST_SHARD, "&eRerolls",
                "&7By clicking here you will be able",
                "&7to define the rerolls of this crate.",
                "&6Left-Click: &eGezin."));
        inv.setItem(33, makeButton(Material.HONEYCOMB, "&eKasa Bilgisi",
                "&7Kasa: &f" + key,
                "&7/kasa ödül " + key + " &8(Odul koy/al)"));

        inv.setItem(46, makeButton(Material.SLIME_BALL, "&aEnabled",
                "&7By clicking here you will be able",
                "&7to change if this crate is available.",
                "&7Is Aktif: " + (crateEnabled.getOrDefault(key, true) ? "&aEvet" : "&cHayir"),
                "&6Left-Click: &eDurumu Degistir."));
        inv.setItem(47, makeButton(Material.FLINT_AND_STEEL, "&eAttach Block",
                "&7By clicking here you will be",
                "&7to create a crate by attaching a block.",
                "&6Left-Click: &eSet konum."));
        inv.setItem(49, makeButton(Material.FEATHER, "&6Geri Don",
                "&7Kasalar listesine don."));
        inv.setItem(52, makeButton(Material.BARRIER, "&cDelete Crate",
                "&7By clicking here this crate",
                "&7will be deleted from the server.",
                "&cAll keys in this crates will no longer be valid.",
                "&6Left-Click: &eDelete kasa."));

        player.openInventory(inv);
    }

    private void openKeyEditorGui(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_KEY_PREFIX + key);
        ItemStack pane = makeButton(Material.CYAN_STAINED_GLASS_PANE, "&3Anahtar Slotuna Esya Birak",
                "&7Ortadaki yuvaya anahtar olmasini istedigin esyayi koy.",
                "&7Menuyu kapatinca anahtar otomatik kaydedilir.");
        for (int i = 0; i < 27; i++) {
            if (i != KEY_DROP_SLOT && i != 22) {
                inv.setItem(i, pane);
            }
        }
        inv.setItem(KEY_DROP_SLOT, getKeyTemplate(key, 1));
        inv.setItem(22, makeButton(Material.FEATHER, "&6Geri Don ve Kaydet",
                "&7Ortadaki esyayi bu kasanin anahtari olarak kaydeder."));
        player.openInventory(inv);
    }

    private void openRewardsEditGui(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_REWARDS_PREFIX + key);
        List<ItemStack> rewards = getRewards(key);
        for (int i = 0; i < Math.min(rewards.size(), 45); i++) {
            inv.setItem(i, rewards.get(i).clone());
        }
        inv.setItem(49, makeButton(Material.FEATHER, "&6Geri Don",
                "&7Item koyup alabilirsin; kapatinca oduller kaydedilir."));
        player.openInventory(inv);
    }

    private void openPreviewGui(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_PREVIEW_PREFIX + key);
        List<ItemStack> rewards = getRewards(key);
        for (int i = 0; i < Math.min(rewards.size(), 54); i++) {
            inv.setItem(i, rewards.get(i).clone());
        }
        player.openInventory(inv);
    }

    private void saveRewardsFromGui(String crateName, Inventory inv) {
        String key = crateName.toLowerCase(Locale.ROOT);
        List<ItemStack> updated = new ArrayList<>();
        for (int i = 0; i < Math.min(inv.getSize(), 45); i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && !item.getType().isAir()) {
                updated.add(item.clone());
            }
        }
        crateRewards.put(key, updated);
        saveCrates();
    }

    private boolean consumeKey(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        for (ItemStack stack : player.getInventory().getContents()) {
            if (isKeyForCrate(stack, key) && stack.getAmount() > 0) {
                stack.setAmount(stack.getAmount() - 1);
                return true;
            }
        }
        return false;
    }

    private boolean openCrate(Player player, String crateName, boolean requireKey) {
        String key = crateName.toLowerCase(Locale.ROOT);
        if (!crateExists(key)) {
            player.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", key));
            return false;
        }
        if (!crateEnabled.getOrDefault(key, true)) {
            player.sendMessage(msg("crate-disabled", "&cBu kasa su an aktif degil."));
            return false;
        }
        List<ItemStack> rewards = getRewards(key);
        if (rewards.isEmpty()) {
            player.sendMessage(msg("no-rewards", "&cBu kasada henuz odul tanimli degil!"));
            return false;
        }
        if (requireKey && !consumeKey(player, key)) {
            player.sendMessage(msg("no-key", "&cBu kasayi acmak icin &f%crate% &canahtarina sahip degilsin!").replace("%crate%", key));
            return false;
        }
        ItemStack won = rewards.get(ThreadLocalRandom.current().nextInt(rewards.size())).clone();
        giveItemSafely(player, won);
        player.sendMessage(getPrefix() + color("&a" + key + " &7kasasindan &e" + won.getAmount() + "x " + won.getType().name() + " &7kazandin!"));
        return true;
    }

    private void giveItemSafely(Player player, ItemStack item) {
        HashMap<Integer, ItemStack> overflow = player.getInventory().addItem(item);
        for (ItemStack drop : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }
    }

    private int parseAmount(String[] args, int index, int def) {
        if (args.length <= index) return def;
        try {
            return Math.max(1, Integer.parseInt(args[index]));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("novaricrates.admin")) {
            sender.sendMessage(msg("no-permission", "&cBu komutu kullanma yetkin yok!"));
            return true;
        }

        if (args.length == 0) {
            if (sender instanceof Player player) {
                openMainEditor(player);
            } else {
                sender.sendMessage(msg("unknown-subcommand", "&eKullanim: &f/kasa <oluştur|sil|edit|kasaver|anahtarver|ödül|önizle|reload>"));
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "reload", "yenile" -> {
                reloadAll();
                sender.sendMessage(msg("reloaded", "&aNovariCrates yapilandirmasi ve hologramlar yenilendi!"));
                return true;
            }
            case "oluştur", "olustur" -> {
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa oluştur <kasaAdı> [materyal]"));
                    return true;
                }
                String name = args[1];
                if (crateExists(name)) {
                    sender.sendMessage(msg("crate-exists", "&cBu isimde bir kasa zaten var: &f%crate%").replace("%crate%", name));
                    return true;
                }
                Material icon = Material.CHEST;
                if (args.length >= 3) {
                    Material parsed = Material.matchMaterial(args[2].toUpperCase(Locale.ROOT));
                    if (parsed != null) icon = parsed;
                }
                createCrate(name, icon);
                sender.sendMessage(msg("crate-created", "&a%crate% &7adli kasa olusturuldu!").replace("%crate%", name));
                return true;
            }
            case "sil" -> {
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa sil <kasaAdı>"));
                    return true;
                }
                if (!deleteCrate(args[1])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[1]));
                    return true;
                }
                sender.sendMessage(msg("crate-deleted", "&c%crate% &7adli kasa silindi!").replace("%crate%", args[1]));
                return true;
            }
            case "edit" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(color("&cBu komut sadece oyuncular icindir."));
                    return true;
                }
                if (args.length < 2) {
                    openMainEditor(player);
                    return true;
                }
                if (!crateExists(args[1])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[1]));
                    return true;
                }
                openSingleCrateEditor(player, args[1]);
                return true;
            }
            case "ödül", "odul" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(color("&cBu komut sadece oyuncular icindir."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa ödül <kasaAdı>"));
                    return true;
                }
                if (!crateExists(args[1])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[1]));
                    return true;
                }
                openRewardsEditGui(player, args[1]);
                return true;
            }
            case "önizle", "onizle" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(color("&cBu komut sadece oyuncular icindir."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa önizle <kasaAdı>"));
                    return true;
                }
                if (!crateExists(args[1])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[1]));
                    return true;
                }
                openPreviewGui(player, args[1]);
                return true;
            }
            case "kasaver" -> {
                if (args.length < 3) {
                    sender.sendMessage(color("&cKullanim: &f/kasa kasaver <oyuncu> <kasaAdı> [adet]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(color("&cOyuncu bulunamadi: &f" + args[1]));
                    return true;
                }
                if (!crateExists(args[2])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[2]));
                    return true;
                }
                int amount = parseAmount(args, 3, 1);
                giveItemSafely(target, buildCrateItem(args[2], amount));
                sender.sendMessage(color("&a" + target.getName() + " &7adli oyuncuya &e" + amount + "x " + args[2] + " &7kasasi verildi."));
                return true;
            }
            case "anahtarver" -> {
                if (args.length < 3) {
                    sender.sendMessage(color("&cKullanim: &f/kasa anahtarver <oyuncu> <kasaAdı> [adet]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(color("&cOyuncu bulunamadi: &f" + args[1]));
                    return true;
                }
                if (!crateExists(args[2])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[2]));
                    return true;
                }
                int amount = parseAmount(args, 3, 1);
                giveItemSafely(target, getKeyTemplate(args[2], amount));
                sender.sendMessage(color("&a" + target.getName() + " &7adli oyuncuya &e" + amount + "x " + args[2] + " &7anahtari verildi."));
                return true;
            }
            case "ödülver", "odulver" -> {
                if (args.length < 3) {
                    sender.sendMessage(color("&cKullanim: &f/kasa ödülver <oyuncu> <kasaAdı> [sıra]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(color("&cOyuncu bulunamadi: &f" + args[1]));
                    return true;
                }
                if (!crateExists(args[2])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[2]));
                    return true;
                }
                List<ItemStack> rewards = getRewards(args[2]);
                if (rewards.isEmpty()) {
                    sender.sendMessage(msg("no-rewards", "&cBu kasada henuz odul tanimli degil!"));
                    return true;
                }
                int idx = parseAmount(args, 3, 1) - 1;
                if (idx < 0 || idx >= rewards.size()) idx = 0;
                giveItemSafely(target, rewards.get(idx).clone());
                sender.sendMessage(color("&a" + target.getName() + " &7adli oyuncuya &e" + args[2] + " &7kasasindan odul verildi."));
                return true;
            }
            default -> {
                sender.sendMessage(msg("unknown-subcommand", "&eKullanim: &f/kasa <oluştur|sil|edit|kasaver|anahtarver|ödül|önizle|reload>"));
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return SUBCOMMANDS.stream()
                    .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .collect(Collectors.toList());
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("sil") || sub.equals("edit") || sub.equals("ödül") || sub.equals("odul")
                    || sub.equals("önizle") || sub.equals("onizle")) {
                return crateRewards.keySet().stream()
                        .filter(c -> c.startsWith(args[1].toLowerCase(Locale.ROOT)))
                        .collect(Collectors.toList());
            }
            if (sub.equals("kasaver") || sub.equals("anahtarver") || sub.equals("ödülver") || sub.equals("odulver")) {
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                        .collect(Collectors.toList());
            }
        }
        if (args.length == 3) {
            return crateRewards.keySet().stream()
                    .filter(c -> c.startsWith(args[2].toLowerCase(Locale.ROOT)))
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String mode = chatPromptMode.remove(player.getUniqueId());
        String crateId = chatPromptCrate.remove(player.getUniqueId());
        if (mode == null || crateId == null) return;

        event.setCancelled(true);
        String input = event.getMessage().trim();
        Bukkit.getScheduler().runTask(this, () -> {
            if (input.equalsIgnoreCase("iptal")) {
                openSingleCrateEditor(player, crateId);
                return;
            }
            if (mode.equals("identifier")) {
                if (renameCrateIdentifier(crateId, input)) {
                    String newKey = input.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
                    player.sendMessage(color("&aIdentifier guncellendi: &f" + newKey));
                    openSingleCrateEditor(player, newKey);
                } else {
                    player.sendMessage(color("&cGecersiz veya zaten kullanilan identifier!"));
                    openSingleCrateEditor(player, crateId);
                }
            } else if (mode.equals("displayname")) {
                crateDisplayNames.put(crateId, input);
                saveCrates();
                refreshCrateHologram(crateId);
                player.sendMessage(color("&aKasa adi guncellendi: " + input));
                openSingleCrateEditor(player, crateId);
            } else if (mode.equals("material")) {
                Material mat = Material.matchMaterial(input.toUpperCase(Locale.ROOT));
                if (mat != null && mat.isItem()) {
                    crateIcons.put(crateId, mat);
                    saveCrates();
                    player.sendMessage(color("&aMateryal guncellendi: &f" + mat.name()));
                } else {
                    player.sendMessage(color("&cGecersiz materyal adi!"));
                }
                openSingleCrateEditor(player, crateId);
            }
        });
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = strip(event.getView().getTitle());
        if (title == null) return;

        if (title.equals(TITLE_MAIN)) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot == 10) openCratesListGui(player);
            else if (slot == 12 || slot == 13 || slot == 14) {
                player.sendMessage(color("&eBu bolum hazir."));
            } else if (slot == 16) {
                reloadAll();
                player.sendMessage(msg("reloaded", "&aNovariCrates yapilandirmasi ve hologramlar yenilendi!"));
            }
            return;
        }

        if (title.equals(TITLE_CRATES)) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot == 49) {
                openMainEditor(player);
                return;
            }
            if (slot == 51) {
                String newName = "kasa" + (crateRewards.size() + 1);
                createCrate(newName, Material.CHEST);
                player.sendMessage(msg("crate-created", "&a%crate% &7adli kasa olusturuldu!").replace("%crate%", newName));
                openCratesListGui(player);
                return;
            }
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
            for (String line : clicked.getItemMeta().getLore()) {
                String plain = strip(line);
                if (plain != null && plain.startsWith("By clicking here")) {
                    List<String> keys = new ArrayList<>(crateRewards.keySet());
                    int idx = 0;
                    for (int s = 10; s < 44; s++) {
                        if (s == 17 || s == 26 || s == 35) {
                            s++;
                            continue;
                        }
                        if (s == slot && idx < keys.size()) {
                            String crateId = keys.get(idx);
                            if (event.getClick() == ClickType.SHIFT_LEFT) {
                                giveItemSafely(player, buildCrateItem(crateId, 1));
                            } else if (event.getClick() == ClickType.SHIFT_RIGHT) {
                                giveItemSafely(player, getKeyTemplate(crateId, 1));
                            } else {
                                openSingleCrateEditor(player, crateId);
                            }
                            return;
                        }
                        idx++;
                    }
                }
            }
            return;
        }

        if (title.startsWith(TITLE_CRATE_PREFIX)) {
            event.setCancelled(true);
            String crateId = title.substring(TITLE_CRATE_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
            int slot = event.getRawSlot();

            if (slot == 10) {
                player.closeInventory();
                chatPromptMode.put(player.getUniqueId(), "identifier");
                chatPromptCrate.put(player.getUniqueId(), crateId);
                player.sendMessage(color("&eYeni identifier yaz (veya &fiptal&e):"));
            } else if (slot == 11) {
                player.closeInventory();
                chatPromptMode.put(player.getUniqueId(), "displayname");
                chatPromptCrate.put(player.getUniqueId(), crateId);
                player.sendMessage(color("&eYeni kasa adi yaz (veya &fiptal&e):"));
            } else if (slot == 13) {
                if (event.getClick().isRightClick()) {
                    giveItemSafely(player, getKeyTemplate(crateId, 1));
                    player.sendMessage(color("&a" + crateId + " &7anahtari verildi."));
                } else {
                    openKeyEditorGui(player, crateId);
                }
            } else if (slot == 15) {
                if (event.getClick().isRightClick()) {
                    Location loc = crateBlocks.get(crateId);
                    if (loc != null && loc.getWorld() != null) {
                        loc.getBlock().setType(crateIcons.getOrDefault(crateId, Material.CHEST));
                        player.sendMessage(color("&aBagli blok materyali guncellendi."));
                    }
                } else {
                    player.closeInventory();
                    chatPromptMode.put(player.getUniqueId(), "material");
                    chatPromptCrate.put(player.getUniqueId(), crateId);
                    player.sendMessage(color("&eYeni materyal adi yaz (orn: &fCHEST&e, &fSCULK_SHRIEKER&e):"));
                }
            } else if (slot == 16) {
                boolean next = !cratePreviewReward.getOrDefault(crateId, false);
                cratePreviewReward.put(crateId, next);
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 19) {
                String cur = crateEngineMode.getOrDefault(crateId, "Vanilla Block");
                crateEngineMode.put(crateId, cur.equals("Vanilla Block") ? "Vanilla Model" : "Vanilla Block");
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 20) {
                openRewardsEditGui(player, crateId);
            } else if (slot == 22) {
                String cur = crateRewardMode.getOrDefault(crateId, "Random");
                crateRewardMode.put(crateId, cur.equals("Random") ? "Selective" : "Random");
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 25) {
                if (event.getClick().isRightClick()) {
                    cratePreviewMenu.put(crateId, "none");
                } else {
                    cratePreviewMenu.put(crateId, "default_rewards_preview");
                }
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 28) {
                if (event.getClick().isRightClick()) {
                    refreshCrateHologram(crateId);
                    player.sendMessage(color("&a" + crateId + " &7hologrami yenilendi."));
                } else {
                    boolean nextHolo = !crateHologramEnabled.getOrDefault(crateId, false);
                    crateHologramEnabled.put(crateId, nextHolo);
                    saveCrates();
                    refreshCrateHologram(crateId);
                    player.sendMessage(color("&a" + crateId + " &7hologrami: " + (nextHolo ? "&aAktif" : "&cKapali")));
                }
                openSingleCrateEditor(player, crateId);
            } else if (slot == 46) {
                boolean next = !crateEnabled.getOrDefault(crateId, true);
                crateEnabled.put(crateId, next);
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 47) {
                player.closeInventory();
                awaitingBlockAttach.put(player.getUniqueId(), crateId);
                player.sendMessage(color("&e" + crateId + " &7kasasina baglamak istedigin bloga sag tikla."));
            } else if (slot == 49) {
                openCratesListGui(player);
            } else if (slot == 52) {
                deleteCrate(crateId);
                player.sendMessage(msg("crate-deleted", "&c%crate% &7adli kasa silindi!").replace("%crate%", crateId));
                openCratesListGui(player);
            }
            return;
        }

        if (title.startsWith(TITLE_KEY_PREFIX)) {
            String crateId = title.substring(TITLE_KEY_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
            int rawSlot = event.getRawSlot();
            if (rawSlot < 27) {
                if (rawSlot == KEY_DROP_SLOT) {
                    return;
                }
                event.setCancelled(true);
                if (rawSlot == 22) {
                    ItemStack chosen = event.getInventory().getItem(KEY_DROP_SLOT);
                    setCustomKeyItem(crateId, chosen);
                    player.sendMessage(color("&3" + crateId + " &7kasasinin anahtari guncellendi!"));
                    openSingleCrateEditor(player, crateId);
                }
            }
            return;
        }

        if (title.startsWith(TITLE_REWARDS_PREFIX)) {
            if (event.getRawSlot() == 49) {
                event.setCancelled(true);
                String crateId = title.substring(TITLE_REWARDS_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
                saveRewardsFromGui(crateId, event.getInventory());
                openSingleCrateEditor(player, crateId);
            }
            return;
        }

        if (title.startsWith(TITLE_PREVIEW_PREFIX)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        String title = strip(event.getView().getTitle());
        if (title == null) return;

        if (title.startsWith(TITLE_REWARDS_PREFIX)) {
            String crateId = title.substring(TITLE_REWARDS_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
            saveRewardsFromGui(crateId, event.getInventory());
            if (event.getPlayer() instanceof Player player) {
                player.sendMessage(color("&a" + crateId + " &7kasasinin odulleri kaydedildi!"));
            }
        } else if (title.startsWith(TITLE_KEY_PREFIX)) {
            String crateId = title.substring(TITLE_KEY_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
            ItemStack chosen = event.getInventory().getItem(KEY_DROP_SLOT);
            setCustomKeyItem(crateId, chosen);
            if (event.getPlayer() instanceof Player player) {
                player.sendMessage(color("&3" + crateId + " &7kasasinin anahtar esyasi kaydedildi!"));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockBreak(BlockBreakEvent event) {
        String crateId = getCrateAtBlock(event.getBlock().getLocation());
        if (crateId != null) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            if (isDebounced(player)) return;
            if (player.isSneaking() && player.hasPermission("novaricrates.admin")) {
                openSingleCrateEditor(player, crateId);
            } else {
                openPreviewGui(player, crateId);
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        Player player = event.getPlayer();

        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            String attachCrate = awaitingBlockAttach.remove(player.getUniqueId());
            if (attachCrate != null) {
                event.setCancelled(true);
                Block clicked = event.getClickedBlock();
                crateBlocks.put(attachCrate, clicked.getLocation());
                saveCrates();
                refreshCrateHologram(attachCrate);
                player.sendMessage(color("&a" + attachCrate + " &7kasasi secilen bloga baglandi ve hologrami olusturuldu!"));
                return;
            }
        }

        if (event.getClickedBlock() != null) {
            String blockCrate = getCrateAtBlock(event.getClickedBlock().getLocation());
            if (blockCrate != null) {
                event.setCancelled(true);
                if (isDebounced(player)) return;
                if (action == Action.LEFT_CLICK_BLOCK) {
                    if (player.isSneaking() && player.hasPermission("novaricrates.admin")) {
                        openSingleCrateEditor(player, blockCrate);
                    } else {
                        openPreviewGui(player, blockCrate);
                    }
                } else if (action == Action.RIGHT_CLICK_BLOCK) {
                    openCrate(player, blockCrate, true);
                }
                return;
            }
        }

        ItemStack item = event.getItem();
        String crateId = getCrateIdFromItem(item);
        if (crateId != null && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)) {
            event.setCancelled(true);
            if (isDebounced(player)) return;
            if (openCrate(player, crateId, true) && item != null && item.getAmount() > 0) {
                item.setAmount(item.getAmount() - 1);
            }
        }
    }
}package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

public class NovariCratesPlugin extends JavaPlugin implements Listener, TabCompleter {

    private static final String TITLE_MAIN = "Novaris Crates > Editor";
    private static final String TITLE_CRATES = "Editor > Crates";
    private static final String TITLE_CRATE_PREFIX = "Editor > ... > Crate: ";
    private static final String TITLE_REWARDS_PREFIX = "Editor > Oduller: ";
    private static final String TITLE_KEY_PREFIX = "Editor > Anahtar: ";
    private static final String TITLE_PREVIEW_PREFIX = "Onizle: ";
    private static final int KEY_DROP_SLOT = 13;

    private File cratesFile;
    private FileConfiguration cratesConfig;
    private NamespacedKey crateItemKey;
    private NamespacedKey keyIdTag;
    private NamespacedKey holoCrateKey;

    private final Map<String, List<ItemStack>> crateRewards = new LinkedHashMap<>();
    private final Map<String, ItemStack> crateKeyItems = new LinkedHashMap<>();
    private final Map<String, Material> crateIcons = new LinkedHashMap<>();
    private final Map<String, String> crateDisplayNames = new LinkedHashMap<>();
    private final Map<String, Boolean> crateEnabled = new LinkedHashMap<>();
    private final Map<String, Boolean> cratePreviewReward = new LinkedHashMap<>();
    private final Map<String, Boolean> crateHologramEnabled = new LinkedHashMap<>();
    private final Map<String, String> crateRewardMode = new LinkedHashMap<>();
    private final Map<String, String> crateEngineMode = new LinkedHashMap<>();
    private final Map<String, String> cratePreviewMenu = new LinkedHashMap<>();
    private final Map<String, Location> crateBlocks = new LinkedHashMap<>();

    private final Map<UUID, String> chatPromptMode = new HashMap<>();
    private final Map<UUID, String> chatPromptCrate = new HashMap<>();
    private final Map<UUID, String> awaitingBlockAttach = new HashMap<>();
    private final Map<UUID, Long> lastInteractTime = new HashMap<>();

    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "oluştur", "sil", "edit", "kasaver", "anahtarver", "ödül", "ödülver", "önizle", "reload", "yenile"
    );

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.cratesFile = new File(getDataFolder(), "crates.yml");
        this.crateItemKey = new NamespacedKey(this, "crate_id");
        this.keyIdTag = new NamespacedKey(this, "custom_key_crate_id");
        this.holoCrateKey = new NamespacedKey(this, "holo_crate_id");

        loadCrates();
        refreshAllHolograms();

        if (getCommand("kasa") != null) {
            getCommand("kasa").setExecutor(this);
            getCommand("kasa").setTabCompleter(this);
        }

        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("NovariCrates aktif edildi!");
    }

    @Override
    public void onDisable() {
        saveCrates();
        removeAllSpawnedHolograms();
        getLogger().info("NovariCrates kapatildi.");
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    private String strip(String text) {
        return ChatColor.stripColor(text == null ? "" : text);
    }

    private String getPrefix() {
        return color(getConfig().getString("prefix", "&6&lNOVARIS KASA &8»&7 "));
    }

    private String msg(String path, String def) {
        String raw = getConfig().getString("messages." + path);
        if (raw == null || raw.isBlank()) {
            raw = def;
        }
        return getPrefix() + color(raw);
    }

    private void reloadAll() {
        reloadConfig();
        removeAllSpawnedHolograms();
        loadCrates();
        refreshAllHolograms();
    }

    private void loadCrates() {
        if (!cratesFile.exists()) {
            saveResource("crates.yml", false);
        }
        cratesConfig = YamlConfiguration.loadConfiguration(cratesFile);
        crateRewards.clear();
        crateKeyItems.clear();
        crateIcons.clear();
        crateDisplayNames.clear();
        crateEnabled.clear();
        cratePreviewReward.clear();
        crateHologramEnabled.clear();
        crateRewardMode.clear();
        crateEngineMode.clear();
        cratePreviewMenu.clear();
        crateBlocks.clear();

        ConfigurationSection section = cratesConfig.getConfigurationSection("crates");
        if (section == null) return;

        for (String crateName : section.getKeys(false)) {
            String key = crateName.toLowerCase(Locale.ROOT);
            String matName = section.getString(crateName + ".icon", "CHEST");
            Material icon = Material.matchMaterial(matName);
            crateIcons.put(key, icon != null ? icon : Material.CHEST);

            String defaultDisplay = "&3&l" + key.toUpperCase(Locale.ROOT);
            crateDisplayNames.put(key, section.getString(crateName + ".display-name", defaultDisplay));
            crateEnabled.put(key, section.getBoolean(crateName + ".enabled", true));
            cratePreviewReward.put(key, section.getBoolean(crateName + ".preview-reward", false));
            crateHologramEnabled.put(key, section.getBoolean(crateName + ".hologram", false));
            crateRewardMode.put(key, section.getString(crateName + ".reward-mode", "Random"));
            crateEngineMode.put(key, section.getString(crateName + ".engine-mode", "Vanilla Block"));
            cratePreviewMenu.put(key, section.getString(crateName + ".preview-menu", "default_rewards_preview"));

            ItemStack savedKey = section.getItemStack(crateName + ".key-item");
            if (savedKey != null && !savedKey.getType().isAir()) {
                crateKeyItems.put(key, tagKeyItem(key, savedKey));
            } else {
                crateKeyItems.put(key, buildDefaultKeyItem(key, 1));
            }

            Object locObj = section.get(crateName + ".block");
            if (locObj instanceof Location loc) {
                crateBlocks.put(key, loc);
            }

            List<ItemStack> items = new ArrayList<>();
            List<?> rawList = section.getList(crateName + ".rewards");
            if (rawList != null) {
                for (Object obj : rawList) {
                    if (obj instanceof ItemStack stack) {
                        items.add(stack.clone());
                    }
                }
            }
            crateRewards.put(key, items);
        }
    }

    private void saveCrates() {
        if (cratesConfig == null) return;
        cratesConfig.set("crates", null);
        for (Map.Entry<String, List<ItemStack>> entry : crateRewards.entrySet()) {
            String crate = entry.getKey();
            String base = "crates." + crate;
            cratesConfig.set(base + ".icon", crateIcons.getOrDefault(crate, Material.CHEST).name());
            cratesConfig.set(base + ".display-name", crateDisplayNames.getOrDefault(crate, crate));
            cratesConfig.set(base + ".enabled", crateEnabled.getOrDefault(crate, true));
            cratesConfig.set(base + ".preview-reward", cratePreviewReward.getOrDefault(crate, false));
            cratesConfig.set(base + ".hologram", crateHologramEnabled.getOrDefault(crate, false));
            cratesConfig.set(base + ".reward-mode", crateRewardMode.getOrDefault(crate, "Random"));
            cratesConfig.set(base + ".engine-mode", crateEngineMode.getOrDefault(crate, "Vanilla Block"));
            cratesConfig.set(base + ".preview-menu", cratePreviewMenu.getOrDefault(crate, "default_rewards_preview"));
            cratesConfig.set(base + ".key-item", getKeyTemplate(crate, 1));
            if (crateBlocks.containsKey(crate)) {
                cratesConfig.set(base + ".block", crateBlocks.get(crate));
            }
            cratesConfig.set(base + ".rewards", entry.getValue());
        }
        try {
            cratesConfig.save(cratesFile);
        } catch (IOException e) {
            getLogger().severe("crates.yml kaydedilemedi: " + e.getMessage());
        }
    }

    // --- HOLOGRAM YONETIMI (3 SATIR + %name% + TURKUAZ RENK) ---
    private void removeCrateHologram(String crateId) {
        String key = crateId.toLowerCase(Locale.ROOT);
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof ArmorStand stand) {
                    String tag = stand.getPersistentDataContainer().get(holoCrateKey, PersistentDataType.STRING);
                    if (key.equals(tag)) {
                        stand.remove();
                    }
                }
            }
        }
    }

    private void removeAllSpawnedHolograms() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof ArmorStand stand) {
                    if (stand.getPersistentDataContainer().has(holoCrateKey, PersistentDataType.STRING)) {
                        stand.remove();
                    }
                }
            }
        }
    }

    private String formatHologramTitle(String crateId) {
        String key = crateId.toLowerCase(Locale.ROOT);
        String rawName = crateDisplayNames.getOrDefault(key, key.toUpperCase(Locale.ROOT));
        String cleanedName = strip(color(rawName));
        if (cleanedName == null || cleanedName.isBlank()) {
            cleanedName = key.toUpperCase(Locale.ROOT);
        }
        String template = getConfig().getString("hologram.title-format", "&3&l%name% KASASI");
        return color(template.replace("%name%", cleanedName));
    }

    private void spawnHoloLine(World world, Location loc, String text, String crateKey) {
        world.spawn(loc, ArmorStand.class, as -> {
            as.setVisible(false);
            as.setGravity(false);
            as.setMarker(true);
            as.setInvulnerable(true);
            as.setSmall(true);
            as.setCustomNameVisible(true);
            as.setCustomName(text);
            as.getPersistentDataContainer().set(holoCrateKey, PersistentDataType.STRING, crateKey);
        });
    }

    private void refreshCrateHologram(String crateId) {
        String key = crateId.toLowerCase(Locale.ROOT);
        removeCrateHologram(key);

        if (!crateHologramEnabled.getOrDefault(key, false)) return;
        Location blockLoc = crateBlocks.get(key);
        if (blockLoc == null || blockLoc.getWorld() == null) return;

        World world = blockLoc.getWorld();
        double baseX = blockLoc.getBlockX() + 0.5;
        double baseY = blockLoc.getBlockY() + 1.05;
        double baseZ = blockLoc.getBlockZ() + 0.5;

        String line1 = color(getConfig().getString("hologram.line-2", "&3Açmak İçin &3&nSağ Tıkla!"));
        String line2 = color(getConfig().getString("hologram.line-3", "&3İncelemek İçin &3&nSol Tıkla"));
        String line3 = formatHologramTitle(key);

        spawnHoloLine(world, new Location(world, baseX, baseY, baseZ), line2, key);
        spawnHoloLine(world, new Location(world, baseX, baseY + 0.28, baseZ), line1, key);
        spawnHoloLine(world, new Location(world, baseX, baseY + 0.58, baseZ), line3, key);
    }

    private void refreshAllHolograms() {
        for (String key : crateRewards.keySet()) {
            refreshCrateHologram(key);
        }
    }

    private boolean crateExists(String name) {
        return crateRewards.containsKey(name.toLowerCase(Locale.ROOT));
    }

    private boolean createCrate(String name, Material icon) {
        String key = name.toLowerCase(Locale.ROOT);
        if (crateRewards.containsKey(key)) return false;
        crateIcons.put(key, icon == null ? Material.CHEST : icon);
        crateDisplayNames.put(key, "&3&l" + key.toUpperCase(Locale.ROOT));
        crateKeyItems.put(key, buildDefaultKeyItem(key, 1));
        crateEnabled.put(key, true);
        cratePreviewReward.put(key, false);
        crateHologramEnabled.put(key, false);
        crateRewardMode.put(key, "Random");
        crateEngineMode.put(key, "Vanilla Block");
        cratePreviewMenu.put(key, "default_rewards_preview");
        crateRewards.put(key, new ArrayList<>());
        saveCrates();
        return true;
    }

    private boolean renameCrateIdentifier(String oldName, String newName) {
        String oldKey = oldName.toLowerCase(Locale.ROOT);
        String newKey = newName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        if (newKey.isEmpty() || !crateRewards.containsKey(oldKey) || crateRewards.containsKey(newKey)) {
            return false;
        }
        removeCrateHologram(oldKey);

        List<ItemStack> rewards = crateRewards.remove(oldKey);
        ItemStack keyItem = crateKeyItems.remove(oldKey);
        Material icon = crateIcons.remove(oldKey);
        String disp = crateDisplayNames.remove(oldKey);
        Boolean en = crateEnabled.remove(oldKey);
        Boolean pr = cratePreviewReward.remove(oldKey);
        Boolean he = crateHologramEnabled.remove(oldKey);
        String rm = crateRewardMode.remove(oldKey);
        String em = crateEngineMode.remove(oldKey);
        String pm = cratePreviewMenu.remove(oldKey);
        Location bl = crateBlocks.remove(oldKey);

        crateRewards.put(newKey, rewards != null ? rewards : new ArrayList<>());
        crateKeyItems.put(newKey, keyItem != null ? tagKeyItem(newKey, keyItem) : buildDefaultKeyItem(newKey, 1));
        crateIcons.put(newKey, icon != null ? icon : Material.CHEST);
        crateDisplayNames.put(newKey, disp != null ? disp : "&3&l" + newKey.toUpperCase(Locale.ROOT));
        crateEnabled.put(newKey, en != null ? en : true);
        cratePreviewReward.put(newKey, pr != null ? pr : false);
        crateHologramEnabled.put(newKey, he != null ? he : false);
        crateRewardMode.put(newKey, rm != null ? rm : "Random");
        crateEngineMode.put(newKey, em != null ? em : "Vanilla Block");
        cratePreviewMenu.put(newKey, pm != null ? pm : "default_rewards_preview");
        if (bl != null) crateBlocks.put(newKey, bl);
        saveCrates();
        refreshCrateHologram(newKey);
        return true;
    }

    private boolean deleteCrate(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (!crateRewards.containsKey(key)) return false;
        removeCrateHologram(key);
        crateRewards.remove(key);
        crateKeyItems.remove(key);
        crateIcons.remove(key);
        crateDisplayNames.remove(key);
        crateEnabled.remove(key);
        cratePreviewReward.remove(key);
        crateHologramEnabled.remove(key);
        crateRewardMode.remove(key);
        crateEngineMode.remove(key);
        cratePreviewMenu.remove(key);
        crateBlocks.remove(key);
        saveCrates();
        return true;
    }

    private List<ItemStack> getRewards(String crateName) {
        return crateRewards.computeIfAbsent(crateName.toLowerCase(Locale.ROOT), k -> new ArrayList<>());
    }

    private ItemStack makeButton(Material mat, String name, String... loreLines) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(name));
            List<String> lore = new ArrayList<>();
            for (String line : loreLines) {
                lore.add(color(line));
            }
            meta.setLore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack buildCrateItem(String crateName, int amount) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Material icon = crateIcons.getOrDefault(key, Material.CHEST);
        ItemStack stack = new ItemStack(icon, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&3&l" + key.toUpperCase(Locale.ROOT) + " &bKasasi"));
            meta.setLore(Arrays.asList(
                    color("&7Yerlestirilebilir kasa blogu"),
                    color("&8Novaris Craft Kasa Sistemi")
            ));
            meta.getPersistentDataContainer().set(crateItemKey, PersistentDataType.STRING, key);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack buildDefaultKeyItem(String crateName, int amount) {
        String key = crateName.toLowerCase(Locale.ROOT);
        ItemStack stack = new ItemStack(Material.FEATHER, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&3&l" + key.toUpperCase(Locale.ROOT) + " &bAnahtari"));
            meta.setLore(Arrays.asList(
                    color("&7" + key.toUpperCase(Locale.ROOT) + " kasasini acmak icin kullanilir"),
                    color("&8Novaris Craft Kasa Anahtari")
            ));
            stack.setItemMeta(meta);
        }
        return tagKeyItem(key, stack);
    }

    private ItemStack tagKeyItem(String crateId, ItemStack original) {
        String key = crateId.toLowerCase(Locale.ROOT);
        ItemStack copy = original.clone();
        copy.setAmount(1);
        ItemMeta meta = copy.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(keyIdTag, PersistentDataType.STRING, key);
            copy.setItemMeta(meta);
        }
        return copy;
    }

    private ItemStack getKeyTemplate(String crateId, int amount) {
        String key = crateId.toLowerCase(Locale.ROOT);
        ItemStack base = crateKeyItems.getOrDefault(key, buildDefaultKeyItem(key, 1)).clone();
        base.setAmount(Math.max(1, amount));
        return tagKeyItem(key, base);
    }

    private void setCustomKeyItem(String crateId, ItemStack newItem) {
        String key = crateId.toLowerCase(Locale.ROOT);
        if (newItem == null || newItem.getType().isAir()) {
            crateKeyItems.put(key, buildDefaultKeyItem(key, 1));
        } else {
            crateKeyItems.put(key, tagKeyItem(key, newItem));
        }
        saveCrates();
    }

    private boolean isKeyForCrate(ItemStack stack, String crateId) {
        if (stack == null || stack.getType().isAir()) return false;
        String key = crateId.toLowerCase(Locale.ROOT);
        if (stack.hasItemMeta()) {
            String tagged = stack.getItemMeta().getPersistentDataContainer().get(keyIdTag, PersistentDataType.STRING);
            if (key.equals(tagged)) return true;
        }
        ItemStack template = getKeyTemplate(key, 1);
        ItemStack single = stack.clone();
        single.setAmount(1);
        return single.isSimilar(template);
    }

    private String getCrateIdFromItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(crateItemKey, PersistentDataType.STRING);
    }

    private String getCrateAtBlock(Location loc) {
        if (loc == null) return null;
        for (Map.Entry<String, Location> entry : crateBlocks.entrySet()) {
            Location b = entry.getValue();
            if (b != null && b.getWorld() != null && b.getWorld().equals(loc.getWorld())
                    && b.getBlockX() == loc.getBlockX()
                    && b.getBlockY() == loc.getBlockY()
                    && b.getBlockZ() == loc.getBlockZ()) {
                return entry.getKey();
            }
        }
        return null;
    }

    private boolean isDebounced(Player player) {
        long now = System.currentTimeMillis();
        Long prev = lastInteractTime.get(player.getUniqueId());
        if (prev != null && (now - prev) < 250L) {
            return true;
        }
        lastInteractTime.put(player.getUniqueId(), now);
        return false;
    }

    // --- GUI MENULER ---
    private void openMainEditor(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_MAIN);
        inv.setItem(10, makeButton(Material.CHEST, "&aCrates",
                "&7By clicking here, you will be able",
                "&7to explore and manage all available crates.",
                "&6Left-Click: &eGezin."));
        inv.setItem(12, makeButton(Material.PAPER, "&aMigrations",
                "&7Explore options for migrating from other crate plugins",
                "&7and manage the migration process by clicking here.",
                "&6Left-Click: &eGezin."));
        inv.setItem(13, makeButton(Material.FIREWORK_ROCKET, "&aSettings",
                "&7By clicking here, you will be able",
                "&7to explore and customize plugin settings.",
                "&6Left-Click: &eGezin."));
        inv.setItem(14, makeButton(Material.COMPARATOR, "&aAddons",
                "&7Explore additional features and enhancements",
                "&7by clicking here to access the addons menu.",
                "&6Left-Click: &eGezin."));
        inv.setItem(16, makeButton(Material.EMERALD, "&aReload Config",
                "&7By clicking here, you will initiate",
                "&7a reload of all plugin configs.",
                "&6Left-Click: &eYeniden Yukle."));
        player.openInventory(inv);
    }

    private void openCratesListGui(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_CRATES);
        int slot = 10;
        for (String crateName : crateRewards.keySet()) {
            if (slot == 17 || slot == 26 || slot == 35) slot += 2;
            if (slot >= 44) break;
            Material icon = crateIcons.getOrDefault(crateName, Material.CHEST);
            String disp = crateDisplayNames.getOrDefault(crateName, crateName);
            inv.setItem(slot++, makeButton(icon, disp + " &7(Id: &f" + crateName + "&7)",
                    "&7By clicking here you will be",
                    "&7able to configure this crate.",
                    "&6Left-Click: &eGezin.",
                    "&6Shift + Left-Click: &eYerlestirilebilir kasa al.",
                    "&6Shift + Right-Click: &eKasa anahtari al."));
        }
        inv.setItem(49, makeButton(Material.FEATHER, "&6Geri Don", "&7Onceki menuye don."));
        inv.setItem(51, makeButton(Material.LIME_STAINED_GLASS_PANE, "&aAdd Crate",
                "&7By clicking here you will be",
                "&7able to create a new crate.",
                "&6Left-Click: &eOlustur."));
        player.openInventory(inv);
    }

    private void openSingleCrateEditor(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_CRATE_PREFIX + key);

        inv.setItem(10, makeButton(Material.NAME_TAG, "&eIdentifier",
                "&7By clicking here you will be able",
                "&7to rename your crate identifier.",
                "&7This identifier need to be unique.",
                "&7Identifier: &f" + key,
                "&6Left-Click: &eChange identifier."));
        inv.setItem(11, makeButton(Material.PAPER, "&eDisplay name",
                "&7By clicking here you will be able",
                "&7to rename your crate name.",
                "&7Gorunen Isim: " + crateDisplayNames.getOrDefault(key, key),
                "&6Left-Click: &eChange gorunen isim."));
        inv.setItem(13, makeButton(Material.FEATHER, "&eKey",
                "&7By clicking here you will be able",
                "&7to configure the key of this crate.",
                "&7Mevcut Anahtar: &f" + getKeyTemplate(key, 1).getType().name(),
                "&6Left-Click: &eAnahtar esyasi sec/birak.",
                "&6Right-Click: &e1 adet anahtar al."));
        inv.setItem(15, makeButton(Material.BLUE_DYE, "&eBlock Material",
                "&7By clicking here you will be",
                "&7able to change the material that",
                "&7is used for the crate block.",
                "&7Materyal: &f" + crateIcons.getOrDefault(key, Material.CHEST).name(),
                "&6Left-Click: &eChoose materyal.",
                "&6Right-Click: &eBlogu Guncelle."));
        inv.setItem(16, makeButton(Material.NAUTILUS_SHELL, "&ePreview Reward",
                "&7By clicking here you will enable",
                "&7a preview reward above each crate.",
                "&7Is Aktif: " + (cratePreviewReward.getOrDefault(key, false) ? "&aEvet" : "&cHayir"),
                "&6Left-Click: &eDurumu Degistir."));

        inv.setItem(19, makeButton(crateIcons.getOrDefault(key, Material.CHEST), "&eEngine Mode",
                "&7By clicking here you will be able",
                "&7change engine that this crate will use.",
                "&7Mevcut: &f" + crateEngineMode.getOrDefault(key, "Vanilla Block"),
                "&6Left-Click: &eMotoru degistir."));
        inv.setItem(20, makeButton(Material.BREWING_STAND, "&eRewards",
                "&7By clicking here you will be able to",
                "&7configure all the rewards that a player",
                "&7can earn by opening this crate.",
                "&7Odul Sayisi: &e" + getRewards(key).size(),
                "&6Left-Click: &eGezin."));
        inv.setItem(22, makeButton(Material.DIAMOND, "&eRewards Mode",
                "&7By clicking here, you can change",
                "&7the mode this reward system will use.",
                "&7Mod: &f" + crateRewardMode.getOrDefault(key, "Random"),
                "&6Left/Right-Click: &eSecenegi degistir."));
        inv.setItem(24, makeButton(Material.GOLDEN_APPLE, "&eMilestones",
                "&7By clicking here you will be able",
                "&7to define the milestones of this crate.",
                "&7Current Milestone: &fNotset",
                "&6Left-Click: &eGezin."));
        inv.setItem(25, makeButton(Material.ENDER_EYE, "&ePreview Menu",
                "&7By clicking here you will be able to configure",
                "&7what preview menu this crate will have.",
                "&7Menu: &f" + cratePreviewMenu.getOrDefault(key, "default_rewards_preview"),
                "&6Left-Click: &eChoose menu.",
                "&6Right-Click: &eRemove menu."));

        inv.setItem(28, makeButton(Material.NETHER_STAR, "&eHologram",
                "&7By clicking here you will be able to",
                "&7configure the hologram above this crate.",
                "&7Durum: " + (crateHologramEnabled.getOrDefault(key, false) ? "&aAktif" : "&cKapali"),
                "&6Left-Click: &eAc/Kapat &7| &6Right-Click: &eYenile."));
        inv.setItem(29, makeButton(Material.BOOK, "&eOthers",
                "&7By clicking here you will be able",
                "&7to set some other attributes.",
                "&6Left-Click: &eGezin."));
        inv.setItem(31, makeButton(Material.AMETHYST_SHARD, "&eRerolls",
                "&7By clicking here you will be able",
                "&7to define the rerolls of this crate.",
                "&6Left-Click: &eGezin."));
        inv.setItem(33, makeButton(Material.HONEYCOMB, "&eKasa Bilgisi",
                "&7Kasa: &f" + key,
                "&7/kasa ödül " + key + " &8(Odul koy/al)"));

        inv.setItem(46, makeButton(Material.SLIME_BALL, "&aEnabled",
                "&7By clicking here you will be able",
                "&7to change if this crate is available.",
                "&7Is Aktif: " + (crateEnabled.getOrDefault(key, true) ? "&aEvet" : "&cHayir"),
                "&6Left-Click: &eDurumu Degistir."));
        inv.setItem(47, makeButton(Material.FLINT_AND_STEEL, "&eAttach Block",
                "&7By clicking here you will be",
                "&7to create a crate by attaching a block.",
                "&6Left-Click: &eSet konum."));
        inv.setItem(49, makeButton(Material.FEATHER, "&6Geri Don",
                "&7Kasalar listesine don."));
        inv.setItem(52, makeButton(Material.BARRIER, "&cDelete Crate",
                "&7By clicking here this crate",
                "&7will be deleted from the server.",
                "&cAll keys in this crates will no longer be valid.",
                "&6Left-Click: &eDelete kasa."));

        player.openInventory(inv);
    }

    private void openKeyEditorGui(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_KEY_PREFIX + key);
        ItemStack pane = makeButton(Material.CYAN_STAINED_GLASS_PANE, "&3Anahtar Slotuna Esya Birak",
                "&7Ortadaki yuvaya anahtar olmasini istedigin esyayi koy.",
                "&7Menuyu kapatinca anahtar otomatik kaydedilir.");
        for (int i = 0; i < 27; i++) {
            if (i != KEY_DROP_SLOT && i != 22) {
                inv.setItem(i, pane);
            }
        }
        inv.setItem(KEY_DROP_SLOT, getKeyTemplate(key, 1));
        inv.setItem(22, makeButton(Material.FEATHER, "&6Geri Don ve Kaydet",
                "&7Ortadaki esyayi bu kasanin anahtari olarak kaydeder."));
        player.openInventory(inv);
    }

    private void openRewardsEditGui(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_REWARDS_PREFIX + key);
        List<ItemStack> rewards = getRewards(key);
        for (int i = 0; i < Math.min(rewards.size(), 45); i++) {
            inv.setItem(i, rewards.get(i).clone());
        }
        inv.setItem(49, makeButton(Material.FEATHER, "&6Geri Don",
                "&7Item koyup alabilirsin; kapatinca oduller kaydedilir."));
        player.openInventory(inv);
    }

    private void openPreviewGui(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_PREVIEW_PREFIX + key);
        List<ItemStack> rewards = getRewards(key);
        for (int i = 0; i < Math.min(rewards.size(), 54); i++) {
            inv.setItem(i, rewards.get(i).clone());
        }
        player.openInventory(inv);
    }

    private void saveRewardsFromGui(String crateName, Inventory inv) {
        String key = crateName.toLowerCase(Locale.ROOT);
        List<ItemStack> updated = new ArrayList<>();
        for (int i = 0; i < Math.min(inv.getSize(), 45); i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && !item.getType().isAir()) {
                updated.add(item.clone());
            }
        }
        crateRewards.put(key, updated);
        saveCrates();
    }

    private boolean consumeKey(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        for (ItemStack stack : player.getInventory().getContents()) {
            if (isKeyForCrate(stack, key) && stack.getAmount() > 0) {
                stack.setAmount(stack.getAmount() - 1);
                return true;
            }
        }
        return false;
    }

    private boolean openCrate(Player player, String crateName, boolean requireKey) {
        String key = crateName.toLowerCase(Locale.ROOT);
        if (!crateExists(key)) {
            player.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", key));
            return false;
        }
        if (!crateEnabled.getOrDefault(key, true)) {
            player.sendMessage(msg("crate-disabled", "&cBu kasa su an aktif degil."));
            return false;
        }
        List<ItemStack> rewards = getRewards(key);
        if (rewards.isEmpty()) {
            player.sendMessage(msg("no-rewards", "&cBu kasada henuz odul tanimli degil!"));
            return false;
        }
        if (requireKey && !consumeKey(player, key)) {
            player.sendMessage(msg("no-key", "&cBu kasayi acmak icin &f%crate% &canahtarina sahip degilsin!").replace("%crate%", key));
            return false;
        }
        ItemStack won = rewards.get(ThreadLocalRandom.current().nextInt(rewards.size())).clone();
        giveItemSafely(player, won);
        player.sendMessage(getPrefix() + color("&a" + key + " &7kasasindan &e" + won.getAmount() + "x " + won.getType().name() + " &7kazandin!"));
        return true;
    }

    private void giveItemSafely(Player player, ItemStack item) {
        HashMap<Integer, ItemStack> overflow = player.getInventory().addItem(item);
        for (ItemStack drop : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }
    }

    private int parseAmount(String[] args, int index, int def) {
        if (args.length <= index) return def;
        try {
            return Math.max(1, Integer.parseInt(args[index]));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("novaricrates.admin")) {
            sender.sendMessage(msg("no-permission", "&cBu komutu kullanma yetkin yok!"));
            return true;
        }

        if (args.length == 0) {
            if (sender instanceof Player player) {
                openMainEditor(player);
            } else {
                sender.sendMessage(msg("unknown-subcommand", "&eKullanim: &f/kasa <oluştur|sil|edit|kasaver|anahtarver|ödül|önizle|reload>"));
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "reload", "yenile" -> {
                reloadAll();
                sender.sendMessage(msg("reloaded", "&aNovariCrates yapilandirmasi ve hologramlar yenilendi!"));
                return true;
            }
            case "oluştur", "olustur" -> {
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa oluştur <kasaAdı> [materyal]"));
                    return true;
                }
                String name = args[1];
                if (crateExists(name)) {
                    sender.sendMessage(msg("crate-exists", "&cBu isimde bir kasa zaten var: &f%crate%").replace("%crate%", name));
                    return true;
                }
                Material icon = Material.CHEST;
                if (args.length >= 3) {
                    Material parsed = Material.matchMaterial(args[2].toUpperCase(Locale.ROOT));
                    if (parsed != null) icon = parsed;
                }
                createCrate(name, icon);
                sender.sendMessage(msg("crate-created", "&a%crate% &7adli kasa olusturuldu!").replace("%crate%", name));
                return true;
            }
            case "sil" -> {
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa sil <kasaAdı>"));
                    return true;
                }
                if (!deleteCrate(args[1])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[1]));
                    return true;
                }
                sender.sendMessage(msg("crate-deleted", "&c%crate% &7adli kasa silindi!").replace("%crate%", args[1]));
                return true;
            }
            case "edit" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(color("&cBu komut sadece oyuncular icindir."));
                    return true;
                }
                if (args.length < 2) {
                    openMainEditor(player);
                    return true;
                }
                if (!crateExists(args[1])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[1]));
                    return true;
                }
                openSingleCrateEditor(player, args[1]);
                return true;
            }
            case "ödül", "odul" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(color("&cBu komut sadece oyuncular icindir."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa ödül <kasaAdı>"));
                    return true;
                }
                if (!crateExists(args[1])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[1]));
                    return true;
                }
                openRewardsEditGui(player, args[1]);
                return true;
            }
            case "önizle", "onizle" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(color("&cBu komut sadece oyuncular icindir."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa önizle <kasaAdı>"));
                    return true;
                }
                if (!crateExists(args[1])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[1]));
                    return true;
                }
                openPreviewGui(player, args[1]);
                return true;
            }
            case "kasaver" -> {
                if (args.length < 3) {
                    sender.sendMessage(color("&cKullanim: &f/kasa kasaver <oyuncu> <kasaAdı> [adet]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(color("&cOyuncu bulunamadi: &f" + args[1]));
                    return true;
                }
                if (!crateExists(args[2])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[2]));
                    return true;
                }
                int amount = parseAmount(args, 3, 1);
                giveItemSafely(target, buildCrateItem(args[2], amount));
                sender.sendMessage(color("&a" + target.getName() + " &7adli oyuncuya &e" + amount + "x " + args[2] + " &7kasasi verildi."));
                return true;
            }
            case "anahtarver" -> {
                if (args.length < 3) {
                    sender.sendMessage(color("&cKullanim: &f/kasa anahtarver <oyuncu> <kasaAdı> [adet]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(color("&cOyuncu bulunamadi: &f" + args[1]));
                    return true;
                }
                if (!crateExists(args[2])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[2]));
                    return true;
                }
                int amount = parseAmount(args, 3, 1);
                giveItemSafely(target, getKeyTemplate(args[2], amount));
                sender.sendMessage(color("&a" + target.getName() + " &7adli oyuncuya &e" + amount + "x " + args[2] + " &7anahtari verildi."));
                return true;
            }
            case "ödülver", "odulver" -> {
                if (args.length < 3) {
                    sender.sendMessage(color("&cKullanim: &f/kasa ödülver <oyuncu> <kasaAdı> [sıra]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(color("&cOyuncu bulunamadi: &f" + args[1]));
                    return true;
                }
                if (!crateExists(args[2])) {
                    sender.sendMessage(msg("crate-not-found", "&cBoyle bir kasa bulunamadi: &f%crate%").replace("%crate%", args[2]));
                    return true;
                }
                List<ItemStack> rewards = getRewards(args[2]);
                if (rewards.isEmpty()) {
                    sender.sendMessage(msg("no-rewards", "&cBu kasada henuz odul tanimli degil!"));
                    return true;
                }
                int idx = parseAmount(args, 3, 1) - 1;
                if (idx < 0 || idx >= rewards.size()) idx = 0;
                giveItemSafely(target, rewards.get(idx).clone());
                sender.sendMessage(color("&a" + target.getName() + " &7adli oyuncuya &e" + args[2] + " &7kasasindan odul verildi."));
                return true;
            }
            default -> {
                sender.sendMessage(msg("unknown-subcommand", "&eKullanim: &f/kasa <oluştur|sil|edit|kasaver|anahtarver|ödül|önizle|reload>"));
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return SUBCOMMANDS.stream()
                    .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .collect(Collectors.toList());
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("sil") || sub.equals("edit") || sub.equals("ödül") || sub.equals("odul")
                    || sub.equals("önizle") || sub.equals("onizle")) {
                return crateRewards.keySet().stream()
                        .filter(c -> c.startsWith(args[1].toLowerCase(Locale.ROOT)))
                        .collect(Collectors.toList());
            }
            if (sub.equals("kasaver") || sub.equals("anahtarver") || sub.equals("ödülver") || sub.equals("odulver")) {
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                        .collect(Collectors.toList());
            }
        }
        if (args.length == 3) {
            return crateRewards.keySet().stream()
                    .filter(c -> c.startsWith(args[2].toLowerCase(Locale.ROOT)))
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String mode = chatPromptMode.remove(player.getUniqueId());
        String crateId = chatPromptCrate.remove(player.getUniqueId());
        if (mode == null || crateId == null) return;

        event.setCancelled(true);
        String input = event.getMessage().trim();
        Bukkit.getScheduler().runTask(this, () -> {
            if (input.equalsIgnoreCase("iptal")) {
                openSingleCrateEditor(player, crateId);
                return;
            }
            if (mode.equals("identifier")) {
                if (renameCrateIdentifier(crateId, input)) {
                    String newKey = input.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
                    player.sendMessage(color("&aIdentifier guncellendi: &f" + newKey));
                    openSingleCrateEditor(player, newKey);
                } else {
                    player.sendMessage(color("&cGecersiz veya zaten kullanilan identifier!"));
                    openSingleCrateEditor(player, crateId);
                }
            } else if (mode.equals("displayname")) {
                crateDisplayNames.put(crateId, input);
                saveCrates();
                refreshCrateHologram(crateId);
                player.sendMessage(color("&aKasa adi guncellendi: " + input));
                openSingleCrateEditor(player, crateId);
            } else if (mode.equals("material")) {
                Material mat = Material.matchMaterial(input.toUpperCase(Locale.ROOT));
                if (mat != null && mat.isItem()) {
                    crateIcons.put(crateId, mat);
                    saveCrates();
                    player.sendMessage(color("&aMateryal guncellendi: &f" + mat.name()));
                } else {
                    player.sendMessage(color("&cGecersiz materyal adi!"));
                }
                openSingleCrateEditor(player, crateId);
            }
        });
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = strip(event.getView().getTitle());
        if (title == null) return;

        if (title.equals(TITLE_MAIN)) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot == 10) openCratesListGui(player);
            else if (slot == 12 || slot == 13 || slot == 14) {
                player.sendMessage(color("&eBu bolum hazir."));
            } else if (slot == 16) {
                reloadAll();
                player.sendMessage(msg("reloaded", "&aNovariCrates yapilandirmasi ve hologramlar yenilendi!"));
            }
            return;
        }

        if (title.equals(TITLE_CRATES)) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot == 49) {
                openMainEditor(player);
                return;
            }
            if (slot == 51) {
                String newName = "kasa" + (crateRewards.size() + 1);
                createCrate(newName, Material.CHEST);
                player.sendMessage(msg("crate-created", "&a%crate% &7adli kasa olusturuldu!").replace("%crate%", newName));
                openCratesListGui(player);
                return;
            }
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta().getLore() == null) return;
            for (String line : clicked.getItemMeta().getLore()) {
                String plain = strip(line);
                if (plain != null && plain.startsWith("By clicking here")) {
                    List<String> keys = new ArrayList<>(crateRewards.keySet());
                    int idx = 0;
                    for (int s = 10; s < 44; s++) {
                        if (s == 17 || s == 26 || s == 35) {
                            s++;
                            continue;
                        }
                        if (s == slot && idx < keys.size()) {
                            String crateId = keys.get(idx);
                            if (event.getClick() == ClickType.SHIFT_LEFT) {
                                giveItemSafely(player, buildCrateItem(crateId, 1));
                            } else if (event.getClick() == ClickType.SHIFT_RIGHT) {
                                giveItemSafely(player, getKeyTemplate(crateId, 1));
                            } else {
                                openSingleCrateEditor(player, crateId);
                            }
                            return;
                        }
                        idx++;
                    }
                }
            }
            return;
        }

        if (title.startsWith(TITLE_CRATE_PREFIX)) {
            event.setCancelled(true);
            String crateId = title.substring(TITLE_CRATE_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
            int slot = event.getRawSlot();

            if (slot == 10) {
                player.closeInventory();
                chatPromptMode.put(player.getUniqueId(), "identifier");
                chatPromptCrate.put(player.getUniqueId(), crateId);
                player.sendMessage(color("&eYeni identifier yaz (veya &fiptal&e):"));
            } else if (slot == 11) {
                player.closeInventory();
                chatPromptMode.put(player.getUniqueId(), "displayname");
                chatPromptCrate.put(player.getUniqueId(), crateId);
                player.sendMessage(color("&eYeni kasa adi yaz (veya &fiptal&e):"));
            } else if (slot == 13) {
                if (event.getClick().isRightClick()) {
                    giveItemSafely(player, getKeyTemplate(crateId, 1));
                    player.sendMessage(color("&a" + crateId + " &7anahtari verildi."));
                } else {
                    openKeyEditorGui(player, crateId);
                }
            } else if (slot == 15) {
                if (event.getClick().isRightClick()) {
                    Location loc = crateBlocks.get(crateId);
                    if (loc != null && loc.getWorld() != null) {
                        loc.getBlock().setType(crateIcons.getOrDefault(crateId, Material.CHEST));
                        player.sendMessage(color("&aBagli blok materyali guncellendi."));
                    }
                } else {
                    player.closeInventory();
                    chatPromptMode.put(player.getUniqueId(), "material");
                    chatPromptCrate.put(player.getUniqueId(), crateId);
                    player.sendMessage(color("&eYeni materyal adi yaz (orn: &fCHEST&e, &fSCULK_SHRIEKER&e):"));
                }
            } else if (slot == 16) {
                boolean next = !cratePreviewReward.getOrDefault(crateId, false);
                cratePreviewReward.put(crateId, next);
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 19) {
                String cur = crateEngineMode.getOrDefault(crateId, "Vanilla Block");
                crateEngineMode.put(crateId, cur.equals("Vanilla Block") ? "Vanilla Model" : "Vanilla Block");
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 20) {
                openRewardsEditGui(player, crateId);
            } else if (slot == 22) {
                String cur = crateRewardMode.getOrDefault(crateId, "Random");
                crateRewardMode.put(crateId, cur.equals("Random") ? "Selective" : "Random");
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 25) {
                if (event.getClick().isRightClick()) {
                    cratePreviewMenu.put(crateId, "none");
                } else {
                    cratePreviewMenu.put(crateId, "default_rewards_preview");
                }
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 28) {
                if (event.getClick().isRightClick()) {
                    refreshCrateHologram(crateId);
                    player.sendMessage(color("&a" + crateId + " &7hologrami yenilendi."));
                } else {
                    boolean nextHolo = !crateHologramEnabled.getOrDefault(crateId, false);
                    crateHologramEnabled.put(crateId, nextHolo);
                    saveCrates();
                    refreshCrateHologram(crateId);
                    player.sendMessage(color("&a" + crateId + " &7hologrami: " + (nextHolo ? "&aAktif" : "&cKapali")));
                }
                openSingleCrateEditor(player, crateId);
            } else if (slot == 46) {
                boolean next = !crateEnabled.getOrDefault(crateId, true);
                crateEnabled.put(crateId, next);
                saveCrates();
                openSingleCrateEditor(player, crateId);
            } else if (slot == 47) {
                player.closeInventory();
                awaitingBlockAttach.put(player.getUniqueId(), crateId);
                player.sendMessage(color("&e" + crateId + " &7kasasina baglamak istedigin bloga sag tikla."));
            } else if (slot == 49) {
                openCratesListGui(player);
            } else if (slot == 52) {
                deleteCrate(crateId);
                player.sendMessage(msg("crate-deleted", "&c%crate% &7adli kasa silindi!").replace("%crate%", crateId));
                openCratesListGui(player);
            }
            return;
        }

        if (title.startsWith(TITLE_KEY_PREFIX)) {
            String crateId = title.substring(TITLE_KEY_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
            int rawSlot = event.getRawSlot();
            if (rawSlot < 27) {
                if (rawSlot == KEY_DROP_SLOT) {
                    return;
                }
                event.setCancelled(true);
                if (rawSlot == 22) {
                    ItemStack chosen = event.getInventory().getItem(KEY_DROP_SLOT);
                    setCustomKeyItem(crateId, chosen);
                    player.sendMessage(color("&3" + crateId + " &7kasasinin anahtari guncellendi!"));
                    openSingleCrateEditor(player, crateId);
                }
            }
            return;
        }

        if (title.startsWith(TITLE_REWARDS_PREFIX)) {
            if (event.getRawSlot() == 49) {
                event.setCancelled(true);
                String crateId = title.substring(TITLE_REWARDS_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
                saveRewardsFromGui(crateId, event.getInventory());
                openSingleCrateEditor(player, crateId);
            }
            return;
        }

        if (title.startsWith(TITLE_PREVIEW_PREFIX)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        String title = strip(event.getView().getTitle());
        if (title == null) return;

        if (title.startsWith(TITLE_REWARDS_PREFIX)) {
            String crateId = title.substring(TITLE_REWARDS_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
            saveRewardsFromGui(crateId, event.getInventory());
            if (event.getPlayer() instanceof Player player) {
                player.sendMessage(color("&a" + crateId + " &7kasasinin odulleri kaydedildi!"));
            }
        } else if (title.startsWith(TITLE_KEY_PREFIX)) {
            String crateId = title.substring(TITLE_KEY_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
            ItemStack chosen = event.getInventory().getItem(KEY_DROP_SLOT);
            setCustomKeyItem(crateId, chosen);
            if (event.getPlayer() instanceof Player player) {
                player.sendMessage(color("&3" + crateId + " &7kasasinin anahtar esyasi kaydedildi!"));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockBreak(BlockBreakEvent event) {
        String crateId = getCrateAtBlock(event.getBlock().getLocation());
        if (crateId != null) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            if (isDebounced(player)) return;
            if (player.isSneaking() && player.hasPermission("novaricrates.admin")) {
                openSingleCrateEditor(player, crateId);
            } else {
                openPreviewGui(player, crateId);
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        Player player = event.getPlayer();

        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            String attachCrate = awaitingBlockAttach.remove(player.getUniqueId());
            if (attachCrate != null) {
                event.setCancelled(true);
                Block clicked = event.getClickedBlock();
                crateBlocks.put(attachCrate, clicked.getLocation());
                saveCrates();
                refreshCrateHologram(attachCrate);
                player.sendMessage(color("&a" + attachCrate + " &7kasasi secilen bloga baglandi ve hologrami olusturuldu!"));
                return;
            }
        }

        if (event.getClickedBlock() != null) {
            String blockCrate = getCrateAtBlock(event.getClickedBlock().getLocation());
            if (blockCrate != null) {
                event.setCancelled(true);
                if (isDebounced(player)) return;
                if (action == Action.LEFT_CLICK_BLOCK) {
                    if (player.isSneaking() && player.hasPermission("novaricrates.admin")) {
                        openSingleCrateEditor(player, blockCrate);
                    } else {
                        openPreviewGui(player, blockCrate);
                    }
                } else if (action == Action.RIGHT_CLICK_BLOCK) {
                    openCrate(player, blockCrate, true);
                }
                return;
            }
        }

        ItemStack item = event.getItem();
        String crateId = getCrateIdFromItem(item);
        if (crateId != null && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)) {
            event.setCancelled(true);
            if (isDebounced(player)) return;
            if (openCrate(player, crateId, true) && item != null && item.getAmount() > 0) {
                item.setAmount(item.getAmount() - 1);
            }
        }
    }
}
