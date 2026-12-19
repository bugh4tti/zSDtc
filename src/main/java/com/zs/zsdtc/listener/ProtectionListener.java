package com.zs.zsdtc.listener;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.manager.DtcManager;
import com.zs.zsdtc.model.Dtc;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.world.StructureGrowEvent;

/** Protección propia de zSDtc: no depende de WorldGuard ni de otros plugins. */
public class ProtectionListener implements Listener {

    private final ZSDtc pl;
    private final DtcManager m;

    public ProtectionListener(ZSDtc pl) {
        this.pl = pl;
        this.m = pl.dtcs();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBreak(BlockBreakEvent e) {
        Dtc d = m.coreAt(e.getBlock());
        if (d == null) return;
        e.setCancelled(true);
        e.setDropItems(false);
        e.setExpToDrop(0);
        // En modo BREAK cada intento de minar el bloque cuenta como golpe (con la Wand no).
        if (!pl.items().isWand(e.getPlayer().getInventory().getItemInMainHand())) {
            m.hitBreak(e.getPlayer(), d);
        }
    }

    /** Segunda barrera: si otro plugin des-cancela el evento, se vuelve a cancelar. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onBreakMonitor(BlockBreakEvent e) {
        if (m.isCore(e.getBlock()) && !e.isCancelled()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(m::isCore);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(m::isCore);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBurn(BlockBurnEvent e) {
        if (m.isCore(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFade(BlockFadeEvent e) {
        if (m.isCore(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFlow(BlockFromToEvent e) {
        if (m.isCore(e.getToBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) {
            if (m.isCore(b)) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) {
            if (m.isCore(b)) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityChange(EntityChangeBlockEvent e) {
        if (m.isCore(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent e) {
        if (m.isCore(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (m.isCore(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGrow(StructureGrowEvent e) {
        e.getBlocks().removeIf(bs -> m.isCore(bs.getBlock()));
    }
}
