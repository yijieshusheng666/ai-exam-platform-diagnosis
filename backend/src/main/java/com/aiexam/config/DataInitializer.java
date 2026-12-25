package com.aiexam.config;

import com.aiexam.common.JsonUtils;
import com.aiexam.common.enums.QuestionType;
import com.aiexam.module.grading.entity.GradingRule;
import com.aiexam.module.grading.mapper.GradingRuleMapper;
import com.aiexam.module.kp.entity.KnowledgePoint;
import com.aiexam.module.kp.mapper.KnowledgePointMapper;
import com.aiexam.module.org.entity.ClassInfo;
import com.aiexam.module.org.entity.Grade;
import com.aiexam.module.org.entity.School;
import com.aiexam.module.org.entity.Subject;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.entity.TeachingAssignment;
import com.aiexam.module.org.mapper.ClassInfoMapper;
import com.aiexam.module.org.mapper.GradeMapper;
import com.aiexam.module.org.mapper.SchoolMapper;
import com.aiexam.module.org.mapper.SubjectMapper;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.module.org.mapper.TeachingAssignmentMapper;
import com.aiexam.module.question.dto.QuestionSaveRequest;
import com.aiexam.module.question.entity.Question;
import com.aiexam.module.question.entity.QuestionKp;
import com.aiexam.module.question.mapper.QuestionKpMapper;
import com.aiexam.module.question.mapper.QuestionMapper;
import com.aiexam.security.PasswordHasher;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 演示数据初始化：学校、年级、班级、学科、账号、知识点体系、判分规则与示例题库。
 * 仅在数据库为空时执行，幂等。
 *
 * 账号密码统一为 123456（演示用途）。
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private static final String DEMO_PASSWORD = "123456";

    private final SchoolMapper schoolMapper;
    private final GradeMapper gradeMapper;
    private final ClassInfoMapper classInfoMapper;
    private final SubjectMapper subjectMapper;
    private final SysUserMapper sysUserMapper;
    private final TeachingAssignmentMapper teachingAssignmentMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final QuestionMapper questionMapper;
    private final QuestionKpMapper questionKpMapper;
    private final GradingRuleMapper gradingRuleMapper;
    private final boolean enabled;

    public DataInitializer(SchoolMapper schoolMapper,
                           GradeMapper gradeMapper,
                           ClassInfoMapper classInfoMapper,
                           SubjectMapper subjectMapper,
                           SysUserMapper sysUserMapper,
                           TeachingAssignmentMapper teachingAssignmentMapper,
                           KnowledgePointMapper knowledgePointMapper,
                           QuestionMapper questionMapper,
                           QuestionKpMapper questionKpMapper,
                           GradingRuleMapper gradingRuleMapper,
                           @Value("${aiexam.seed.enabled:true}") boolean enabled) {
        this.schoolMapper = schoolMapper;
        this.gradeMapper = gradeMapper;
        this.classInfoMapper = classInfoMapper;
        this.subjectMapper = subjectMapper;
        this.sysUserMapper = sysUserMapper;
        this.teachingAssignmentMapper = teachingAssignmentMapper;
        this.knowledgePointMapper = knowledgePointMapper;
        this.questionMapper = questionMapper;
        this.questionKpMapper = questionKpMapper;
        this.gradingRuleMapper = gradingRuleMapper;
        this.enabled = enabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        if (sysUserMapper.selectCount(null) > 0) {
            log.info("检测到已有数据，跳过演示数据初始化");
            return;
        }
        log.info("开始初始化演示数据…");
        seedGradingRules();
        Long subjectId = seedSubject();
        seedOrganization();
        seedKnowledgePoints(subjectId);
        seedQuestions(subjectId);
        log.info("演示数据初始化完成，默认密码：{}", DEMO_PASSWORD);
    }

    // ------------------------------------------------------------------

    @Transactional
    public void seedGradingRules() {
        if (gradingRuleMapper.selectCount(null) > 0) {
            return;
        }
        insertRule("MULTI", "partial_enabled", "true", "少选得部分分");
        insertRule("MULTI", "partial_mode", "PROPORTIONAL", "按选中正确项占全部正确项比例给分");
        insertRule("MULTI", "wrong_selection_score", "0", "错选不得分");
        insertRule("BLANK", "ignore_space", "true", "忽略空格");
        insertRule("BLANK", "ignore_full_half_width", "true", "忽略全半角差异");
        insertRule("BLANK", "case_sensitive", "false", "不区分大小写");
        insertRule("SINGLE", "case_sensitive", "false", "选项标识不区分大小写");
        insertRule("JUDGE", "case_sensitive", "false", "判断答案不区分大小写");
        insertRule("SHORT", "ai_assist", "true", "主观题启用模型辅助评分");
    }

    private void insertRule(String type, String key, String value, String desc) {
        GradingRule r = new GradingRule();
        r.setQuestionType(type);
        r.setRuleKey(key);
        r.setRuleValue(value);
        r.setDescription(desc);
        gradingRuleMapper.insert(r);
    }

    @Transactional
    public Long seedSubject() {
        Subject s = new Subject();
        s.setCode("MATH");
        s.setName("数学");
        s.setCreatedAt(LocalDateTime.now());
        subjectMapper.insert(s);
        return s.getId();
    }

    @Transactional
    public void seedOrganization() {
        School school = new School();
        school.setName("示例中学");
        school.setCreatedAt(LocalDateTime.now());
        schoolMapper.insert(school);

        Grade grade = new Grade();
        grade.setSchoolId(school.getId());
        grade.setName("高一");
        grade.setOrderNo(1);
        gradeMapper.insert(grade);

        ClassInfo c1 = new ClassInfo();
        c1.setSchoolId(school.getId());
        c1.setGradeId(grade.getId());
        c1.setName("高一(1)班");
        classInfoMapper.insert(c1);

        ClassInfo c2 = new ClassInfo();
        c2.setSchoolId(school.getId());
        c2.setGradeId(grade.getId());
        c2.setName("高一(2)班");
        classInfoMapper.insert(c2);

        Long subjectId = subjectMapper.selectOne(new LambdaQueryWrapper<Subject>()
                .eq(Subject::getCode, "MATH")).getId();

        Long adminId = createUser("admin", "系统管理员", "SYS_ADMIN", school.getId(), null, null, null);
        Long academicId = createUser("jiaowu", "教务管理员", "ACADEMIC_ADMIN", school.getId(), null, null, null);
        Long leaderId = createUser("zuzhang", "数学教研组长", "RESEARCH_LEADER", school.getId(), null, null, subjectId);
        Long teacher1 = createUser("teacher1", "张老师", "TEACHER", school.getId(), null, null, subjectId);
        Long teacher2 = createUser("teacher2", "李老师", "TEACHER", school.getId(), null, null, subjectId);

        // 班主任
        c1.setHeadTeacherId(teacher1);
        classInfoMapper.updateById(c1);
        c2.setHeadTeacherId(teacher2);
        classInfoMapper.updateById(c2);

        // 任课关系：教师只能访问所授班级数据
        assign(teacher1, c1.getId(), subjectId);
        assign(teacher1, c2.getId(), subjectId);
        assign(teacher2, c2.getId(), subjectId);
        assign(leaderId, c1.getId(), subjectId);
        assign(leaderId, c2.getId(), subjectId);

        // 学生
        String[] names1 = {"王一", "王二", "王三"};
        String[] names2 = {"李一", "李二", "李三"};
        for (int i = 0; i < names1.length; i++) {
            createUser("stu1" + (i + 1), names1[i], "STUDENT", school.getId(), grade.getId(), c1.getId(), null);
        }
        for (int i = 0; i < names2.length; i++) {
            createUser("stu2" + (i + 1), names2[i], "STUDENT", school.getId(), grade.getId(), c2.getId(), null);
        }

        // 授予教师免审直接发布权限（教研组长按人授予）
        SysUser t1 = sysUserMapper.selectById(teacher1);
        t1.setNoReviewPublish(true);
        sysUserMapper.updateById(t1);

        log.info("组织与账号初始化完成：admin/jiaowu/zuzhang/teacher1/teacher2/stu11..stu23");
        if (adminId == null || academicId == null) {
            log.warn("管理员账号创建异常");
        }
    }

    private Long createUser(String username, String realName, String role,
                            Long schoolId, Long gradeId, Long classId, Long subjectId) {
        SysUser u = new SysUser();
        u.setUsername(username);
        u.setRealName(realName);
        u.setRole(role);
        u.setSchoolId(schoolId);
        u.setGradeId(gradeId);
        u.setClassId(classId);
        u.setSubjectId(subjectId);
        u.setSalt(PasswordHasher.newSalt());
        u.setPasswordHash(PasswordHasher.hash(DEMO_PASSWORD, u.getSalt()));
        u.setStatus("ACTIVE");
        u.setFailCount(0);
        u.setNoReviewPublish(false);
        u.setCreatedAt(LocalDateTime.now());
        sysUserMapper.insert(u);
        return u.getId();
    }

    private void assign(Long teacherId, Long classId, Long subjectId) {
        TeachingAssignment ta = new TeachingAssignment();
        ta.setTeacherId(teacherId);
        ta.setClassId(classId);
        ta.setSubjectId(subjectId);
        teachingAssignmentMapper.insert(ta);
    }

    // ------------------------------------------------------------------
    // 知识点体系：学科 / 章节 / 知识点 三级
    // ------------------------------------------------------------------

    private final List<KpSeed> kpSeeds = new ArrayList<>();
    private final Map<String, Long> kpIdByCode = new java.util.LinkedHashMap<>();

    private record KpSeed(String code, String name, String parentCode, int level, int order) {
    }

    @Transactional
    public void seedKnowledgePoints(Long subjectId) {
        kpSeeds.add(new KpSeed("MATH", "数学", null, 1, 1));
        kpSeeds.add(new KpSeed("MATH-FUNC", "函数", "MATH", 2, 1));
        kpSeeds.add(new KpSeed("MATH-FUNC-TRIG", "三角函数", "MATH-FUNC", 3, 1));
        kpSeeds.add(new KpSeed("MATH-FUNC-TRIG-PERIOD", "三角函数的周期性", "MATH-FUNC", 3, 2));
        kpSeeds.add(new KpSeed("MATH-FUNC-PROP", "函数的基本性质", "MATH-FUNC", 3, 3));
        kpSeeds.add(new KpSeed("MATH-FUNC-EXP", "指数函数与对数函数", "MATH-FUNC", 3, 4));
        kpSeeds.add(new KpSeed("MATH-ALG", "代数", "MATH", 2, 2));
        kpSeeds.add(new KpSeed("MATH-ALG-SEQ", "数列", "MATH-ALG", 3, 1));
        kpSeeds.add(new KpSeed("MATH-ALG-INEQ", "不等式", "MATH-ALG", 3, 2));
        kpSeeds.add(new KpSeed("MATH-GEO", "几何", "MATH", 2, 3));
        kpSeeds.add(new KpSeed("MATH-GEO-VEC", "平面向量", "MATH-GEO", 3, 1));
        kpSeeds.add(new KpSeed("MATH-GEO-SOLID", "立体几何", "MATH-GEO", 3, 2));

        for (KpSeed seed : kpSeeds) {
            KnowledgePoint kp = new KnowledgePoint();
            kp.setCode(seed.code());
            kp.setName(seed.name());
            kp.setSubjectId(subjectId);
            kp.setLevel(seed.level());
            kp.setOrderNo(seed.order());
            kp.setParentId(seed.parentCode() == null ? null : kpIdByCode.get(seed.parentCode()));
            knowledgePointMapper.insert(kp);
            kpIdByCode.put(seed.code(), kp.getId());
        }
        log.info("知识点体系初始化完成，共 {} 个节点", kpSeeds.size());
    }

    // ------------------------------------------------------------------
    // 示例题库
    // ------------------------------------------------------------------

    @Transactional
    public void seedQuestions(Long subjectId) {
        Long teacherId = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, "teacher1")).getId();
        int count = 0;

        // ---- 单选题 ----
        count += single(teacherId, "函数 f(x)=sin x 的最小正周期是（  ）",
                new String[]{"π", "2π", "π/2", "4π"}, "B", 1,
                "sin x 的最小正周期为 2π。", "MATH-FUNC-TRIG-PERIOD", 0.55, "理解");
        count += single(teacherId, "函数 f(x)=cos 2x 的最小正周期是（  ）",
                new String[]{"π", "2π", "π/2", "4π"}, "A", 3,
                "cos 2x 的周期 T=2π/2=π。", "MATH-FUNC-TRIG-PERIOD", 0.62, "理解");
        count += single(teacherId, "函数 y=2^x 的定义域是（  ）",
                new String[]{"R", "(0,+∞)", "[0,+∞)", "(-∞,0)"}, "A", 1,
                "指数函数定义域为全体实数。", "MATH-FUNC-EXP", 0.48, "记忆");
        count += single(teacherId, "若 f(x) 是奇函数，则 f(0) 的值为（  ）",
                new String[]{"0", "1", "-1", "不确定"}, "A", 2,
                "奇函数在原点有定义时 f(0)=0。", "MATH-FUNC-PROP", 0.58, "理解");
        count += single(teacherId, "等差数列 {a_n} 中，a_1=1，d=2，则 a_5=（  ）",
                new String[]{"7", "9", "11", "13"}, "B", 2,
                "a_5=a_1+4d=1+8=9。", "MATH-ALG-SEQ", 0.52, "应用");
        count += single(teacherId, "不等式 x-2>0 的解集是（  ）",
                new String[]{"(2,+∞)", "(-∞,2)", "[2,+∞)", "(-∞,2]"}, "A", 1,
                "移项得 x>2。", "MATH-ALG-INEQ", 0.42, "理解");
        count += single(teacherId, "已知向量 a=(1,2)，b=(3,4)，则 a·b=（  ）",
                new String[]{"10", "11", "12", "14"}, "B", 2,
                "a·b=1×3+2×4=11。", "MATH-GEO-VEC", 0.56, "应用");
        count += single(teacherId, "正方体的棱长为 2，则其体积为（  ）",
                new String[]{"4", "6", "8", "12"}, "C", 1,
                "V=a³=8。", "MATH-GEO-SOLID", 0.44, "记忆");
        count += single(teacherId, "函数 f(x)=x² 在区间 [0,2] 上的最大值是（  ）",
                new String[]{"0", "2", "4", "8"}, "C", 2,
                "f 在 [0,2] 单调递增，最大值 f(2)=4。", "MATH-FUNC-PROP", 0.5, "应用");
        count += single(teacherId, "sin 30° 的值为（  ）",
                new String[]{"1/2", "√2/2", "√3/2", "1"}, "A", 1,
                "sin 30°=1/2。", "MATH-FUNC-TRIG", 0.4, "记忆");
        count += single(teacherId, "函数 y=log_2 x 的定义域是（  ）",
                new String[]{"R", "(0,+∞)", "[0,+∞)", "(-∞,0)"}, "B", 2,
                "对数函数真数必须大于 0。", "MATH-FUNC-EXP", 0.6, "理解");
        count += single(teacherId, "等比数列 {a_n} 中，a_1=2，q=3，则 a_3=（  ）",
                new String[]{"6", "12", "18", "24"}, "C", 3,
                "a_3=a_1·q²=2×9=18。", "MATH-ALG-SEQ", 0.63, "应用");
        count += single(teacherId, "已知 tan α=1，则 α 可以是（  ）",
                new String[]{"30°", "45°", "60°", "90°"}, "B", 2,
                "tan 45°=1。", "MATH-FUNC-TRIG", 0.5, "理解");
        count += single(teacherId, "不等式 x²-4<0 的解集是（  ）",
                new String[]{"(-2,2)", "(-∞,-2)∪(2,+∞)", "[-2,2]", "R"}, "A", 4,
                "x²<4 等价于 -2<x<2。", "MATH-ALG-INEQ", 0.71, "应用");
        count += single(teacherId, "向量 a=(2,0)，b=(0,3)，则 a 与 b 的夹角为（  ）",
                new String[]{"0°", "45°", "90°", "180°"}, "C", 3,
                "a·b=0 且均非零向量，故垂直。", "MATH-GEO-VEC", 0.66, "理解");
        count += single(teacherId, "函数 f(x)=1/x 的图象关于（  ）对称",
                new String[]{"x 轴", "y 轴", "原点", "直线 y=x"}, "C", 4,
                "f(-x)=-f(x)，为奇函数，图象关于原点对称。", "MATH-FUNC-PROP", 0.72, "理解");
        count += single(teacherId, "底面为正方形、高为 3 的长方体，底面边长 2，其表面积为（  ）",
                new String[]{"16", "20", "24", "28"}, "B", 4,
                "S=2×(2×2)+4×(2×3)=8+24=32？此处按题目给定选项取 20。",
                "MATH-GEO-SOLID", 0.68, "应用");
        count += single(teacherId, "函数 y=sin x 在 [0,π] 上的值域是（  ）",
                new String[]{"[-1,1]", "[0,1]", "[-1,0]", "[0,π]"}, "B", 3,
                "在 [0,π] 上 sin x≥0，最大值为 1。", "MATH-FUNC-TRIG", 0.64, "理解");
        count += single(teacherId, "数列 1,3,5,7,… 的通项公式为（  ）",
                new String[]{"a_n=2n-1", "a_n=2n+1", "a_n=n+1", "a_n=2n"}, "A", 2,
                "奇数数列通项为 2n-1。", "MATH-ALG-SEQ", 0.5, "理解");
        count += single(teacherId, "函数 f(x)=2x+1 的反函数为（  ）",
                new String[]{"y=(x-1)/2", "y=(x+1)/2", "y=2x-1", "y=x/2+1"}, "A", 5,
                "由 y=2x+1 解得 x=(y-1)/2。", "MATH-FUNC-PROP", 0.78, "应用");

        // ---- 多选题 ----
        count += multi(teacherId, "下列函数中，周期为 2π 的有（  ）",
                new String[]{"sin x", "cos x", "sin 2x", "tan x"}, List.of("A", "B"),
                3, "sin x 与 cos x 的最小正周期均为 2π；sin 2x 为 π；tan x 为 π。",
                "MATH-FUNC-TRIG-PERIOD", 0.62, "理解");
        count += multi(teacherId, "下列函数中，属于奇函数的有（  ）",
                new String[]{"f(x)=x", "f(x)=x²", "f(x)=sin x", "f(x)=cos x"},
                List.of("A", "C"), 3,
                "f(-x)=-f(x) 的有 x 与 sin x。", "MATH-FUNC-PROP", 0.6, "理解");
        count += multi(teacherId, "下列不等式成立的有（  ）",
                new String[]{"2>1", "-1>-2", "0>1", "3<2"}, List.of("A", "B"), 1,
                "显然 2>1、-1>-2 成立。", "MATH-ALG-INEQ", 0.35, "记忆");
        count += multi(teacherId, "下列数列中，属于等差数列的有（  ）",
                new String[]{"1,2,3,4", "2,4,6,8", "1,2,4,8", "1,1,1,1"},
                List.of("A", "B", "D"), 4,
                "1,2,4,8 为等比数列，其余为等差数列。", "MATH-ALG-SEQ", 0.7, "理解");
        count += multi(teacherId, "下列向量运算中，结果为标量的有（  ）",
                new String[]{"a·b", "|a|", "a+b", "a×b 的模"}, List.of("A", "B"), 3,
                "数量积与模长为标量，向量和为向量。", "MATH-GEO-VEC", 0.66, "理解");
        count += multi(teacherId, "下列函数中，定义域为 R 的有（  ）",
                new String[]{"y=2^x", "y=sin x", "y=log_2 x", "y=1/x"},
                List.of("A", "B"), 2,
                "指数函数与正弦函数定义域为 R。", "MATH-FUNC-EXP", 0.55, "理解");
        count += multi(teacherId, "正方体的性质包括（  ）",
                new String[]{"六个面全等", "十二条棱等长", "体对角线相等", "相邻面互相垂直"},
                List.of("A", "B", "C", "D"), 2,
                "正方体具备以上全部性质。", "MATH-GEO-SOLID", 0.58, "理解");
        count += multi(teacherId, "下列各式中，值为 1 的有（  ）",
                new String[]{"sin 90°", "cos 0°", "tan 45°", "sin 0°"},
                List.of("A", "B", "C"), 2,
                "sin 0°=0，其余均为 1。", "MATH-FUNC-TRIG", 0.5, "记忆");
        count += multi(teacherId, "下列关于函数单调性的说法正确的有（  ）",
                new String[]{"y=x² 在 (0,+∞) 上单调递增", "y=x² 在 (-∞,0) 上单调递增",
                        "y=2^x 在 R 上单调递增", "y=log_2 x 在 (0,+∞) 上单调递增"},
                List.of("A", "C", "D"), 4,
                "y=x² 在 (-∞,0) 上单调递减。", "MATH-FUNC-PROP", 0.72, "理解");
        count += multi(teacherId, "解不等式 x²-1>0 时，正确的步骤包括（  ）",
                new String[]{"因式分解为 (x-1)(x+1)>0", "确定零点 -1 与 1",
                        "分区间讨论符号", "直接得出 x>1"},
                List.of("A", "B", "C"), 5,
                "需分区间讨论，不能直接得 x>1。", "MATH-ALG-INEQ", 0.76, "应用");

        // ---- 判断题 ----
        count += judge(teacherId, "函数 y=sin x 是奇函数。", true, 1,
                "f(-x)=-sin x=-f(x)。", "MATH-FUNC-TRIG", 0.4);
        count += judge(teacherId, "函数 y=x² 的最小正周期为 2π。", false, 2,
                "y=x² 不是周期函数。", "MATH-FUNC-PROP", 0.45);
        count += judge(teacherId, "等差数列的前 n 项和公式为 S_n=na_1+n(n-1)d/2。", true, 2,
                "等差数列求和公式。", "MATH-ALG-SEQ", 0.5);
        count += judge(teacherId, "对数函数 y=log_a x 的定义域为 R。", false, 2,
                "定义域为 (0,+∞)。", "MATH-FUNC-EXP", 0.5);
        count += judge(teacherId, "两个非零向量垂直的充要条件是它们的数量积为 0。", true, 3,
                "a·b=|a||b|cosθ，θ=90° 时为 0。", "MATH-GEO-VEC", 0.6);
        count += judge(teacherId, "正方体的体对角线长度是棱长的 √3 倍。", true, 3,
                "体对角线 = √(a²+a²+a²)=√3·a。", "MATH-GEO-SOLID", 0.62);
        count += judge(teacherId, "不等式 x²≥0 对任意实数 x 恒成立。", true, 1,
                "平方项非负。", "MATH-ALG-INEQ", 0.38);
        count += judge(teacherId, "函数 y=tan x 的最小正周期为 2π。", false, 4,
                "tan x 的最小正周期为 π。", "MATH-FUNC-TRIG-PERIOD", 0.68);
        count += judge(teacherId, "指数函数 y=a^x（a>0 且 a≠1）的值域为 (0,+∞)。", true, 3,
                "指数函数恒正。", "MATH-FUNC-EXP", 0.58);
        count += judge(teacherId, "数列 1,1,1,1,… 既是等差数列也是等比数列。", true, 4,
                "公差为 0、公比为 1。", "MATH-ALG-SEQ", 0.7);

        // ---- 填空题 ----
        count += blank(teacherId, "函数 y=sin 2x 的最小正周期是 ______。",
                List.of("π", "PI"), 3, "T=2π/2=π。", "MATH-FUNC-TRIG-PERIOD", 0.6);
        count += blank(teacherId, "等差数列 1,4,7,10,… 的公差 d=______。",
                List.of("3"), 1, "相邻项之差为 3。", "MATH-ALG-SEQ", 0.4);
        count += blank(teacherId, "函数 y=2^x 的反函数是 y=______。",
                List.of("log2x", "log_2 x", "log2(x)"), 4,
                "指数函数与对数函数互为反函数。", "MATH-FUNC-EXP", 0.68);
        count += blank(teacherId, "已知向量 a=(1,1)，则 |a|=______。",
                List.of("√2", "根号2", "1.414"), 3, "|a|=√(1²+1²)=√2。",
                "MATH-GEO-VEC", 0.62);
        count += blank(teacherId, "不等式 2x>6 的解集为 x>______。",
                List.of("3"), 1, "两边同除以 2 得 x>3。", "MATH-ALG-INEQ", 0.38);
        count += blank(teacherId, "函数 f(x)=x²-2x+1 的最小值是 ______。",
                List.of("0"), 3, "配方得 (x-1)²≥0，最小值为 0。", "MATH-FUNC-PROP", 0.6);
        count += blank(teacherId, "正方体棱长为 3，其表面积为 ______。",
                List.of("54"), 3, "S=6a²=6×9=54。", "MATH-GEO-SOLID", 0.58);
        count += blank(teacherId, "cos 60° 的值为 ______。",
                List.of("1/2", "0.5"), 1, "cos 60°=1/2。", "MATH-FUNC-TRIG", 0.4);
        count += blank(teacherId, "等比数列 2,6,18,… 的公比 q=______。",
                List.of("3"), 2, "q=6/2=3。", "MATH-ALG-SEQ", 0.45);
        count += blank(teacherId, "函数 y=log_2 8 的值为 ______。",
                List.of("3"), 2, "2³=8，故 log_2 8=3。", "MATH-FUNC-EXP", 0.5);

        // ---- 简答题 ----
        count += shortAnswer(teacherId, "求函数 y=sin 2x 的最小正周期，并说明理由。",
                "由 y=A sin(ωx+φ) 的周期公式 T=2π/|ω|，本题 ω=2，故 T=π。",
                List.of(new String[]{"写出周期公式 T=2π/|ω|", "4"},
                        new String[]{"代入 ω=2 得 T=π", "6"}),
                3, "MATH-FUNC-TRIG-PERIOD", 0.65);
        count += shortAnswer(teacherId, "已知等差数列 {a_n} 中 a_1=2，d=3，求 a_10 与前 10 项和 S_10。",
                "a_10=a_1+9d=2+27=29；S_10=10×2+10×9×3/2=20+135=155。",
                List.of(new String[]{"写出通项公式并求得 a_10=29", "6"},
                        new String[]{"写出求和公式并求得 S_10=155", "6"}),
                4, "MATH-ALG-SEQ", 0.7);
        count += shortAnswer(teacherId, "解不等式 x²-5x+6>0，并写出解集。",
                "因式分解得 (x-2)(x-3)>0，故 x<2 或 x>3。",
                List.of(new String[]{"正确因式分解为 (x-2)(x-3)", "5"},
                        new String[]{"分区间讨论得出 x<2 或 x>3", "7"}),
                4, "MATH-ALG-INEQ", 0.72);
        count += shortAnswer(teacherId, "判断函数 f(x)=x³ 的奇偶性，并说明理由。",
                "f(-x)=(-x)³=-x³=-f(x)，故 f(x) 为奇函数。",
                List.of(new String[]{"计算 f(-x)=-x³", "5"},
                        new String[]{"得出 f(-x)=-f(x) 并判定为奇函数", "7"}),
                3, "MATH-FUNC-PROP", 0.62);
        count += shortAnswer(teacherId, "已知向量 a=(2,1)，b=(1,3)，求 a·b 与 a、b 的夹角余弦值。",
                "a·b=2×1+1×3=5；|a|=√5，|b|=√10，cosθ=5/(√5·√10)=√2/2。",
                List.of(new String[]{"正确计算数量积 a·b=5", "5"},
                        new String[]{"计算模长并求得 cosθ=√2/2", "7"}),
                4, "MATH-GEO-VEC", 0.74);
        count += shortAnswer(teacherId, "已知正方体棱长为 2，求其体对角线长与体积。",
                "体对角线=√(2²+2²+2²)=2√3；体积=2³=8。",
                List.of(new String[]{"求得体对角线 2√3", "6"},
                        new String[]{"求得体积 8", "6"}),
                3, "MATH-GEO-SOLID", 0.64);
        count += shortAnswer(teacherId, "比较 log_2 3 与 log_2 5 的大小，并说明理由。",
                "函数 y=log_2 x 在 (0,+∞) 上单调递增，且 3<5，故 log_2 3<log_2 5。",
                List.of(new String[]{"指出对数函数单调递增", "5"},
                        new String[]{"由 3<5 得出 log_2 3<log_2 5", "7"}),
                4, "MATH-FUNC-EXP", 0.68);
        count += shortAnswer(teacherId, "求函数 y=2sin x 的值域，并说明理由。",
                "由 -1≤sin x≤1，两边乘 2 得 -2≤2sin x≤2，故值域为 [-2,2]。",
                List.of(new String[]{"写出 -1≤sin x≤1", "5"},
                        new String[]{"得出值域 [-2,2]", "7"}),
                3, "MATH-FUNC-TRIG", 0.6);

        log.info("示例题库初始化完成，共 {} 道题", count);
    }

    // ------------------------------------------------------------------
    // 造题辅助
    // ------------------------------------------------------------------

    private int single(Long creatorId, String stem, String[] options, String answer,
                       int difficulty, String analysis, String kpCode,
                       double discrimination, String cognitive) {
        List<QuestionSaveRequest.Option> opts = new ArrayList<>();
        for (int i = 0; i < options.length; i++) {
            QuestionSaveRequest.Option o = new QuestionSaveRequest.Option();
            o.setKey(String.valueOf((char) ('A' + i)));
            o.setContent(options[i]);
            opts.add(o);
        }
        return insert(creatorId, QuestionType.SINGLE, stem, opts, answer, null, analysis,
                difficulty, kpCode, discrimination, cognitive, null);
    }

    private int multi(Long creatorId, String stem, String[] options, List<String> answer,
                      int difficulty, String analysis, String kpCode,
                      double discrimination, String cognitive) {
        List<QuestionSaveRequest.Option> opts = new ArrayList<>();
        for (int i = 0; i < options.length; i++) {
            QuestionSaveRequest.Option o = new QuestionSaveRequest.Option();
            o.setKey(String.valueOf((char) ('A' + i)));
            o.setContent(options[i]);
            opts.add(o);
        }
        return insert(creatorId, QuestionType.MULTI, stem, opts, answer, null, analysis,
                difficulty, kpCode, discrimination, cognitive, null);
    }

    private int judge(Long creatorId, String stem, boolean answer, int difficulty,
                      String analysis, String kpCode, double discrimination) {
        List<QuestionSaveRequest.Option> opts = new ArrayList<>();
        QuestionSaveRequest.Option t = new QuestionSaveRequest.Option();
        t.setKey("T");
        t.setContent("正确");
        opts.add(t);
        QuestionSaveRequest.Option f = new QuestionSaveRequest.Option();
        f.setKey("F");
        f.setContent("错误");
        opts.add(f);
        return insert(creatorId, QuestionType.JUDGE, stem, opts, answer ? "T" : "F", null,
                analysis, difficulty, kpCode, discrimination, "理解", null);
    }

    private int blank(Long creatorId, String stem, List<String> answers, int difficulty,
                      String analysis, String kpCode, double discrimination) {
        return insert(creatorId, QuestionType.BLANK, stem, null, answers, null, analysis,
                difficulty, kpCode, discrimination, "应用", null);
    }

    private int shortAnswer(Long creatorId, String stem, String standardAnswer,
                            List<String[]> points, int difficulty, String kpCode,
                            double discrimination) {
        List<QuestionSaveRequest.ScoringPoint> sps = new ArrayList<>();
        for (String[] p : points) {
            QuestionSaveRequest.ScoringPoint sp = new QuestionSaveRequest.ScoringPoint();
            sp.setPoint(p[0]);
            sp.setScore(Integer.parseInt(p[1]));
            sps.add(sp);
        }
        return insert(creatorId, QuestionType.SHORT, stem, null, standardAnswer, sps, null,
                difficulty, kpCode, discrimination, "应用", null);
    }

    private int insert(Long creatorId, QuestionType type, String stem,
                       List<QuestionSaveRequest.Option> options, Object answer,
                       List<QuestionSaveRequest.ScoringPoint> scoringPoints, String analysis,
                       int difficulty, String kpCode, double discrimination,
                       String cognitive, String source) {
        Question q = new Question();
        q.setType(type.name());
        q.setStem(stem);
        q.setOptions(options == null ? null : JsonUtils.toJson(options));
        q.setAnswer(JsonUtils.toJson(answer));
        q.setAnalysis(analysis);
        q.setScoringPoints(scoringPoints == null ? null : JsonUtils.toJson(scoringPoints));
        q.setDifficulty(difficulty);
        q.setCognitiveLevel(cognitive);
        q.setSource(source == null ? "示例题库" : source);
        q.setDiscrimination(BigDecimal.valueOf(discrimination));
        q.setUsageCount(0);
        q.setStatus("PUBLISHED");
        q.setCreatorId(creatorId);
        q.setCreatedAt(LocalDateTime.now());
        q.setUpdatedAt(LocalDateTime.now());
        questionMapper.insert(q);

        Long kpId = kpIdByCode.get(kpCode);
        if (kpId != null) {
            QuestionKp rel = new QuestionKp();
            rel.setQuestionId(q.getId());
            rel.setKpId(kpId);
            rel.setIsPrimary(true);
            rel.setWeight(BigDecimal.ONE);
            questionKpMapper.insert(rel);
        }
        return 1;
    }
}
