package com.zs.zsdtc;

import com.zs.zsdtc.command.DtcCommand;
import com.zs.zsdtc.fx.FxManager;
import com.zs.zsdtc.gui.Menus;
import com.zs.zsdtc.gui.ScheduleMenu;
import com.zs.zsdtc.hook.DtcExpansion;
import com.zs.zsdtc.listener.CoreListener;
import com.zs.zsdtc.listener.ProtectionListener;
import com.zs.zsdtc.manager.AnnounceManager;
import com.zs.zsdtc.manager.BossBarManager;
import com.zs.zsdtc.manager.DtcManager;
import com.zs.zsdtc.manager.HoloManager;
import com.zs.zsdtc.manager.ItemManager;
import com.zs.zsdtc.manager.ScheduleManager;
import com.zs.zsdtc.manager.StatsManager;
import com.zs.zsdtc.util.IO;
import com.zs.zsdtc.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public class ZSDtc extends JavaPlugin {

    private File dataFile;
    private YamlConfiguration data;
    private boolean dirty;

    private DtcManager dtcs;
    private ItemManager items;
    private StatsManager stats;
    private BossBarManager bars;
    private AnnounceManager announce;
    private ScheduleManager schedule;
    private FxManager fx;
    private Menus menus;
    private HoloManager holos;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);

        stats = new StatsManager(this);
        announce = new AnnounceManager(this);
        bars = new BossBarManager(this);
        fx = new FxManager(this);
        items = new ItemManager(this);
        schedule = new ScheduleManager(this);
        dtcs = new DtcManager(this);
        menus = new Menus(this);
        holos = new HoloManager(this);
        new ScheduleMenu(this);

        schedule.migrate();
        dtcs.load();

        DtcCommand cmd = new DtcCommand(this);
        PluginCommand pc = getCommand("zsdtc");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        Bukkit.getPluginManager().registerEvents(new ProtectionListener(this), this);
        Bukkit.getPluginManager().registerEvents(new CoreListener(this), this);

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new DtcExpansion(this).register();
        }

        Bukkit.getScheduler().runTask(this, () -> dtcs.restore());
        schedule.start();
        dtcs.startTicker();
        holos.start();
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (dirty) saveData();
            stats.saveIfDirty();
        }, 100L, 100L);
    }

    @Override
    public void onDisable() {
        if (holos != null) holos.stop();
        if (dtcs != null) dtcs.shutdown();
        if (fx != null) fx.stopAll();
        saveData();
        if (stats != null) stats.save();
    }

    public synchronized void saveData() {
        dirty = false;
        IO.save(data, dataFile);
    }

    public void markDirty() { dirty = true; }

    public YamlConfiguration data() { return data; }
    public DtcManager dtcs() { return dtcs; }
    public ItemManager items() { return items; }
    public StatsManager stats() { return stats; }
    public BossBarManager bars() { return bars; }
    public AnnounceManager announce() { return announce; }
    public ScheduleManager schedule() { return schedule; }
    public FxManager fx() { return fx; }
    public Menus menus() { return menus; }
    public HoloManager holos() { return holos; }

    public String raw(String key, String... kv) {
        String s = getConfig().getString("messages." + key);
        if (s == null) s = key;
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", kv[i + 1]);
        return Text.c(s);
    }

    public String m(String key, String... kv) {
        return Text.c(getConfig().getString("messages.prefix", "")) + raw(key, kv);
    }

    public void msg(CommandSender s, String key, String... kv) {
        s.sendMessage(m(key, kv));
    }

    public boolean need(CommandSender s, String perm) {
        if (s.hasPermission(perm)) return true;
        msg(s, "no-permission");
        return false;
    }
}
