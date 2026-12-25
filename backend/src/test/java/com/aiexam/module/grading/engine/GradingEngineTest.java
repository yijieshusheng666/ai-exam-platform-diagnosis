package com.aiexam.module.grading.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 判分规则单元测试（可维护性要求：判分规则属于核心逻辑，需有单元测试覆盖）。
 */
class GradingEngineTest {

    private static final BigDecimal FULL = BigDecimal.valueOf(4);

    // ------------------------------------------------------------------
    // 单选
    // ------------------------------------------------------------------

    @Test
    @DisplayName("单选：答案正确得满分")
    void singleCorrect() {
        GradingEngine.Outcome o = GradingEngine.grade("SINGLE", "\"B\"", "\"B\"", FULL, Map.of());
        assertEquals(0, o.score.compareTo(FULL));
        assertEquals("NONE", o.errorType);
        assertFalse(o.needsManual);
    }

    @Test
    @DisplayName("单选：答案错误得零分")
    void singleWrong() {
        GradingEngine.Outcome o = GradingEngine.grade("SINGLE", "\"B\"", "\"A\"", FULL, Map.of());
        assertEquals(0, o.score.compareTo(BigDecimal.ZERO));
        assertEquals("WRONG", o.errorType);
    }

    @Test
    @DisplayName("单选：未作答按零分计")
    void singleUnanswered() {
        GradingEngine.Outcome o = GradingEngine.grade("SINGLE", "\"B\"", null, FULL, Map.of());
        assertEquals(0, o.score.compareTo(BigDecimal.ZERO));
        assertEquals("UNANSWERED", o.errorType);
    }

    // ------------------------------------------------------------------
    // 判断
    // ------------------------------------------------------------------

    @Test
    @DisplayName("判断：支持 T/F 与 正确/错误 等价写法")
    void judgeEquivalentForms() {
        assertEquals(0, GradingEngine.grade("JUDGE", "\"T\"", "\"T\"", FULL, Map.of()).score.compareTo(FULL));
        assertEquals(0, GradingEngine.grade("JUDGE", "\"T\"", "\"正确\"", FULL, Map.of()).score.compareTo(FULL));
        assertEquals(0, GradingEngine.grade("JUDGE", "\"F\"", "\"错误\"", FULL, Map.of()).score.compareTo(FULL));
        assertEquals(0, GradingEngine.grade("JUDGE", "\"F\"", "\"T\"", FULL, Map.of()).score.compareTo(BigDecimal.ZERO));
    }

    // ------------------------------------------------------------------
    // 多选：少选得部分分、错选不得分
    // ------------------------------------------------------------------

    @Test
    @DisplayName("多选：全部选对得满分")
    void multiAllCorrect() {
        GradingEngine.Outcome o = GradingEngine.grade("MULTI", "[\"A\",\"B\"]", "[\"A\",\"B\"]",
                FULL, Map.of("partial_enabled", "true"));
        assertEquals(0, o.score.compareTo(FULL));
        assertEquals("NONE", o.errorType);
    }

    @Test
    @DisplayName("多选：少选按比例得部分分")
    void multiPartial() {
        // 标准答案 A、B、C，选中 A、B -> 2/3
        GradingEngine.Outcome o = GradingEngine.grade("MULTI", "[\"A\",\"B\",\"C\"]", "[\"A\",\"B\"]",
                FULL, Map.of("partial_enabled", "true", "partial_mode", "PROPORTIONAL"));
        assertEquals(0, o.score.compareTo(BigDecimal.valueOf(2.67)));
        assertEquals("PARTIAL", o.errorType);
    }

    @Test
    @DisplayName("多选：错选不得分")
    void multiWrongSelectionGetsZero() {
        // 标准答案 A、B，选中 A、D（错选）
        GradingEngine.Outcome o = GradingEngine.grade("MULTI", "[\"A\",\"B\"]", "[\"A\",\"D\"]",
                FULL, Map.of("partial_enabled", "true", "wrong_selection_score", "0"));
        assertEquals(0, o.score.compareTo(BigDecimal.ZERO));
        assertEquals("WRONG", o.errorType);
    }

    @Test
    @DisplayName("多选：规则可配置——关闭部分分时少选得零分")
    void multiPartialDisabledByRule() {
        GradingEngine.Outcome o = GradingEngine.grade("MULTI", "[\"A\",\"B\"]", "[\"A\"]",
                FULL, Map.of("partial_enabled", "false"));
        assertEquals(0, o.score.compareTo(BigDecimal.ZERO));
        assertEquals("PARTIAL", o.errorType);
    }

    @Test
    @DisplayName("多选：规则可配置——HALF 模式固定给一半分")
    void multiHalfMode() {
        GradingEngine.Outcome o = GradingEngine.grade("MULTI", "[\"A\",\"B\",\"C\"]", "[\"A\"]",
                FULL, Map.of("partial_enabled", "true", "partial_mode", "HALF"));
        assertEquals(0, o.score.compareTo(BigDecimal.valueOf(2.00)));
    }

    @Test
    @DisplayName("多选：选项顺序无关")
    void multiOrderInsensitive() {
        GradingEngine.Outcome o = GradingEngine.grade("MULTI", "[\"A\",\"B\"]", "[\"B\",\"A\"]",
                FULL, Map.of());
        assertEquals(0, o.score.compareTo(FULL));
    }

    // ------------------------------------------------------------------
    // 填空：多个等价答案与模糊匹配
    // ------------------------------------------------------------------

    @Test
    @DisplayName("填空：匹配任一等价答案即得满分")
    void blankMultipleEquivalentAnswers() {
        GradingEngine.Outcome o = GradingEngine.grade("BLANK", "[\"π\",\"PI\"]", "[\"PI\"]",
                FULL, Map.of());
        assertEquals(0, o.score.compareTo(FULL));
    }

    @Test
    @DisplayName("填空：忽略空格差异")
    void blankIgnoresSpace() {
        GradingEngine.Outcome o = GradingEngine.grade("BLANK", "[\"log2x\"]", "[\"log 2 x\"]",
                FULL, Map.of("ignore_space", "true"));
        assertEquals(0, o.score.compareTo(FULL));
    }

    @Test
    @DisplayName("填空：忽略全半角差异")
    void blankIgnoresFullHalfWidth() {
        GradingEngine.Outcome o = GradingEngine.grade("BLANK", "[\"1/2\"]", "[\"１／２\"]",
                FULL, Map.of("ignore_full_half_width", "true"));
        assertEquals(0, o.score.compareTo(FULL));
    }

    @Test
    @DisplayName("填空：默认不区分大小写，可配置为区分")
    void blankCaseSensitivity() {
        assertEquals(0, GradingEngine.grade("BLANK", "[\"PI\"]", "[\"pi\"]",
                FULL, Map.of("case_sensitive", "false")).score.compareTo(FULL));
        assertEquals(0, GradingEngine.grade("BLANK", "[\"PI\"]", "[\"pi\"]",
                FULL, Map.of("case_sensitive", "true")).score.compareTo(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("填空：匹配失败时进入人工复核队列")
    void blankMismatchGoesManual() {
        GradingEngine.Outcome o = GradingEngine.grade("BLANK", "[\"3\"]", "[\"完全错误的答案\"]",
                FULL, Map.of());
        assertTrue(o.needsManual, "匹配失败必须转人工复核");
        assertEquals("BLANK_MISMATCH", o.errorType);
    }

    // ------------------------------------------------------------------
    // 主观题不走自动判分
    // ------------------------------------------------------------------

    @Test
    @DisplayName("主观题不走自动判分，标记为需人工")
    void subjectiveNeedsManual() {
        GradingEngine.Outcome o = GradingEngine.grade("SHORT", "\"标准答案\"", "\"学生答案\"",
                FULL, Map.of());
        assertTrue(o.needsManual);
        assertEquals(0, o.score.compareTo(BigDecimal.ZERO));
    }

    // ------------------------------------------------------------------
    // 归一化
    // ------------------------------------------------------------------

    @Test
    @DisplayName("全角转半角")
    void fullWidthToHalfWidth() {
        assertEquals("abc123", GradingEngine.toHalfWidth("ａｂｃ１２３"));
        assertEquals(" ", GradingEngine.toHalfWidth("\u3000"));
    }

    @Test
    @DisplayName("模糊匹配组合：去空格 + 全半角 + 忽略大小写")
    void combinedFuzzyMatch() {
        assertTrue(GradingEngine.matches(" ＬＯＧ 2 Ｘ ", "log2x", true, true, false));
        assertFalse(GradingEngine.matches("log3x", "log2x", true, true, false));
    }

    @Test
    @DisplayName("标准答案缺失时转人工")
    void missingStandardAnswer() {
        GradingEngine.Outcome o = GradingEngine.grade("SINGLE", null, "\"A\"", FULL, Map.of());
        assertTrue(o.needsManual);
    }
}
