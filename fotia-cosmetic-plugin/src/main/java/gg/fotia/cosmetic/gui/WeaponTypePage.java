package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.WeaponType;

import java.util.List;

record WeaponTypePage(
        int index,
        int count,
        List<WeaponType> visibleTypes,
        WeaponType selectedType
) {
    WeaponTypePage {
        visibleTypes = List.copyOf(visibleTypes);
    }

    static WeaponTypePage resolve(
            List<WeaponType> weaponTypes,
            int pageSize,
            int requestedPage,
            WeaponType requestedType
    ) {
        if (weaponTypes.isEmpty()) {
            throw new IllegalArgumentException("Weapon types cannot be empty");
        }
        if (pageSize <= 0) {
            throw new IllegalArgumentException("Weapon type page size must be positive");
        }
        int pageCount = Math.max(1, (weaponTypes.size() + pageSize - 1) / pageSize);
        int pageIndex = Math.min(Math.max(0, requestedPage), pageCount - 1);
        int from = pageIndex * pageSize;
        int to = Math.min(weaponTypes.size(), from + pageSize);
        List<WeaponType> visible = weaponTypes.subList(from, to);
        WeaponType selected = visible.contains(requestedType) ? requestedType : visible.getFirst();
        return new WeaponTypePage(pageIndex, pageCount, visible, selected);
    }
}
