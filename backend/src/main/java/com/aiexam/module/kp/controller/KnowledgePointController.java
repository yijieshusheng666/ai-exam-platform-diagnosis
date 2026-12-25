package com.aiexam.module.kp.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.kp.dto.KpTreeNode;
import com.aiexam.module.kp.entity.KnowledgePoint;
import com.aiexam.module.kp.service.KnowledgePointService;
import com.aiexam.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 知识点模块接口。
 * 权限依据表 2-2「知识点体系」行：教师读、教研组长写、教务读、管理员写。
 */
@RestController
@RequestMapping("/api/knowledge-points")
public class KnowledgePointController {

    private final KnowledgePointService knowledgePointService;

    public KnowledgePointController(KnowledgePointService knowledgePointService) {
        this.knowledgePointService = knowledgePointService;
    }

    /** 表 6-2：获取知识点树，权限为教师及以上。 */
    @GetMapping("/tree")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<List<KpTreeNode>> tree(@RequestParam(required = false) Long subjectId) {
        return ApiResponse.ok(knowledgePointService.tree(subjectId));
    }

    @GetMapping
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<List<KnowledgePoint>> list(@RequestParam(required = false) Long subjectId) {
        return ApiResponse.ok(knowledgePointService.listFlat(subjectId));
    }

    @PostMapping
    @RequireRole({Role.RESEARCH_LEADER, Role.SYS_ADMIN})
    public ApiResponse<KnowledgePoint> create(@RequestBody KnowledgePoint input) {
        return ApiResponse.ok(knowledgePointService.create(input));
    }

    @PutMapping("/{id}")
    @RequireRole({Role.RESEARCH_LEADER, Role.SYS_ADMIN})
    public ApiResponse<KnowledgePoint> update(@PathVariable Long id, @RequestBody KnowledgePoint input) {
        return ApiResponse.ok(knowledgePointService.update(id, input));
    }
}
