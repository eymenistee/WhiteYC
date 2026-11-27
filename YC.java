package com.whitemc.yc;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class YC extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private static final double RADIUS = 15.0;
    private static final String PREFIX = "&7WhiteMC | ";
    private static final String PERM = "whitemc.yc";

    private final Set<UUID> chatOpen = new HashSet<>();
    private final Map<UUID, UUID> spectating = new HashMap<>();   // izleyen -> izlenen
    private final Map<UUID, GameMode> oldMode = new HashMap<>();  // izleyenin eski modu

    @Override
    public void onEnable() {
        getCommand("yc").setExecutor(this);
        getCommand("yc").setTabCompleter(this);
        Bukkit.getPluginManager().registerEvents(this, this);

        // 15 blok sınırı kontrolü (her 5 tick)
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (UUID spectatorId : new ArrayList<>(spectating.keySet())) {
                Player spectator = Bukkit.getPlayer(spectatorId);
                Player target = Bukkit.getPlayer(spectating.get(spectatorId));

                if (spectator == null) {
                    spectating.remove(spectatorId);
                    oldMode.remove(spectatorId);
                    continue;
                }
                if (target == null || !target.isOnline()) {
                    msg(spectator, "&cİzlediğin oyuncu oyundan çıktı.");
                    stopSpectate(spectator);
                    continue;
                }
                if (!spectator.getWorld().equals(target.getWorld())
                        || spectator.getLocation().distance(target.getLocation()) > RADIUS) {
                    spectator.teleport(target.getLocation());
                }
            }
        }, 5L, 5L);
    }

    @Override
    public void onDisable() {
        for (UUID id : new ArrayList<>(spectating.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                p.setGameMode(oldMode.getOrDefault(id, GameMode.SURVIVAL));
            }
        }
        spectating.clear();
        oldMode.clear();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Bu komutu sadece oyuncular kullanabilir.");
            return true;
        }
        if (!player.hasPermission(PERM)) {
            msg(player, "&cBu komutu kullanamazsın!");
            return true;
        }

        // /yc -> yetkili sohbetini aç/kapat
        if (args.length == 0) {
            if (chatOpen.remove(player.getUniqueId())) {
                msg(player, "&cYetkili sohbeti kapatıldı.");
            } else {
                chatOpen.add(player.getUniqueId());
                msg(player, "&aYetkili sohbeti açıldı.");
            }
            return true;
        }

        // /yc spectate ...
        if (args[0].equalsIgnoreCase("spectate")) {
            if (args.length < 2) {
                msg(player, "&cKullanım: /yc spectate <oyuncu> veya /yc spectate leave");
                return true;
            }

            String a = args[1];
            // /yc spectate leave | çık | cık
            if (a.equalsIgnoreCase("leave") || a.equalsIgnoreCase("çık")
                    || a.equalsIgnoreCase("cık") || a.equalsIgnoreCase("cik")) {
                if (!spectating.containsKey(player.getUniqueId())) {
                    msg(player, "&cZaten kimseyi izlemiyorsun.");
                    return true;
                }
                stopSpectate(player);
                msg(player, "&cİzleme bitti.");
                player.performCommand("spawn"); // /spawn komutunu çalıştır
                return true;
            }

            Player target = Bukkit.getPlayerExact(a);
            if (target == null) {
                msg(player, "&cOyuncu bulunamadı.");
                return true;
            }
            if (target.equals(player)) {
                msg(player, "&cKendini izleyemezsin.");
                return true;
            }

            if (!spectating.containsKey(player.getUniqueId())) {
                oldMode.put(player.getUniqueId(), player.getGameMode());
            }
            spectating.put(player.getUniqueId(), target.getUniqueId());
            player.setGameMode(GameMode.SPECTATOR);
            player.teleport(target.getLocation());
            msg(player, "&a" + target.getName() + " adlı oyuncuyu izliyorsun. &7(" + (int) RADIUS
                    + " blok sınırı, çıkmak için /yc spectate leave)");
            return true;
        }

        msg(player, "&cKullanım: /yc veya /yc spectate <oyuncu|leave>");
        return true;
    }

    private void stopSpectate(Player p) {
        spectating.remove(p.getUniqueId());
        GameMode old = oldMode.remove(p.getUniqueId());
        p.setGameMode(old != null ? old : GameMode.SURVIVAL);
    }

    // Yetkili sohbeti
    @EventHandler
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        if (!chatOpen.contains(p.getUniqueId())) return;

        e.setCancelled(true);
        String line = color("&6YC &8| &7" + p.getName() + "&8: &f") + e.getMessage();
        Bukkit.getScheduler().runTask(this, () -> {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.hasPermission(PERM)) online.sendMessage(line);
            }
            Bukkit.getConsoleSender().sendMessage(line);
        });
    }

    // Çıkış yapan yetkilinin modu eski haline dönsün
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        chatOpen.remove(p.getUniqueId());
        if (spectating.containsKey(p.getUniqueId())) {
            stopSpectate(p);
        }
    }

    // Tab tamamlama
    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission(PERM)) return out;

        if (args.length == 1) {
            if ("spectate".startsWith(args[0].toLowerCase())) out.add("spectate");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("spectate")) {
            String s = args[1].toLowerCase();
            if ("leave".startsWith(s)) out.add("leave");
            if ("çık".startsWith(s)) out.add("çık");
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase().startsWith(s)) out.add(p.getName());
            }
        }
        return out;
    }

    private void msg(Player p, String text) {
        p.sendMessage(color(PREFIX + text));
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
