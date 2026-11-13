package gg.fotia.cosmetic.sets;

import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.catalog.LocalizedText;
import java.util.List;
import java.util.Objects;

/** 套装只引用目录成员；所有权和期限仍由单件资料管理。 */
public record CosmeticSetDefinition(String id, int sortOrder, LocalizedText text,
                                    ItemSpec icon, String futureUiIcon, List<String> members, String rarity) {
    public CosmeticSetDefinition(String id, int sortOrder, LocalizedText text, ItemSpec icon, String futureUiIcon, List<String> members) {
        this(id, sortOrder, text, icon, futureUiIcon, members, "none");
    }
    public CosmeticSetDefinition {
        rarity = gg.fotia.cosmetic.rarity.RarityCatalog.id(rarity);
        if (id == null || !id.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("套装 ID 格式无效");
        Objects.requireNonNull(text); Objects.requireNonNull(icon);
        members = List.copyOf(members);
        if (members.isEmpty()) throw new IllegalArgumentException("套装必须至少包含一个成员");
        if (members.stream().distinct().count() != members.size()) throw new IllegalArgumentException("套装成员 ID 重复");
    }
}
