package com.aiexam.security;

import com.aiexam.common.BizException;
import com.aiexam.common.JsonUtils;
import com.aiexam.common.enums.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 令牌签发与校验。
 * 令牌载荷含用户标识、角色与所属班级；签名采用 HMAC-SHA256。
 */
@Component
public class TokenService {

    private final byte[] secret;
    private final long ttlMillis;

    public TokenService(@Value("${aiexam.security.token-secret}") String secret,
                        @Value("${aiexam.security.token-ttl-hours:12}") long ttlHours) {
        if (secret.isBlank()) {
            this.secret = new byte[32];
            new java.security.SecureRandom().nextBytes(this.secret);
        } else {
            this.secret = secret.getBytes(StandardCharsets.UTF_8);
        }
        this.ttlMillis = ttlHours * 3600_000L;
    }

    public record IssuedToken(String token, String jti, long expiresAt) {
    }

    public IssuedToken issue(Long userId, String username, String realName, Role role,
                             Long schoolId, Long gradeId, Long classId, Long subjectId) {
        String jti = UUID.randomUUID().toString().replace("-", "");
        long exp = System.currentTimeMillis() + ttlMillis;

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("uid", userId);
        payload.put("uname", username);
        payload.put("rname", realName);
        payload.put("role", role.name());
        payload.put("schoolId", schoolId);
        payload.put("gradeId", gradeId);
        payload.put("classId", classId);
        payload.put("subjectId", subjectId);
        payload.put("jti", jti);
        payload.put("exp", exp);

        String body = base64Url(JsonUtils.toJson(payload).getBytes(StandardCharsets.UTF_8));
        String sig = base64Url(PasswordHasher.hmacSha256(secret, body.getBytes(StandardCharsets.UTF_8)));
        return new IssuedToken(body + "." + sig, jti, exp);
    }

    public CurrentUser verify(String token) {
        if (token == null || token.isBlank()) {
            throw BizException.unauthorized("缺少令牌");
        }
        int dot = token.indexOf('.');
        if (dot <= 0) {
            throw BizException.unauthorized("令牌格式错误");
        }
        String body = token.substring(0, dot);
        String sig = token.substring(dot + 1);
        String expected = base64Url(PasswordHasher.hmacSha256(secret, body.getBytes(StandardCharsets.UTF_8)));
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                sig.getBytes(StandardCharsets.UTF_8))) {
            throw BizException.unauthorized("令牌签名无效");
        }

        Map<String, Object> payload;
        try {
            String json = new String(Base64.getUrlDecoder().decode(body), StandardCharsets.UTF_8);
            payload = JsonUtils.toObj(json, Map.class);
        } catch (Exception e) {
            throw BizException.unauthorized("令牌载荷解析失败");
        }

        long exp = ((Number) payload.get("exp")).longValue();
        if (System.currentTimeMillis() > exp) {
            throw BizException.unauthorized("令牌已过期，请重新登录");
        }

        CurrentUser user = new CurrentUser();
        user.setId(((Number) payload.get("uid")).longValue());
        user.setUsername((String) payload.get("uname"));
        user.setRealName((String) payload.get("rname"));
        user.setRole(Role.of((String) payload.get("role")));
        user.setSchoolId(asLong(payload.get("schoolId")));
        user.setGradeId(asLong(payload.get("gradeId")));
        user.setClassId(asLong(payload.get("classId")));
        user.setSubjectId(asLong(payload.get("subjectId")));
        user.setJti((String) payload.get("jti"));
        return user;
    }

    private static Long asLong(Object v) {
        return v == null ? null : ((Number) v).longValue();
    }

    private static String base64Url(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
}
