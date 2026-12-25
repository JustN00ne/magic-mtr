package org.justnoone.jme.util;

import java.util.ArrayList;
import java.util.List;

/**
 * What a station sign shows for an MTR station name, kept free of Minecraft classes so it can be unit tested.
 */
public final class StationSignText {

    private static final int MAX_LINES = 2;
    /**
     * The letters between U+0100 and U+017F that the sign font (Istok Web Bold) does not have.
     */
    private static final String MISSING_LATIN = "\u0122\u0123\u0126\u012E\u012F\u0132\u0133\u0136\u0137\u0138\u013B\u013C\u013F\u0140\u0145\u0146\u0149\u0152\u0153\u0156\u0157\u015E\u015F\u0162\u0163\u0166\u0167\u0172\u0173";

    private StationSignText() {
    }

    /**
     * The lines of a sign: one per language of the name ({@code "東京|Tokyo"}), at most two. What follows {@code ||} is
     * a remark in MTR's names and is left out.
     */
    public static List<String> lines(String name) {
        final List<String> lines = new ArrayList<>();
        if (name == null) {
            return lines;
        }
        final int remark = name.indexOf("||");
        for (final String part : (remark >= 0 ? name.substring(0, remark) : name).split("\\|")) {
            final String line = part.trim();
            if (!line.isEmpty() && lines.size() < MAX_LINES) {
                lines.add(line);
            }
        }
        return lines;
    }

    /**
     * Whether the sign font has every letter of the line; if not, the line is written in Minecraft's font.
     */
    public static boolean isInSignFont(String line) {
        return line.codePoints().allMatch(codePoint -> codePoint >= 0x20 && codePoint <= 0x7E
                || codePoint >= 0xA0 && codePoint <= 0xFF
                || codePoint >= 0x100 && codePoint <= 0x17F && MISSING_LATIN.indexOf(codePoint) < 0
                || codePoint >= 0x400 && codePoint <= 0x45F
                || codePoint >= 0x2010 && codePoint <= 0x2014
                || codePoint >= 0x2018 && codePoint <= 0x201E);
    }
}
