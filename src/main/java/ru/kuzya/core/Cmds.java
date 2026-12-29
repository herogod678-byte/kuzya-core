package ru.kuzya.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** Замена базовых команд EssentialsX: режимы, скорость, полёт, лечение, телепорт, ваниш, баны и муты. */
public final class Cmds implements CommandExecutor, TabCompleter {
    private final KuzyaCore pl;

    public Cmds(KuzyaCore pl) {
        this.pl = pl;
    }

    private static void msg(CommandSender s, String t) {
        s.sendMessage(T.m(t));
    }

    private boolean perm(CommandSender s, String p) {
        if (s.hasPermission(p) || s.hasPermission("kcore.admin")) return true;
        msg(s, "&cУ тебя нет прав на эту команду.");
        return false;
    }

    private Player target(CommandSender s, String[] a, int idx) {
        if (a.length > idx) {
            Player t = Bukkit.getPlayerExact(a[idx]);
            if (t == null) msg(s, "&cИгрок &f" + a[idx] + " &cне в сети.");
            return t;
        }
        if (s instanceof Player p) return p;
        msg(s, "&cУкажи ник игрока.");
        return null;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "gmc": gm(s, GameMode.CREATIVE, a, 0); break;
            case "gms": gm(s, GameMode.SURVIVAL, a, 0); break;
            case "gma": gm(s, GameMode.ADVENTURE, a, 0); break;
            case "gmsp": gm(s, GameMode.SPECTATOR, a, 0); break;
            case "gm": gmAny(s, a); break;
            case "speed": speed(s, a); break;
            case "fly": fly(s, a); break;
            case "heal": heal(s, a); break;
            case "feed": feed(s, a); break;
            case "tp": tp(s, a); break;
            case "tphere": tphere(s, a); break;
            case "vanish": vanish(s, a); break;
            case "ban": ban(s, a, false); break;
            case "tempban": ban(s, a, true); break;
            case "unban": unban(s, a); break;
            case "mute": mute(s, a, false); break;
            case "tempmute": mute(s, a, true); break;
            case "unmute": unmute(s, a); break;
            case "kick": kick(s, a); break;
            default: break;
        }
        return true;
    }

    // ---------- Режимы ----------

    private void gmAny(CommandSender s, String[] a) {
        if (a.length == 0) {
            msg(s, "&eИспользуй: &f/gm <0|1|2|3|s|c|a|sp> [ник]");
            return;
        }
        GameMode m = switch (a[0].toLowerCase(Locale.ROOT)) {
            case "0", "s", "survival" -> GameMode.SURVIVAL;
            case "1", "c", "creative" -> GameMode.CREATIVE;
            case "2", "a", "adventure" -> GameMode.ADVENTURE;
            case "3", "sp", "spectator" -> GameMode.SPECTATOR;
            default -> null;
        };
        if (m == null) {
            msg(s, "&cРежим: 0 (выживание), 1 (креатив), 2 (приключение), 3 (наблюдатель).");
            return;
        }
        gm(s, m, a, 1);
    }

    private void gm(CommandSender s, GameMode m, String[] a, int idx) {
        if (!perm(s, "kcore.gm")) return;
        Player t = target(s, a, idx);
        if (t == null) return;
        t.setGameMode(m);
        msg(t, "&aРежим игры: &f" + modeName(m));
        if (s != t) msg(s, "&aИгроку &f" + t.getName() + " &aвыдан режим &f" + modeName(m));
    }

    private String modeName(GameMode m) {
        return switch (m) {
            case SURVIVAL -> "выживание";
            case CREATIVE -> "креатив";
            case ADVENTURE -> "приключение";
            case SPECTATOR -> "наблюдатель";
        };
    }

    private void speed(CommandSender s, String[] a) {
        if (!perm(s, "kcore.speed")) return;
        if (!(s instanceof Player p)) {
            msg(s, "Только для игроков.");
            return;
        }
        if (a.length == 0) {
            msg(s, "&eИспользуй: &f/speed <1-10> &7(или &f/speed reset&7)");
            return;
        }
        if (a[0].equalsIgnoreCase("reset")) {
            p.setWalkSpeed(0.2f);
            p.setFlySpeed(0.1f);
            msg(s, "&aСкорость сброшена.");
            return;
        }
        float n;
        try {
            n = Float.parseFloat(a[0].replace(',', '.'));
        } catch (NumberFormatException ex) {
            msg(s, "&cСкорость — число от 1 до 10.");
            return;
        }
        if (n < 1 || n > 10) {
            msg(s, "&cСкорость — число от 1 до 10.");
            return;
        }
        if (p.isFlying()) {
            p.setFlySpeed(0.1f + (n - 1f) * (0.9f / 9f));
            msg(s, "&aСкорость полёта: &f" + n);
        } else {
            p.setWalkSpeed(0.2f + (n - 1f) * (0.8f / 9f));
            msg(s, "&aСкорость ходьбы: &f" + n);
        }
    }

    private void fly(CommandSender s, String[] a) {
        if (!perm(s, "kcore.fly")) return;
        Player t = target(s, a, 0);
        if (t == null) return;
        boolean on = !t.getAllowFlight();
        t.setAllowFlight(on);
        if (!on) t.setFlying(false);
        msg(t, on ? "&aПолёт включён." : "&eПолёт выключен.");
        if (s != t) msg(s, "&aПолёт игрока &f" + t.getName() + ": " + (on ? "включён" : "выключен"));
    }

    private void heal(CommandSender s, String[] a) {
        if (!perm(s, "kcore.heal")) return;
        Player t = target(s, a, 0);
        if (t == null) return;
        AttributeInstance at = t.getAttribute(Attribute.MAX_HEALTH);
        t.setHealth(at != null ? at.getValue() : 20.0);
        t.setFoodLevel(20);
        t.setSaturation(20f);
        t.setFireTicks(0);
        msg(t, "&aТы вылечен.");
        if (s != t) msg(s, "&aИгрок &f" + t.getName() + " &aвылечен.");
    }

    private void feed(CommandSender s, String[] a) {
        if (!perm(s, "kcore.heal")) return;
        Player t = target(s, a, 0);
        if (t == null) return;
        t.setFoodLevel(20);
        t.setSaturation(20f);
        msg(t, "&aТы накормлен.");
        if (s != t) msg(s, "&aИгрок &f" + t.getName() + " &aнакормлен.");
    }

    private void tp(CommandSender s, String[] a) {
        if (!perm(s, "kcore.tp")) return;
        if (a.length == 1 && s instanceof Player p) {
            Player t = Bukkit.getPlayerExact(a[0]);
            if (t == null) {
                msg(s, "&cИгрок не в сети.");
                return;
            }
            p.teleport(t.getLocation());
            msg(s, "&aТелепорт к &f" + t.getName());
        } else if (a.length == 2) {
            Player x = Bukkit.getPlayerExact(a[0]);
            Player y = Bukkit.getPlayerExact(a[1]);
            if (x == null || y == null) {
                msg(s, "&cИгрок не в сети.");
                return;
            }
            x.teleport(y.getLocation());
            msg(s, "&aТелепорт &f" + x.getName() + " &aк &f" + y.getName());
        } else if (a.length == 3 && s instanceof Player p) {
            try {
                double x = Double.parseDouble(a[0]);
                double y = Double.parseDouble(a[1]);
                double z = Double.parseDouble(a[2]);
                p.teleport(new org.bukkit.Location(p.getWorld(), x, y, z, p.getLocation().getYaw(), p.getLocation().getPitch()));
            } catch (NumberFormatException ex) {
                msg(s, "&cКоординаты — числа.");
            }
        } else {
            msg(s, "&eИспользуй: &f/tp <ник> &7| &f/tp <ник1> <ник2> &7| &f/tp <x> <y> <z>");
        }
    }

    private void tphere(CommandSender s, String[] a) {
        if (!perm(s, "kcore.tp")) return;
        if (!(s instanceof Player p) || a.length < 1) {
            msg(s, "&eИспользуй: &f/tphere <ник>");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null) {
            msg(s, "&cИгрок не в сети.");
            return;
        }
        t.teleport(p.getLocation());
        msg(s, "&aИгрок &f" + t.getName() + " &aтелепортирован к тебе.");
    }

    private void vanish(CommandSender s, String[] a) {
        if (!perm(s, "kcore.vanish")) return;
        Player t = target(s, a, 0);
        if (t == null) return;
        pl.vanish().toggle(t);
        if (s != t) msg(s, "&aВаниш игрока &f" + t.getName() + ": " + (pl.vanish().is(t) ? "включён" : "выключен"));
    }

    // ---------- Баны и муты ----------

    private OfflinePlayer find(CommandSender s, String name) {
        Player on = Bukkit.getPlayerExact(name);
        if (on != null) return on;
        @SuppressWarnings("deprecation")
        OfflinePlayer op = Bukkit.getOfflinePlayer(name);
        if (op.hasPlayedBefore()) return op;
        msg(s, "&cИгрок &f" + name + " &cне найден (он ни разу не заходил).");
        return null;
    }

    private String joinFrom(String[] a, int from) {
        if (a.length <= from) return "Нарушение правил";
        StringBuilder b = new StringBuilder();
        for (int i = from; i < a.length; i++) {
            if (b.length() > 0) b.append(' ');
            b.append(a[i]);
        }
        return b.toString();
    }

    private void ban(CommandSender s, String[] a, boolean temp) {
        if (!perm(s, temp ? "kcore.tempban" : "kcore.ban")) return;
        if (a.length < (temp ? 2 : 1)) {
            msg(s, temp ? "&eИспользуй: &f/tempban <ник> <срок: 30m, 2h, 7d> [причина]" : "&eИспользуй: &f/ban <ник> [причина]");
            return;
        }
        long dur = 0;
        if (temp) {
            dur = Dur.parse(a[1]);
            if (dur < 0) {
                msg(s, "&cСрок вроде &f30m&c, &f2h&c, &f7d&c, &f1w&c.");
                return;
            }
        }
        OfflinePlayer t = find(s, a[0]);
        if (t == null) return;
        String reason = joinFrom(a, temp ? 2 : 1);
        String by = s.getName();
        pl.punish().addBan(t.getUniqueId(), t.getName() != null ? t.getName() : a[0], reason, by, dur);
        Player on = t.getPlayer();
        if (on != null) on.kick(pl.punish().banScreen(pl.punish().ban(t.getUniqueId())));
        Bukkit.broadcast(T.m("&c" + a[0] + " &7забанен. Причина: &f" + reason));
    }

    private void unban(CommandSender s, String[] a) {
        if (!perm(s, "kcore.unban")) return;
        if (a.length < 1) {
            msg(s, "&eИспользуй: &f/unban <ник>");
            return;
        }
        @SuppressWarnings("deprecation")
        OfflinePlayer t = Bukkit.getOfflinePlayer(a[0]);
        msg(s, pl.punish().removeBan(t.getUniqueId()) ? "&aИгрок &f" + a[0] + " &aразбанен." : "&cЭтот игрок не в бане.");
    }

    private void mute(CommandSender s, String[] a, boolean temp) {
        if (!perm(s, "kcore.mute")) return;
        if (a.length < (temp ? 2 : 1)) {
            msg(s, temp ? "&eИспользуй: &f/tempmute <ник> <срок> [причина]" : "&eИспользуй: &f/mute <ник> [причина]");
            return;
        }
        long dur = 0;
        if (temp) {
            dur = Dur.parse(a[1]);
            if (dur < 0) {
                msg(s, "&cСрок вроде &f30m&c, &f2h&c, &f7d&c.");
                return;
            }
        }
        OfflinePlayer t = find(s, a[0]);
        if (t == null) return;
        String reason = joinFrom(a, temp ? 2 : 1);
        pl.punish().addMute(t.getUniqueId(), t.getName() != null ? t.getName() : a[0], reason, s.getName(), dur);
        Player on = t.getPlayer();
        if (on != null) {
            on.sendMessage(T.m("&c🔇 Тебя замутили" + (dur > 0 ? " на &f" + Dur.left(dur) : " навсегда") + "&c. Причина: &f" + reason));
        }
        msg(s, "&aИгрок &f" + a[0] + " &aзамучен.");
    }

    private void unmute(CommandSender s, String[] a) {
        if (!perm(s, "kcore.mute")) return;
        if (a.length < 1) {
            msg(s, "&eИспользуй: &f/unmute <ник>");
            return;
        }
        @SuppressWarnings("deprecation")
        OfflinePlayer t = Bukkit.getOfflinePlayer(a[0]);
        if (pl.punish().removeMute(t.getUniqueId())) {
            msg(s, "&aМут с игрока &f" + a[0] + " &aснят.");
            Player on = t.getPlayer();
            if (on != null) on.sendMessage(T.m("&aМут снят, можно писать."));
        } else {
            msg(s, "&cЭтот игрок не в муте.");
        }
    }

    private void kick(CommandSender s, String[] a) {
        if (!perm(s, "kcore.kick")) return;
        if (a.length < 1) {
            msg(s, "&eИспользуй: &f/kick <ник> [причина]");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null) {
            msg(s, "&cИгрок не в сети.");
            return;
        }
        t.kick(T.m("&cТебя кикнули с сервера\n&7Причина: &f" + joinFrom(a, 1)));
        msg(s, "&aИгрок &f" + t.getName() + " &aкикнут.");
    }

    // ---------- Подсказки ----------

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        boolean players = switch (name) {
            case "gm" -> a.length == 2;
            case "gmc", "gms", "gma", "gmsp", "fly", "heal", "feed", "vanish", "tphere", "ban", "unban", "mute", "unmute", "kick", "tempban", "tempmute" -> a.length == 1;
            case "tp" -> a.length <= 2;
            default -> false;
        };
        if (players) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(last)) out.add(p.getName());
            }
        } else if (name.equals("gm") && a.length == 1) {
            for (String x : List.of("0", "1", "2", "3")) out.add(x);
        } else if ((name.equals("tempban") || name.equals("tempmute")) && a.length == 2) {
            out.addAll(List.of("30m", "2h", "1d", "7d", "30d"));
        }
        return out;
    }

}
