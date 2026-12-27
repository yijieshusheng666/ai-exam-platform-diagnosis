package com.aiexam.module.exam.service;

import com.aiexam.common.BizException;
import com.aiexam.module.diagnosis.service.DiagnosisService;
import com.aiexam.common.JsonUtils;
import com.aiexam.module.exam.entity.Exam;
import com.aiexam.module.exam.entity.ExamSession;
import com.aiexam.module.exam.entity.ExamSnapshotQuestion;
import com.aiexam.module.exam.entity.MakeupRequest;
import com.aiexam.module.exam.entity.ScoreReview;
import com.aiexam.module.exam.mapper.MakeupRequestMapper;
import com.aiexam.module.exam.mapper.ScoreReviewMapper;
import com.aiexam.module.grading.entity.Grading;
import com.aiexam.module.grading.service.GradingService;
import com.aiexam.module.org.service.AuditService;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.DataScopeService;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 补交申请（FR-03-04、AC-21）与成绩复核（FR-04-04）服务。
 */
@Service
public class ReviewService {

    private final MakeupRequestMapper makeupRequestMapper;
    private final ScoreReviewMapper scoreReviewMapper;
    private final SessionService sessionService;
    private final ExamService examService;
    private final GradingService gradingService;
    private final DataScopeService dataScopeService;
    private final DiagnosisService diagnosisService;
    private final AuditService auditService;

    public ReviewService(DiagnosisService diagnosisService, MakeupRequestMapper makeupRequestMapper,
                         ScoreReviewMapper scoreReviewMapper,
                         SessionService sessionService,
                         ExamService examService,
                         GradingService gradingService,
                         DataScopeService dataScopeService,
                         AuditService auditService) {
        this.makeupRequestMapper = makeupRequestMapper;
        this.scoreReviewMapper = scoreReviewMapper;
        this.sessionService = sessionService;
        this.examService = examService;
        this.gradingService = gradingService;
        this.dataScopeService = dataScopeService;
        this.diagnosisService = diagnosisService;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------
    // 补交申请
    // ------------------------------------------------------------------

    /**
     * 断线超过作答时长仍未恢复的，允许在考试结束前提交补交申请，由教师审核。
     * 学生凭本地记录发起补交申请。
     */
    @Transactional
    public MakeupRequest applyMakeup(Long sessionId, String reason, List<SessionService.AnswerPayload> localAnswers) {
        CurrentUser user = UserContext.require();
        ExamSession session = sessionService.lockOwnSession(sessionId);
        Exam exam = examService.lockExam(session.getExamId());

        if (!"AUTO".equals(session.getSubmitType()) || Boolean.TRUE.equals(exam.getScorePublished())) {
            throw BizException.conflict("仅限超时自动交卷且尚未发布成绩的会话申请补交");
        }
        if (localAnswers == null || localAnswers.isEmpty()) throw new BizException("没有需要补交的答案");
        var validIds = examService.snapshotQuestions(exam.getId()).stream().map(ExamSnapshotQuestion::getQuestionId).toList();
        if (localAnswers.stream().anyMatch(a -> a == null || a.getQuestionId() == null || !validIds.contains(a.getQuestionId()))) {
            throw new BizException("补交题目与试卷不符");
        }
        if (!LocalDateTime.now().isBefore(exam.getEndAt())) {
            throw BizException.conflict("考试已结束，无法提交补交申请");
        }
        if (reason == null || reason.isBlank()) {
            throw new BizException("补交原因不能为空");
        }
        long exists = makeupRequestMapper.selectCount(new LambdaQueryWrapper<MakeupRequest>()
                .eq(MakeupRequest::getSessionId, sessionId));
        if (exists > 0) {
            throw BizException.conflict("该会话已提交过补交申请");
        }

        MakeupRequest req = new MakeupRequest();
        req.setSessionId(sessionId);
        req.setExamId(session.getExamId());
        req.setStudentId(user.getId());
        req.setReason(reason);
        req.setLocalAnswers(JsonUtils.toJson(localAnswers));
        req.setStatus("PENDING");
        req.setCreatedAt(LocalDateTime.now());
        makeupRequestMapper.insert(req);

        auditService.record("MAKEUP_APPLY", "MAKEUP_REQUEST", req.getId(),
                Map.of("sessionId", sessionId, "answerCount", localAnswers == null ? 0 : localAnswers.size()));
        return req;
    }

    public List<MakeupRequest> makeupRequests(Long examId, String status) {
        CurrentUser user = UserContext.require();
        LambdaQueryWrapper<MakeupRequest> qw = new LambdaQueryWrapper<>();
        if (user.isStudent()) {
            qw.eq(MakeupRequest::getStudentId, user.getId());
        }
        if (examId != null) {
            qw.eq(MakeupRequest::getExamId, examId);
        }
        if (status != null && !status.isBlank()) {
            qw.eq(MakeupRequest::getStatus, status);
        }
        qw.orderByDesc(MakeupRequest::getId);
        List<MakeupRequest> list = makeupRequestMapper.selectList(qw);
        if (user.isStudent()) {
            return list;
        }
        // 教师只能访问所授班级数据
        List<MakeupRequest> scoped = new ArrayList<>();
        for (MakeupRequest r : list) {
            try {
                dataScopeService.assertStudentReadable(user, r.getStudentId());
                scoped.add(r);
            } catch (BizException ignored) {
                // 越权数据不返回
            }
        }
        return scoped;
    }

    /** 教师审核补交申请；通过后补录答案并重新判分，成绩更新且留痕。 */
    @Transactional
    public MakeupRequest reviewMakeup(Long id, boolean approved, String comment) {
        CurrentUser user = UserContext.require();
        if (!user.isTeacher() && !user.isResearchLeader()) {
            throw BizException.forbidden("仅教师与教研组长可审核补交申请");
        }
        MakeupRequest req = makeupRequestMapper.selectOne(new LambdaQueryWrapper<MakeupRequest>()
                .eq(MakeupRequest::getId, id).last("FOR UPDATE"));
        if (req == null) {
            throw BizException.notFound("补交申请不存在");
        }
        dataScopeService.assertStudentReadable(user, req.getStudentId());
        if (!"PENDING".equals(req.getStatus())) {
            throw BizException.conflict("该申请已处理");
        }

        req.setStatus(approved ? "APPROVED" : "REJECTED");
        req.setReviewerId(user.getId());
        req.setReviewComment(comment);
        req.setReviewedAt(LocalDateTime.now());
        makeupRequestMapper.updateById(req);

        if (approved) {
            ExamSession session = sessionService.requireSession(req.getSessionId());
            List<SessionService.AnswerPayload> local = JsonUtils.toList(req.getLocalAnswers(),
                    SessionService.AnswerPayload.class);
            List<ExamSnapshotQuestion> snapshot = examService.snapshotQuestions(session.getExamId());
            List<Long> regraded = new ArrayList<>();
            for (SessionService.AnswerPayload payload : local) {
                boolean valid = snapshot.stream()
                        .anyMatch(s -> Objects.equals(s.getQuestionId(), payload.getQuestionId()));
                if (valid) {
                    // 补录：调用方已完成数据范围校验，不再校验会话归属
                    sessionService.saveAnswerForMakeup(session.getId(), payload.getQuestionId(),
                            payload.getContent(), payload.getMarked(), payload.getDurationSec());
                    regraded.add(payload.getQuestionId());
                }
            }
            // 补录后重新判分并更新成绩
            gradingService.regradeQuestions(session.getId(), regraded);
            if ("IN_PROGRESS".equals(session.getStatus())) {
                sessionService.submitInternalWithoutOwnerCheck(session, "MAKEUP");
            }
        }

        auditService.record("MAKEUP_REVIEW", "MAKEUP_REQUEST", id,
                Map.of("approved", approved, "comment", comment == null ? "" : comment));
        return req;
    }

    // ------------------------------------------------------------------
    // 成绩复核
    // ------------------------------------------------------------------

    /** 学生对成绩提出复核申请。 */
    @Transactional
    public ScoreReview applyScoreReview(Long sessionId, Long questionId, String reason) {
        CurrentUser user = UserContext.require();
        ExamSession session = sessionService.lockOwnSession(sessionId);
        Exam exam = examService.lockExam(session.getExamId());
        if (!Boolean.TRUE.equals(exam.getScorePublished())) {
            throw BizException.conflict("成绩尚未发布，无法申请复核");
        }
        if (reason == null || reason.isBlank()) {
            throw new BizException("复核原因不能为空");
        }

        if (questionId == null) throw new BizException("请选择需复核的题目");
        if (scoreReviewMapper.selectCount(new LambdaQueryWrapper<ScoreReview>()
                .eq(ScoreReview::getSessionId, sessionId).eq(ScoreReview::getQuestionId, questionId)
                .eq(ScoreReview::getStatus, "PENDING")) > 0) throw BizException.conflict("该题已提交复核");
        Grading g = gradingService.findGrading(sessionId, questionId);
        if (g == null) throw BizException.notFound("该题评分记录不存在");
        BigDecimal oldScore = g.getFinalScore();

        ScoreReview review = new ScoreReview();
        review.setExamId(session.getExamId());
        review.setSessionId(sessionId);
        review.setStudentId(user.getId());
        review.setQuestionId(questionId);
        review.setReason(reason);
        review.setStatus("PENDING");
        review.setOldScore(oldScore);
        review.setCreatedAt(LocalDateTime.now());
        scoreReviewMapper.insert(review);

        auditService.record("SCORE_REVIEW_APPLY", "SCORE_REVIEW", review.getId(),
                Map.of("sessionId", sessionId, "questionId", questionId));
        return review;
    }

    public List<ScoreReview> scoreReviews(Long examId, String status) {
        CurrentUser user = UserContext.require();
        LambdaQueryWrapper<ScoreReview> qw = new LambdaQueryWrapper<>();
        if (user.isStudent()) {
            qw.eq(ScoreReview::getStudentId, user.getId());
        }
        if (examId != null) {
            qw.eq(ScoreReview::getExamId, examId);
        }
        if (status != null && !status.isBlank()) {
            qw.eq(ScoreReview::getStatus, status);
        }
        qw.orderByDesc(ScoreReview::getId);
        List<ScoreReview> list = scoreReviewMapper.selectList(qw);
        if (user.isStudent()) {
            return list;
        }
        List<ScoreReview> scoped = new ArrayList<>();
        for (ScoreReview r : list) {
            try {
                dataScopeService.assertStudentReadable(user, r.getStudentId());
                scoped.add(r);
            } catch (BizException ignored) {
                // 越权数据不返回
            }
        }
        return scoped;
    }

    /** 教师复核并留痕；成绩调整保留原值与新值。 */
    @Transactional
    public ScoreReview reviewScore(Long id, boolean approved, BigDecimal newScore, String comment) {
        CurrentUser user = UserContext.require();
        if (!user.isTeacher() && !user.isResearchLeader()) {
            throw BizException.forbidden("仅教师与教研组长可处理成绩复核");
        }
        ScoreReview review = scoreReviewMapper.selectOne(new LambdaQueryWrapper<ScoreReview>()
                .eq(ScoreReview::getId, id).last("FOR UPDATE"));
        if (review == null) {
            throw BizException.notFound("复核申请不存在");
        }
        dataScopeService.assertStudentReadable(user, review.getStudentId());
        if (!"PENDING".equals(review.getStatus())) {
            throw BizException.conflict("该申请已处理");
        }

        review.setStatus(approved ? "APPROVED" : "REJECTED");
        review.setReviewerId(user.getId());
        review.setReviewComment(comment);
        review.setReviewedAt(LocalDateTime.now());

        if (approved) {
            if (newScore == null) {
                throw new BizException("复核通过必须填写新分数");
            }
            review.setNewScore(newScore);
            if (review.getQuestionId() == null) {
                throw new BizException("请按题复核，避免将整卷分差计入任意题目");
            }
            examService.lockExam(review.getExamId());
            gradingService.adjustScore(review.getSessionId(), review.getQuestionId(), newScore, user.getId());
            diagnosisService.diagnoseStudent(review.getExamId(), review.getStudentId());
            diagnosisService.collectWrongItems(review.getExamId(), sessionService.requireSession(review.getSessionId()));
        }
        scoreReviewMapper.updateById(review);

        auditService.record("SCORE_REVIEW_HANDLE", "SCORE_REVIEW", id,
                Map.of("approved", approved,
                        "oldScore", review.getOldScore() == null ? "" : review.getOldScore().toString(),
                        "newScore", review.getNewScore() == null ? "" : review.getNewScore().toString(),
                        "comment", comment == null ? "" : comment));
        return review;
    }
}
