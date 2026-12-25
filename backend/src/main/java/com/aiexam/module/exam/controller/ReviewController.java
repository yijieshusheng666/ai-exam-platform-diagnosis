package com.aiexam.module.exam.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.exam.entity.MakeupRequest;
import com.aiexam.module.exam.entity.ScoreReview;
import com.aiexam.module.exam.service.ReviewService;
import com.aiexam.module.exam.service.SessionService;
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

/** 补交申请与成绩复核接口。 */
@RestController
@RequestMapping("/api")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    public static class MakeupApplyRequest {
        private String reason;
        private List<SessionService.AnswerPayload> localAnswers;

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }

        public List<SessionService.AnswerPayload> getLocalAnswers() {
            return localAnswers;
        }

        public void setLocalAnswers(List<SessionService.AnswerPayload> localAnswers) {
            this.localAnswers = localAnswers;
        }
    }

    public static class ReviewHandleRequest {
        private boolean approved;
        private String comment;
        private BigDecimal newScore;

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

        public BigDecimal getNewScore() {
            return newScore;
        }

        public void setNewScore(BigDecimal newScore) {
            this.newScore = newScore;
        }
    }

    public static class ScoreReviewApplyRequest {
        private Long questionId;
        private String reason;

        public Long getQuestionId() {
            return questionId;
        }

        public void setQuestionId(Long questionId) {
            this.questionId = questionId;
        }

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }
    }

    /** FR-03-04 异常补交申请。 */
    @PostMapping("/sessions/{id}/makeup-request")
    @RequireRole({Role.STUDENT})
    public ApiResponse<MakeupRequest> applyMakeup(@PathVariable Long id,
                                                  @RequestBody MakeupApplyRequest req) {
        return ApiResponse.ok(reviewService.applyMakeup(id, req.getReason(), req.getLocalAnswers()));
    }

    @GetMapping("/makeup-requests")
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<List<MakeupRequest>> makeupRequests(@RequestParam(required = false) Long examId,
                                                           @RequestParam(required = false) String status) {
        return ApiResponse.ok(reviewService.makeupRequests(examId, status));
    }

    /** 教师审核补交申请，补录后成绩更新且留痕（AC-21）。 */
    @PutMapping("/makeup-requests/{id}")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<MakeupRequest> reviewMakeup(@PathVariable Long id,
                                                   @RequestBody ReviewHandleRequest req) {
        return ApiResponse.ok(reviewService.reviewMakeup(id, req.isApproved(), req.getComment()));
    }

    /** FR-04-04 学生对成绩提出复核申请。 */
    @PostMapping("/sessions/{id}/score-review")
    @RequireRole({Role.STUDENT})
    public ApiResponse<ScoreReview> applyScoreReview(@PathVariable Long id,
                                                     @RequestBody ScoreReviewApplyRequest req) {
        return ApiResponse.ok(reviewService.applyScoreReview(id, req.getQuestionId(), req.getReason()));
    }

    @GetMapping("/score-reviews")
    @RequireRole({Role.STUDENT, Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN})
    public ApiResponse<List<ScoreReview>> scoreReviews(@RequestParam(required = false) Long examId,
                                                       @RequestParam(required = false) String status) {
        return ApiResponse.ok(reviewService.scoreReviews(examId, status));
    }

    /** 教师处理复核申请并留痕。 */
    @PutMapping("/score-reviews/{id}")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER})
    public ApiResponse<ScoreReview> reviewScore(@PathVariable Long id,
                                                @RequestBody ReviewHandleRequest req) {
        return ApiResponse.ok(reviewService.reviewScore(id, req.isApproved(),
                req.getNewScore(), req.getComment()));
    }
}
