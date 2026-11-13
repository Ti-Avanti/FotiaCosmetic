package gg.fotia.cosmetic.rarity;

import gg.fotia.cosmetic.catalog.LocalizedText;

/** 菜单品质元数据，与原版物品 Rarity 和玩家所有权分离。 */
public record RarityDefinition(String id, String nameKey, LocalizedText text, boolean showLabel) { }
