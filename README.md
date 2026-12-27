# 基于AI学情诊断与自动组卷的在线考试平台

本项目依据《需求规格说明书-基于AI学情诊断与自动组卷的在线考试平台.docx》实现。验收步骤、修复记录和验证范围见[项目审查与验收](docs/项目审查与验收.md)。

## 目录结构

```
.
├── 需求规格说明书-…docx          需求文档（未改动）
├── backend/                      Spring Boot 3 后端
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/aiexam/
│       │   ├── common/           统一返回体、异常、枚举
│       │   ├── security/         令牌鉴权、数据范围校验
│       │   ├── model/            模型调用统一适配层
│       │   ├── module/           业务模块
│       │   │   ├── kp/           知识点模块
│       │   │   ├── question/     题库模块
│       │   │   ├── paper/        组卷模块（含 solver 求解器）
│       │   │   ├── exam/         考试模块（计划/作答/防作弊/补交/复核）
│       │   │   ├── grading/      阅卷模块（含 engine 判分引擎）
│       │   │   ├── diagnosis/    诊断模块（含 engine 掌握度计算）
│       │   │   ├── practice/     练习模块
│       │   │   ├── stat/         教务统计
│       │   │   └── org/          组织权限与审计
│       │   └── config/           配置、演示数据初始化
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/schema.sql     数据库结构
│       └── test/java/            核心逻辑单元测试
├── frontend/                     Vue 3 + Vite 前端
├── scripts/build.sh              一键构建脚本
├── docs/                         交付文档
│   ├── 接口文档.md
│   └── 数据库设计文档.md
└── README.md
```

## 一、运行环境

| 项目 | 要求 | 说明 |
|---|---|---|
| JDK | 17 及以上 | 编译目标为 Java 17 字节码 |
| Maven | 3.8 及以上 | |
| MySQL | 8.0 | 字符集 utf8mb4 |
| Node.js | 18 及以上 | 仅构建前端时需要 |
| 浏览器 | Chrome 100+ / Edge 100+ | |

未使用 Redis：文档建议用 Redis 承载作答会话与限流，本版将作答会话持久化到 MySQL（见「与文档的差异说明」）。

## 二、启动方式

### 1. 初始化数据库

```bash
mysql -uroot -p<密码> --default-character-set=utf8mb4 < backend/src/main/resources/db/schema.sql
```

脚本会创建 `ai_exam_platform` 库与 29 张表。仅在显式启用 `SEED_ENABLED=true` 且数据库为空时，`DataInitializer` 会写入演示数据
（学校、年级、班级、学科、11 个账号、12 个知识点、58 道示例题、9 条判分规则）。

### 2. 配置数据库连接

通过环境变量覆盖 `application.yml` 中的默认值：

```bash
export DB_HOST=127.0.0.1
export DB_PORT=3306
export DB_NAME=ai_exam_platform
export DB_USER=root
export DB_PASSWORD=你的密码
# 仅本地演示首次初始化时启用，关闭该开关不会删除已创建的演示账号
export SEED_ENABLED=true
```

数据库密码没有内置默认值。未设置 `TOKEN_SECRET` 时，服务启动时随机生成签名密钥，重启后需要重新登录。正式部署请注入独立随机密钥，使用专用数据库账号，关闭演示开关并移除或更换所有演示凭据。空库不开启演示模式时需要自行配置初始管理员。

### 3. 启动后端（同时提供前端页面）

在 Windows PowerShell 中，从项目根目录执行以下命令。请先初始化数据库，并将 JAVA_HOME 指向 JDK 17 或以上版本。

```powershell
$env:DB_PASSWORD = '你的数据库密码'
$env:SEED_ENABLED = 'true'
$env:SERVER_ADDRESS = '127.0.0.1'
./scripts/build.ps1
& "$env:JAVA_HOME/bin/java.exe" -jar backend/target/ai-exam-platform-1.0.0.jar
```

其他环境可以使用已提交的前端静态资源启动后端。

```bash
cd backend
mvn clean verify
java -jar target/ai-exam-platform-1.0.0.jar
```

- 访问入口：`http://localhost:8080/`
- 端口被占用时：`SERVER_PORT=8090 java -jar target/ai-exam-platform-1.0.0.jar`

> 仓库中已包含构建好的前端产物（`backend/src/main/resources/static`），直接启动 jar 即可访问完整界面。

### 4. 前端开发模式（可选）

```bash
cd frontend
npm ci
npm run dev        # http://localhost:5173 ，/api 代理到 8080
```

修改前端后重新构建并复制到后端：

```bash
bash scripts/build.sh
```

### 5. 运行单元测试

```bash
cd backend
mvn test
```

覆盖组卷求解、判分规则、诊断算法三类核心逻辑，JaCoCo 强制要求行覆盖率不低于 70%。

## 三、演示账号

密码统一为 `123456`（演示用途，密码以 PBKDF2 加盐哈希存储）。

| 用户名 | 姓名 | 角色 |
|---|---|---|
| `stu11` ~ `stu13` | 王一/王二/王三 | 学生（高一(1)班） |
| `stu21` ~ `stu23` | 李一/李二/李三 | 学生（高一(2)班） |
| `teacher1` | 张老师 | 教师（高一(1)班班主任，已授予免审直接发布） |
| `teacher2` | 李老师 | 教师（高一(2)班班主任） |
| `zuzhang` | 数学教研组长 | 教研组长 |
| `jiaowu` | 教务管理员 | 教务管理员 |
| `admin` | 系统管理员 | 系统管理员 |

## 四、模型调用配置

模型调用经统一适配层 `ModelGateway` 封装，可切换供应商：

```bash
# 默认：本地启发式实现，离线可运行
MODEL_PROVIDER=local

# 调用 OpenAI 兼容接口的大模型服务
MODEL_PROVIDER=remote MODEL_BASE_URL=https://api.openai.com/v1 MODEL_API_KEY=sk-xxx MODEL_NAME=gpt-4o-mini

# 关闭模型：主观题转纯人工评分，归因段落为空（对应 AC-19 降级）
MODEL_PROVIDER=none
```

## 五、核心流程

主流程状态与文档表 4-1 一致：

```
建题 DRAFT → 审题 PENDING_REVIEW → 组卷 PAPER_READY → 发布 PUBLISHED
  → 作答 IN_PROGRESS → 阅卷 GRADING → 诊断 DIAGNOSED → 归档 ARCHIVED
```

每次状态跃迁都记录时间与操作人（`status_log` 表）。

## 六、与文档的差异说明

以下为实现过程中对文档信息不足或环境限制的处理，依据一并说明。

1. **未使用 Redis。** 文档「技术选型建议」明确「技术栈不作为强制约束」。本机未安装 Redis，
   为保证系统可运行，作答会话与判分状态直接落库，未引入缓存层。文档要求的「作答数据双写策略」
   因此未实现，属于已知缺口。

2. **模型默认使用本地启发式实现。** 文档要求主观题辅助评分与错误归因由大模型完成，但未提供
   模型服务地址与密钥。`MODEL_PROVIDER=local` 用确定性的关键词重合度计算给出要点比对与建议分，
   保证「机器建议 + 人工确认」流程可运行；它是**非大模型**实现，仅用于离线演示。
   配置 `remote` 后切换为真实大模型。模型建议分在任何模式下都不直接作为最终成绩。

3. **数据库名使用 `ai_exam_platform`。** 本机已存在名为 `ai_exam` 的库（含 11 张与本项目无关的
   `t_*` 空表），为避免污染既有数据，改用独立库名。库内表结构与文档表 6-1 完全一致。

4. **知识点配比按分值占比计算。** 文档举例「某章节占比不低于百分之四十」未说明基数，
   结合文档「降低该题型分值占比」的表述，本版按**分值占比**计算。

5. **难度分布为整卷约束。** 文档要求「按题型分组独立进行」，同时给出整卷难度分布。
   本版先按整卷求各难度档目标题数，再分配到各题型，避免某一题型因缺少某难度档而无法成卷。

6. **知识点关联一并快照。** 文档表 6-1 的快照字段未列出知识点关联，但 AC-15 要求题库修改不影响
   已发布考试。为保证诊断结果可复现，`exam_snapshot_question` 增加了 `kp_relations` 字段。

7. **补交申请、成绩复核、练习作答等支撑表**不在文档表 6-1 的「核心表」清单中，
   但分别由 FR-03-04、FR-04-04、FR-06-02 明确要求，故补充建表。文档已说明
   「完整字段在数据库设计文档中给出」。

8. **P2 功能未实现。** FR-02-04 试卷版本与复用、FR-08-02 题目质量分析优先级为 P2，
   文档标注「可延后」，本版未实现。

## 七、已知限制

- 未做并发压测，文档性能指标（AC-16 开考并发、AC-17 作答并发、AC-18 诊断耗时）未实测。
- 单场考试参考人数上限五千人的容量设计未验证。
- 题目图片与作答附件的对象存储未接入（文档列为外部依赖）。
- 短信服务与统一认证未接入，仅保留本地账号通道（文档已允许该降级）。
- 已用 Chrome 无头浏览器验证主要流程和窄屏布局。真实手机、跨浏览器兼容性和远程模型质量仍需专项测试。
