package com.zs.zsdtc.listener;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.manager.DtcManager;
import com.zs.zsdtc.manager.ItemManager;
import com.zs.zsdtc.model.Dtc;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class CoreListener implements Listener {

    private final ZSDtc pl;
    private final DtcManager m;
    private final ItemManager items;

    public CoreListener(ZSDtc pl) {
        this.pl = pl;
        this.m = pl.dtcs();
        this.items = pl.items();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        ItemStack it = e.getItem();
        Action a = e.getAction();

        // Wand
        if (it != null && items.isWand(it)) {
            Block b = e.getClickedBlock();
            if (b == null || !p.hasPermission("zsdtc.manage")) return;
            if (a == Action.LEFT_CLICK_BLOCK || a == Action.RIGHT_CLICK_BLOCK) {
                e.setCancelled(true);
                int n = a == Action.LEFT_CLICK_BLOCK ? 1 : 2;
                m.setPos(p, n, b.getLocation());
                Location l = b.getLocation();
                pl.msg(p, "pos-set", "n", String.valueOf(n), "pos", l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ());
            }
            return;
        }

        // Golpe al núcleo
        if (a == Action.LEFT_CLICK_BLOCK && e.getClickedBlock() != null) {
            Dtc d = m.coreAt(e.getClickedBlock());
            if (d != null) {
                e.setCancelled(true);
                m.hit(p, d);
                return;
            }
        }

        // Ítem activador
        if ((a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK) && it != null) {
            String token = items.tokenOf(it);
            if (token != null) {
                e.setCancelled(true);
                useStartItem(p, it, token);
            }
        }
    }

    private void useStartItem(Player p, ItemStack it, String token) {
        String dn = items.dtcOfToken(token);
        Dtc d = dn == null ? null : m.get(dn);
        if (d == null) {
            // Token inexistente o ya consumido: es una copia/duplicado. Se elimina.
            p.getInventory().setItemInMainHand(null);
            pl.msg(p, "start-item-invalid");
            return;
        }
        if (d.running) {
            pl.msg(p, "already-running", "dtc", d.name);
            return;
        }
        if (!items.consume(token)) {
            p.getInventory().setItemInMainHand(null);
            pl.msg(p, "start-item-invalid");
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getAmount() > 1) hand.setAmount(hand.getAmount() - 1);
        else p.getInventory().setItemInMainHand(null);
        String err = m.start(d, p.getName());
        if (err != null) {
            items.restore(token, d.name);
            ItemStack back = it.clone();
            back.setAmount(1);
            p.getInventory().addItem(back).values().forEach(r -> p.getWorld().dropItemNaturally(p.getLocation(), r));
            pl.msg(p, err, "dtc", d.name);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onWandBreak(BlockBreakEvent e) {
        if (items.isWand(e.getPlayer().getInventory().getItemInMainHand())) e.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        m.deliverPending(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        m.quit(e.getPlayer().getUniqueId());
        pl.menus().clear(e.getPlayer().getUniqueId());
    }
                  }
