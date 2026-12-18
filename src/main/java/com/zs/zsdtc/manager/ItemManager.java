package com.zs.zsdtc.manager;

import com.zs.zsdtc.ZSDtc;
import com.zs.zsdtc.model.Dtc;
import com.zs.zsdtc.util.Text;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ItemManager {

    private final ZSDtc pl;
    private final NamespacedKey WAND;
    private final NamespacedKey TOKEN;

    public ItemManager(ZSDtc pl) {
        this.pl = pl;
        WAND = new NamespacedKey(pl, "wand");
        TOKEN = new NamespacedKey(pl, "start_token");
    }

    private Material mat(String path, Material def) {
        Material m = Material.matchMaterial(pl.getConfig().getString(path, def.name()));
        return m == null ? def : m;
    }

    public ItemStack wand() {
        ItemStack i = new ItemStack(mat("items.wand.material", Material.GOLDEN_AXE));
        ItemMeta m = i.getItemMeta();
        if (m != null) {
            m.setDisplayName(Text.c(pl.getConfig().getString("items.wand.name", "Wand")));
            List<String> lore = new ArrayList<>();
            for (String l : pl.getConfig().getStringList("items.wand.lore")) lore.add(Text.c(l));
            m.setLore(lore);
            m.getPersistentDataContainer().set(WAND, PersistentDataType.STRING, "1");
            i.setItemMeta(m);
        }
        return i;
    }

    public boolean isWand(ItemStack i) {
        if (i == null || !i.hasItemMeta()) return false;
        return i.getItemMeta().getPersistentDataContainer().has(WAND, PersistentDataType.STRING);
    }

    /** Ítem único: cada uno lleva un token que se registra y se consume una sola vez. */
    public ItemStack startItem(Dtc d) {
        String token = UUID.randomUUID().toString();
        pl.data().set("tokens." + token, d.name);
        pl.saveData();
        ItemStack i = new ItemStack(mat("items.start.material", Material.NETHER_STAR));
        ItemMeta m = i.getItemMeta();
        if (m != null) {
            Map<String, String> ph = pl.dtcs().ph(d);
            m.setDisplayName(Text.c(Text.rep(pl.getConfig().getString("items.start.name", "{dtc}"), ph)));
            List<String> lore = new ArrayList<>();
            for (String l : pl.getConfig().getStringList("items.start.lore")) lore.add(Text.c(Text.rep(l, ph)));
            m.setLore(lore);
            m.getPersistentDataContainer().set(TOKEN, PersistentDataType.STRING, token);
            i.setItemMeta(m);
        }
        return i;
    }

    public String tokenOf(ItemStack i) {
        if (i == null || !i.hasItemMeta()) return null;
        return i.getItemMeta().getPersistentDataContainer().get(TOKEN, PersistentDataType.STRING);
    }

    public String dtcOfToken(String token) {
        return pl.data().getString("tokens." + token);
    }

    public synchronized boolean consume(String token) {
        if (!pl.data().contains("tokens." + token)) return false;
        pl.data().set("tokens." + token, null);
        pl.saveData();
        return true;
    }

    public synchronized void restore(String token, String dtc) {
        pl.data().set("tokens." + token, dtc);
        pl.saveData();
    }

    public void purge(String dtc) {
        ConfigurationSection s = pl.data().getConfigurationSection("tokens");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            if (dtc.equalsIgnoreCase(s.getString(k))) pl.data().set("tokens." + k, null);
        }
    }
          }
