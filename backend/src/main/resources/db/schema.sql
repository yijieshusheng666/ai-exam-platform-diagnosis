-- =====================================================================
-- 基于AI学情诊断与自动组卷的在线考试平台  数据库结构
-- 依据：需求规格说明书 V1.0
--   表 6-1 核心数据表（13 张，全部按文档字段落地）
--   其余表为文档功能需求（FR-01~FR-08）明确要求但未列入表 6-1 的支撑表
-- 字符集：utf8mb4
-- =====================================================================

CREATE DATABASE IF NOT EXISTS `ai_exam_platform`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;

USE `ai_exam_platform`;

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------
-- 0. 支撑表：学科 / 学校 / 年级 / 班级 / 账号（FR-07-01 组织与账号）
-- ---------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `subject` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT,
  `code`       VARCHAR(32)  NOT NULL COMMENT '学科编码',
  `name`       VARCHAR(64)  NOT NULL COMMENT '学科名称',
  `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_subject_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学科表';

CREATE TABLE IF NOT EXISTS `school` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT,
  `name`       VARCHAR(128) NOT NULL COMMENT '学校名称',
  `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学校表';

CREATE TABLE IF NOT EXISTS `grade` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT,
  `school_id`  BIGINT      NOT NULL,
  `name`       VARCHAR(64) NOT NULL COMMENT '年级名称',
  `order_no`   INT         NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_grade_school` (`school_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='年级表';

CREATE TABLE IF NOT EXISTS `class_info` (
  `id`              BIGINT      NOT NULL AUTO_INCREMENT,
  `school_id`       BIGINT      NOT NULL,
  `grade_id`        BIGINT      NOT NULL,
  `name`            VARCHAR(64) NOT NULL COMMENT '班级名称',
  `head_teacher_id` BIGINT      NULL COMMENT '班主任（个人报告推送对象）',
  PRIMARY KEY (`id`),
  KEY `idx_class_grade` (`grade_id`),
  KEY `idx_class_school` (`school_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='班级表';

-- 角色：STUDENT 学生 / TEACHER 教师 / RESEARCH_LEADER 教研组长
--       ACADEMIC_ADMIN 教务管理员 / SYS_ADMIN 系统管理员
CREATE TABLE IF NOT EXISTS `sys_user` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `username`           VARCHAR(64)  NOT NULL,
  `password_hash`      VARCHAR(255) NOT NULL COMMENT 'PBKDF2 加盐哈希',
  `salt`               VARCHAR(64)  NOT NULL,
  `real_name`          VARCHAR(64)  NOT NULL,
  `role`               VARCHAR(32)  NOT NULL,
  `school_id`          BIGINT       NULL,
  `grade_id`           BIGINT       NULL,
  `class_id`           BIGINT       NULL COMMENT '学生所属班级',
  `subject_id`         BIGINT       NULL COMMENT '教师/教研组长任教学科',
  `no_review_publish`  TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '免审直接发布权限（教研组长按人授予）',
  `status`             VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/LOCKED/DISABLED',
  `fail_count`         INT          NOT NULL DEFAULT 0 COMMENT '连续登录失败次数',
  `lock_until`         DATETIME     NULL COMMENT '锁定截止时间（失败5次锁30分钟）',
  `session_token`      VARCHAR(64)  NULL COMMENT '当前有效令牌标识（限制同一账号多端登录）',
  `last_login_at`      DATETIME     NULL,
  `created_at`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_username` (`username`),
  KEY `idx_user_class` (`class_id`),
  KEY `idx_user_role` (`role`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='账号表';

-- 教师任课关系：教师只能访问所授班级数据（安全需求）
CREATE TABLE IF NOT EXISTS `teaching_assignment` (
  `id`         BIGINT   NOT NULL AUTO_INCREMENT,
  `teacher_id` BIGINT   NOT NULL,
  `class_id`   BIGINT   NOT NULL,
  `subject_id` BIGINT   NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_teaching` (`teacher_id`, `class_id`, `subject_id`),
  KEY `idx_teaching_class` (`class_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教师任课表';

-- ---------------------------------------------------------------------
-- 1. knowledge_point 知识点表（表 6-1）
--    层级为 学科(1) / 章节(2) / 知识点(3) 三级，每个节点唯一编码
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `knowledge_point` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT,
  `code`       VARCHAR(64)  NOT NULL COMMENT '唯一编码',
  `name`       VARCHAR(128) NOT NULL,
  `parent_id`  BIGINT       NULL COMMENT '父节点，一级节点为 NULL',
  `subject_id` BIGINT       NOT NULL COMMENT '学科归属',
  `level`      INT          NOT NULL COMMENT '1学科 2章节 3知识点',
  `order_no`   INT          NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kp_code` (`code`),
  KEY `idx_kp_parent` (`parent_id`),
  KEY `idx_kp_subject` (`subject_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识点表';

-- ---------------------------------------------------------------------
-- 2. question 题目表（表 6-1）
--    type: SINGLE 单选 / MULTI 多选 / JUDGE 判断 / BLANK 填空 / SHORT 简答
--    status: DRAFT 草稿 / PENDING_REVIEW 待审 / PUBLISHED 已发布 / DISABLED 已停用
--    difficulty: 1容易 2较易 3中等 4较难 5困难（教师主观判定）
--    measured_difficulty: 实测难度（由作答数据累计，组卷默认使用）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `question` (
  `id`                   BIGINT        NOT NULL AUTO_INCREMENT,
  `type`                 VARCHAR(16)   NOT NULL,
  `stem`                 TEXT          NOT NULL COMMENT '题干',
  `options`              JSON          NULL COMMENT '客观题选项 [{key,content}]',
  `answer`               JSON          NOT NULL COMMENT '标准答案',
  `analysis`             TEXT          NULL COMMENT '解析（学生可见）',
  `scoring_points`       JSON          NULL COMMENT '评分要点（主观题）[{point,score}]',
  `difficulty`           INT           NOT NULL COMMENT '主观难度 1-5',
  `measured_difficulty`  DECIMAL(4,2)  NULL COMMENT '实测难度 0-1，null 表示数据不足',
  `cognitive_level`      VARCHAR(16)   NULL COMMENT '认知层次',
  `source`               VARCHAR(128)  NULL COMMENT '来源',
  `discrimination`       DECIMAL(4,2)  NULL COMMENT '区分度',
  `usage_count`          INT           NOT NULL DEFAULT 0 COMMENT '被考试使用次数',
  `status`               VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
  `creator_id`           BIGINT        NOT NULL,
  `review_comment`       VARCHAR(500)  NULL COMMENT '审核退回意见',
  `reviewer_id`          BIGINT        NULL,
  `reviewed_at`          DATETIME      NULL,
  `grading_rule_override` JSON         NULL COMMENT '单题判分规则覆盖',
  `created_at`           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_question_status` (`status`),
  KEY `idx_question_type` (`type`),
  KEY `idx_question_creator` (`creator_id`),
  KEY `idx_question_difficulty` (`difficulty`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='题目表';

-- ---------------------------------------------------------------------
-- 3. question_kp 题目知识点关联表（表 6-1，多对多）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `question_kp` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT,
  `question_id` BIGINT      NOT NULL,
  `kp_id`       BIGINT      NOT NULL,
  `is_primary`  TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否主知识点',
  `weight`      DECIMAL(4,2) NOT NULL DEFAULT 1.00 COMMENT '该知识点在题目中的权重',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_question_kp` (`question_id`, `kp_id`),
  KEY `idx_qkp_kp` (`kp_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='题目知识点关联表';

-- ---------------------------------------------------------------------
-- 4. paper 试卷表（表 6-1）
--    status: PAPER_READY 成卷定稿
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `paper` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `title`        VARCHAR(200) NOT NULL,
  `subject_id`   BIGINT       NOT NULL,
  `total_score`  INT          NOT NULL,
  `constraints`  JSON         NOT NULL COMMENT '组卷约束（保存时记录，便于复用与追溯）',
  `status`       VARCHAR(20)  NOT NULL DEFAULT 'PAPER_READY',
  `creator_id`   BIGINT       NOT NULL,
  `created_at`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_paper_subject` (`subject_id`),
  KEY `idx_paper_creator` (`creator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='试卷表';

-- ---------------------------------------------------------------------
-- 5. paper_question 试卷题目表（表 6-1）
--    locked: 锁定后再次求解时保持不变（试卷微调）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `paper_question` (
  `id`           BIGINT      NOT NULL AUTO_INCREMENT,
  `paper_id`     BIGINT      NOT NULL,
  `question_id`  BIGINT      NOT NULL,
  `seq`          INT         NOT NULL COMMENT '题序',
  `score`        INT         NOT NULL COMMENT '分值',
  `group_type`   VARCHAR(16) NOT NULL COMMENT '题型分组',
  `locked`       TINYINT(1)  NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_paper_question` (`paper_id`, `question_id`),
  KEY `idx_pq_question` (`question_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='试卷题目表';

-- ---------------------------------------------------------------------
-- 6. exam 考试表（表 6-1）
--    status: PUBLISHED 已发布 / IN_PROGRESS 作答中 / GRADING 阅卷中
--            DIAGNOSED 已诊断 / ARCHIVED 已归档
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `exam` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `paper_id`           BIGINT       NOT NULL,
  `title`              VARCHAR(200) NOT NULL,
  `start_at`           DATETIME     NOT NULL COMMENT '考试窗口开始',
  `end_at`             DATETIME     NOT NULL COMMENT '考试窗口结束',
  `duration`           INT          NOT NULL COMMENT '作答时长（分钟），与窗口分离',
  `allow_early_submit` TINYINT(1)   NOT NULL DEFAULT 1,
  `proctor_enabled`    TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否开启防作弊',
  `status`             VARCHAR(20)  NOT NULL DEFAULT 'PUBLISHED',
  `score_published`    TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '成绩是否已确认发布（发布前学生不可见）',
  `creator_id`         BIGINT       NOT NULL,
  `created_at`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_exam_paper` (`paper_id`),
  KEY `idx_exam_status` (`status`),
  KEY `idx_exam_window` (`start_at`, `end_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试表';

-- ---------------------------------------------------------------------
-- 7. exam_class 考试参考班级表（表 6-1）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `exam_class` (
  `id`       BIGINT NOT NULL AUTO_INCREMENT,
  `exam_id`  BIGINT NOT NULL,
  `class_id` BIGINT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_exam_class` (`exam_id`, `class_id`),
  KEY `idx_ec_class` (`class_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试参考班级表';

-- ---------------------------------------------------------------------
-- 8. 试卷快照（模块协作关系：考试模块在发布时对试卷做快照）
--    快照与标准答案分离存储；作答接口不返回答案字段（安全需求）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `exam_snapshot_question` (
  `id`           BIGINT      NOT NULL AUTO_INCREMENT,
  `exam_id`      BIGINT      NOT NULL,
  `question_id`  BIGINT      NOT NULL,
  `seq`          INT         NOT NULL,
  `score`        INT         NOT NULL,
  `type`         VARCHAR(16) NOT NULL,
  `stem`         TEXT        NOT NULL,
  `options`      JSON        NULL,
  `difficulty`   INT         NOT NULL,
  `kp_relations` JSON        NULL COMMENT '知识点关联快照 [{kpId,isPrimary,weight}]，保证诊断可复现',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_snapshot_q` (`exam_id`, `question_id`),
  KEY `idx_snapshot_exam` (`exam_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='试卷快照-题目内容（不含答案）';

CREATE TABLE IF NOT EXISTS `exam_snapshot_answer` (
  `id`             BIGINT      NOT NULL AUTO_INCREMENT,
  `exam_id`        BIGINT      NOT NULL,
  `question_id`    BIGINT      NOT NULL,
  `answer`         JSON        NOT NULL,
  `scoring_points` JSON        NULL,
  `analysis`       TEXT        NULL,
  `grading_rule_override` JSON NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_snapshot_a` (`exam_id`, `question_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='试卷快照-标准答案（独立存储）';

-- ---------------------------------------------------------------------
-- 9. exam_session 作答会话表（表 6-1）
--    status: IN_PROGRESS 作答中 / SUBMITTED 已交卷 / GRADED 已阅卷
--    submit_type: MANUAL 主动交卷 / AUTO 到时自动交卷 / MAKEUP 补交
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `exam_session` (
  `id`                BIGINT      NOT NULL AUTO_INCREMENT,
  `exam_id`           BIGINT      NOT NULL,
  `student_id`        BIGINT      NOT NULL,
  `started_at`        DATETIME    NOT NULL,
  `deadline_at`       DATETIME    NOT NULL COMMENT 'started_at + duration',
  `submitted_at`      DATETIME    NULL,
  `submit_type`       VARCHAR(20) NULL,
  `status`            VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
  `question_order`    JSON        NULL COMMENT '题目顺序随机化结果',
  `option_order`      JSON        NULL COMMENT '选项顺序随机化结果',
  `last_heartbeat_at` DATETIME    NULL,
  `offline_seconds`   INT         NOT NULL DEFAULT 0 COMMENT '累计断线时长',
  `client_ip`         VARCHAR(64) NULL,
  `total_score`       DECIMAL(6,2) NULL COMMENT '总分（阅卷完成并发布后可见）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_session` (`exam_id`, `student_id`),
  KEY `idx_session_student` (`student_id`),
  KEY `idx_session_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='作答会话表';

-- ---------------------------------------------------------------------
-- 10. answer 作答记录表（表 6-1）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `answer` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT,
  `session_id`  BIGINT      NOT NULL,
  `question_id` BIGINT      NOT NULL,
  `content`     JSON        NULL COMMENT '学生答案',
  `answered_at` DATETIME    NULL,
  `marked`      TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '题目标记',
  `duration_sec` INT        NOT NULL DEFAULT 0 COMMENT '该题作答用时（诊断统计用）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_answer` (`session_id`, `question_id`),
  KEY `idx_answer_question` (`question_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='作答记录表';

-- ---------------------------------------------------------------------
-- 11. grading 评分记录表（表 6-1）
--     ai_status: NOT_APPLICABLE 不适用 / SUCCEEDED 已生成建议
--                FAILED 辅助评分未完成 / SKIPPED 未调用
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `grading` (
  `id`           BIGINT        NOT NULL AUTO_INCREMENT,
  `session_id`   BIGINT        NOT NULL,
  `question_id`  BIGINT        NOT NULL,
  `auto_score`   DECIMAL(6,2)  NULL COMMENT '客观题自动判分结果',
  `ai_score`     DECIMAL(6,2)  NULL COMMENT '模型建议分（仅参考）',
  `ai_detail`    JSON          NULL COMMENT '要点比对表 [{point,hit,suggestScore,reason}]',
  `ai_status`    VARCHAR(24)   NOT NULL DEFAULT 'NOT_APPLICABLE',
  `final_score`  DECIMAL(6,2)  NULL COMMENT '最终分（以教师确认为准）',
  `comment`      VARCHAR(1000) NULL COMMENT '批注',
  `needs_manual` TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '需人工复核',
  `grader_id`    BIGINT        NULL,
  `graded_at`    DATETIME      NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_grading` (`session_id`, `question_id`),
  KEY `idx_grading_session` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='评分记录表';

-- ---------------------------------------------------------------------
-- 12. diagnosis 诊断结果表（表 6-1）
--     confidence: HIGH / MEDIUM / LOW
--     level: MASTERED 已掌握 / BASIC 基本掌握 / WEAK 薄弱 / NOT_MASTERED 未掌握
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `diagnosis` (
  `id`                   BIGINT        NOT NULL AUTO_INCREMENT,
  `exam_id`              BIGINT        NOT NULL,
  `student_id`           BIGINT        NOT NULL,
  `kp_id`                BIGINT        NOT NULL,
  `mastery`              DECIMAL(5,2)  NOT NULL COMMENT '掌握度 0-100',
  `confidence`           VARCHAR(8)    NOT NULL,
  `level`                VARCHAR(16)   NOT NULL,
  `score_rate`           DECIMAL(5,4)  NOT NULL COMMENT '加权得分率',
  `question_count`       INT           NOT NULL COMMENT '有效作答题目数',
  `avg_duration_sec`     INT           NOT NULL DEFAULT 0 COMMENT '平均作答用时',
  `difficulty_coverage`  INT           NOT NULL DEFAULT 0 COMMENT '覆盖难度档数',
  `error_type_dist`      JSON          NULL COMMENT '错误类型分布',
  `created_at`           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_diagnosis` (`exam_id`, `student_id`, `kp_id`),
  KEY `idx_diag_student` (`student_id`),
  KEY `idx_diag_exam` (`exam_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='诊断结果表';

-- ---------------------------------------------------------------------
-- 13. wrong_item 错题表（表 6-1）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `wrong_item` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `student_id`     BIGINT       NOT NULL,
  `question_id`    BIGINT       NOT NULL,
  `exam_id`        BIGINT       NOT NULL,
  `kp_id`          BIGINT       NOT NULL COMMENT '题目主知识点',
  `mastered_flag`  TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '标记已掌握',
  `attribution`    VARCHAR(200) NULL COMMENT '错误归因描述（不超过80字）',
  `created_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wrong` (`student_id`, `question_id`, `exam_id`),
  KEY `idx_wrong_student` (`student_id`),
  KEY `idx_wrong_kp` (`kp_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='错题表';

-- ---------------------------------------------------------------------
-- 14. behavior_log 行为异常表（表 6-1）
--     type: BLUR 切屏 / COPY 复制 / PASTE 粘贴 / CONTEXT_MENU 右键 / MULTI_LOGIN 多端登录
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `behavior_log` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT,
  `session_id`  BIGINT      NOT NULL,
  `type`        VARCHAR(32) NOT NULL,
  `detail`      JSON        NULL COMMENT '次数与时长等明细',
  `occurred_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_behavior_session` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='行为异常表';

-- ---------------------------------------------------------------------
-- 支撑表：审计 / 状态跃迁 / 补交 / 复核 / 练习 / 判分规则
-- ---------------------------------------------------------------------

-- FR-07-02 操作审计：记录题目修改、成绩调整、导出等敏感操作
CREATE TABLE IF NOT EXISTS `audit_log` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT,
  `actor_id`    BIGINT      NULL,
  `actor_role`  VARCHAR(32) NULL,
  `action`      VARCHAR(64) NOT NULL,
  `target_type` VARCHAR(64) NULL,
  `target_id`   VARCHAR(64) NULL,
  `detail`      JSON        NULL,
  `result`      VARCHAR(16) NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/DENIED/FAILED',
  `ip`          VARCHAR(64) NULL,
  `created_at`  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_audit_action` (`action`),
  KEY `idx_audit_actor` (`actor_id`),
  KEY `idx_audit_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作审计表';

-- 主流程状态跃迁记录时间与操作人（第四章）
CREATE TABLE IF NOT EXISTS `status_log` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT,
  `entity_type` VARCHAR(32) NOT NULL COMMENT 'QUESTION/PAPER/EXAM/SESSION',
  `entity_id`   BIGINT      NOT NULL,
  `from_status` VARCHAR(24) NULL,
  `to_status`   VARCHAR(24) NOT NULL,
  `operator_id` BIGINT      NULL,
  `remark`      VARCHAR(500) NULL,
  `created_at`  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_status_entity` (`entity_type`, `entity_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='状态跃迁记录表';

-- FR-03-04 异常补交申请（AC-21）
CREATE TABLE IF NOT EXISTS `makeup_request` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `session_id`     BIGINT       NOT NULL,
  `exam_id`        BIGINT       NOT NULL,
  `student_id`     BIGINT       NOT NULL,
  `reason`         VARCHAR(500) NOT NULL,
  `local_answers`  JSON         NOT NULL COMMENT '客户端本地暂存答案',
  `status`         VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
  `reviewer_id`    BIGINT       NULL,
  `review_comment` VARCHAR(500) NULL,
  `reviewed_at`    DATETIME     NULL,
  `created_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_makeup_session` (`session_id`),
  KEY `idx_makeup_exam` (`exam_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='补交申请表';

-- FR-04-04 成绩复核（AC-11 相关留痕）
CREATE TABLE IF NOT EXISTS `score_review` (
  `id`             BIGINT        NOT NULL AUTO_INCREMENT,
  `exam_id`        BIGINT        NOT NULL,
  `session_id`     BIGINT        NOT NULL,
  `student_id`     BIGINT        NOT NULL,
  `question_id`    BIGINT        NULL COMMENT '为空表示整卷复核',
  `reason`         VARCHAR(500)  NOT NULL,
  `status`         VARCHAR(16)   NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
  `old_score`      DECIMAL(6,2)  NULL COMMENT '原值',
  `new_score`      DECIMAL(6,2)  NULL COMMENT '新值',
  `reviewer_id`    BIGINT        NULL,
  `review_comment` VARCHAR(500)  NULL,
  `reviewed_at`    DATETIME      NULL,
  `created_at`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_review_exam` (`exam_id`),
  KEY `idx_review_student` (`student_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成绩复核申请表';

-- FR-05-04 分层练习推荐 / FR-06-02 错题重练
-- practice_type: LAYERED 分层练习 / RETRY 错题重练
-- layer: CONSOLIDATE 巩固层 / IMPROVE 提升层 / EXTEND 拓展层
-- status: SUGGESTED 系统建议 / CONFIRMED 教师确认
CREATE TABLE IF NOT EXISTS `practice` (
  `id`              BIGINT      NOT NULL AUTO_INCREMENT,
  `student_id`      BIGINT      NOT NULL,
  `exam_id`         BIGINT      NULL COMMENT '来源考试',
  `practice_type`   VARCHAR(16) NOT NULL,
  `layer`           VARCHAR(16) NULL,
  `kp_id`           BIGINT      NULL COMMENT '错题重练的目标知识点',
  `status`          VARCHAR(16) NOT NULL DEFAULT 'SUGGESTED',
  `total_score`     INT         NOT NULL DEFAULT 0,
  `created_by`      BIGINT      NOT NULL,
  `confirmed_by`    BIGINT      NULL,
  `confirmed_at`    DATETIME    NULL,
  `created_at`      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_practice_student` (`student_id`),
  KEY `idx_practice_exam` (`exam_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='练习表';

CREATE TABLE IF NOT EXISTS `practice_question` (
  `id`          BIGINT NOT NULL AUTO_INCREMENT,
  `practice_id` BIGINT NOT NULL,
  `question_id` BIGINT NOT NULL,
  `seq`         INT    NOT NULL,
  `score`       INT    NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_practice_q` (`practice_id`, `question_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='练习题目表';

CREATE TABLE IF NOT EXISTS `practice_answer` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `practice_id` BIGINT       NOT NULL,
  `question_id` BIGINT       NOT NULL,
  `content`     JSON         NULL,
  `score`       DECIMAL(6,2) NULL,
  `answered_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_practice_a` (`practice_id`, `question_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='练习作答表';

-- 可维护性要求：判分规则需可配置，不同题型的给分方式不写死在代码中
CREATE TABLE IF NOT EXISTS `grading_rule` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `question_type` VARCHAR(16) NOT NULL,
  `rule_key`     VARCHAR(64)  NOT NULL,
  `rule_value`   VARCHAR(255) NOT NULL,
  `description`  VARCHAR(255) NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rule` (`question_type`, `rule_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='判分规则配置表';
