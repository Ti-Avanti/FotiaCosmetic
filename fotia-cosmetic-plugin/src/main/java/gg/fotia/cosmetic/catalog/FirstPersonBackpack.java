package gg.fotia.cosmetic.catalog;

import java.util.Objects;

public record FirstPersonBackpack(ItemSpec item, int height) {
    public FirstPersonBackpack {
        Objects.requireNonNull(item, "item");
        // 原版单个生成包组限 4096 个包，每层云需要生成、元数据和挂载三个包。
        if (height < 1 || height > (4096 - 10) / 3) {
            throw new IllegalArgumentException("背饰 height 必须为 1 至 1362 之间的整数");
        }
    }
}
