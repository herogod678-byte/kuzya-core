package ru.kuzya.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class KuzyaCore extends JavaPlugin implements CommandExecutor, TabCompleter {
    private Punish punish;
    private Vanish vanish;
    private Msgs msgs;
    private Trade trade;
    private CommandGuard guard;
    private Eco eco;
    private boolean ecoTried;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        punish = new Punish(this);
        vanish = new Vanish(this);
        msgs = new Msgs(this);
        trade = new Trade(this);
        guard = new CommandGuard(this);
        Bukkit.getPluginManager().registerEvents(punish, this);
        Bukkit.getPluginManager().registerEvents(vanish, this);
        Bukkit.getPluginManager().registerEvents(msgs, this);
        Bukkit.getPluginManager().registerEvents(trade, this);
        Bukkit.getPluginManager().registerEvents(guard, this);

        Cmds cmds = new Cmds(this);
        for (String n : List.of("gmc", "gms", "gma", "gmsp", "gm", "speed", "fly", "heal", "feed", "tp", "tphere",
                "vanish", "ban", "tempban", "unban", "mute", "tempmute", "unmute", "kick")) {
            PluginCommand pc = getCommand(n);
            if (pc != null) {
                pc.setExecutor(cmds);
                pc.setTabCompleter(cmds);
            }
        }
        for (String n : List.of("trade", "pvp", "kcore")) {
            PluginCommand pc = getCommand(n);
            if (pc != null) {
                pc.setExecutor(this);
                pc.setTabCompleter(this);
            }
        }
        Bukkit.getScheduler().runTaskTimer(this, () -> vanish.tick(), 40L, 40L);
        // забаненных, которые уже онлайн (бан выдан до перезапуска плагина), выкидываем
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                Punish.Entry b = punish.ban(p.getUniqueId());
                if (b != null) punish.kickBanned(p, b);
            }
        }, 200L, 200L);
        getLogger().info("KuzyaCore включён.");
    }

    @Override
    public void onDisable() {
        if (trade != null) trade.closeAll();
        if (punish != null) punish.save();
    }

    public Punish punish() { return punish; }
    public Vanish vanish() { return vanish; }
    public Msgs msgs() { return msgs; }

    public Eco eco() {
        if (eco == null && !ecoTried) {
            org.bukkit.plugin.Plugin shop = Bukkit.getPluginManager().getPlugin("KuzyaShop");
            if (shop != null && shop.isEnabled()) {
                ecoTried = true;
                try {
                    eco = new Eco(shop);
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    getLogger().warning("Не удалось подключить экономику KuzyaShop: " + ex.getMessage());
                }
            }
        }
        return eco;
    }

    // ---------- /trade, /pvp, /kcore ----------

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase(Locale.ROOT);
        if (n.equals("kcore")) {
            kcore(s, a);
            return true;
        }
        if (!(s instanceof Player p)) {
            s.sendMessage("Только для игроков.");
            return true;
        }
        if (n.equals("trade")) {
            trade.command(p, a);
        } else if (n.equals("pvp")) {
            pvp(p, a);
        }
        return true;
    }

    private void pvp(Player p, String[] a) {
        if (!msgs.isNewbie(p)) {
            p.sendMessage(T.m("&7У тебя нет защиты новичка (или ты от неё отказался). PvP работает по правилам региона."));
            return;
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("confirm")) {
            msgs.disableFor(p);
            p.sendMessage(T.m("&cЗащита новичка отключена навсегда. Теперь тебя могут бить."));
            return;
        }
        p.sendMessage(T.m("&aТы под защитой новичка: осталось &f" + Dur.left(msgs.leftMs(p)) + "&a. Никто не может бить тебя, и ты не можешь бить игроков."));
        p.sendMessage(T.m("&7Отказаться от защиты можно навсегда: &f/pvp confirm"));
    }

    private void kcore(CommandSender s, String[] a) {
        if (!s.hasPermission("kcore.admin")) {
            s.sendMessage(T.m("&cНет прав."));
            return;
        }
        if (a.length == 0) {
            s.sendMessage(T.m("&e/kcore reload &7— перечитать config.yml"));
            s.sendMessage(T.m("&e/kcore lpsetup &7— создать группы и права в LuckPerms (файл luckperms-setup.txt)"));
            s.sendMessage(T.m("&e/kcore lpfile &7— показать, где лежит файл с командами"));
            return;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "reload":
                reloadConfig();
                guard.reload();
                s.sendMessage(T.m("&aКонфиг перечитан."));
                break;
            case "lpsetup":
                lpSetup(s);
                break;
            case "lpfile":
                s.sendMessage(T.m("&7Файл: &fplugins/KuzyaCore/luckperms-setup.txt &7(можно выполнить вручную по строкам)."));
                break;
            default:
                s.sendMessage(T.m("&cНеизвестная подкоманда."));
                break;
        }
    }

    private void lpSetup(CommandSender s) {
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            s.sendMessage(T.m("&cLuckPerms не найден."));
            return;
        }
        List<String> lines = new ArrayList<>();
        try (InputStream in = getResource("luckperms-setup.txt")) {
            if (in == null) {
                s.sendMessage(T.m("&cФайл не найден в плагине."));
                return;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String l;
            while ((l = r.readLine()) != null) {
                l = l.trim();
                if (l.isEmpty() || l.startsWith("#")) continue;
                lines.add(l);
            }
        } catch (IOException ex) {
            s.sendMessage(T.m("&cНе удалось прочитать файл: " + ex.getMessage()));
            return;
        }
        s.sendMessage(T.m("&aВыполняю " + lines.size() + " команд LuckPerms, это займёт около " + (lines.size() / 4 + 1) + " сек..."));
        final int total = lines.size();
        for (int i = 0; i < total; i++) {
            final String line = lines.get(i);
            final boolean last = i == total - 1;
            Bukkit.getScheduler().runTaskLater(this, () -> {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
                if (last) s.sendMessage(T.m("&aГотово: группы и права LuckPerms настроены."));
            }, 5L * (i + 1));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String n = cmd.getName().toLowerCase(Locale.ROOT);
        if (n.equals("kcore") && a.length == 1) out.addAll(List.of("reload", "lpsetup", "lpfile"));
        else if (n.equals("trade") && a.length == 1) {
            out.addAll(List.of("accept", "deny"));
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        }
        return out;
    }
}
