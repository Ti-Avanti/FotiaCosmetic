package gg.fotia.cosmetic.api.menu;

/** 提供器负责发送业务消息；closeMenu 仅在操作成功后关闭当前会话。 */
public record ExternalMenuResult(boolean successful, boolean closeMenu) {
    public static ExternalMenuResult success() { return new ExternalMenuResult(true, false); }
    public static ExternalMenuResult rejected() { return new ExternalMenuResult(false, false); }
}
