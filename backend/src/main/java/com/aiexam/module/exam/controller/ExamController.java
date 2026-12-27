package com.aiexam.module.exam.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.exam.dto.CreateExamRequest;
import com.aiexam.module.exam.dto.ExamPaperVO;
import com.aiexam.module.exam.dto.ExamVO;
import com.aiexam.module.exam.service.ExamService;
import com.aiexam.module.exam.service.SessionService;
import com.aiexam.security.RequireRole;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 考试模块接口。
 * 权限依据表 2-2「考试发布」行：教师写、教研组长写、教务写。
 */
@RestController
@RequestMapping("/api/exams")
public class ExamController {

    private final ExamService examService;
    private final SessionService sessionService;

    public ExamController(ExamService examService, SessionService sessionService) {
        this.examService = examService;
        this.sessionService = sessionService;
    }

    @GetMapping
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<List<ExamVO>> list(@RequestParam(required = false) Long classId,
                                          @RequestParam(required = false) String status) {
        return ApiResponse.ok(examService.list(classId, status));
    }

    @GetMapping("/{id}")
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<ExamVO> detail(@PathVariable Long id) {
        examService.requireReadable(id);
        return ApiResponse.ok(examService.getVo(id));
    }

    /** 表 6-2：创建考试计划，权限为教师/教务。 */
    @PostMapping
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<ExamVO> create(@Valid @RequestBody CreateExamRequest req) {
        return ApiResponse.ok(examService.create(req));
    }

    /** 表 6-2：获取作答试卷（含快照），权限为参考学生。 */
    @GetMapping("/{id}/paper")
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<ExamPaperVO> paper(@PathVariable Long id) {
        return ApiResponse.ok(sessionService.getPaperForAnswer(id));
    }

    /** 开始作答：学生在窗口内任一时点开始，从开始计时起算作答时长。 */
    @PostMapping("/{id}/start")
    @RequireRole({Role.STUDENT})
    public ApiResponse<Map<String, Object>> start(@PathVariable Long id) {
        var session = sessionService.startSession(id);
        return ApiResponse.ok(Map.of(
                "sessionId", session.getId(),
                "examId", session.getExamId(),
                "startedAt", session.getStartedAt(),
                "deadlineAt", session.getDeadlineAt(),
                "status", session.getStatus()));
    }
}
