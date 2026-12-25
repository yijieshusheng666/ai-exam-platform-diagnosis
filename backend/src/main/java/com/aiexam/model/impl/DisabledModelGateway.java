package com.aiexam.model.impl;

import com.aiexam.model.ModelGateway;
import com.aiexam.model.ModelSchemaValidator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 关闭模型：主观题转纯人工评分并标注「辅助评分未完成」，归因段落为空。
 * 对应 AC-19 降级能力：断开模型服务后阅卷，客观题正常判分，主观题转人工，页面明确提示。
 */
@Component
@ConditionalOnProperty(name = "aiexam.model.provider", havingValue = "none")
public class DisabledModelGateway implements ModelGateway {

    @Override
    public String providerName() {
        return "disabled";
    }

    @Override
    public boolean available() {
        return false;
    }

    @Override
    public ScoringSuggestion suggestScore(ScoringInput input) {
        ScoringSuggestion out = new ScoringSuggestion();
        out.schemaValid = false;
        out.failureReason = "模型服务未启用，辅助评分未完成";
        return out;
    }

    @Override
    public String attributeError(AttributionInput input) {
        return null;
    }
}
