package com.aiexam.module.diagnosis.engine;

import com.aiexam.common.enums.Confidence;
import com.aiexam.common.enums.MasteryLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 诊断算法单元测试（可维护性要求：诊断算法属于核心逻辑，需有单元测试覆盖）。
 * 重点验证确定性可复现（AC-12）与薄弱项排序（AC-13）。
 */
class MasteryCalculatorTest {

    private static MasteryCalculator.Observation obs(int difficulty, double fullScore,
                                                     double finalScore, boolean answered) {
        return new MasteryCalculator.Observation(1L, difficulty, 1.0, fullScore, finalScore,
                answered, 30, finalScore >= fullScore ? "NONE" : "WRONG");
    }

    @Test
    @DisplayName("全对得满分掌握度，分级为已掌握")
    void allCorrectGivesFullMastery() {
        List<MasteryCalculator.Observation> list = List.of(
                obs(3, 4, 4, true), obs(3, 4, 4, true), obs(4, 4, 4, true));
        MasteryCalculator.Result r = MasteryCalculator.calculate(list);
        assertEquals(100.0, r.mastery);
        assertEquals(MasteryLevel.MASTERED.name(), r.level);
        assertEquals(3, r.questionCount);
        assertEquals(2, r.difficultyCoverage);
    }

    @Test
    @DisplayName("全错得零掌握度，分级为未掌握")
    void allWrongGivesZeroMastery() {
        List<MasteryCalculator.Observation> list = List.of(
                obs(3, 4, 0, true), obs(3, 4, 0, true), obs(4, 4, 0, true));
        MasteryCalculator.Result r = MasteryCalculator.calculate(list);
        assertEquals(0.0, r.mastery);
        assertEquals(MasteryLevel.NOT_MASTERED.name(), r.level);
    }

    @Test
    @DisplayName("难度加权：同样得分率下，答对难题的掌握度更高")
    void difficultyWeightingMatters() {
        // 容易题(权重0.8)全对 + 难题(权重1.4)全错
        List<MasteryCalculator.Observation> easyHard = List.of(
                obs(1, 4, 4, true), obs(5, 4, 0, true));
        // 难题全对 + 容易题全错
        List<MasteryCalculator.Observation> hardEasy = List.of(
                obs(5, 4, 4, true), obs(1, 4, 0, true));
        double a = MasteryCalculator.calculate(easyHard).mastery;
        double b = MasteryCalculator.calculate(hardEasy).mastery;
        assertTrue(b > a, "答对难题应反映更高的掌握度，实际 a=" + a + " b=" + b);
    }

    @Test
    @DisplayName("知识点权重参与加权")
    void knowledgePointWeightParticipates() {
        MasteryCalculator.Observation low = new MasteryCalculator.Observation(
                1L, 3, 0.5, 4, 4, true, 30, "NONE");
        MasteryCalculator.Observation high = new MasteryCalculator.Observation(
                2L, 3, 2.0, 4, 0, true, 30, "WRONG");
        MasteryCalculator.Result r = MasteryCalculator.calculate(List.of(low, high));
        // 权重高的错题拉低掌握度
        assertTrue(r.mastery < 50.0, "高权重错题应显著拉低掌握度，实际 " + r.mastery);
    }

    @Test
    @DisplayName("未答题目按零分计入掌握度，但不计入有效作答题数")
    void unansweredCountsZeroButNotEffective() {
        List<MasteryCalculator.Observation> list = List.of(
                obs(3, 4, 4, true),
                obs(3, 4, 0, false)); // 未作答
        MasteryCalculator.Result r = MasteryCalculator.calculate(list);
        assertEquals(1, r.questionCount, "有效作答题数只统计已作答");
        assertEquals(50.0, r.mastery);
    }

    @Test
    @DisplayName("置信度：作答少于三道标为低")
    void lowConfidenceWhenFewQuestions() {
        // 仅两道题（少于三道），即使覆盖多档难度也必须标为低置信度
        MasteryCalculator.Result r = MasteryCalculator.calculate(List.of(
                obs(1, 4, 4, true), obs(5, 4, 4, true)));
        assertEquals(2, r.questionCount);
        assertEquals(Confidence.LOW.name(), r.confidence, "少于三道必须标为低置信度");
    }

    @Test
    @DisplayName("置信度：恰好三道且覆盖多档难度标为中")
    void mediumConfidenceAtThreeQuestions() {
        MasteryCalculator.Result r = MasteryCalculator.calculate(List.of(
                obs(1, 4, 4, true), obs(3, 4, 4, true), obs(5, 4, 4, true)));
        assertEquals(3, r.questionCount);
        assertEquals(Confidence.MEDIUM.name(), r.confidence);
    }

    @Test
    @DisplayName("置信度：仅覆盖单一难度标为低")
    void lowConfidenceWhenSingleDifficulty() {
        MasteryCalculator.Result r = MasteryCalculator.calculate(List.of(
                obs(3, 4, 4, true), obs(3, 4, 4, true), obs(3, 4, 4, true),
                obs(3, 4, 4, true), obs(3, 4, 4, true)));
        assertEquals(1, r.difficultyCoverage);
        assertEquals(Confidence.LOW.name(), r.confidence);
    }

    @Test
    @DisplayName("置信度：题量充足且覆盖多档难度标为高")
    void highConfidenceWhenEnoughCoverage() {
        MasteryCalculator.Result r = MasteryCalculator.calculate(List.of(
                obs(1, 4, 4, true), obs(2, 4, 4, true), obs(3, 4, 4, true),
                obs(4, 4, 4, true), obs(5, 4, 4, true), obs(3, 4, 4, true)));
        assertEquals(Confidence.HIGH.name(), r.confidence);
    }

    @Test
    @DisplayName("确定性可复现：同一批数据多次计算结果完全一致（AC-12）")
    void deterministicAndReproducible() {
        List<MasteryCalculator.Observation> list = List.of(
                obs(1, 4, 2, true), obs(3, 4, 4, true), obs(5, 4, 0, true),
                obs(2, 4, 3, true), obs(4, 4, 1, true), obs(3, 4, 4, true));
        MasteryCalculator.Result r1 = MasteryCalculator.calculate(list);
        MasteryCalculator.Result r2 = MasteryCalculator.calculate(list);
        MasteryCalculator.Result r3 = MasteryCalculator.calculate(list);
        assertEquals(r1.mastery, r2.mastery);
        assertEquals(r2.mastery, r3.mastery);
        assertEquals(r1.confidence, r2.confidence);
        assertEquals(r1.confidence, r3.confidence);
        assertEquals(r1.level, r2.level);
        assertEquals(r1.scoreRate, r2.scoreRate);
    }

    @Test
    @DisplayName("错误类型分布统计")
    void errorTypeDistribution() {
        List<MasteryCalculator.Observation> list = new ArrayList<>();
        list.add(obs(3, 4, 4, true));
        list.add(new MasteryCalculator.Observation(2L, 3, 1.0, 4, 0, true, 30, "WRONG"));
        list.add(new MasteryCalculator.Observation(3L, 3, 1.0, 4, 0, true, 30, "WRONG"));
        list.add(new MasteryCalculator.Observation(4L, 3, 1.0, 4, 2, true, 30, "PARTIAL"));
        MasteryCalculator.Result r = MasteryCalculator.calculate(list);
        assertEquals(1, r.errorTypeDist.get("NONE"));
        assertEquals(2, r.errorTypeDist.get("WRONG"));
        assertEquals(1, r.errorTypeDist.get("PARTIAL"));
    }

    @Test
    @DisplayName("平均作答用时统计")
    void averageDuration() {
        List<MasteryCalculator.Observation> list = new ArrayList<>();
        list.add(new MasteryCalculator.Observation(1L, 3, 1.0, 4, 4, true, 20, "NONE"));
        list.add(new MasteryCalculator.Observation(2L, 3, 1.0, 4, 4, true, 40, "NONE"));
        MasteryCalculator.Result r = MasteryCalculator.calculate(list);
        assertEquals(30, r.avgDurationSec);
    }

    @Test
    @DisplayName("空观测返回零掌握度与低置信度")
    void emptyObservations() {
        MasteryCalculator.Result r = MasteryCalculator.calculate(List.of());
        assertEquals(0.0, r.mastery);
        assertEquals(Confidence.LOW.name(), r.confidence);
        assertEquals(MasteryLevel.NOT_MASTERED.name(), r.level);
    }

    @Test
    @DisplayName("薄弱项排序：未掌握排在首位（AC-13）")
    void weakItemsSortedNotMasteredFirst() {
        List<MasteryCalculator.Result> results = new ArrayList<>();
        List<Long> kpIds = new ArrayList<>();

        MasteryCalculator.Result mastered = new MasteryCalculator.Result();
        mastered.mastery = 90; mastered.level = MasteryLevel.MASTERED.name();
        mastered.questionCount = 5;
        results.add(mastered); kpIds.add(1L);

        MasteryCalculator.Result notMastered = new MasteryCalculator.Result();
        notMastered.mastery = 10; notMastered.level = MasteryLevel.NOT_MASTERED.name();
        notMastered.questionCount = 5;
        results.add(notMastered); kpIds.add(2L);

        MasteryCalculator.Result weak = new MasteryCalculator.Result();
        weak.mastery = 50; weak.level = MasteryLevel.WEAK.name();
        weak.questionCount = 5;
        results.add(weak); kpIds.add(3L);

        List<MasteryCalculator.Result> sorted = MasteryCalculator.sortWeakFirst(results, kpIds);
        assertEquals(MasteryLevel.NOT_MASTERED.name(), sorted.get(0).level, "未掌握必须排首位");
        assertEquals(MasteryLevel.WEAK.name(), sorted.get(1).level);
        assertEquals(MasteryLevel.MASTERED.name(), sorted.get(2).level);
    }

    @Test
    @DisplayName("掌握度分级边界：80/60/40")
    void masteryLevelBoundaries() {
        assertEquals(MasteryLevel.MASTERED, MasteryLevel.ofScore(80));
        assertEquals(MasteryLevel.MASTERED, MasteryLevel.ofScore(100));
        assertEquals(MasteryLevel.BASIC, MasteryLevel.ofScore(79.99));
        assertEquals(MasteryLevel.BASIC, MasteryLevel.ofScore(60));
        assertEquals(MasteryLevel.WEAK, MasteryLevel.ofScore(59.99));
        assertEquals(MasteryLevel.WEAK, MasteryLevel.ofScore(40));
        assertEquals(MasteryLevel.NOT_MASTERED, MasteryLevel.ofScore(39.99));
        assertEquals(MasteryLevel.NOT_MASTERED, MasteryLevel.ofScore(0));
    }

    @Test
    @DisplayName("置信度判定规则")
    void confidenceRules() {
        assertEquals(Confidence.LOW, Confidence.judge(2, 5));
        assertEquals(Confidence.LOW, Confidence.judge(5, 1));
        assertEquals(Confidence.MEDIUM, Confidence.judge(3, 2));
        assertEquals(Confidence.MEDIUM, Confidence.judge(5, 2));
        assertEquals(Confidence.HIGH, Confidence.judge(6, 3));
        assertNotEquals(Confidence.HIGH, Confidence.judge(5, 3));
    }
}
