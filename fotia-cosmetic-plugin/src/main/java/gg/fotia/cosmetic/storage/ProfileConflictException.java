package gg.fotia.cosmetic.storage;

/** 乐观锁冲突；调用方重新加载并重新执行拥有/穿戴校验后重试。 */
public final class ProfileConflictException extends RuntimeException {
    public ProfileConflictException() { super("玩家资料已被其他服务器更新"); }
    public ProfileConflictException(Throwable cause) { super("数据库并发事务需要重试", cause); }

    public static boolean causedBy(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause())
            if (cause instanceof ProfileConflictException) return true;
        return false;
    }
}
