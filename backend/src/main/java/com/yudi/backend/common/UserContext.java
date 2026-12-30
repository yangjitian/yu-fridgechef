package com.yudi.backend.common;

/**
 * 当前请求线程的用户上下文（由鉴权拦截器写入并在请求结束时清理）。
 *
 * <p>配合虚拟线程使用时，仅用于单次请求处理链路；跨线程异步任务应显式传递 {@code userId}，
 * 不依赖 {@link ThreadLocal} 隐式透传。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    /**
     * 登录用户快照。
     *
     * @param userId   用户主键 ID
     * @param username 登录账号
     * @param role     角色编码（USER / ADMIN）
     */
    public record LoginUser(Long userId, String username, String role) {
    }

    public static void set(LoginUser loginUser) {
        HOLDER.set(loginUser);
    }

    public static void set(Long userId, String username, String role) {
        HOLDER.set(new LoginUser(userId, username, role));
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static Long getUserId() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.userId();
    }

    public static String getUsername() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.username();
    }

    public static String getRole() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.role();
    }

    public static boolean isAdmin() {
        return "ADMIN".equals(getRole());
    }

    public static void clear() {
        HOLDER.remove();
    }
}
