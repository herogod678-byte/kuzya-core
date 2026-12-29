package ru.kuzya.core;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;

/** Запрещённые команды и список команд в подсказке (/ + Tab) только из белого списка. */
public final class CommandGuard implements Listener {
    private final KuzyaCore pl;
    private Set<String> blocked = new HashSet<>();
    private Set<String> visible = new HashSet<>();

    public CommandGuard(KuzyaCore pl) {
        this.pl = pl;
        reload();
    }

    public void reload() {
        blocked = lower(pl.getConfig().getStringList("blocked-commands"));
        visible = lower(pl.getConfig().getStringList("visible-commands"));
    }

    private static Set<String> lower(List<String> l) {
        Set<String> s = new HashSet<>();
        for (String x : l) s.add(x.toLowerCase(Locale.ROOT));
        return s;
    }

    private boolean bypass(Player p) {
        return p.hasPermission("kcore.cmdbypass");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (bypass(p)) return;
        String raw = e.getMessage();
        if (raw.length() < 2) return;
        String label = raw.substring(1).split("\\s+")[0].toLowerCase(Locale.ROOT);
        boolean namespaced = label.contains(":");
        if (namespaced || blocked.contains(label)) {
            e.setCancelled(true);
            p.sendMessage(T.m("&fНеизвестная команда. Напиши &e/menu&f, чтобы увидеть, что можно."));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSend(PlayerCommandSendEvent e) {
        if (bypass(e.getPlayer())) return;
        e.getCommands().removeIf(c -> !visible.contains(c.toLowerCase(Locale.ROOT)));
    }
}
