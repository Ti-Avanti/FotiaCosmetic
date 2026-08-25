package gg.fotia.cosmetic.catalog;

import java.util.List;

public record CatalogLoadResult(CosmeticCatalog catalog, List<String> errors) {
    public CatalogLoadResult {
        errors = List.copyOf(errors);
    }
}
