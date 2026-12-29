package ru.kuzya.core;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldLoadEvent;

/** Сообщения входа/выхода, достижения и защита новичков от PvP. */
public final class Msgs implements Listener {
    private final KuzyaCore pl;
    private final Set<UUID> optOut = new HashSet<>();
    private final File file;

    public Msgs(KuzyaCore pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "newbie.yml");
        if (file.exists()) {
            for (String s : YamlConfiguration.loadConfiguration(file).getStringList("opt-out")) {
                try {
                    optOut.add(UUID.fromString(s));
                } catch (IllegalArgumentException ignored) {
                    // пропускаем
                }
            }
        }
        for (World w : Bukkit.getWorlds()) w.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
    }

    @EventHandler
    public void onWorld(WorldLoadEvent e) {
        e.getWorld().setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
    }

    @EventHandler
    public void onAdv(PlayerAdvancementDoneEvent e) {
        e.message(null);
    }

    // ---------- Вход и выход ----------

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent e) {
        e.joinMessage(null);
        Player p = e.getPlayer();
        if (!p.hasPlayedBefore()) {
            String m = pl.getConfig().getString("first-join-message", "&e{player} &fвпервые на сервере!");
            Bukkit.broadcast(T.m(m.replace("{player}", p.getName())));
            return;
        }
        String g = Grp.of(p);
        if (g.equals("default")) return;
        String m = pl.getConfig().getString("join-messages." + g, "");
        if (!m.isEmpty()) {
            final String text = m.replace("{player}", p.getName());
            Bukkit.getScheduler().runTask(pl, () -> {
                if (!pl.vanish().is(p)) Bukkit.broadcast(T.m(text));
            });
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent e) {
        e.quitMessage(null);
    }

    // ---------- Новички ----------

    public boolean isNewbie(Player p) {
        if (optOut.contains(p.getUniqueId())) return false;
        long ticks = p.getStatistic(Statistic.PLAY_ONE_MINUTE);
        long limit = (long) (pl.getConfig().getDouble("newbie.hours", 2.0) * 72000L);
        return ticks < limit;
    }

    public long leftMs(Player p) {
        long limit = (long) (pl.getConfig().getDouble("newbie.hours", 2.0) * 72000L);
        long ticks = p.getStatistic(Statistic.PLAY_ONE_MINUTE);
        return Math.max(0, (limit - ticks) * 50L);
    }

    public void disableFor(Player p) {
        optOut.add(p.getUniqueId());
        java.util.List<String> l = new java.util.ArrayList<>();
        for (UUID u : optOut) l.add(u.toString());
        YamlConfiguration y = new YamlConfiguration();
        y.set("opt-out", l);
        try {
            pl.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            pl.getLogger().severe("Не удалось сохранить newbie.yml: " + ex.getMessage());
        }
    }

    private Player playerOf(Entity d) {
        if (d instanceof Player p) return p;
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player sp) return sp;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player att = playerOf(e.getDamager());
        if (att == null || att.equals(victim)) return;
        if (isDuelWorld(victim.getWorld())) return;
        if (isNewbie(victim)) {
            e.setCancelled(true);
            att.sendActionBar(T.m("&c🛡 Этот игрок новичок — ему нельзя наносить урон"));
        } else if (isNewbie(att)) {
            e.setCancelled(true);
            att.sendMessage(T.m("&e🛡 Ты новичок: первые " + pl.getConfig().getDouble("newbie.hours", 2.0)
                    + " ч игры PvP отключено. Осталось &f" + Dur.left(leftMs(att)) + "&e. Отказаться от защиты: &f/pvp"));
        }
    }

    private boolean isDuelWorld(World w) {
        return w.getName().startsWith("duel_");
    }
}
