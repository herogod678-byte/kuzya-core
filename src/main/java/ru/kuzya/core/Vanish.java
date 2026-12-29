package ru.kuzya.core;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Тихий ваниш: игрока не видят, не слышат, мобы не замечают, ничего не подбирается. */
public final class Vanish implements Listener {
    private final KuzyaCore pl;
    private final Set<UUID> hidden = new HashSet<>();

    public Vanish(KuzyaCore pl) {
        this.pl = pl;
    }

    public boolean is(Player p) {
        return hidden.contains(p.getUniqueId());
    }

    public int hiddenCount() {
        return hidden.size();
    }

    private boolean canSee(Player viewer) {
        return viewer.hasPermission("kcore.vanish.see");
    }

    public void set(Player p, boolean on) {
        if (on) hidden.add(p.getUniqueId());
        else hidden.remove(p.getUniqueId());
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p)) continue;
            if (on && !canSee(o)) o.hidePlayer(pl, p);
            else o.showPlayer(pl, p);
        }
        p.setCollidable(!on);
        p.setSleepingIgnored(on);
        p.setAffectsSpawning(!on);
        p.sendMessage(T.m(on ? "&aВаниш включён. Тебя никто не видит и не замечает."
                : "&eВаниш выключен. Тебя снова видно."));
    }

    public void toggle(Player p) {
        set(p, !is(p));
    }

    /** Раз в 2 секунды показываем подсказку скрытым игрокам. */
    public void tick() {
        for (UUID id : hidden) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendActionBar(T.m("&7[&bВаниш&7] &fТебя никто не видит"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent e) {
        Player j = e.getPlayer();
        for (UUID id : hidden) {
            Player v = Bukkit.getPlayer(id);
            if (v != null && !canSee(j)) j.hidePlayer(pl, v);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (hidden.remove(p.getUniqueId())) {
            p.setCollidable(true);
            p.setSleepingIgnored(false);
            p.setAffectsSpawning(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent e) {
        if (e.getTarget() instanceof Player p && is(p)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && is(p)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL && is(e.getPlayer())) e.setCancelled(true);
    }
}
