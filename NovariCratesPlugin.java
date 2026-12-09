package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

public class NovariCratesPlugin extends JavaPlugin implements Listener, TabCompleter {

    private File cratesFile;
    private FileConfiguration cratesConfig;
    private NamespacedKey crateItemKey;
    private NamespacedKey keyItemKey;

    private final Map<String, List<ItemStack>> crateRewards = new LinkedHashMap<>();
    private final Map<String, Material> crateIcons = new LinkedHashMap<>();

    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "oluştur", "sil", "edit", "kasaver", "anahtarver", "ödülver", "önizle", "reload", "yenile"
    );

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.cratesFile = new File(getDataFolder(), "crates.yml");
        this.crateItemKey = new NamespacedKey(this, "crate_id");
        this.keyItemKey = new NamespacedKey(this, "key_id");

        loadCrates();

        if (getCommand("kasa") != null) {
            getCommand("kasa").setExecutor(this);
            getCommand("kasa").setTabCompleter(this);
        }

        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("NovariCrates tek sinif yapisi ile aktif edildi!");
    }

    @Override
    public void onDisable() {
        saveCrates();
        getLogger().info("NovariCrates kapatildi.");
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    private String msg(String path) {
        String prefix = getConfig().getString("prefix", "&6&lNOVARIS KASA &8»&7 ");
        String raw = getConfig().getString("messages." + path, "&cMesaj bulunamadi: " + path);
        return color(prefix + raw);
    }

    private void reloadAll() {
        reloadConfig();
        loadCrates();
    }

    private void loadCrates() {
        if (!cratesFile.exists()) {
            saveResource("crates.yml", false);
        }
        cratesConfig = YamlConfiguration.loadConfiguration(cratesFile);
        crateRewards.clear();
        crateIcons.clear();

        ConfigurationSection section = cratesConfig.getConfigurationSection("crates");
        if (section == null) return;

        for (String crateName : section.getKeys(false)) {
            String key = crateName.toLowerCase(Locale.ROOT);
            String matName = section.getString(crateName + ".icon", "CHEST");
            Material icon = Material.matchMaterial(matName);
            crateIcons.put(key, icon != null ? icon : Material.CHEST);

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
            cratesConfig.set(base + ".rewards", entry.getValue());
        }
        try {
            cratesConfig.save(cratesFile);
        } catch (IOException e) {
            getLogger().severe("crates.yml kaydedilemedi: " + e.getMessage());
        }
    }

    private boolean crateExists(String name) {
        return crateRewards.containsKey(name.toLowerCase(Locale.ROOT));
    }

    private boolean createCrate(String name, Material icon) {
        String key = name.toLowerCase(Locale.ROOT);
        if (crateRewards.containsKey(key)) return false;
        crateIcons.put(key, icon == null ? Material.CHEST : icon);
        crateRewards.put(key, new ArrayList<>());
        saveCrates();
        return true;
    }

    private boolean deleteCrate(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (!crateRewards.containsKey(key)) return false;
        crateRewards.remove(key);
        crateIcons.remove(key);
        saveCrates();
        return true;
    }

    private List<ItemStack> getRewards(String crateName) {
        return crateRewards.computeIfAbsent(crateName.toLowerCase(Locale.ROOT), k -> new ArrayList<>());
    }

    private void addRewardItem(String crateName, ItemStack item) {
        String key = crateName.toLowerCase(Locale.ROOT);
        if (!crateRewards.containsKey(key) || item == null || item.getType().isAir()) return;
        crateRewards.get(key).add(item.clone());
        saveCrates();
    }

    private ItemStack buildCrateItem(String crateName, int amount) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Material icon = crateIcons.getOrDefault(key, Material.CHEST);
        ItemStack stack = new ItemStack(icon, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&6&l" + crateName.toUpperCase(Locale.ROOT) + " &eKasasi"));
            meta.setLore(Arrays.asList(
                    color("&7Sag tiklayarak ac veya &f/kasa önizle " + key + " &7ile bak"),
                    color("&8Novaris Craft Kasa Sistemi")
            ));
            meta.getPersistentDataContainer().set(crateItemKey, PersistentDataType.STRING, key);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack buildKeyItem(String crateName, int amount) {
        String key = crateName.toLowerCase(Locale.ROOT);
        ItemStack stack = new ItemStack(Material.TRIPWIRE_HOOK, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&e&l" + crateName.toUpperCase(Locale.ROOT) + " &6Anahtari"));
            meta.setLore(Arrays.asList(
                    color("&7" + crateName.toUpperCase(Locale.ROOT) + " kasasini acmak icin kullanilir"),
                    color("&8Novaris Craft Anahtar")
            ));
            meta.getPersistentDataContainer().set(keyItemKey, PersistentDataType.STRING, key);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private String getCrateIdFromItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(crateItemKey, PersistentDataType.STRING);
    }

    private String getKeyIdFromItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(keyItemKey, PersistentDataType.STRING);
    }

    private void openEditGui(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 54, color("&8Duzenle: &6" + key));
        List<ItemStack> rewards = getRewards(key);
        for (int i = 0; i < Math.min(rewards.size(), 54); i++) {
            inv.setItem(i, rewards.get(i).clone());
        }
        player.openInventory(inv);
    }

    private void saveEditGui(String crateName, Inventory inv) {
        String key = crateName.toLowerCase(Locale.ROOT);
        List<ItemStack> updated = new ArrayList<>();
        for (ItemStack item : inv.getContents()) {
            if (item != null && !item.getType().isAir()) {
                updated.add(item.clone());
            }
        }
        crateRewards.put(key, updated);
        saveCrates();
    }

    private void openPreviewGui(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 54, color("&8Onizle: &e" + key));
        List<ItemStack> rewards = getRewards(key);
        for (int i = 0; i < Math.min(rewards.size(), 54); i++) {
            inv.setItem(i, rewards.get(i).clone());
        }
        player.openInventory(inv);
    }

    private boolean consumeKey(Player player, String crateName) {
        String key = crateName.toLowerCase(Locale.ROOT);
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && key.equals(getKeyIdFromItem(stack)) && stack.getAmount() > 0) {
                stack.setAmount(stack.getAmount() - 1);
                return true;
            }
        }
        return false;
    }

    private boolean openCrate(Player player, String crateName, boolean requireKey) {
        String key = crateName.toLowerCase(Locale.ROOT);
        if (!crateExists(key)) {
            player.sendMessage(msg("crate-not-found").replace("%crate%", key));
            return false;
        }
        List<ItemStack> rewards = getRewards(key);
        if (rewards.isEmpty()) {
            player.sendMessage(msg("no-rewards"));
            return false;
        }
        if (requireKey && !consumeKey(player, key)) {
            player.sendMessage(msg("no-key").replace("%crate%", key));
            return false;
        }
        ItemStack won = rewards.get(ThreadLocalRandom.current().nextInt(rewards.size())).clone();
        giveItemSafely(player, won);
        player.sendMessage(color(getConfig().getString("prefix", "&6&lNOVARIS KASA &8»&7 ")
                + "&a" + key + " &7kasasindan &e" + won.getAmount() + "x " + won.getType().name() + " &7kazandin!"));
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
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("novaricrates.admin")) {
            sender.sendMessage(msg("no-permission"));
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(msg("unknown-subcommand"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "reload", "yenile" -> {
                reloadAll();
                sender.sendMessage(msg("reloaded"));
                return true;
            }
            case "oluştur", "olustur" -> {
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa oluştur <kasaAdı> [materyal]"));
                    return true;
                }
                String name = args[1];
                if (crateExists(name)) {
                    sender.sendMessage(msg("crate-exists").replace("%crate%", name));
                    return true;
                }
                Material icon = Material.CHEST;
                if (args.length >= 3) {
                    Material parsed = Material.matchMaterial(args[2].toUpperCase(Locale.ROOT));
                    if (parsed != null) icon = parsed;
                }
                createCrate(name, icon);
                sender.sendMessage(msg("crate-created").replace("%crate%", name));
                return true;
            }
            case "sil" -> {
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa sil <kasaAdı>"));
                    return true;
                }
                if (!deleteCrate(args[1])) {
                    sender.sendMessage(msg("crate-not-found").replace("%crate%", args[1]));
                    return true;
                }
                sender.sendMessage(msg("crate-deleted").replace("%crate%", args[1]));
                return true;
            }
            case "edit" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(color("&cBu komut sadece oyuncular icindir."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(color("&cKullanim: &f/kasa edit <kasaAdı>"));
                    return true;
                }
                if (!crateExists(args[1])) {
                    sender.sendMessage(msg("crate-not-found").replace("%crate%", args[1]));
                    return true;
                }
                openEditGui(player, args[1]);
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
                    sender.sendMessage(msg("crate-not-found").replace("%crate%", args[1]));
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
                    sender.sendMessage(msg("crate-not-found").replace("%crate%", args[2]));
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
                    sender.sendMessage(msg("crate-not-found").replace("%crate%", args[2]));
                    return true;
                }
                int amount = parseAmount(args, 3, 1);
                giveItemSafely(target, buildKeyItem(args[2], amount));
                sender.sendMessage(color("&a" + target.getName() + " &7adli oyuncuya &e" + amount + "x " + args[2] + " &7anahtari verildi."));
                return true;
            }
            case "ödülver", "odulver" -> {
                if (args.length >= 3 && args[1].equalsIgnoreCase("ekle")) {
                    if (!(sender instanceof Player player)) {
                        sender.sendMessage(color("&cBu komut sadece oyuncular icindir."));
                        return true;
                    }
                    if (!crateExists(args[2])) {
                        sender.sendMessage(msg("crate-not-found").replace("%crate%", args[2]));
                        return true;
                    }
                    ItemStack hand = player.getInventory().getItemInMainHand();
                    if (hand.getType().isAir()) {
                        sender.sendMessage(color("&cElinde kasaya eklenecek bir esya tutmalisin!"));
                        return true;
                    }
                    addRewardItem(args[2], hand);
                    sender.sendMessage(color("&a" + args[2] + " &7kasasina elindeki esya odul olarak eklendi!"));
                    return true;
                }

                if (args.length < 3) {
                    sender.sendMessage(color("&cKullanim: &f/kasa ödülver <oyuncu> <kasaAdı> [sıra] &7veya &f/kasa ödülver ekle <kasaAdı>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(color("&cOyuncu bulunamadi: &f" + args[1]));
                    return true;
                }
                if (!crateExists(args[2])) {
                    sender.sendMessage(msg("crate-not-found").replace("%crate%", args[2]));
                    return true;
                }
                List<ItemStack> rewards = getRewards(args[2]);
                if (rewards.isEmpty()) {
                    sender.sendMessage(msg("no-rewards"));
                    return true;
                }
                int idx = parseAmount(args, 3, 1) - 1;
                if (idx < 0 || idx >= rewards.size()) idx = 0;
                giveItemSafely(target, rewards.get(idx).clone());
                sender.sendMessage(color("&a" + target.getName() + " &7adli oyuncuya &e" + args[2] + " &7kasasindan odul verildi."));
                return true;
            }
            default -> {
                sender.sendMessage(msg("unknown-subcommand"));
                return true;
            }
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return SUBCOMMANDS.stream()
                    .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .collect(Collectors.toList());
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("sil") || sub.equals("edit") || sub.equals("önizle") || sub.equals("onizle")) {
                return crateRewards.keySet().stream()
                        .filter(c -> c.startsWith(args[1].toLowerCase(Locale.ROOT)))
                        .collect(Collectors.toList());
            }
            if (sub.equals("kasaver") || sub.equals("anahtarver") || sub.equals("ödülver") || sub.equals("odulver")) {
                List<String> list = new ArrayList<>();
                if (sub.equals("ödülver") || sub.equals("odulver")) list.add("ekle");
                Bukkit.getOnlinePlayers().forEach(p -> list.add(p.getName()));
                return list.stream()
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
    public void onInventoryClick(InventoryClickEvent event) {
        String title = ChatColor.stripColor(event.getView().getTitle());
        if (title.startsWith("Onizle: ")) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        String title = ChatColor.stripColor(event.getView().getTitle());
        if (title.startsWith("Duzenle: ")) {
            String crateName = title.replace("Duzenle: ", "").trim();
            saveEditGui(crateName, event.getInventory());
            if (event.getPlayer() instanceof Player player) {
                player.sendMessage(color("&a" + crateName + " &7kasasinin odulleri kaydedildi!"));
            }
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        String crateId = getCrateIdFromItem(item);
        if (crateId != null) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            if (openCrate(player, crateId, true)) {
                if (item != null && item.getAmount() > 0) {
                    item.setAmount(item.getAmount() - 1);
                }
            }
        }
    }
}
