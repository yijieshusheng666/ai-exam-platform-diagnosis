package com.aiexam.module.grading.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.grading.service.GradingService;
import com.aiexam.module.diagnosis.service.DiagnosisService;
import com.aiexam.module.exam.service.ExamService;
import com.aiexam.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 阅卷模块接口。
 * 权限依据表 2-2「阅卷」行：教师写、教研组长写、教务读。
 */
@RestController
@RequestMapping("/api")
public class GradingController {

    private final GradingService gradingService;
    private final ExamService examService;
    private final DiagnosisService diagnosisService;

    public GradingController(GradingService gradingService,
                             ExamService examService,
                             DiagnosisService diagnosisService) {
        this.gradingService = gradingService;
        this.examService = examService;
        this.diagnosisService = diagnosisService;
    }

    public static class SubmitGradingRequest {
        private BigDecimal finalScore;
        private String comment;
        /** 教师逐条修改后的要点比对结果 */
        private List<Map<String, Object>> pointAdjustments;

        public BigDecimal getFinalScore() {
            return finalScore;
        }

        public void setFinalScore(BigDecimal finalScore) {
            this.finalScore = finalScore;
        }

        public String getComment() {
            return comment;
        }

        public void setComment(String comment) {
            this.comment = comment;
        }

        public List<Map<String, Object>> getPointAdjustments() {
            return pointAdjustments;
        }

        public void setPointAdjustments(List<Map<String, Object>> pointAdjustments) {
            this.pointAdjustments = pointAdjustments;
        }
    }

    /** 表 6-2：获取待阅卷列表，权限为教师。支持按题与按人两种模式。 */
    @GetMapping("/exams/{id}/grading-queue")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<Map<String, Object>> queue(@PathVariable Long id,
                                                  @RequestParam(required = false) String mode,
                                                  @RequestParam(required = false) Long questionId,
                                                  @RequestParam(required = false) Long studentId) {
        return ApiResponse.ok(gradingService.gradingQueue(id, mode, questionId, studentId));
    }

    /** 表 6-2：提交评分，权限为教师。最终分以教师确认为准。 */
    @PutMapping("/gradings/{id}")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Map<String, Object>> submit(@PathVariable Long id,
                                                   @RequestBody SubmitGradingRequest req) {
        return ApiResponse.ok(gradingService.submitGrading(id, req.getFinalScore(),
                req.getComment(), req.getPointAdjustments()));
    }

    /** 预览成绩（教师确认发布前，学生不可见）。 */
    @GetMapping("/exams/{id}/score-preview")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<Map<String, Object>> preview(@PathVariable Long id) {
        return ApiResponse.ok(gradingService.scorePreview(id));
    }

    /**
     * 成绩确认发布。发布后学生可见，并异步触发诊断。
     * 全部题目评分完成后才允许发布。
     */
    @PostMapping("/exams/{id}/publish-scores")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<Map<String, Object>> publishScores(@PathVariable Long id) {
        examService.assertManageAll(id);
        long pending = gradingService.pendingCount(id);
        if (pending > 0) {
            return ApiResponse.fail(409, "仍有 " + pending + " 道题未完成评分，不能发布成绩");
        }
        examService.publishScores(id);
        diagnosisService.diagnoseExamAsync(id);
        return ApiResponse.ok(Map.of("examId", id, "scorePublished", true,
                "note", "成绩已发布，诊断已异步启动"));
    }

    /** 异常流程：阅卷中发现题干或答案有误，该题全员计分或作废。 */
    @PostMapping("/exams/{id}/questions/{questionId}/handle-error")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Void> handleQuestionError(@PathVariable Long id,
                                                 @PathVariable Long questionId,
                                                 @RequestParam String action,
                                                 @RequestParam(required = false) BigDecimal score) {
        gradingService.scoreQuestionForAll(id, questionId, action, score);
        return ApiResponse.ok();
    }
}
