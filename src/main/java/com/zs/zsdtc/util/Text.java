package com.zs.zsdtc.util;

import org.bukkit.ChatColor;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Text {

    private static final Pattern HEX = Pattern.compile("&?#([A-Fa-f0-9]{6})");
    private static final Pattern TIME = Pattern.compile("(\\d+)([dhms]?)");

    private Text() {}

    /** Colorea con & y HEX (#RRGGBB o &#RRGGBB). */
    public static String c(String s) {
        if (s == null) return "";
        Matcher m = HEX.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            StringBuilder r = new StringBuilder();
            r.append(ChatColor.COLOR_CHAR).append('x');
            for (char ch : m.group(1).toCharArray()) r.append(ChatColor.COLOR_CHAR).append(ch);
            m.appendReplacement(sb, Matcher.quoteReplacement(r.toString()));
        }
        m.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    public static String rep(String s, Map<String, String> ph) {
        if (s == null) return "";
        if (ph != null) {
            for (Map.Entry<String, String> e : ph.entrySet()) {
                s = s.replace("{" + e.getKey() + "}", e.getValue() == null ? "" : e.getValue());
            }
        }
        return s;
    }

    public static String time(long sec) {
        if (sec < 0) sec = 0;
        long h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        return h > 0 ? String.format("%02d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }

    /** Devuelve segundos o -1 si es inválido. Acepta 90, 30s, 10m, 1h30m, 1d. */
    public static long parseTime(String in) {
        if (in == null) return -1;
        String s = in.toLowerCase().trim();
        if (s.isEmpty()) return -1;
        Matcher m = TIME.matcher(s);
        long total = 0;
        int pos = 0;
        try {
            while (m.find()) {
                if (m.start() != pos) return -1;
                pos = m.end();
                long v = Long.parseLong(m.group(1));
                switch (m.group(2)) {
                    case "d": total += v * 86400; break;
                    case "h": total += v * 3600; break;
                    case "m": total += v * 60; break;
                    default: total += v; break;
                }
            }
        } catch (NumberFormatException e) {
            return -1;
        }
        return pos == s.length() && total > 0 ? total : -1;
    }
        }
