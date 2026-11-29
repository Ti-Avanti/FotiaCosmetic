package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.CosmeticSlot;

/** 颜色页保存纹样页的翻页位置；草稿只属于当前窗口。 */
record TrimMenuState(CosmeticSlot slot, String pattern, String color, int patternPage) {
    static TrimMenuState patterns(CosmeticSlot slot) { return new TrimMenuState(slot, "", "", 0); }
    boolean colors() { return !pattern.isEmpty(); }
    TrimMenuState open(String key, int page) { return new TrimMenuState(slot, key, "", page); }
    TrimMenuState choose(String key) { return new TrimMenuState(slot, pattern, key, patternPage); }
}
