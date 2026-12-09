package com.novariscraft.crates;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class CrateCommand implements CommandExecutor, TabCompleter {

    private final NovariCratesPlugin plugin;

    public CrateCommand(NovariCratesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Bu komut oyuncu içindir.");
                return true;
            }
            plugin.getCrateManager().openMainMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("reload")) {
            if (!sender.hasPermission("novaricrates.admin")) {
                sender.sendMessage(plugin.getPrefix() + "&cYetkin yok.");
                return true;
            }
            plugin.reloadConfig();
            plugin.getCrateManager().loadAll();
            sender.sendMessage(plugin.getPrefix() + "&aKasalar ve hologramlar yeniden yüklendi.");
            return true;
        }

        if (sub.equals("holo")) {
            if (!sender.hasPermission("novaricrates.admin")) {
                sender.sendMessage(plugin.getPrefix() + "&cYetkin yok.");
                return true;
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Bu komut oyuncu içindir.");
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage(plugin.getPrefix() + "&eKullanım: /kasa holo <kasa>");
                return true;
            }
            CrateData crate = plugin.getCrateManager().getCrate(args[1]);
            if (crate == null) {
                sender.sendMessage(plugin.getPrefix() + "&cBöyle bir kasa bulunamadı.");
                return true;
            }
            Location loc = player.getLocation().clone().add(0, 1.5, 0);
            plugin.getCrateManager().setCrateHologramLocation(crate.getId(), loc);
            sender.sendMessage(plugin.getPrefix() + "&a" + crate.getId() + " &7kasası için hologram ayarlandı.");
            return true;
        }

        if (sub.equals("anahtarver")) {
            if (!sender.hasPermission("novaricrates.admin")) {
                sender.sendMessage(plugin.getPrefix() + "&cYetkin yok.");
                return true;
            }
            if (args.length < 4) {
                sender.sendMessage(plugin.getPrefix() + "&eKullanım: /kasa anahtarver <oyuncu> <kasa> <adet>");
                return true;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(plugin.getPrefix() + "&cOyuncu bulunamadı.");
                return true;
            }
            CrateData crate = plugin.getCrateManager().getCrate(args[2]);
            if (crate == null) {
                sender.sendMessage(plugin.getPrefix() + "&cKasa bulunamadı.");
                return true;
            }
            int amount;
            try {
                amount = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                sender.sendMessage(plugin.getPrefix() + "&cGeçerli bir sayı gir.");
                return true;
            }
            if (amount <= 0) {
                sender.sendMessage(plugin.getPrefix() + "&cAdet 0'dan büyük olmalı.");
                return true;
            }
            plugin.getCrateManager().addKeys(target.getUniqueId(), crate.getId(), amount);
            sender.sendMessage(plugin.getPrefix() + "&e" + target.getName() + " &7oyuncusuna &a" + amount + "x " + plugin.color(crate.getDisplayName()) + " &7anahtarı verildi.");
            target.sendMessage(plugin.getPrefix() + "&a" + amount + "x " + plugin.color(crate.getDisplayName()) + " &7anahtarı kazandın!");
            return true;
        }

        if (sub.equals("ac") || sub.equals("aç")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Bu komut oyuncu içindir.");
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage(plugin.getPrefix() + "&eKullanım: /kasa aç <kasa>");
                return true;
            }
            CrateData crate = plugin.getCrateManager().getCrate(args[1]);
            if (crate == null) {
                sender.sendMessage(plugin.getPrefix() + "&cKasa bulunamadı.");
                return true;
            }
            if (!plugin.getCrateManager().consumeKey(player.getUniqueId(), crate.getId())) {
                sender.sendMessage(plugin.getPrefix() + "&cBu kasa için anahtarın yok.");
                return true;
            }
            RewardItem won = plugin.getCrateManager().rollReward(crate);
            plugin.getCrateManager().giveReward(player, won);
            return true;
        }

        sender.sendMessage(plugin.getPrefix() + "&eKomutlar: /kasa, /kasa aç <kasa>, /kasa anahtarver <oyuncu> <kasa> <adet>, /kasa holo <kasa>, /kasa reload");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("aç", "anahtarver", "holo", "reload").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("aç") || args[0].equalsIgnoreCase("ac") || args[0].equalsIgnoreCase("holo"))) {
            return plugin.getCrateManager().getAllCrates().stream()
                    .map(CrateData::getId)
                    .filter(s -> s.startsWith(args[1].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("anahtarver")) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(s -> s.toLowerCase().startsWith(args[1].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("anahtarver")) {
            return plugin.getCrateManager().getAllCrates().stream()
                    .map(CrateData::getId)
                    .filter(s -> s.startsWith(args[2].toLowerCase()))
                    .collect(Collectors.toList());
        }
        return new ArrayList<>();
    }
}
