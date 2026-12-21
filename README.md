# ExamMind Studio

**面向课程教学与本地实验的题库与考试工作台。** 用遗传算法按目标难度和分类覆盖组卷，完成考试发布、限时作答、自动判分和成绩复盘。按需接入 DeepSeek，生成候选题、解析错题并生成学习周报。

## 组卷、判分与学习反馈

| 流程 | 实现 |
| --- | --- |
| 题库与组卷 | 管理员维护题目、分类和难度，可手动选题，也可从已有题库自动组卷。遗传算法以目标平均难度的偏差和分类缺失作为适应度惩罚，默认使用 20 个个体、迭代 30 代、保留 20% 精英，变异概率为 10%。 |
| 考试与判分 | 管理员发布或结束考试。学生限时作答，服务端核对提交题号、自动判分并保存答卷。管理员可查阅答卷与题目区分度，导出 Excel 成绩表。 |
| 练习与复盘 | 学生可自主练习、筛选错题、标记已掌握题目，并回看历史答卷与最近五次成绩趋势。个人知识图谱以知识点卡片呈现掌握度。 |
| DeepSeek 辅助 | 按考点生成候选题，经管理员确认后导入题库。配置密钥后，还可使用 AI 错题解析、题库知识 Wiki 和学习周报。 |

## 工作台

截图使用虚构题目、演示账号和模拟成绩，复现方法见[截图说明](docs/screenshots/README.md)。

### 题库管理

按分类筛选、维护题目，或从 AI 出题入口生成候选题。

![题目列表、分类筛选和 AI 出题入口](docs/screenshots/question-management.png)

### 考试管理

查看考试状态、答卷与成绩，导出 Excel 成绩表。

![管理员考试管理界面](docs/screenshots/exam-management.png)

### 学生学习面板

进入待参加的考试，查看错题、学习统计和成绩趋势。

![学生考试入口、错题本和成绩趋势](docs/screenshots/student-dashboard.png)

## 系统设计

Vue 3 工作台通过 REST API 调用 Spring Boot。后端通过 JDBC 和 Druid 连接 MySQL，将题目、考试配置、卷面题目顺序和分值、答卷与成绩保存到 9 张业务表。组卷和判分在本地后端执行，配置 DeepSeek 后由服务层发起生成或分析请求。

| 入口 | 内容 |
| --- | --- |
| [后端](exam_web/backend) | Java 17、Spring Boot 2.7.18、JDBC、Druid 和 Apache POI |
| [前端](exam_web/frontend) | Vue 3、TypeScript 和 Vite 5 |
| [系统设计](docs/architecture.md) | API 入口、模块关系、数据表与 AI 调用边界 |
| [课程设计参考](docs/course-design.md) | 课程需求与代码对照、推荐阅读顺序 |

## 本地启动

### 1. 准备环境

安装 JDK 17（`JAVA_HOME` 指向该版本）、Maven 3.8+、Node.js 20+、npm 和 MySQL 8.0。默认 JDBC 配置会创建 `exam_web` 数据库，请使用具备相应建库、建表与读写权限的本地开发账号。

```sh
git clone https://github.com/doudou0308/ExamMind_Studio.git
cd ExamMind_Studio
```

### 2. 配置并启动后端

| 环境变量 | 默认值 | 用途 |
| --- | --- | --- |
| `DB_URL` | 本机 `3306` 端口的 `exam_web` 数据库 | JDBC 连接地址，默认允许自动建库 |
| `DB_USERNAME` | `root` | MySQL 账号 |
| `DB_PASSWORD` | 空 | MySQL 密码 |
| `BOOTSTRAP_ADMIN_PASSWORD` | 空 | 创建首个 `admin` 账号时必填，至少 12 个字符 |
| `SERVER_PORT` | `8081` | 后端监听端口 |
| `DEEPSEEK_API_KEY` | 空 | 可选，启用 AI 功能 |
| `DEEPSEEK_BASE_URL` | `https://api.deepseek.com` | 服务根地址，后端追加 `/v1/chat/completions` |

PowerShell：

```powershell
$env:DB_USERNAME = 'your_database_user'
$env:DB_PASSWORD = Read-Host -MaskInput 'MySQL 密码'
$env:BOOTSTRAP_ADMIN_PASSWORD = Read-Host -MaskInput '首次管理员密码（至少 12 个字符）'
Set-Location exam_web/backend
mvn spring-boot:run
```

macOS / Linux：

```sh
export DB_USERNAME='your_database_user'
export DB_PASSWORD='replace-with-your-database-password'
export BOOTSTRAP_ADMIN_PASSWORD='replace-with-a-unique-admin-password'
cd exam_web/backend
mvn spring-boot:run
```

首次启动会创建业务表，并在数据库中没有 `admin` 时创建管理员。管理员密码以该账号创建时设置的值为准。学生账号和演示成绩由使用者自行准备。[数据库初始化脚本](exam_web/backend/src/main/resources/init.sql)

如需本地配置文件，请在 `exam_web/backend/config/` 创建受 Git 忽略的 `application-local.yml`，通过 `mvn spring-boot:run -Dspring-boot.run.profiles=local` 启用。环境变量由启动后端的终端传入。采用根目录 `.env` 时，需由启动环境显式加载。

### 3. 启动前端并验证考试流程

在新终端中，从仓库根目录执行：

```sh
cd exam_web/frontend
npm ci
npm run dev
```

打开 <http://localhost:3001>，用 `admin` 和初始化时设置的密码登录。创建测试学生和题目，组卷并发布考试。登录测试学生账号，完成首次改密后作答并交卷。交卷后应可查看成绩，管理员可在对应考试下查阅答卷。

Vite 将 `/api` 代理到本机 `8081` 端口。如果后端使用 `8082`，请在启动前端的终端设置相同的 `SERVER_PORT`。PowerShell 使用 `$env:SERVER_PORT = '8082'`，macOS / Linux 使用 `SERVER_PORT=8082 npm run dev`。

题库、组卷、考试和判分只需本地应用与 MySQL。使用 AI 功能时，在启动后端前设置 `DEEPSEEK_API_KEY`，调用用量由所配置的服务计费。

## 构建与验证

```sh
# 仓库根目录：检查 Git 跟踪的文件
python scripts/check_publication.py

# 后端：编译、单元测试与打包
cd exam_web/backend
mvn verify

# 前端：安装锁定依赖并生成 Vite 构建
cd ../frontend
npm ci
npm run build
```

后端产物为 `exam_web/backend/target/exam-web-backend-1.0.0.jar`。前端的 `build` 脚本调用 Vite 打包。

CI 使用临时 MySQL 8 空库验证学生登录、取题、交卷、重复交卷保护、成绩查询及 Excel 导出。要在本机复现，请在临时 MySQL 实例中创建空库 `exam_flow_test`，给 `exam_test` 授予该库权限。在后端目录设置 `RUN_EXAM_FLOW=true`、`EXAM_FLOW_PASSWORD`，以及可选的 `EXAM_FLOW_PORT`（默认 `3306`），再执行 `mvn verify`。测试会用两道各 5 分的虚构题验证判分，成功交卷后应返回 5 / 10，历史查询和数据库均应读出 5 分。每次复现使用新的测试库。

## 数据与部署

公开仓库提供源码、空表结构和合成演示资料。运行产生的业务数据保存在使用者的 MySQL 中。启用 DeepSeek 后，题目和相关作答信息可能发送至已配置的服务，请用合成数据演示，或按实际需要去标识。

项目面向课程学习与本地验证。正式部署前须处理旧密码存储、会话有效期、学生名单访问和跨域配置等问题。[安全与数据说明](SECURITY.md)

## 许可证

[MIT](LICENSE)
