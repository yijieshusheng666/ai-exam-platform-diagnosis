package com.aiexam.module.exam.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.exam.entity.BehaviorLog;
import com.aiexam.module.exam.service.SessionService;
import com.aiexam.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 作答会话接口。
 * 权限依据表 2-2「在线作答」行：仅学生写。
 * 学生只能访问本人作答会话，越权请求一律拒绝并记录（AC-14）。
 */
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    public static class SaveAnswerRequest {
        private Long questionId;
        private Object content;
        private Boolean marked;
        private Integer durationSec;

        public Long getQuestionId() {
            return questionId;
        }

        public void setQuestionId(Long questionId) {
            this.questionId = questionId;
        }

        public Object getContent() {
            return content;
        }

        public void setContent(Object content) {
            this.content = content;
        }

        public Boolean getMarked() {
            return marked;
        }

        public void setMarked(Boolean marked) {
            this.marked = marked;
        }

        public Integer getDurationSec() {
            return durationSec;
        }

        public void setDurationSec(Integer durationSec) {
            this.durationSec = durationSec;
        }
    }

    public static class SubmitRequest {
        /** 客户端暂存的全部答案，用于交卷全量校验 */
        private List<SessionService.AnswerPayload> answers;

        public List<SessionService.AnswerPayload> getAnswers() {
            return answers;
        }

        public void setAnswers(List<SessionService.AnswerPayload> answers) {
            this.answers = answers;
        }
    }

    public static class BehaviorRequest {
        private String type;
        private Map<String, Object> detail;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public Map<String, Object> getDetail() {
            return detail;
        }

        public void setDetail(Map<String, Object> detail) {
            this.detail = detail;
        }
    }

    /** 表 6-2：提交单题答案，权限为参考学生。 */
    @PostMapping("/{id}/answers")
    @RequireRole({Role.STUDENT})
    public ApiResponse<Map<String, Object>> saveAnswer(@PathVariable Long id,
                                                       @RequestBody SaveAnswerRequest req) {
        var answer = sessionService.saveAnswer(id, req.getQuestionId(), req.getContent(),
                req.getMarked(), req.getDurationSec());
        return ApiResponse.ok(Map.of(
                "answerId", answer.getId(),
                "questionId", answer.getQuestionId(),
                "marked", answer.getMarked(),
                "answeredAt", answer.getAnsweredAt() == null ? "" : answer.getAnsweredAt().toString()));
    }

    /** 表 6-2：作答心跳，权限为参考学生。 */
    @PostMapping("/{id}/heartbeat")
    @RequireRole({Role.STUDENT})
    public ApiResponse<Map<String, Object>> heartbeat(@PathVariable Long id) {
        return ApiResponse.ok(sessionService.heartbeat(id));
    }

    /** 表 6-2：交卷，权限为参考学生。接口幂等。 */
    @PostMapping("/{id}/submit")
    @RequireRole({Role.STUDENT})
    public ApiResponse<Map<String, Object>> submit(@PathVariable Long id,
                                                   @RequestBody(required = false) SubmitRequest req) {
        return ApiResponse.ok(sessionService.submit(id,
                req == null ? null : req.getAnswers(), "MANUAL"));
    }

    /** 断线续答：恢复作答进度。 */
    @GetMapping("/{id}/scores")
    @RequireRole({Role.STUDENT})
    public ApiResponse<List<Map<String, Object>>> scores(@PathVariable Long id) {
        return ApiResponse.ok(sessionService.scoreDetails(id));
    }

    @GetMapping("/{id}")
    @RequireRole({Role.STUDENT})
    public ApiResponse<Map<String, Object>> resume(@PathVariable Long id) {
        return ApiResponse.ok(sessionService.resumeState(id));
    }

    /** 防作弊：上报异常行为，仅形成记录供教师参考，不直接判为作弊。 */
    @PostMapping("/{id}/behaviors")
    @RequireRole({Role.STUDENT})
    public ApiResponse<BehaviorLog> behavior(@PathVariable Long id,
                                             @RequestBody BehaviorRequest req) {
        return ApiResponse.ok(sessionService.reportBehavior(id, req.getType(), req.getDetail()));
    }

    /** 异常行为记录仅教师与管理员可见，不向学生展示。 */
    @GetMapping("/{id}/behaviors")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<List<BehaviorLog>> behaviors(@PathVariable Long id) {
        sessionService.requireReadableSession(id);
        return ApiResponse.ok(sessionService.behaviors(id));
    }
}
