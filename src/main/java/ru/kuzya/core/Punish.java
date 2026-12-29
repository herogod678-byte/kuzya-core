package ru.kuzya.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

/** Баны и муты: хранение, экран бана, проверка при входе и в чате. */
public final class Punish implements Listener {
    public static final class Entry {
        public String name;
        public String reason;
        public String by;
        public long at;
        /** 0 — навсегда. */
        public long until;
    }

    private final KuzyaCore pl;
    private final Map<UUID, Entry> bans = new HashMap<>();
    private final Map<UUID, Entry> mutes = new HashMap<>();
    private final File file;

    public Punish(KuzyaCore pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "punish.yml");
        load();
    }

    // ---------- Доступ ----------

    private Entry active(Map<UUID, Entry> m, UUID id) {
        Entry e = m.get(id);
        if (e == null) return null;
        if (e.until > 0 && System.currentTimeMillis() > e.until) {
            m.remove(id);
            save();
            return null;
        }
        return e;
    }

    public Entry ban(UUID id) { return active(bans, id); }
    public Entry mute(UUID id) { return active(mutes, id); }

    public void addBan(UUID id, String name, String reason, String by, long durationMs) {
        bans.put(id, make(name, reason, by, durationMs));
        save();
    }

    public void addMute(UUID id, String name, String reason, String by, long durationMs) {
        mutes.put(id, make(name, reason, by, durationMs));
        save();
    }

    public boolean removeBan(UUID id) {
        boolean r = bans.remove(id) != null;
        if (r) save();
        return r;
    }

    public boolean removeMute(UUID id) {
        boolean r = mutes.remove(id) != null;
        if (r) save();
        return r;
    }

    private Entry make(String name, String reason, String by, long dur) {
        Entry e = new Entry();
        e.name = name;
        e.reason = reason;
        e.by = by;
        e.at = System.currentTimeMillis();
        e.until = dur > 0 ? e.at + dur : 0;
        return e;
    }

    // ---------- Экран бана ----------

    public Component banScreen(Entry e) {
        String when;
        if (e.until <= 0) {
            when = "&cНАВСЕГДА";
        } else {
            when = "&fдо " + new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(e.until))
                    + " &7(осталось &f" + Dur.left(e.until - System.currentTimeMillis()) + "&7)";
        }
        String s = "&c&l⛔ ВЫ ЗАБАНЕНЫ ⛔\n"
                + "&8&m                              \n\n"
                + "&7Сервер: &d&lPOHMELIECRAFT&f.MOM\n\n"
                + "&7Причина: &f" + e.reason + "\n"
                + "&7Срок: " + when + "\n"
                + "&7Выдал: &f" + e.by + "\n\n"
                + "&8&m                              \n"
                + "&7Не согласен? Подай апелляцию:\n"
                + "&e" + pl.getConfig().getString("appeal-link", "ссылка будет позже");
        return T.m(s);
    }

    // ---------- События ----------

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        Entry b = ban(e.getUniqueId());
        if (b != null) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, banScreen(b));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Entry m = mute(e.getPlayer().getUniqueId());
        if (m == null) return;
        e.setCancelled(true);
        e.getPlayer().sendMessage(muteText(m));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Entry m = mute(e.getPlayer().getUniqueId());
        if (m == null) return;
        String msg = e.getMessage();
        String label = msg.substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        int c = label.indexOf(':');
        if (c >= 0) label = label.substring(c + 1);
        List<String> list = pl.getConfig().getStringList("muted-blocked-commands");
        if (list.contains(label)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(muteText(m));
        }
    }

    private Component muteText(Entry m) {
        String t = m.until <= 0 ? "навсегда" : "ещё " + Dur.left(m.until - System.currentTimeMillis());
        return T.m("&c🔇 Ты в муте (" + t + "). Причина: &f" + m.reason);
    }

    // ---------- Файл ----------

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        read(y.getConfigurationSection("bans"), bans);
        read(y.getConfigurationSection("mutes"), mutes);
    }

    private void read(ConfigurationSection s, Map<UUID, Entry> into) {
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            if (c == null) continue;
            try {
                Entry e = new Entry();
                e.name = c.getString("name", "?");
                e.reason = c.getString("reason", "Нарушение правил");
                e.by = c.getString("by", "?");
                e.at = c.getLong("at");
                e.until = c.getLong("until");
                into.put(UUID.fromString(k), e);
            } catch (IllegalArgumentException ignored) {
                // битая запись
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        write(y, "bans", bans);
        write(y, "mutes", mutes);
        try {
            pl.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            pl.getLogger().severe("Не удалось сохранить punish.yml: " + ex.getMessage());
        }
    }

    private void write(YamlConfiguration y, String root, Map<UUID, Entry> m) {
        for (Map.Entry<UUID, Entry> en : m.entrySet()) {
            String p = root + "." + en.getKey();
            y.set(p + ".name", en.getValue().name);
            y.set(p + ".reason", en.getValue().reason);
            y.set(p + ".by", en.getValue().by);
            y.set(p + ".at", en.getValue().at);
            y.set(p + ".until", en.getValue().until);
        }
    }

    public void kickBanned(Player p, Entry e) {
        p.kick(banScreen(e));
    }

    public static boolean isOnline(UUID id) {
        return Bukkit.getPlayer(id) != null;
    }
}
