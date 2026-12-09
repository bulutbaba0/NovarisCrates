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

public class CrateGuiListener implements Listener {

    private final NovariCratesPlugin plugin;

    public CrateGuiListener(NovariCratesPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        for (CrateData crate : plugin.getCrateManager().getAllCrates()) {
            plugin.getHologramHook().updateForPlayer(player, crate);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        String mainTitle = plugin.color(plugin.getConfig().getString("main-menu-title", "&8&lNovarisCraft &8- &6Kasalar"));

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
                        startSpin(player, crate);
                    }
                    return;
                }
            }
            return;
        }

        if (title.startsWith(plugin.color("&8İçerik: ")) || title.startsWith(plugin.color(plugin.getConfig().getString("spin-title-prefix", "&8Açılıyor: &e")))) {
            event.setCancelled(true);
        }
    }

    private void startSpin(Player player, CrateData crate) {
        List<RewardItem> rewards = crate.getRewards();
        if (rewards.isEmpty()) {
            player.sendMessage(plugin.getPrefix() + "&cBu kasada ödül tanımlı değil.");
            return;
        }
        if (!plugin.getCrateManager().consumeKey(player.getUniqueId(), crate.getId())) {
            player.sendMessage(plugin.getPrefix() + "&cBu kasa için anahtarın yok.");
            return;
        }

        RewardItem finalReward = plugin.getCrateManager().rollReward(crate);
        Inventory spinInv = Bukkit.createInventory(null, 27, plugin.color(plugin.getConfig().getString("spin-title-prefix", "&8Açılıyor: &e") + crate.getDisplayName()));
        player.openInventory(spinInv);

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancel();
                    return;
                }
                for (int i = 0; i < 27; i++) {
                    if (i != 13) {
                        spinInv.setItem(i, new ItemStack(Material.GRAY_STAINED_GLASS_PANE));
                    }
                }
                if (ticks < 16) {
                    RewardItem randomShow = rewards.get(ticks % rewards.size());
                    spinInv.setItem(13, randomShow.buildDisplayItem(plugin));
                    ticks += 2;
                } else {
                    spinInv.setItem(13, finalReward.buildDisplayItem(plugin));
                    plugin.getCrateManager().giveReward(player, finalReward);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }
}
