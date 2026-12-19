package com.zs.zsdtc.gui;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Menú de horarios de un DTC: agregar, modificar y eliminar. Se engancha al botón "Horarios" del
 * menú de cada DTC (Menus.java no hace falta tocarlo).
 */
public class ScheduleMenu implements Listener {

    private static class SHolder implements InventoryHolder {
        final String dtc;
        final Map<Integer, String> act = new HashMap<>();
        Inventory inv;

        SHolder(String dtc) {
            this.dtc = dtc;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static class Prompt {
        final String dtc, old;

        Prompt(String dtc, String old) {
            this.dtc = dtc;
            this.old = old;
        }
    }

    private final ZSDtc pl;
    private final Map<UUID, Prompt> prompts = new HashMap<>();

    public ScheduleMenu(ZSDtc pl) {
        this.pl = pl;
        Bukkit.getPluginManager().registerEvents(this, pl);
    }

    private void later(Runnable r) {
        Bukkit.getScheduler().runTask(pl, r);
    }

    private ItemStack item(String key, Map<String, String> ph) {
        ConfigurationSection s = pl.getConfig().getConfigurationSection("gui.items." + key);
        Material m = Material.matchMaterial(s != null ? s.getString("material", "STONE") : "STONE");
        if (m == null || !m.isItem()) m = Material.STONE;
        ItemStack it = new ItemStack(m);
        ItemMeta im = it.getItemMeta();
        if (im != null) {
            im.setDisplayName(Text.c(Text.rep(s != null ? s.getString("name", "&f" + key) : "&f" + key, ph)));
            List<String> lore = new ArrayList<>();
            if (s != null) for (String l : s.getStringList("lore")) lore.add(Text.c(Text.rep(l, ph)));
            im.setLore(lore);
            im.addItemFlags(ItemFlag.values());
            it.setItemMeta(im);
        }
        return it;
    }

    private void put(SHolder h, String key, String action, Map<String, String> ph) {
        int sl = pl.getConfig().getInt("gui.items." + key + ".slot", 0);
        if (sl >= h.inv.getSize()) return;
        h.inv.setItem(sl, item(key, ph));
        if (action != null) h.act.put(sl, action);
    }

    public void open(Player p, Dtc d) {
        Map<String, String> ph = pl.dtcs().ph(d);
        ph.put("zone", pl.schedule().zone().getId());
        SHolder h = new SHolder(d.name);
        h.inv = Bukkit.createInventory(h, 54, Text.c(Text.rep(pl.getConfig().getString("gui.titles.schedule", "Horarios"), ph)));
        int i = 0;
        for (String t : pl.schedule().list(d)) {
            if (i >= 45) break;
            Map<String, String> eph = new HashMap<>(ph);
            eph.put("time", t);
            h.inv.setItem(i, item("sch-entry", eph));
            h.act.put(i, "t:" + t);
            i++;
        }
        put(h, "sch-add", "add", ph);
        put(h, "sch-clear", "clear", ph);
        put(h, "sch-info", null, ph);
        put(h, "sch-back", "back", ph);
        p.openInventory(h.inv);
    }

    // ------------------------------------------------------------------ enganche con el menú del DTC

    @EventHandler(priority = EventPriority.LOWEST)
    public void hook(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menus.Holder h) || !h.type.equals("INFO")) return;
        if (e.getClickedInventory() != e.getInventory()) return;
        if (!"schedule".equals(h.act.get(e.getSlot()))) return;
        h.act.remove(e.getSlot()); // Menus ya no procesa la acción vieja
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!pl.need(p, "zsdtc.scheduler")) return;
        Dtc d = pl.dtcs().get(h.dtc);
        if (d == null) return;
        later(() -> open(p, d));
    }

    // ------------------------------------------------------------------ clics del menú de horarios

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof SHolder h)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String a = h.act.get(e.getSlot());
        if (a == null) return;
        Dtc d = pl.dtcs().get(h.dtc);
        if (d == null) {
            p.closeInventory();
            return;
        }
        if (a.equals("back")) {
            later(() -> pl.menus().openInfo(p, d));
            return;
        }
        if (!pl.need(p, "zsdtc.scheduler")) return;
        ClickType ct = e.getClick();
        if (a.equals("add")) {
            ask(p, d, null);
        } else if (a.equals("clear")) {
            if (!ct.isShiftClick()) {
                pl.msg(p, "confirm-clear");
                return;
            }
            pl.schedule().remove(d, null);
            pl.msg(p, "schedule-removed", "dtc", d.name);
            later(() -> open(p, d));
        } else if (a.startsWith("t:")) {
            String time = a.substring(2);
            if (ct == ClickType.SHIFT_RIGHT) {
                pl.schedule().remove(d, time);
                later(() -> open(p, d));
            } else {
                ask(p, d, time);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof SHolder) e.setCancelled(true);
    }

    private void ask(Player p, Dtc d, String old) {
        p.closeInventory();
        prompts.put(p.getUniqueId(), new Prompt(d.name, old));
        pl.msg(p, old == null ? "prompt-schedule" : "prompt-schedule-edit");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        Prompt pr = prompts.get(e.getPlayer().getUniqueId());
        if (pr == null) return;
        e.setCancelled(true);
        prompts.remove(e.getPlayer().getUniqueId());
        String msg = e.getMessage().trim();
        Player p = e.getPlayer();
        later(() -> {
            Dtc d = pl.dtcs().get(pr.dtc);
            if (d == null) return;
            if (msg.equalsIgnoreCase("cancel") || msg.equalsIgnoreCase("cancelar")) {
                pl.msg(p, "prompt-cancelled");
            } else {
                String err = pr.old == null ? pl.schedule().add(d, msg) : pl.schedule().edit(d, pr.old, msg);
                if (err != null) pl.msg(p, err, "dtc", d.name);
            }
            open(p, d);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        prompts.remove(e.getPlayer().getUniqueId());
    }
}
