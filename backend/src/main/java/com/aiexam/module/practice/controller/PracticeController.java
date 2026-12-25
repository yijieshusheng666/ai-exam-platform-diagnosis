package com.aiexam.module.practice.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.practice.entity.Practice;
import com.aiexam.module.practice.service.PracticeService;
import com.aiexam.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 练习模块接口。
 * 权限依据表 2-2「错题本」行：学生写本人；教师读本班；教研组长读本学科。
 */
@RestController
@RequestMapping("/api/practice")
public class PracticeController {

    private final PracticeService practiceService;

    public PracticeController(PracticeService practiceService) {
        this.practiceService = practiceService;
    }

    public static class GenerateLayeredRequest {
        private Long studentId;
        private Long examId;
        private String layer;
        private Integer count;

        public Long getStudentId() {
            return studentId;
        }

        public void setStudentId(Long studentId) {
            this.studentId = studentId;
        }

        public Long getExamId() {
            return examId;
        }

        public void setExamId(Long examId) {
            this.examId = examId;
        }

        public String getLayer() {
            return layer;
        }

        public void setLayer(String layer) {
            this.layer = layer;
        }

        public Integer getCount() {
            return count;
        }

        public void setCount(Integer count) {
            this.count = count;
        }
    }

    public static class GenerateRetryRequest {
        private Long studentId;
        private Long kpId;
        private Integer count;
        private LocalDateTime from;
        private LocalDateTime to;

        public Long getStudentId() {
            return studentId;
        }

        public void setStudentId(Long studentId) {
            this.studentId = studentId;
        }

        public Long getKpId() {
            return kpId;
        }

        public void setKpId(Long kpId) {
            this.kpId = kpId;
        }

        public Integer getCount() {
            return count;
        }

        public void setCount(Integer count) {
            this.count = count;
        }

        public LocalDateTime getFrom() {
            return from;
        }

        public void setFrom(LocalDateTime from) {
            this.from = from;
        }

        public LocalDateTime getTo() {
            return to;
        }

        public void setTo(LocalDateTime to) {
            this.to = to;
        }
    }

    /** 表 6-2：生成分层练习，权限为教师。 */
    @PostMapping("/generate")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Map<String, Object>> generateLayered(@RequestBody GenerateLayeredRequest req) {
        return ApiResponse.ok(practiceService.generateLayered(req.getStudentId(),
                req.getExamId(), req.getLayer(), req.getCount()));
    }

    /** 分层建议（不落库）。 */
    @GetMapping("/layer-suggestion")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Map<String, Object>> layerSuggestion(@RequestParam Long studentId,
                                                            @RequestParam(required = false) Long examId) {
        return ApiResponse.ok(practiceService.suggestLayer(studentId, examId));
    }

    /** 教师确认分层练习后生效。 */
    @PostMapping("/{id}/confirm")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Practice> confirm(@PathVariable Long id) {
        return ApiResponse.ok(practiceService.confirm(id));
    }

    /** FR-06-02 错题重练：按知识点或时间生成重练卷。 */
    @PostMapping("/retry")
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Map<String, Object>> generateRetry(@RequestBody GenerateRetryRequest req) {
        Long studentId = req.getStudentId();
        if (studentId == null) {
            studentId = com.aiexam.security.UserContext.require().getId();
        }
        return ApiResponse.ok(practiceService.generateRetry(studentId, req.getKpId(),
                req.getCount(), req.getFrom(), req.getTo()));
    }

    @GetMapping
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<List<Practice>> list(@RequestParam(required = false) Long studentId,
                                            @RequestParam(required = false) String practiceType) {
        Long sid = studentId == null
                ? com.aiexam.security.UserContext.require().getId() : studentId;
        return ApiResponse.ok(practiceService.list(sid, practiceType));
    }

    @GetMapping("/{id}")
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        return ApiResponse.ok(practiceService.detail(id));
    }

    /** 练习作答：客观题自动判分。 */
    @PostMapping("/{id}/answers")
    @RequireRole({Role.STUDENT})
    public ApiResponse<Map<String, Object>> submitAnswers(@PathVariable Long id,
                                                          @RequestBody Map<Long, Object> answers) {
        return ApiResponse.ok(practiceService.submitAnswers(id, answers));
    }
}
