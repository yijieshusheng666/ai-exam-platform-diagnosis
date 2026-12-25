package com.aiexam.module.diagnosis.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.diagnosis.entity.WrongItem;
import com.aiexam.module.diagnosis.service.DiagnosisService;
import com.aiexam.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 诊断模块与错题本接口。
 * 权限依据表 2-2「学情报告」与「错题本」行。
 */
@RestController
@RequestMapping("/api")
public class DiagnosisController {

    private final DiagnosisService diagnosisService;

    public DiagnosisController(DiagnosisService diagnosisService) {
        this.diagnosisService = diagnosisService;
    }

    /** 表 6-2：获取学生诊断报告，权限为本人/教师。 */
    @GetMapping("/diagnosis/student/{id}")
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<Map<String, Object>> studentReport(@PathVariable Long id,
                                                          @RequestParam(required = false) Long examId) {
        return ApiResponse.ok(diagnosisService.studentReport(id, examId));
    }

    /** 表 6-2：获取班级诊断报告，权限为教师及以上。 */
    @GetMapping("/diagnosis/class/{id}")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<Map<String, Object>> classReport(@PathVariable Long id,
                                                        @RequestParam(required = false) Long examId) {
        return ApiResponse.ok(diagnosisService.classReport(id, examId));
    }

    /** 手动触发整场考试的诊断（成绩发布后自动触发，此接口用于复算验证 AC-12）。 */
    @PostMapping("/diagnosis/exams/{examId}/run")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<Map<String, Object>> run(@PathVariable Long examId) {
        int count = diagnosisService.diagnoseExam(examId);
        return ApiResponse.ok(Map.of("examId", examId, "studentCount", count));
    }

    /** 表 6-2：错题列表，权限为学生本人。 */
    @GetMapping("/wrong-items")
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Map<String, Object>> wrongItems(@RequestParam(required = false) Long studentId,
                                                       @RequestParam(required = false) Long kpId,
                                                       @RequestParam(required = false) Boolean mastered,
                                                       @RequestParam(required = false) Long examId) {
        return ApiResponse.ok(diagnosisService.wrongItems(studentId, kpId, mastered, examId));
    }

    @GetMapping("/wrong-items/{id}")
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Map<String, Object>> wrongItemDetail(@PathVariable Long id) {
        return ApiResponse.ok(diagnosisService.wrongItemDetail(id));
    }

    public static class MarkRequest {
        private boolean mastered;

        public boolean isMastered() {
            return mastered;
        }

        public void setMastered(boolean mastered) {
            this.mastered = mastered;
        }
    }

    /** 错题标记已掌握：标记后不再出现在待练列表，但仍保留在错题本中可查。 */
    @PutMapping("/wrong-items/{id}/mastered")
    @RequireRole({Role.STUDENT})
    public ApiResponse<WrongItem> markMastered(@PathVariable Long id,
                                               @RequestBody MarkRequest req) {
        return ApiResponse.ok(diagnosisService.markMastered(id, req.isMastered()));
    }
}
