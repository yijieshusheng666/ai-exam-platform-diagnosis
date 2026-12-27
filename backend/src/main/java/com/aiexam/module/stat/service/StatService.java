package com.aiexam.module.stat.service;

import com.aiexam.common.BizException;
import com.aiexam.common.enums.FlowStatus;
import com.aiexam.module.diagnosis.entity.Diagnosis;
import com.aiexam.module.diagnosis.service.DiagnosisService;
import com.aiexam.module.exam.entity.Exam;
import com.aiexam.module.exam.entity.ExamClass;
import com.aiexam.module.exam.entity.ExamSession;
import com.aiexam.module.exam.mapper.ExamClassMapper;
import com.aiexam.module.exam.mapper.ExamMapper;
import com.aiexam.module.exam.mapper.ExamSessionMapper;
import com.aiexam.module.exam.service.ExamService;
import com.aiexam.module.kp.entity.KnowledgePoint;
import com.aiexam.module.grading.entity.Grading;
import com.aiexam.module.grading.mapper.GradingMapper;
import com.aiexam.module.kp.mapper.KnowledgePointMapper;
import com.aiexam.module.org.entity.ClassInfo;
import com.aiexam.module.org.entity.Subject;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.mapper.ClassInfoMapper;
import com.aiexam.module.org.mapper.SubjectMapper;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.module.org.service.AuditService;
import com.aiexam.module.paper.entity.Paper;
import com.aiexam.module.paper.service.PaperService;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.DataScopeService;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 教务统计服务（FR-08-01：按班级、学科、知识点多维统计）与成绩归档。
 */
@Service
public class StatService {

    private final ExamMapper examMapper;
    private final ExamClassMapper examClassMapper;
    private final ExamSessionMapper examSessionMapper;
    private final ExamService examService;
    private final PaperService paperService;
    private final DiagnosisService diagnosisService;
    private final ClassInfoMapper classInfoMapper;
    private final SubjectMapper subjectMapper;
    private final SysUserMapper sysUserMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final DataScopeService dataScopeService;
    private final GradingMapper gradingMapper;
    private final AuditService auditService;

    public StatService(ExamMapper examMapper,
                       ExamClassMapper examClassMapper,
                       ExamSessionMapper examSessionMapper,
                       ExamService examService,
                       PaperService paperService,
                       DiagnosisService diagnosisService,
                       ClassInfoMapper classInfoMapper,
                       SubjectMapper subjectMapper,
                       SysUserMapper sysUserMapper,
                       KnowledgePointMapper knowledgePointMapper,
                       DataScopeService dataScopeService,
                       GradingMapper gradingMapper,
                       AuditService auditService) {
        this.examMapper = examMapper;
        this.examClassMapper = examClassMapper;
        this.examSessionMapper = examSessionMapper;
        this.examService = examService;
        this.paperService = paperService;
        this.diagnosisService = diagnosisService;
        this.classInfoMapper = classInfoMapper;
        this.subjectMapper = subjectMapper;
        this.sysUserMapper = sysUserMapper;
        this.knowledgePointMapper = knowledgePointMapper;
        this.dataScopeService = dataScopeService;
        this.gradingMapper = gradingMapper;
        this.auditService = auditService;
    }

    /**
     * 按班级、学科、知识点多维统计。
     * 报表查询目标 ≤ 5 秒（学期数据，六个维度）。
     */
    public Map<String, Object> statistics(Long examId, Long classId, Long subjectId) {
        CurrentUser user = UserContext.require();
        if (user.isStudent()) {
            throw BizException.forbidden("学生无权访问教务统计");
        }

        LambdaQueryWrapper<Exam> qw = new LambdaQueryWrapper<>();
        if (examId != null) {
            qw.eq(Exam::getId, examId);
        }
        qw.orderByDesc(Exam::getStartAt);
        List<Exam> exams = examMapper.selectList(qw);
        if (subjectId != null) {
            List<Long> paperIds = paperService.list(subjectId, null).stream()
                    .map(Paper::getId).toList();
            exams = exams.stream().filter(e -> paperIds.contains(e.getPaperId())).toList();
        }
        if (classId != null) {
            dataScopeService.assertClassReadable(user, classId);
            List<Long> examIds = examClassMapper.selectList(new LambdaQueryWrapper<ExamClass>()
                            .eq(ExamClass::getClassId, classId))
                    .stream().map(ExamClass::getExamId).distinct().toList();
            exams = exams.stream().filter(e -> examIds.contains(e.getId())).toList();
        }

        var readable = dataScopeService.readableClassIds(user);
        if (classId != null) readable = java.util.Set.of(classId);
        if (readable.isEmpty()) exams = Collections.emptyList();
        else {
            var allowed = examClassMapper.selectList(new LambdaQueryWrapper<ExamClass>()
                    .in(ExamClass::getClassId, readable)).stream().map(ExamClass::getExamId).collect(Collectors.toSet());
            exams = exams.stream().filter(e -> allowed.contains(e.getId())).toList();
        }
        List<Long> scopedExamIds = exams.stream().map(Exam::getId).toList();
        if (scopedExamIds.isEmpty()) {
            return Map.of("examCount", 0, "sessionCount", 0, "byClass", List.of(), "byExam", List.of(),
                    "bySubject", List.of(), "byKnowledgePoint", List.of(), "scoreBands", Map.of(), "submitTypes", Map.of());
        }

        List<ExamSession> sessions = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .in(ExamSession::getExamId, scopedExamIds));
        var studentClass = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getRole, "STUDENT").in(SysUser::getClassId, readable)).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getClassId));
        sessions = sessions.stream().filter(s -> studentClass.containsKey(s.getStudentId())).toList();
        List<Diagnosis> diagnoses = diagnosisService.allDiagnoses(null).stream()
                .filter(d -> scopedExamIds.contains(d.getExamId()) && studentClass.containsKey(d.getStudentId()))
                .toList();

        Map<Long, String> classNames = classInfoMapper.selectList(null).stream()
                .collect(Collectors.toMap(ClassInfo::getId, ClassInfo::getName));
        Map<Long, String> subjectNames = subjectMapper.selectList(null).stream()
                .collect(Collectors.toMap(Subject::getId, Subject::getName));
        Map<Long, String> kpNames = knowledgePointMapper.selectList(null).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, KnowledgePoint::getName));


        // 维度一：按班级
        Map<Long, List<ExamSession>> byClass = new LinkedHashMap<>();
        for (ExamSession s : sessions) {
            Long cid = studentClass.get(s.getStudentId());
            if (cid == null) {
                continue;
            }
            if (classId != null && !Objects.equals(cid, classId)) {
                continue;
            }
            byClass.computeIfAbsent(cid, k -> new ArrayList<>()).add(s);
        }
        List<Map<String, Object>> classRows = new ArrayList<>();
        for (Map.Entry<Long, List<ExamSession>> e : byClass.entrySet()) {
            classRows.add(row(classNames.get(e.getKey()), e.getKey(), e.getValue()));
        }

        // 维度二：按学科
        Map<Long, List<ExamSession>> bySubject = new LinkedHashMap<>();
        Map<Long, Long> paperSubject = paperService.list(null, null).stream()
                .collect(Collectors.toMap(Paper::getId, Paper::getSubjectId));
        for (ExamSession s : sessions) {
            Exam exam = exams.stream().filter(x -> x.getId().equals(s.getExamId())).findFirst().orElse(null);
            if (exam == null) {
                continue;
            }
            Long sid = paperSubject.get(exam.getPaperId());
            if (sid == null) {
                continue;
            }
            bySubject.computeIfAbsent(sid, k -> new ArrayList<>()).add(s);
        }
        List<Map<String, Object>> subjectRows = new ArrayList<>();
        for (Map.Entry<Long, List<ExamSession>> e : bySubject.entrySet()) {
            subjectRows.add(row(subjectNames.get(e.getKey()), e.getKey(), e.getValue()));
        }

        // 维度三：按知识点
        Map<Long, List<Diagnosis>> byKp = diagnoses.stream()
                .collect(Collectors.groupingBy(Diagnosis::getKpId, LinkedHashMap::new, Collectors.toList()));
        List<Map<String, Object>> kpRows = new ArrayList<>();
        for (Map.Entry<Long, List<Diagnosis>> e : byKp.entrySet()) {
            double avg = e.getValue().stream().mapToDouble(d -> d.getMastery().doubleValue())
                    .average().orElse(0);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("kpId", e.getKey());
            r.put("kpName", kpNames.get(e.getKey()));
            r.put("studentCount", e.getValue().stream().map(Diagnosis::getStudentId).distinct().count());
            r.put("avgMastery", BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP));
            r.put("lowConfidenceCount", e.getValue().stream()
                    .filter(d -> "LOW".equals(d.getConfidence())).count());
            kpRows.add(r);
        }
        kpRows.sort((a, b) -> ((BigDecimal) a.get("avgMastery")).compareTo((BigDecimal) b.get("avgMastery")));

        // 只统计当前数据范围内的待阅记录，不加载答案和评语。
        Map<Long, Long> pendingBySession = sessions.isEmpty() ? Map.of() :
                gradingMapper.selectList(new LambdaQueryWrapper<Grading>()
                        .select(Grading::getSessionId)
                        .in(Grading::getSessionId, sessions.stream().map(ExamSession::getId).toList())
                        .isNull(Grading::getFinalScore))
                        .stream().collect(Collectors.groupingBy(Grading::getSessionId, Collectors.counting()));

        // 维度四：考试整体
        List<Map<String, Object>> examRows = new ArrayList<>();
        for (Exam exam : exams) {
            List<ExamSession> es = sessions.stream()
                    .filter(s -> s.getExamId().equals(exam.getId())).toList();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("examId", exam.getId());
            r.put("title", exam.getTitle());
            r.put("status", exam.getStatus());
            r.put("scorePublished", exam.getScorePublished());
            r.put("sessionCount", es.size());
            r.put("submittedCount", es.stream().filter(s -> !"IN_PROGRESS".equals(s.getStatus())).count());
            r.put("pendingCount", es.stream().mapToLong(s -> pendingBySession.getOrDefault(s.getId(), 0L)).sum());
            r.put("scoreCount", es.stream().filter(s -> s.getTotalScore() != null).count());
            r.put("avgScore", avgScore(es));
            examRows.add(r);
        }

        // 维度五：分数段分布
        Map<String, Integer> scoreBands = new LinkedHashMap<>();
        scoreBands.put("90-100", 0);
        scoreBands.put("80-89", 0);
        scoreBands.put("70-79", 0);
        scoreBands.put("60-69", 0);
        scoreBands.put("0-59", 0);
        var fullScores = exams.stream().collect(Collectors.toMap(Exam::getId,
                e -> examService.snapshotQuestions(e.getId()).stream().mapToInt(q -> q.getScore()).sum()));
        for (ExamSession s : sessions) {
            if (s.getTotalScore() == null || fullScores.get(s.getExamId()) <= 0) {
                continue;
            }
            double v = 100 * s.getTotalScore().doubleValue() / fullScores.get(s.getExamId());
            String band = v >= 90 ? "90-100" : v >= 80 ? "80-89" : v >= 70 ? "70-79"
                    : v >= 60 ? "60-69" : "0-59";
            scoreBands.merge(band, 1, Integer::sum);
        }

        // 维度六：提交方式分布
        Map<String, Integer> submitTypes = new LinkedHashMap<>();
        for (ExamSession s : sessions) {
            String t = s.getSubmitType() == null ? "未交卷" : s.getSubmitType();
            submitTypes.merge(t, 1, Integer::sum);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("examCount", exams.size());
        result.put("sessionCount", sessions.size());
        result.put("byClass", classRows);
        result.put("bySubject", subjectRows);
        result.put("byKnowledgePoint", kpRows);
        result.put("byExam", examRows);
        result.put("scoreBands", scoreBands);
        result.put("submitTypes", submitTypes);
        result.put("studentNameSample", studentClass.size());
        return result;
    }

    private Map<String, Object> row(String name, Long id, List<ExamSession> sessions) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("name", name);
        r.put("sessionCount", sessions.size());
        r.put("submittedCount", sessions.stream()
                .filter(s -> !"IN_PROGRESS".equals(s.getStatus())).count());
        r.put("avgScore", avgScore(sessions));
        r.put("maxScore", sessions.stream().filter(s -> s.getTotalScore() != null)
                .mapToDouble(s -> s.getTotalScore().doubleValue()).max().orElse(0));
        r.put("minScore", sessions.stream().filter(s -> s.getTotalScore() != null)
                .mapToDouble(s -> s.getTotalScore().doubleValue()).min().orElse(0));
        return r;
    }

    private BigDecimal avgScore(List<ExamSession> sessions) {
        double avg = sessions.stream().filter(s -> s.getTotalScore() != null)
                .mapToDouble(s -> s.getTotalScore().doubleValue()).average().orElse(0);
        return BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP);
    }

    // ------------------------------------------------------------------
    // 成绩归档与导出
    // ------------------------------------------------------------------

    /**
     * 成绩归档：成绩锁定、不可修改（表 2-2：教研组长读、教务写）。
     * 考试成绩一经归档不可修改，如需更正须走复核流程并保留原值与新值。
     */
    @Transactional
    public Exam archive(Long examId) {
        CurrentUser user = UserContext.require();
        if (!user.isAcademicAdmin()) {
            auditService.recordDenied("ARCHIVE_DENIED", "EXAM", examId,
                    Map.of("actor", user.getId(), "role", user.getRole().name()), null);
            throw BizException.forbidden("仅教务管理员可归档成绩");
        }
        Exam exam = examService.requireExam(examId);
        if (!Boolean.TRUE.equals(exam.getScorePublished())) {
            throw BizException.conflict("成绩尚未发布，不能归档");
        }
        examService.updateStatus(examId, FlowStatus.ARCHIVED.name(), "成绩归档");
        auditService.record("SCORE_ARCHIVE", "EXAM", examId, Map.of("archived", true));
        return examService.requireExam(examId);
    }

    /**
     * 成绩导出。导出成绩需二次确认并记录审计日志。
     *
     * @param confirmed 是否已完成二次确认
     */
    public List<Map<String, Object>> exportScores(Long examId, boolean confirmed) {
        CurrentUser user = UserContext.require();
        if (!user.isAcademicAdmin() && !user.isResearchLeader()) {
            throw BizException.forbidden("仅教务管理员与教研组长可导出成绩");
        }
        if (!confirmed) {
            throw new BizException("导出成绩需二次确认，请确认后重试");
        }
        Exam exam = examService.requireExam(examId);

        List<ExamSession> sessions = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId));
        Map<Long, String> names = sessions.isEmpty() ? Map.of() : sysUserMapper.selectBatchIds(
                        sessions.stream().map(ExamSession::getStudentId).distinct().toList())
                .stream().collect(Collectors.toMap(SysUser::getId, SysUser::getRealName));

        List<Map<String, Object>> rows = new ArrayList<>();
        for (ExamSession s : sessions) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("studentId", s.getStudentId());
            r.put("studentName", names.get(s.getStudentId()));
            r.put("status", s.getStatus());
            r.put("submitType", s.getSubmitType());
            r.put("submittedAt", s.getSubmittedAt());
            r.put("totalScore", s.getTotalScore());
            rows.add(r);
        }
        auditService.record("SCORE_EXPORT", "EXAM", examId,
                Map.of("rowCount", rows.size(), "examTitle", exam.getTitle()));
        return rows;
    }
}
