package com.zs.zsdtc.manager;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public class AnnounceManager {

    private final ZSDtc pl;

    public AnnounceManager(ZSDtc pl) {
        this.pl = pl;
    }

    public void fire(String event, Dtc d, Map<String, String> ph) {
        ConfigurationSection s = pl.getConfig().getConfigurationSection("announcements." + event);
        if (s == null || !s.getBoolean("enabled", true)) return;

        Collection<Player> targets = new ArrayList<>(Bukkit.getOnlinePlayers());
        if ("WORLD".equalsIgnoreCase(s.getString("audience", "ALL")) && d != null) {
            World w = Bukkit.getWorld(d.world);
            if (w != null) targets = new ArrayList<>(w.getPlayers());
        }

        List<String> chat = s.getStringList("chat");
        String title = Text.c(Text.rep(s.getString("title", ""), ph));
        String sub = Text.c(Text.rep(s.getString("subtitle", ""), ph));
        String bar = Text.c(Text.rep(s.getString("actionbar", ""), ph));
        String sk = s.getString("sound.key", "");
        float vol = (float) s.getDouble("sound.volume", 1.0);
        float pit = (float) s.getDouble("sound.pitch", 1.0);

        for (Player p : targets) {
            for (String l : chat) p.sendMessage(Text.c(Text.rep(l, ph)));
            if (!title.isEmpty() || !sub.isEmpty()) {
                p.sendTitle(title, sub, s.getInt("fade-in", 10), s.getInt("stay", 60), s.getInt("fade-out", 10));
            }
            if (!bar.isEmpty()) {
                p.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(bar));
            }
            if (!sk.isEmpty()) p.playSound(p.getLocation(), sk, vol, pit);
        }
    }
        }
