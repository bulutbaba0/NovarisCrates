package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;

public class CrateListener implements Listener {

    private final NovariCratesPlugin plugin;

    public CrateListener(NovariCratesPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        for (CrateData crate : plugin.getCrateManager().getAllCrates()) {
            plugin.getHologramManager().updatePlayerLines(player, crate);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        String mainTitle = plugin.color(plugin.getConfig().getString("main-menu-title", "&8&lKasalar"));

        if (title.equals(mainTitle)) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType() == Material.AIR) return;

            for (CrateData crate : plugin.getCrateManager().getAllCrates()) {
                if (crate.getGuiMaterial() == clicked.getType()) {
                    if (event.getClick() == ClickType.RIGHT) {
                        plugin.getCrateManager().openPreviewMenu(player, crate);
                    } else {
                        player.closeInventory();
                        spinCrate(player, crate);
                    }
                    return;
                }
            }
            return;
        }

        String spinPrefix = plugin.color(plugin.getConfig().getString("spin-title-prefix", "&8Açılıyor: "));
        if (title.startsWith(plugin.color("&8İçerik: ")) || title.startsWith(spinPrefix)) {
            event.setCancelled(true);
        }
    }

    private void spinCrate(Player player, CrateData crate) {
        List<RewardItem> rewards = crate.getRewards();
        if (rewards.isEmpty()) {
            player.sendMessage(plugin.getPrefix() + "&cBu kasada ödül yok.");
            return;
        }
        if (!plugin.getCrateManager().consumeKey(player.getUniqueId(), crate.getId())) {
            player.sendMessage(plugin.getPrefix() + "&cAnahtarın yok.");
            return;
        }

        RewardItem won = plugin.getCrateManager().rollReward(crate);
        String spinPrefix = plugin.color(plugin.getConfig().getString("spin-title-prefix", "&8Açılıyor: "));
        Inventory inv = Bukkit.createInventory(null, 27, spinPrefix + plugin.color(crate.getDisplayName()));
        player.openInventory(inv);

        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancel();
                    return;
                }
                for (int i = 0; i < 27; i++) {
                    if (i != 13) {
                        inv.setItem(i, new ItemStack(Material.GRAY_STAINED_GLASS_PANE));
                    }
                }
                if (step < 16) {
                    RewardItem preview = rewards.get(step % rewards.size());
                    inv.setItem(13, preview.toMenuItem(plugin));
                    step += 2;
                } else {
                    inv.setItem(13, won.toMenuItem(plugin));
                    plugin.getCrateManager().giveReward(player, won);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }
}
