package gg.fotia.cosmetic.catalog;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CatalogLoaderDefaultsTest {
    @Test
    void balloonLeadDefaultsToTheVisualCarrierInsteadOfFloatingAboveIt() {
        assertEquals(
                new Vector3d(0.0D, 0.0D, 0.0D),
                CatalogLoader.DEFAULT_BALLOON_LEAD_OFFSET
        );
    }
}
