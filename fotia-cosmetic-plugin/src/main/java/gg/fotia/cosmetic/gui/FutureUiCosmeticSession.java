package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.gui.preview.CosmeticPreviewService;
import java.util.UUID;

/** 只保存分页和渲染状态；穿戴状态始终来自玩家资料。 */
final class FutureUiCosmeticSession {
    final String token=UUID.randomUUID().toString();
    final String menu;
    final boolean compact;
    MenuState state;
    boolean busy;
    boolean previewLoading;
    boolean refreshQueued;
    boolean grid;
    gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot lastProfile;
    long nextSetExpiration = Long.MAX_VALUE;
    long lastClick;
    int categoryPage;
    String focused = "";
    final java.util.Map<String,CosmeticPreviewService.Result> thumbnails=new java.util.LinkedHashMap<>(24,.75f,true);
    final java.util.Set<String> pendingThumbnails=new java.util.HashSet<>();
    CosmeticPreviewService.Request requestedPreview;
    CosmeticPreviewService.Result preview;
    FutureUiCosmeticSession(MenuState state,String menu,boolean compact){this.state=state;this.menu=menu;this.compact=compact;}
    void thumbnail(String id,CosmeticPreviewService.Result image){
        thumbnails.put(id,image);
        while(thumbnails.size()>64)thumbnails.remove(thumbnails.keySet().iterator().next());
    }
}
