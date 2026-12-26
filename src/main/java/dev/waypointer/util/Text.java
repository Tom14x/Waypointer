package dev.waypointer.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Legacy colour-code helpers. All texts are kept as §-strings because Bedrock forms need them. */
public final class Text {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final Pattern AMP_CODE = Pattern.compile("&([0-9a-fk-orA-FK-OR])");
    private static final Pattern SECTION_CODE = Pattern.compile("§[0-9a-fk-orA-FK-OR]");

    private Text() {}

    /** Translates &x colour codes to §x (a lone "&" like in "Rename & change icon" is kept). */
    public static String color(String s) {
        if (s == null) return "";
        return AMP_CODE.matcher(s).replaceAll("§$1");
    }

    public static String strip(String s) {
        return s == null ? "" : SECTION_CODE.matcher(s).replaceAll("");
    }

    public static String format(String s, Map<String, ?> placeholders) {
        if (s == null) return "";
        String out = s;
        for (Map.Entry<String, ?> e : placeholders.entrySet()) {
            out = out.replace("{" + e.getKey() + "}", String.valueOf(e.getValue()));
        }
        return out;
    }

    /** Component for item names / lore: legacy-parsed and not italic. */
    public static Component item(String s) {
        return LEGACY.deserialize(color(s)).decoration(TextDecoration.ITALIC, false);
    }

    public static Component comp(String s) {
        return LEGACY.deserialize(color(s));
    }

    /** Last active colour/format codes of a string, to continue them on the next line. */
    public static String lastColors(String s) {
        StringBuilder codes = new StringBuilder();
        Matcher m = SECTION_CODE.matcher(s);
        while (m.find()) {
            char c = Character.toLowerCase(m.group().charAt(1));
            if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || c == 'r') {
                codes.setLength(0); // a colour resets formats
            }
            if (c != 'r') codes.append('§').append(c);
        }
        return codes.toString();
    }

    /** Splits on \n and word-wraps each line to roughly {@code width} visible characters. */
    public static List<String> wrap(String s, int width) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        String carry = "";
        for (String rawLine : color(s).split("\n", -1)) {
            String line = carry + rawLine;
            StringBuilder cur = new StringBuilder();
            int visible = 0;
            for (String word : line.split(" ", -1)) {
                int wl = strip(word).length();
                if (visible > 0 && visible + 1 + wl > width) {
                    String done = cur.toString();
                    out.add(done);
                    cur = new StringBuilder(lastColors(done));
                    visible = 0;
                }
                if (visible > 0) { cur.append(' '); visible++; }
                cur.append(word);
                visible += wl;
            }
            String done = cur.toString();
            out.add(done);
            carry = lastColors(done);
        }
        return out;
    }
}
