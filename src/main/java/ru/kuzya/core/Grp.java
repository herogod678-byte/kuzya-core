package ru.kuzya.core;

import org.bukkit.entity.Player;

/** Определение группы игрока по правам LuckPerms (group.<имя>). */
final class Grp {
    static final String[] ORDER = {"admin", "moderator", "media", "kuzya", "premium", "vip"};

    private Grp() {}

    static String of(Player p) {
        for (String g : ORDER) {
            if (p.hasPermission("group." + g)) return g;
        }
        if (p.hasPermission("region.tier.kuzya")) return "kuzya";
        if (p.hasPermission("region.tier.premium")) return "premium";
        if (p.hasPermission("region.tier.vip")) return "vip";
        return "default";
    }

    static boolean vipOrHigher(Player p) {
        return !of(p).equals("default");
    }
}
