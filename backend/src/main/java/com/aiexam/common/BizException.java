package com.aiexam.common;

/**
 * 业务异常。code 约定：
 *   400 参数或业务规则不满足
 *   401 未登录或令牌失效
 *   403 越权（拒绝访问并记录审计日志）
 *   404 资源不存在
 *   409 状态冲突
 *   500 服务端错误
 */
public class BizException extends RuntimeException {

    private final int code;

    public BizException(String message) {
        this(400, message);
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public static BizException unauthorized(String message) {
        return new BizException(401, message);
    }

    public static BizException forbidden(String message) {
        return new BizException(403, message);
    }

    public static BizException notFound(String message) {
        return new BizException(404, message);
    }

    public static BizException conflict(String message) {
        return new BizException(409, message);
    }

    public int getCode() {
        return code;
    }
}
