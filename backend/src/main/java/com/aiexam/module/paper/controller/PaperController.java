package com.aiexam.module.paper.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.paper.dto.GeneratePaperRequest;
import com.aiexam.module.paper.dto.PaperVO;
import com.aiexam.module.paper.entity.Paper;
import com.aiexam.module.paper.service.PaperService;
import com.aiexam.security.RequireRole;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 组卷模块接口。
 * 权限依据表 2-2「自动组卷」行：教师写、教研组长写。
 */
@RestController
@RequestMapping("/api/papers")
public class PaperController {

    private final PaperService paperService;

    public PaperController(PaperService paperService) {
        this.paperService = paperService;
    }

    @GetMapping
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<List<Paper>> list(@RequestParam(required = false) Long subjectId,
                                         @RequestParam(required = false) Long creatorId) {
        return ApiResponse.ok(paperService.list(subjectId, creatorId));
    }

    @GetMapping("/{id}")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<PaperVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(paperService.getVo(id));
    }

    /** 表 6-2：按约束自动组卷，权限为教师。 */
    @PostMapping("/generate")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<Map<String, Object>> generate(@Valid @RequestBody GeneratePaperRequest req) {
        return ApiResponse.ok(paperService.generate(req));
    }

    /** 表 6-2：试卷微调，权限为教师。 */
    @PutMapping("/{id}/questions")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<PaperVO> adjust(@PathVariable Long id,
                                       @Valid @RequestBody GeneratePaperRequest.AdjustRequest req) {
        return ApiResponse.ok(paperService.adjust(id, req));
    }

    /** 发布前完整性检查结果。 */
    @GetMapping("/{id}/integrity")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<PaperVO.IntegrityCheck> integrity(@PathVariable Long id) {
        return ApiResponse.ok(paperService.integrityCheck(id));
    }
}
