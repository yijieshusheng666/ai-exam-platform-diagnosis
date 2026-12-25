package com.aiexam.security;

import com.aiexam.common.BizException;

/** 请求级用户上下文。 */
public final class UserContext {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(CurrentUser user) {
        HOLDER.set(user);
    }

    public static CurrentUser get() {
        return HOLDER.get();
    }

    public static CurrentUser require() {
        CurrentUser u = HOLDER.get();
        if (u == null) {
            throw BizException.unauthorized("未登录或令牌已失效");
        }
        return u;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
