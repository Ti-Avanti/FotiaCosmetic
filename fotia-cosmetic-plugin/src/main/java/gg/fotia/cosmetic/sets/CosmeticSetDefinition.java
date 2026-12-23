package gg.fotia.cosmetic.sets;

import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.catalog.LocalizedText;
import java.util.List;
import java.util.Objects;

/** 每张封面只进入一种列表。子套装与可穿戴的单件分开引用，不产生额外授权。 */
public record CosmeticSetDefinition(String id, int sortOrder, LocalizedText text,
                                    ItemSpec icon, String futureUiIcon, List<String> members,
                                    String rarity, List<String> children) {
    public CosmeticSetDefinition(String id, int sortOrder, LocalizedText text, ItemSpec icon, String futureUiIcon, List<String> members) {
        this(id, sortOrder, text, icon, futureUiIcon, members, "none");
    }
    public CosmeticSetDefinition(String id, int sortOrder, LocalizedText text, ItemSpec icon, String futureUiIcon,
                                 List<String> members, String rarity) {
        this(id, sortOrder, text, icon, futureUiIcon, members, rarity, List.of());
    }
    public CosmeticSetDefinition {
        rarity = gg.fotia.cosmetic.rarity.RarityCatalog.id(rarity);
        if (id == null || !id.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("套装 ID 格式无效");
        Objects.requireNonNull(text);
        Objects.requireNonNull(icon);
        members = List.copyOf(members);
        children = List.copyOf(children);
        if (members.isEmpty() == children.isEmpty())
            throw new IllegalArgumentException("members 和 children 必须且只能填写一个非空列表");
        if (members.stream().distinct().count() != members.size()) throw new IllegalArgumentException("套装成员 ID 重复");
        if (children.stream().distinct().count() != children.size()) throw new IllegalArgumentException("子套装 ID 重复");
    }
    public boolean hasChildren() { return !children.isEmpty(); }
}
