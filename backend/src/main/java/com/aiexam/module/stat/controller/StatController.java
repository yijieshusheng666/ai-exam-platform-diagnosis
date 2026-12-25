package com.aiexam.module.stat.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.exam.entity.Exam;
import com.aiexam.module.stat.service.StatService;
import com.aiexam.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 教务统计与成绩归档接口。
 * 权限依据表 2-2「成绩归档」行：教研组长读、教务写。
 */
@RestController
@RequestMapping("/api/statistics")
public class StatController {

    private final StatService statService;

    public StatController(StatService statService) {
        this.statService = statService;
    }

    /** FR-08-01 按班级、学科、知识点多维统计。 */
    @GetMapping
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<Map<String, Object>> statistics(@RequestParam(required = false) Long examId,
                                                       @RequestParam(required = false) Long classId,
                                                       @RequestParam(required = false) Long subjectId) {
        return ApiResponse.ok(statService.statistics(examId, classId, subjectId));
    }

    /** 成绩归档：成绩锁定、可导出。 */
    @PostMapping("/exams/{id}/archive")
    @RequireRole({Role.ACADEMIC_ADMIN})
    public ApiResponse<Exam> archive(@PathVariable Long id) {
        return ApiResponse.ok(statService.archive(id));
    }

    /** 成绩导出，需二次确认并记录审计日志。 */
    @GetMapping("/exams/{id}/export")
    @RequireRole({Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<List<Map<String, Object>>> export(@PathVariable Long id,
                                                         @RequestParam(defaultValue = "false") boolean confirmed) {
        return ApiResponse.ok(statService.exportScores(id, confirmed));
    }
}
