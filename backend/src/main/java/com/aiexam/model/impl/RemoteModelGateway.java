package com.aiexam.model.impl;

import com.aiexam.common.JsonUtils;
import com.aiexam.model.ModelGateway;
import com.aiexam.model.ModelSchemaValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 远程大模型实现：调用 OpenAI 兼容接口。
 * 评分建议的输出结构必须通过 Schema 校验，校验失败则该题转为纯人工评分。
 * 模型调用失败时不阻塞流程：归因返回 null，报告正常生成。
 */
@Component
@ConditionalOnProperty(name = "aiexam.model.provider", havingValue = "remote")
public class RemoteModelGateway implements ModelGateway {

    private static final Logger log = LoggerFactory.getLogger(RemoteModelGateway.class);

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final HttpClient client;

    public RemoteModelGateway(@Value("${aiexam.model.remote.base-url}") String baseUrl,
                              @Value("${aiexam.model.remote.api-key:}") String apiKey,
                              @Value("${aiexam.model.remote.model:gpt-4o-mini}") String model,
                              @Value("${aiexam.model.remote.timeout-ms:20000}") long timeoutMs) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeoutMs))
                .build();
    }

    @Override
    public String providerName() {
        return "remote:" + model;
    }

    @Override
    public boolean available() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public ScoringSuggestion suggestScore(ScoringInput input) {
        ScoringSuggestion out = new ScoringSuggestion();
        if (!available()) {
            out.schemaValid = false;
            out.failureReason = "模型服务未配置密钥，辅助评分未完成";
            return out;
        }
        String prompt = buildScoringPrompt(input);
        try {
            String content = chat(prompt);
            ScoringSuggestion parsed = parseScoring(content);
            if (parsed == null) {
                out.schemaValid = false;
                out.failureReason = "模型输出无法解析，辅助评分未完成";
                return out;
            }
            boolean valid = ModelSchemaValidator.validateScoring(input, parsed);
            parsed.schemaValid = valid;
            if (!valid) {
                parsed.failureReason = "模型输出未通过 Schema 校验";
            }
            return parsed;
        } catch (Exception e) {
            log.warn("模型评分建议调用失败", e);
            out.schemaValid = false;
            out.failureReason = "模型调用失败：" + e.getMessage();
            return out;
        }
    }

    @Override
    public String attributeError(AttributionInput input) {
        if (!available()) {
            return null;
        }
        String prompt = buildAttributionPrompt(input);
        try {
            String content = chat(prompt);
            if (content == null || content.isBlank()) {
                return null;
            }
            String text = content.trim().replaceAll("^[\"「]|[\"」]$", "");
            if (!ModelSchemaValidator.validateAttribution(text)) {
                text = ModelSchemaValidator.clampAttribution(text);
            }
            return ModelSchemaValidator.validateAttribution(text) ? text : null;
        } catch (Exception e) {
            // 模型调用失败时报告正常生成，归因段落显示为空
            log.warn("模型归因调用失败", e);
            return null;
        }
    }

    // ------------------------------------------------------------------

    private String buildScoringPrompt(ScoringInput input) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是阅卷助手。请把学生答案与评分要点逐条比对，输出严格的 JSON，不要输出任何多余文字。\n");
        sb.append("输出格式：{\"hits\":[{\"point\":\"要点原文\",\"hit\":true,\"suggestScore\":2,\"reason\":\"判断理由\"}],\"totalSuggestScore\":5}\n");
        sb.append("要求：hits 数组长度必须等于评分要点数量；suggestScore 不得为负且不得超过该要点分值；reason 必须非空。\n\n");
        sb.append("题干：").append(nullToEmpty(input.stem)).append("\n");
        sb.append("标准答案：").append(nullToEmpty(input.standardAnswer)).append("\n");
        sb.append("评分要点：\n");
        for (ScoringInput.Point p : input.scoringPoints) {
            sb.append("- ").append(p.point).append("（").append(p.score).append(" 分）\n");
        }
        sb.append("学生答案：").append(nullToEmpty(input.studentAnswer)).append("\n");
        return sb.toString();
    }

    private String buildAttributionPrompt(AttributionInput input) {
        return "请用不超过八十字说明学生为何答错，只输出一句原因描述，不要输出多余文字。\n"
                + "题干：" + nullToEmpty(input.stem) + "\n"
                + "正确答案：" + nullToEmpty(input.correctAnswer) + "\n"
                + "学生答案：" + nullToEmpty(input.studentAnswer) + "\n"
                + "知识点：" + nullToEmpty(input.kpName) + "\n";
    }

    private String chat(String prompt) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0);
        body.put("messages", List.of(Map.of("role", "user", "content", prompt)));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/chat/completions"))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJson(body)))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("模型服务返回 HTTP " + response.statusCode());
        }
        Map<String, Object> parsed = JsonUtils.toObj(response.body(), Map.class);
        Object choices = parsed.get("choices");
        if (!(choices instanceof List<?> list) || list.isEmpty()) {
            throw new IllegalStateException("模型响应缺少 choices");
        }
        Object first = list.get(0);
        if (!(first instanceof Map<?, ?> m)) {
            throw new IllegalStateException("模型响应结构异常");
        }
        Object message = m.get("message");
        if (!(message instanceof Map<?, ?> mm)) {
            throw new IllegalStateException("模型响应缺少 message");
        }
        Object content = mm.get("content");
        return content == null ? null : String.valueOf(content);
    }

    private ScoringSuggestion parseScoring(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }
        String json = extractJson(content);
        try {
            Map<String, Object> raw = JsonUtils.toObj(json, Map.class);
            ScoringSuggestion out = new ScoringSuggestion();
            Object hitsRaw = raw.get("hits");
            if (!(hitsRaw instanceof List<?> hitsList)) {
                return null;
            }
            for (Object h : hitsList) {
                if (!(h instanceof Map<?, ?> m)) {
                    return null;
                }
                ScoringSuggestion.PointHit hit = new ScoringSuggestion.PointHit();
                hit.point = m.get("point") == null ? null : String.valueOf(m.get("point"));
                hit.hit = Boolean.TRUE.equals(m.get("hit"));
                Object score = m.get("suggestScore");
                hit.suggestScore = score instanceof Number n ? n.doubleValue() : 0;
                hit.reason = m.get("reason") == null ? null : String.valueOf(m.get("reason"));
                out.hits.add(hit);
            }
            Object total = raw.get("totalSuggestScore");
            out.totalSuggestScore = total instanceof Number n ? n.doubleValue() : 0;
            return out;
        } catch (Exception e) {
            log.warn("模型评分输出解析失败: {}", json, e);
            return null;
        }
    }

    /** 从模型输出中提取 JSON 对象。 */
    private String extractJson(String content) {
        String s = content.trim();
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return s.substring(start, end + 1);
        }
        return s;
    }

    private static String nullToEmpty(String v) {
        return v == null ? "" : v;
    }
}
