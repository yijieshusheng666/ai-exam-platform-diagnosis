package com.aiexam.module.question.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.question.dto.ImportResult;
import com.aiexam.module.question.dto.QuestionSaveRequest;
import com.aiexam.module.question.dto.QuestionVO;
import com.aiexam.module.question.service.QuestionImportService;
import com.aiexam.module.question.service.QuestionService;
import com.aiexam.security.RequireRole;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 题库模块接口。
 * 权限依据表 2-2「题库维护」行：教师写、教研组长写；「题目审核」行：教研组长写。
 */
@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private final QuestionService questionService;
    private final QuestionImportService questionImportService;

    public QuestionController(QuestionService questionService,
                              QuestionImportService questionImportService) {
        this.questionService = questionService;
        this.questionImportService = questionImportService;
    }

    public static class SubmitReviewRequest {
        /** 是否申请免审直接发布（需具备该权限） */
        private boolean directPublish;

        public boolean isDirectPublish() {
            return directPublish;
        }

        public void setDirectPublish(boolean directPublish) {
            this.directPublish = directPublish;
        }
    }

    public static class ReviewRequest {
        private boolean approved;
        private String comment;

        public boolean isApproved() {
            return approved;
        }

        public void setApproved(boolean approved) {
            this.approved = approved;
        }

        public String getComment() {
            return comment;
        }

        public void setComment(String comment) {
            this.comment = comment;
        }
    }

    public static class DisableRequest {
        private String reason;

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }
    }

    @GetMapping
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Page<QuestionVO>> page(
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Integer difficulty,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long kpId,
            @RequestParam(required = false) Long creatorId,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(questionService.page(pageNo, pageSize, type, difficulty,
                status, kpId, creatorId, keyword));
    }

    @GetMapping("/{id}")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<QuestionVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(questionService.getVo(id));
    }

    /** 表 6-2：创建题目，权限为教师。 */
    @PostMapping
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<QuestionVO> create(@Valid @RequestBody QuestionSaveRequest req) {
        return ApiResponse.ok(questionService.create(req));
    }

    /** 表 6-2：修改题目（草稿态），权限为创建者。 */
    @PutMapping("/{id}")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<QuestionVO> update(@PathVariable Long id,
                                          @Valid @RequestBody QuestionSaveRequest req) {
        return ApiResponse.ok(questionService.update(id, req));
    }

    /** 表 6-2：提交审核，权限为创建者。 */
    @PostMapping("/{id}/submit-review")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<QuestionVO> submitReview(@PathVariable Long id,
                                                @RequestBody(required = false) SubmitReviewRequest req) {
        boolean direct = req != null && req.isDirectPublish();
        return ApiResponse.ok(questionService.submitReview(id, direct));
    }

    /** FR-01-05 题目审核：教研组长。 */
    @PostMapping("/{id}/review")
    @RequireRole({Role.RESEARCH_LEADER})
    public ApiResponse<QuestionVO> review(@PathVariable Long id, @RequestBody ReviewRequest req) {
        return ApiResponse.ok(questionService.review(id, req.isApproved(), req.getComment()));
    }

    /** 停用题目（已被试卷引用的题目不允许物理删除，只能停用）。 */
    @PostMapping("/{id}/disable")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<QuestionVO> disable(@PathVariable Long id,
                                           @RequestBody(required = false) DisableRequest req) {
        return ApiResponse.ok(questionService.disable(id, req == null ? null : req.getReason()));
    }

    /** 表 6-2：批量导入题目，权限为教师。AC-03 要求逐行提示错误原因。 */
    @PostMapping("/import")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<ImportResult> importExcel(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(questionImportService.importExcel(file));
    }

    /** 导入模板下载（FR-01-04 按模板批量导入）。 */
    @GetMapping("/import/template")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ResponseEntity<byte[]> template() {
        byte[] bytes = questionImportService.buildTemplate();
        String name = URLEncoder.encode("题目导入模板.xlsx", StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + name)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    /** 按题型统计已发布题目数（题库概览）。 */
    @GetMapping("/stats/by-type")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<Map<String, Long>> statsByType() {
        return ApiResponse.ok(questionService.countByType());
    }
}
