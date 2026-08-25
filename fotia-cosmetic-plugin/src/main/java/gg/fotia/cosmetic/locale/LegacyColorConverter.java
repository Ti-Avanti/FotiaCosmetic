package gg.fotia.cosmetic.locale;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LegacyColorConverter {
    private static final Pattern SECTION_HEX = Pattern.compile(
            "(?i)§x§([0-9a-f])§([0-9a-f])§([0-9a-f])§([0-9a-f])§([0-9a-f])§([0-9a-f])"
    );
    private static final Pattern SIMPLE_HEX = Pattern.compile("(?i)(?:&|§)#([0-9a-f]{6})");
    private static final Pattern LEGACY_CODE = Pattern.compile("(?i)(?:&|§)([0-9a-fk-or])");
    private static final Map<Character, String> TAGS = Map.ofEntries(
            Map.entry('0', "black"),
            Map.entry('1', "dark_blue"),
            Map.entry('2', "dark_green"),
            Map.entry('3', "dark_aqua"),
            Map.entry('4', "dark_red"),
            Map.entry('5', "dark_purple"),
            Map.entry('6', "gold"),
            Map.entry('7', "gray"),
            Map.entry('8', "dark_gray"),
            Map.entry('9', "blue"),
            Map.entry('a', "green"),
            Map.entry('b', "aqua"),
            Map.entry('c', "red"),
            Map.entry('d', "light_purple"),
            Map.entry('e', "yellow"),
            Map.entry('f', "white"),
            Map.entry('k', "obfuscated"),
            Map.entry('l', "bold"),
            Map.entry('m', "strikethrough"),
            Map.entry('n', "underlined"),
            Map.entry('o', "italic"),
            Map.entry('r', "reset")
    );

    private LegacyColorConverter() {
    }

    public static String toMiniMessage(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }

        Matcher sectionHex = SECTION_HEX.matcher(input);
        StringBuffer sectionBuffer = new StringBuffer(input.length());
        while (sectionHex.find()) {
            String hex = sectionHex.group(1) + sectionHex.group(2) + sectionHex.group(3)
                    + sectionHex.group(4) + sectionHex.group(5) + sectionHex.group(6);
            sectionHex.appendReplacement(sectionBuffer, Matcher.quoteReplacement("<#" + hex + ">"));
        }
        sectionHex.appendTail(sectionBuffer);

        Matcher simpleHex = SIMPLE_HEX.matcher(sectionBuffer.toString());
        StringBuffer hexBuffer = new StringBuffer(sectionBuffer.length());
        while (simpleHex.find()) {
            simpleHex.appendReplacement(hexBuffer, Matcher.quoteReplacement("<#" + simpleHex.group(1) + ">"));
        }
        simpleHex.appendTail(hexBuffer);

        Matcher legacy = LEGACY_CODE.matcher(hexBuffer.toString());
        StringBuffer result = new StringBuffer(hexBuffer.length());
        while (legacy.find()) {
            char code = Character.toLowerCase(legacy.group(1).charAt(0));
            String tag = TAGS.get(code);
            legacy.appendReplacement(result, Matcher.quoteReplacement(tag == null ? "" : "<" + tag + ">"));
        }
        legacy.appendTail(result);
        return result.toString();
    }
}
