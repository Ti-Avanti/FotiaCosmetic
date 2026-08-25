package gg.fotia.cosmetic.accessory;

import java.util.concurrent.atomic.AtomicInteger;

public final class VirtualEntityIdAllocator {
    private final AtomicInteger next = new AtomicInteger(2_000_000_000);

    public int nextId() {
        int id = next.getAndDecrement();
        if (id < 1_500_000_000) {
            throw new IllegalStateException("虚拟实体 ID 空间已耗尽");
        }
        return id;
    }
}
