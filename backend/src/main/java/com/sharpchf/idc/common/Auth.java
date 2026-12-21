package com.sharpchf.idc.common;

public final class Auth {
    private static final ThreadLocal<CurrentUser> CUR = new ThreadLocal<>();

    private Auth() {}

    public static void set(CurrentUser user) {
        CUR.set(user);
    }

    public static void clear() {
        CUR.remove();
    }

    public static CurrentUser optional() {
        return CUR.get();
    }

    public static CurrentUser get() {
        CurrentUser user = CUR.get();
        if (user == null) {
            throw BizException.of(20001, "未登录或令牌失效");
        }
        return user;
    }

    public static void require(String... roles) {
        CurrentUser user = get();
        if (user.admin()) {
            return;
        }
        for (String role : roles) {
            if (user.has(role)) {
                return;
            }
        }
        throw BizException.of(20002, "无该功能权限");
    }

    public static void requireWrite() {
        CurrentUser user = get();
        if (user.readOnly()) {
            throw BizException.of(20002, "管理层账号仅可查询");
        }
    }

    /** 超价、超信用、超领、让步接收等放行，仅系统管理员可授权。 */
    public static void requireOverride(String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.of(10001, "授权原因不能为空");
        }
        if (!get().admin()) {
            throw BizException.of(20002, "该放行须由系统管理员授权");
        }
    }
}
