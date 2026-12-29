package ru.kuzya.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Безопасный обмен: предметы, коины и донат-доллары. Слева — предложение первого игрока, справа — второго. */
public final class Trade implements Listener {
    private static final int READY_A = 45, COINS_A = 46, DON_A = 47, CANCEL = 49, DON_B = 51, COINS_B = 52, READY_B = 53;

    private static final class Req {
        UUID from;
        long at;
    }

    private static final class Session {
        Player a, b;
        Inventory inv;
        boolean readyA, readyB, over;
        long coinsA, coinsB, donA, donB;
    }

    private static final class Holder implements InventoryHolder {
        final Session s;
        Inventory inv;

        Holder(Session s) {
            this.s = s;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final KuzyaCore pl;
    private final Map<UUID, Req> requests = new HashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();
    /** игрок -> "coins" | "donate" */
    private final Map<UUID, String> prompting = new HashMap<>();

    public Trade(KuzyaCore pl) {
        this.pl = pl;
    }

    // ---------- Команда ----------

    public void command(Player p, String[] a) {
        if (a.length == 0) {
            p.sendMessage(T.m("&eИспользуй: &f/trade <ник> &7— предложить обмен. &f/trade accept &7— принять."));
            return;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("accept") || sub.equals("принять")) {
            accept(p);
            return;
        }
        if (sub.equals("deny") || sub.equals("отклонить")) {
            Req r = requests.remove(p.getUniqueId());
            if (r != null) {
                Player f = Bukkit.getPlayer(r.from);
                if (f != null) f.sendMessage(T.m("&c" + p.getName() + " отклонил обмен."));
            }
            p.sendMessage(T.m("&7Запрос отклонён."));
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null || pl.vanish().is(t) && !p.hasPermission("kcore.vanish.see")) {
            p.sendMessage(T.m("&cИгрок не в сети."));
            return;
        }
        if (t.equals(p)) {
            p.sendMessage(T.m("&cС собой обмениваться нельзя."));
            return;
        }
        if (sessions.containsKey(p.getUniqueId()) || sessions.containsKey(t.getUniqueId())) {
            p.sendMessage(T.m("&cКто-то из вас уже в обмене."));
            return;
        }
        Req r = new Req();
        r.from = p.getUniqueId();
        r.at = System.currentTimeMillis();
        requests.put(t.getUniqueId(), r);
        p.sendMessage(T.m("&aЗапрос на обмен отправлен игроку &f" + t.getName() + "&a. Он действует 60 секунд."));
        Component msg = T.m("&6" + p.getName() + " &fпредлагает обмен. ")
                .append(T.m("&a&l[ПРИНЯТЬ]").clickEvent(ClickEvent.runCommand("/trade accept")))
                .append(T.m(" "))
                .append(T.m("&c&l[ОТКЛОНИТЬ]").clickEvent(ClickEvent.runCommand("/trade deny")));
        t.sendMessage(msg);
    }

    private void accept(Player p) {
        Req r = requests.remove(p.getUniqueId());
        if (r == null || System.currentTimeMillis() - r.at > 60_000L) {
            p.sendMessage(T.m("&cУ тебя нет активных запросов на обмен."));
            return;
        }
        Player f = Bukkit.getPlayer(r.from);
        if (f == null) {
            p.sendMessage(T.m("&cИгрок уже вышел."));
            return;
        }
        if (sessions.containsKey(p.getUniqueId()) || sessions.containsKey(f.getUniqueId())) {
            p.sendMessage(T.m("&cКто-то из вас уже в обмене."));
            return;
        }
        Session s = new Session();
        s.a = f;
        s.b = p;
        Holder h = new Holder(s);
        s.inv = Bukkit.createInventory(h, 54, T.m("&8Обмен: " + f.getName() + " ⇄ " + p.getName()));
        h.inv = s.inv;
        sessions.put(f.getUniqueId(), s);
        sessions.put(p.getUniqueId(), s);
        refresh(s);
        f.openInventory(s.inv);
        p.openInventory(s.inv);
    }

    // ---------- Разметка ----------

    private static ItemStack it(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta mt = i.getItemMeta();
        mt.displayName(T.c(name));
        List<Component> l = new ArrayList<>();
        for (String x : lore) l.add(T.c(x));
        mt.lore(l);
        i.setItemMeta(mt);
        return i;
    }

    private static boolean sideA(int slot) {
        return slot / 9 <= 4 && slot % 9 <= 3;
    }

    private static boolean sideB(int slot) {
        return slot / 9 <= 4 && slot % 9 >= 5;
    }

    private boolean own(Session s, Player p, int slot) {
        return (p.equals(s.a) && sideA(slot)) || (p.equals(s.b) && sideB(slot));
    }

    private String coinsText(long v) {
        return pl.eco() != null ? pl.eco().coinsText(v) : "&6" + v;
    }

    private String donText(long c) {
        return pl.eco() != null ? pl.eco().donateText(c) : "&a$" + String.format(Locale.US, "%.2f", c / 100.0);
    }

    private void refresh(Session s) {
        Inventory inv = s.inv;
        for (int slot = 0; slot < 54; slot++) {
            if (slot / 9 <= 4 && (slot % 9 <= 3 || slot % 9 >= 5)) continue;
            inv.setItem(slot, it(Material.GRAY_STAINED_GLASS_PANE, " "));
        }
        inv.setItem(4, it(Material.PAPER, "&6Обмен", "&7Слева — предложение &f" + s.a.getName(),
                "&7Справа — предложение &f" + s.b.getName(), "", "&7Положи предметы в свою половину,", "&7нажми «Готов». Обмен случится,", "&7когда готовы оба."));
        inv.setItem(READY_A, it(s.readyA ? Material.LIME_DYE : Material.RED_DYE,
                s.readyA ? "&a" + s.a.getName() + ": ГОТОВ" : "&c" + s.a.getName() + ": не готов",
                "&7Нажимает только &f" + s.a.getName()));
        inv.setItem(READY_B, it(s.readyB ? Material.LIME_DYE : Material.RED_DYE,
                s.readyB ? "&a" + s.b.getName() + ": ГОТОВ" : "&c" + s.b.getName() + ": не готов",
                "&7Нажимает только &f" + s.b.getName()));
        inv.setItem(COINS_A, it(Material.GOLD_NUGGET, "&6Коины: &f" + s.coinsA, "&7Предлагает: " + coinsText(s.coinsA), "", "&eКлик (владелец) — изменить"));
        inv.setItem(COINS_B, it(Material.GOLD_NUGGET, "&6Коины: &f" + s.coinsB, "&7Предлагает: " + coinsText(s.coinsB), "", "&eКлик (владелец) — изменить"));
        inv.setItem(DON_A, it(Material.EMERALD, "&aДонат $: &f" + String.format(Locale.US, "%.2f", s.donA / 100.0), "&7Предлагает: " + donText(s.donA), "", "&eКлик (владелец) — изменить"));
        inv.setItem(DON_B, it(Material.EMERALD, "&aДонат $: &f" + String.format(Locale.US, "%.2f", s.donB / 100.0), "&7Предлагает: " + donText(s.donB), "", "&eКлик (владелец) — изменить"));
        inv.setItem(CANCEL, it(Material.BARRIER, "&cОтменить обмен", "&7Все вернётся владельцам."));
    }

    private void changed(Session s) {
        s.readyA = false;
        s.readyB = false;
        Bukkit.getScheduler().runTask(pl, () -> {
            if (!s.over) refresh(s);
        });
    }

    // ---------- Клики ----------

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder h)) return;
        Session s = h.s;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (s.over) {
            e.setCancelled(true);
            return;
        }
        ClickType ct = e.getClick();
        if (ct == ClickType.DOUBLE_CLICK || ct == ClickType.CREATIVE || ct == ClickType.UNKNOWN) {
            e.setCancelled(true);
            return;
        }
        int raw = e.getRawSlot();
        if (raw >= top.getSize()) {
            // свой инвентарь
            if (e.isShiftClick()) {
                e.setCancelled(true);
                ItemStack cur = e.getCurrentItem();
                if (cur == null || cur.getType().isAir()) return;
                int free = freeSlot(s, p);
                if (free < 0) {
                    p.sendMessage(T.m("&cТвоя половина обмена заполнена."));
                    return;
                }
                s.inv.setItem(free, cur.clone());
                e.setCurrentItem(null);
                changed(s);
            }
            return;
        }
        e.setCancelled(true);
        if (raw == CANCEL) {
            cancel(s, p.getName() + " отменил обмен.");
            return;
        }
        if (raw == READY_A && p.equals(s.a)) {
            s.readyA = !s.readyA;
            afterReady(s);
        } else if (raw == READY_B && p.equals(s.b)) {
            s.readyB = !s.readyB;
            afterReady(s);
        } else if ((raw == COINS_A && p.equals(s.a)) || (raw == COINS_B && p.equals(s.b))) {
            prompt(s, p, "coins");
        } else if ((raw == DON_A && p.equals(s.a)) || (raw == DON_B && p.equals(s.b))) {
            prompt(s, p, "donate");
        } else if (own(s, p, raw)) {
            if (e.isShiftClick()) {
                ItemStack cur = e.getCurrentItem();
                if (cur == null || cur.getType().isAir()) return;
                s.inv.setItem(raw, null);
                for (ItemStack left : p.getInventory().addItem(cur).values()) {
                    p.getWorld().dropItem(p.getLocation(), left);
                }
                changed(s);
            } else if (ct == ClickType.LEFT || ct == ClickType.RIGHT || ct == ClickType.NUMBER_KEY) {
                e.setCancelled(false);
                changed(s);
            }
        }
    }

    private int freeSlot(Session s, Player p) {
        for (int slot = 0; slot < 45; slot++) {
            if (!own(s, p, slot)) continue;
            ItemStack c = s.inv.getItem(slot);
            if (c == null || c.getType().isAir()) return slot;
        }
        return -1;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder h)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize() && !own(h.s, p, raw)) {
                e.setCancelled(true);
                return;
            }
        }
        changed(h.s);
    }

    private void afterReady(Session s) {
        refresh(s);
        if (s.readyA && s.readyB) execute(s);
    }

    // ---------- Суммы ----------

    private void prompt(Session s, Player p, String kind) {
        if (pl.eco() == null) {
            p.sendMessage(T.m("&cЭкономика недоступна."));
            return;
        }
        prompting.put(p.getUniqueId(), kind);
        p.closeInventory();
        p.sendMessage(T.m(kind.equals("coins")
                ? "&6Напиши в чат, сколько коинов ты отдаёшь (0 — убрать). Отмена: &cотмена"
                : "&6Напиши в чат, сколько долларов донат-баланса ты отдаёшь, например &f1.5 &6(0 — убрать). Отмена: &cотмена"));
        final UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (prompting.remove(id) != null) reopen(s, p);
        }, 20L * 30);
    }

    private void reopen(Session s, Player p) {
        if (!s.over && p.isOnline()) p.openInventory(s.inv);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        String kind = prompting.get(p.getUniqueId());
        if (kind == null) return;
        e.setCancelled(true);
        final String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Bukkit.getScheduler().runTask(pl, () -> handleAmount(p, kind, text));
    }

    private void handleAmount(Player p, String kind, String text) {
        if (prompting.remove(p.getUniqueId()) == null) return;
        Session s = sessions.get(p.getUniqueId());
        if (s == null || s.over) return;
        if (!text.equalsIgnoreCase("отмена") && !text.equalsIgnoreCase("cancel")) {
            try {
                if (kind.equals("coins")) {
                    long v = Long.parseLong(text.replace(" ", ""));
                    if (v < 0) throw new NumberFormatException();
                    if (v > pl.eco().coins(p.getUniqueId())) {
                        p.sendMessage(T.m("&cУ тебя нет столько коинов."));
                    } else if (p.equals(s.a)) {
                        s.coinsA = v;
                        changed(s);
                    } else {
                        s.coinsB = v;
                        changed(s);
                    }
                } else {
                    double d = Double.parseDouble(text.replace(',', '.'));
                    long c = Math.round(d * 100.0);
                    if (c < 0) throw new NumberFormatException();
                    if (c > pl.eco().donate(p.getUniqueId())) {
                        p.sendMessage(T.m("&cУ тебя нет столько донат-баланса."));
                    } else if (p.equals(s.a)) {
                        s.donA = c;
                        changed(s);
                    } else {
                        s.donB = c;
                        changed(s);
                    }
                }
            } catch (NumberFormatException ex) {
                p.sendMessage(T.m("&cНужно число."));
            }
        }
        refresh(s);
        reopen(s, p);
    }

    // ---------- Завершение ----------

    private void execute(Session s) {
        Player a = s.a;
        Player b = s.b;
        Eco eco = pl.eco();
        if ((s.coinsA > 0 || s.coinsB > 0 || s.donA > 0 || s.donB > 0) && eco == null) {
            cancel(s, "Экономика недоступна, обмен отменён.");
            return;
        }
        if (eco != null) {
            if (eco.coins(a.getUniqueId()) < s.coinsA || eco.coins(b.getUniqueId()) < s.coinsB
                    || eco.donate(a.getUniqueId()) < s.donA || eco.donate(b.getUniqueId()) < s.donB) {
                s.readyA = false;
                s.readyB = false;
                refresh(s);
                a.sendMessage(T.m("&cУ кого-то не хватает денег для обмена. Проверьте суммы."));
                b.sendMessage(T.m("&cУ кого-то не хватает денег для обмена. Проверьте суммы."));
                return;
            }
        }
        List<ItemStack> fromA = items(s, true);
        List<ItemStack> fromB = items(s, false);
        if (!fits(b, fromA) || !fits(a, fromB)) {
            s.readyA = false;
            s.readyB = false;
            refresh(s);
            a.sendMessage(T.m("&cУ кого-то в инвентаре нет места для полученных предметов."));
            b.sendMessage(T.m("&cУ кого-то в инвентаре нет места для полученных предметов."));
            return;
        }
        s.over = true;
        if (eco != null) {
            if (s.coinsA > 0 && eco.takeCoins(a.getUniqueId(), s.coinsA)) eco.addCoins(b.getUniqueId(), s.coinsA);
            if (s.coinsB > 0 && eco.takeCoins(b.getUniqueId(), s.coinsB)) eco.addCoins(a.getUniqueId(), s.coinsB);
            if (s.donA > 0 && eco.takeDonate(a.getUniqueId(), s.donA)) eco.addDonate(b.getUniqueId(), s.donA);
            if (s.donB > 0 && eco.takeDonate(b.getUniqueId(), s.donB)) eco.addDonate(a.getUniqueId(), s.donB);
        }
        s.inv.clear();
        give(b, fromA);
        give(a, fromB);
        sessions.remove(a.getUniqueId());
        sessions.remove(b.getUniqueId());
        a.closeInventory();
        b.closeInventory();
        a.sendMessage(T.m("&a&l✔ Обмен с &f" + b.getName() + " &a&lзавершён!"));
        b.sendMessage(T.m("&a&l✔ Обмен с &f" + a.getName() + " &a&lзавершён!"));
    }

    private List<ItemStack> items(Session s, boolean sideA) {
        List<ItemStack> l = new ArrayList<>();
        for (int slot = 0; slot < 45; slot++) {
            if (sideA ? !sideA(slot) : !sideB(slot)) continue;
            ItemStack c = s.inv.getItem(slot);
            if (c != null && !c.getType().isAir()) l.add(c.clone());
        }
        return l;
    }

    private boolean fits(Player p, List<ItemStack> incoming) {
        Inventory sim = Bukkit.createInventory(null, 36);
        ItemStack[] st = p.getInventory().getStorageContents();
        for (int i = 0; i < st.length && i < 36; i++) {
            sim.setItem(i, st[i] == null ? null : st[i].clone());
        }
        for (ItemStack i : incoming) {
            if (!sim.addItem(i.clone()).isEmpty()) return false;
        }
        return true;
    }

    private void give(Player p, List<ItemStack> l) {
        for (ItemStack i : l) {
            for (ItemStack left : p.getInventory().addItem(i).values()) {
                p.getWorld().dropItem(p.getLocation(), left);
            }
        }
    }

    private void cancel(Session s, String reason) {
        if (s.over) return;
        s.over = true;
        give(s.a, items(s, true));
        give(s.b, items(s, false));
        s.inv.clear();
        sessions.remove(s.a.getUniqueId());
        sessions.remove(s.b.getUniqueId());
        prompting.remove(s.a.getUniqueId());
        prompting.remove(s.b.getUniqueId());
        s.a.closeInventory();
        s.b.closeInventory();
        s.a.sendMessage(T.m("&c" + reason));
        s.b.sendMessage(T.m("&c" + reason));
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        Session s = h.s;
        if (s.over) return;
        if (prompting.containsKey(p.getUniqueId())) return;
        cancel(s, p.getName() + " закрыл окно — обмен отменён.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        requests.remove(p.getUniqueId());
        prompting.remove(p.getUniqueId());
        Session s = sessions.get(p.getUniqueId());
        if (s != null) cancel(s, p.getName() + " вышел — обмен отменён.");
    }

    public void closeAll() {
        for (Session s : new ArrayList<>(sessions.values())) cancel(s, "Обмен отменён (перезагрузка).");
    }
}
