# LicenseLens 案例分析书

> 案例类型：课程大作业自拟选题（可扩展开源产品工程）
> 案例定位：以一个"依赖许可证合规审计器"为例，完整走一遍 **需求 → 架构 → 契约 → 测试 → 协作 → 发布** 的设计推演，可直接作为 `docs/DESIGN.docx` 的写作底稿。
> 配套材料：《大作业任务书》《项目选题与参考案例》《项目交付模板与检查清单》。

---

## 1. 案例概述

### 1.1 一句话描述

> 学生开发者在提交课程项目或开源作业前，用一条命令扫描项目的依赖清单，得到一份按风险分级的许可证合规报告，避免无意引入与项目许可证冲突的依赖。

### 1.2 案例背景

课程作业、开源课程项目、毕业设计常常直接复用第三方库。多数学生只关心"能不能用"，不关心"能不能这样用"：

- 项目声明 MIT，却依赖了一个 GPL 库；
- 依赖里混入 AGPL，导致整个作品被要求开源；
- 团队里没人知道依赖的许可证是什么，直到答辩被问到。

商业工具（SCA 平台）通常面向企业、需要联网和账号，课程场景用不上。本案例要做的，是一个**默认离线可复现、可解释、可扩展**的最小工具；v0.3.0 起另提供默认关闭的 `--online` 非权威补充，不承担判定职责。

### 1.3 案例价值

| 维度 | 说明 |
| --- | --- |
| 真实问题 | 许可证冲突是开源协作中的高频问题，不是虚构需求 |
| 可验证 | 输出是文本报告，逐行可断言；审计结论不依赖网络与模型，`--online` 仅作非权威补充 |
| 可扩展 | 新增一个生态（npm / Go / Python）只需新增一个解析器，核心零改动 |
| 范围可控 | 不需要数据库、登录、Web、热加载 |

### 1.4 本案例不解决的问题

只看声明层，不扫描源码或生成 SBOM；许可证判定以本地快照为准，在线查询仅作默认关闭的非权威补充；结论不构成法律意见。完整范围边界见 `docs/LicenseLens分工合作书.md` 5.3。

---

## 2. 目标用户与使用场景

### 2.1 用户画像

| 用户 | 特征 | 关心什么 |
| --- | --- | --- |
| 学生开发者（主） | 有 1—2 个课程项目，会写 pom.xml，不熟悉许可证 | 我这个项目能不能安全提交/开源 |
| 课程助教（次） | 需要快速抽查作业的依赖合规 | 哪些项目存在高风险依赖 |
| 开源新手（次） | 第一次给项目加依赖 | 这个库能不能用 |

### 2.2 用户故事

**故事一（主路径）**

> 作为学生开发者，我在提交课程项目前运行 `licenselens scan --manifest pom.xml`，希望在 1 秒内看到每个依赖的许可证与风险等级，并知道有没有必须处理的高风险项。

**故事二（策略差异）**

> 作为准备开源的学生，我希望用更严格的策略复查一遍：任何弱 copyleft 也要提示，而不是只拦强 copyleft。

**故事三（新生态）**

> 作为同时写前端的学生，我希望同一个工具也能扫 `package-lock.json`，而不是换一个工具、换一套结论。

### 2.3 核心场景完成条件

一条命令执行后，必须同时满足：

1. 终端打印依赖总数、风险分布、阻断项数量；
2. 生成一份 Markdown 报告（或可选 JSON 报告），逐条列出依赖、版本、许可证、风险、判定、理由；
3. 存在被策略阻断的依赖时，退出码为 1；
4. 输入错误时给出可读提示（含路径或行号），不打印堆栈。

---

## 3. 需求分析

### 3.1 功能需求

| 编号 | 需求 | 优先级 | 验收方式 |
| --- | --- | --- | --- |
| FR-1 | 解析 Maven `pom.xml`，提取直接依赖的四元组 | 必须 | 样例工程解析出 4 条 |
| FR-2 | 识别依赖的许可证与风险等级 | 必须 | 报告列与快照一致 |
| FR-3 | 按策略给出允许/警告/阻断判定 | 必须 | 两种策略结果不同 |
| FR-4 | 输出 Markdown 报告文件，可选 JSON 报告 | 必须 | 文件存在且内容逐行比对 |
| FR-5 | 终端摘要与退出码 | 必须 | 5 种退出码（0/1/2/3/4）分别可复现 |
| FR-6 | 未知许可证标记为 UNKNOWN 并汇总 | 必须 | 虚构 artifact 用例 |
| FR-7 | 支持外部解析器插件（目录加载） | 必须 | `distribution` 装配插件后生效，移走后返回 4 |
| FR-8 | 支持多生态扩展（npm / Go / Python） | 必须（扩展） | 扫 `package-lock.json`、`go.mod` 及 Python 五类清单（`requirements.txt` / `pyproject.toml` / `uv.lock` / `environment.yml` / `conda-lock.yml`）成功 |
| FR-9 | 多清单批量扫描 | 可选 | 未实现则写入限制 |

### 3.2 非功能需求

| 编号 | 需求 | 指标 |
| --- | --- | --- |
| NFR-1 | 离线运行 | 默认离线可复现、无网络请求；`--online` 默认关闭，开启后仅作非权威补充且不参与判定与退出码 |
| NFR-2 | 确定性 | 同一输入两次排序一致；报告含生成时间，字节不完全一致 |
| NFR-3 | 性能 | 未实测，不设为验收指标 |
| NFR-4 | 环境 | JDK 21，命令行可运行，不依赖 IDE |
| NFR-5 | 可诊断 | 错误含文件路径；解析错误含行号 |
| NFR-6 | 可扩展 | 新增生态不改核心源码 |

### 3.3 范围边界（写进 README）

见 `docs/LicenseLens分工合作书.md` 5.3 与 `README.md`“用户、场景与范围 / 许可与已知限制”。

---

## 4. 同类工具与本案例的差异

| 类型 | 典型形态 | 本案例的取舍 |
| --- | --- | --- |
| 企业 SCA 平台 | 联网、账号、数据库、Web 报告 | 不做账号/数据库/Web；默认离线 CLI，v0.3.0 起可选非权威在线补充 |
| 构建插件 | 绑定 Maven/Gradle 生命周期 | 独立 CLI，可对任意目录运行 |
| 通用 SPDX 工具 | 追求规范完整 | 只做课程级判断，明确不追求法律准确性 |

**定位差异一句话**：商业工具回答"企业是否合规"，本案例回答"这个课程项目能不能安全提交"。

---

## 5. 总体架构

分层为 CLI → core → spi，插件只依赖 spi；依赖方向 `spi ← core ← cli`、`spi ← npm / Go / Python 插件`。core 内置 Maven 解析器与许可证快照，CLI 负责参数、插件加载与退出码，外部插件通过 SPI 在运行时连接。架构图见 `docs/LicenseLens方向与实施规划.md` 第四节，目录结构见 `README.md`“核心与扩展”与 `docs/LicenseLens分工合作书.md` 2.1。

### 5.1 为什么这样切

| 决策 | 理由 |
| --- | --- |
| 契约单独成模块 | 扩展只依赖它，编译期就阻止越界引用核心 |
| 内置 Maven 解析器放在 core | 它是基础能力，不要求做成插件 |
| 插件 POM 与核心解耦 | 插件仍只依赖 spi、可单独构建；根 reactor 的 `distribution` 统一装配，验证"核心不改" |
| CLI 与 core 分离 | CLI 只做参数与输出，便于对 core 做单元测试 |

---

## 6. 扩展机制设计（本案例的核心考点）

`DependencySource` 是唯一扩展点，接口签名与字段语义见 `docs/CONTRACT.md` 1.1。外部插件在 `META-INF/services/edu.course.licenselens.spi.DependencySource` 声明实现类；CLI 用独立 `URLClassLoader` 加载 `--plugins` 下一级 jar，按 `id()` 字典序取首个 `supports()` 为 `true` 的解析器，内置 Maven 不走 ServiceLoader。加载失败告警跳过。退出码、错误契约与兼容策略见 `docs/CONTRACT.md` 二、三、五节，不在此重复。

## 7. 关键业务流程

### 7.1 主流程

```text
用户 → CLI: licenselens scan --manifest pom.xml --policy campus
CLI  → 解析参数，校验路径
CLI  → 加载插件目录，收集 DependencySource
CLI  → core.scan(file)
core → 选择 supports() 为 true 的解析器
core → parser.parse(file) → List<Dependency>
core → 逐条查 licenses.json → LicenseInfo
core → policy.evaluate(...) → Decision
core → 排序（风险降序，名称升序）→ 渲染报告
core → 返回 ScanResult（含统计与阻断数）
CLI  → 写 report.md，打印摘要，按结果设置退出码
```

### 7.2 失败分支（必须演示其中两条）

```text
分支 A：文件不存在
  CLI 校验路径失败 → 打印 "清单文件不存在: <路径>" → 退出码 2

分支 B：XML 语法错误
  解析器抛 PARSE_ERROR(line=15) → 打印 "第 15 行附近格式错误" → 退出码 3

分支 C：没有可用解析器
  所有 supports() 返回 false → 打印 "未找到可解析该文件的插件，请检查 plugins/ 目录" → 退出码 4

分支 D：插件损坏
  加载 jar 抛异常 → 打印 "WARN: 插件 xxx.jar 无法打开（已跳过）: ..." → 继续扫描 → 退出码由策略判定决定；仅无可用解析器时为 4
```

### 7.3 时序要点

| 步骤 | 关键约束 |
| --- | --- |
| 插件发现 | 必须使用独立类加载器，避免污染应用 classpath |
| 解析 | 解析器只负责"文件 → 依赖列表"，不做许可证判断 |
| 匹配 | 匹配逻辑只在 core，确保不同生态结论一致 |
| 渲染 | 排序稳定，保证同一输入输出排序一致；报告含生成时间，字节不完全一致 |

---

## 8. 数据设计

### 8.1 许可证快照格式（`licenses.json`）

```json
{
  "org.apache.commons:commons-lang3": {
    "spdxId": "Apache-2.0",
    "name": "Apache License 2.0",
    "risk": "PERMISSIVE"
  },
  "com.google.guava:guava": {
    "spdxId": "Apache-2.0",
    "name": "Apache License 2.0",
    "risk": "PERMISSIVE"
  },
  "org.junit.jupiter:junit-jupiter": {
    "spdxId": "EPL-2.0",
    "name": "Eclipse Public License 2.0",
    "risk": "WEAK_COPYLEFT"
  },
  "mysql:mysql-connector-java": {
    "spdxId": "GPL-2.0",
    "name": "GNU General Public License v2.0",
    "risk": "STRONG_COPYLEFT",
    "note": "含 FOSS 例外条款，课程场景按强 copyleft 提示"
  }
}
```

匹配规则：先按 `ecosystem:name` 精确匹配，再回退纯名称；仍未命中才记 `UNKNOWN`，不猜测。

### 8.2 策略定义

| 策略 ID | PERMISSIVE | WEAK_COPYLEFT | STRONG_COPYLEFT | UNKNOWN |
| --- | --- | --- | --- | --- |
| `campus` | 允许 | 允许（提示） | 阻断 | 警告 |
| `permissive-only` | 允许 | 阻断 | 阻断 | 阻断 |

### 8.3 报告格式（`report.md`）

```markdown
# 许可证合规报告

- 清单：samples/demo-maven/pom.xml
- 策略：campus
- 依赖数：4
- 阻断：1

| 依赖 | 版本 | 许可证 | 风险 | 判定 | 理由 |
| --- | --- | --- | --- | --- | --- |
| mysql:mysql-connector-java | 8.0.33 | GPL-2.0 | 强 copyleft | 阻断 | 与 MIT 项目不兼容 |
| org.junit.jupiter:junit-jupiter | 5.10.2 | EPL-2.0 | 弱 copyleft | 允许 | 测试范围可接受 |
| com.google.guava:guava | 33.0.0-jre | Apache-2.0 | 宽松 | 允许 | 无附加义务 |
| org.apache.commons:commons-lang3 | 3.14.0 | Apache-2.0 | 宽松 | 允许 | 无附加义务 |
```

### 8.4 配置项

| 参数 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- |
| `--manifest` | 是 | 无 | 清单文件路径 |
| `--policy` | 否 | `campus` | 策略 ID |
| `--plugins` | 否 | `./plugins` | 插件目录 |
| `--catalog` | 否 | 内置快照 | 外置许可证快照；缺失或非法时回退内置 |
| `--format` | 否 | `markdown` | 报告格式，`markdown` 或 `json` |
| `--out` | 否 | `./report.md` | 报告输出路径 |
| `--online` | 否 | 关闭 | 联网查询注册表并把非权威补充写入 Markdown / JSON 报告；不参与判定与退出码 |

不涉及任何密钥；外置快照通过 `--catalog` 显式指定，联网补充通过 `--online` 显式开启，均不写入仓库配置。

---

## 9. 关键设计决策与取舍

### 决策一：本地许可证快照 vs 在线查询

| 方案 | 优点 | 代价 |
| --- | --- | --- |
| 本地快照（采用） | 离线、可复现、无速率限制 | 数据会过期，需人工维护 |
| 在线 API | 数据新 | 依赖网络与第三方服务，不可复现 |

**结论**：课程场景优先可复现。缓解措施：快照文件版本化，允许 `--catalog` 指定外部映射覆盖；v0.3.0 进一步提供默认关闭的 `--online` 非权威补充，写入报告独立章节并标注 `authoritative: false`，但在线数据不参与许可证匹配、策略判定与退出码。

### 决策二：只解析声明层 vs 解析传递依赖

| 方案 | 优点 | 代价 |
| --- | --- | --- |
| 声明层（采用） | 实现简单，结论可解释 | 漏掉间接引入的高风险依赖 |
| 传递依赖 | 更完整 | 需要解析依赖树、处理冲突与版本仲裁，超出课程范围 |

**结论**：明确写入限制，避免"看起来完整但不准确"。

### 决策三：ServiceLoader + 独立目录 vs 编译期注册

| 方案 | 优点 | 代价 |
| --- | --- | --- |
| 独立目录 + SPI（采用） | 插件可单独发布、单独禁用，核心无需重打包 | 需要类加载器隔离，发现失败要给出明确提示 |
| 编译期注册 | 简单 | 新生态必须改核心，扩展不成立 |

**结论**：扩展能力是作业核心要求，必须选前者；用退出码 4 和插件加载告警弥补可诊断性。

### 决策四：文本报告 vs 结构化输出

**结论**：默认 Markdown 保证可读性，同时提供 `--format json` 输出结构固定、排序一致的 JSON 报告，便于 CI 解析；SBOM 导出仍列为后续演进。

---

## 10. 测试与质量方案

### 10.1 测试矩阵

| 编号 | 类型 | 输入 | 断言 | 覆盖 |
| --- | --- | --- | --- | --- |
| T1 | 正常 | `samples/demo-maven/pom.xml` | 报告 4 行；顺序为 GPL → EPL → Apache | 主流程 + 排序 |
| T2 | 正常 | 同上 + `--policy permissive-only` | EPL 行判定为阻断，退出码 1 | 策略差异 |
| T3 | 边界 | `samples/edge/empty.xml`（无 dependencies） | 0 行，退出码 0，摘要显示“依赖数: 0” | 空输入 |
| T4 | 边界 | 依赖名含 `$` 占位符 | 保留原样并标记 UNKNOWN | 非预期输入 |
| T5 | 失败 | 不存在的路径 | 退出码 2，提示含路径 | 错误反馈 |
| T6 | 失败 | 损坏的 XML（`samples/edge/bad-pom.xml`） | 退出码 3，提示含行号（实测第 15 行附近） | 错误定位 |
| T7 | 扩展 | `distribution` 装配后扫 `package-lock.json` | 报告含 npm 依赖行（如 `lodash:4.17.21`）；`licenselens-it` 的 JUnit 集成测试覆盖 | 扩展接入（已覆盖） |
| T8 | 扩展 | 移走插件 jar 后扫同一文件 | 退出码 4，提示安装插件 | 降级行为 |
| T9 | 扩展 | npm 39 例 + Go 40 例 + Python 77 例（不依赖 core） | 解析结果字段、错误码与发现规则正确，Python 侧覆盖五类清单 | 契约稳定性（三个扩展均已覆盖） |

### 10.2 故意改错演示

| 步骤 | 操作 | 预期 |
| --- | --- | --- |
| 1 | 将报告排序比较器由降序改升序 | T1 红 |
| 2 | 运行 `mvn -B test` | 失败信息指向顺序断言 |
| 3 | `git checkout -- <file>` 恢复 | T1 绿 |

### 10.3 质量控制

| 项 | 选择 |
| --- | --- |
| 构建 | `mvn -B clean verify` |
| 基础检查 | Checkstyle（`mvn checkstyle:check`） |
| CI | GitHub Actions，push / PR 到 `main` / `master` 执行 `mvn -B clean verify` 并跑 T7/T8 smoke，保留一次成功记录 |
| 覆盖率 | 不强制，不做硬门槛 |

---

## 11. 项目治理与协作

### 11.1 分工

A 负责 core 扫描管线、策略、报告与许可证快照；B 负责 SPI 初稿、npm / Go 扩展、CLI 入口与插件加载、装配发布及 core 交付加固；C 负责 Maven 基础解析、Python 扩展与 `--online`。详细边界见 `docs/LicenseLens分工合作书.md`。

### 11.2 协作规则

| 项 | 规则 |
| --- | --- |
| 分支 | `feat/*`、`fix/*`、`test/*`、`docs/*`、`chore/*` |
| 提交 | `feat:` / `fix:` / `test:` / `docs:` / `refactor:` / `chore:` |
| 合并 | 至少 1 名非作者审查通过 |
| 契约变更 | 先改 `docs/CONTRACT.md`，全组确认后再改代码 |
| 审查要求 | 必须指出具体行为、边界或测试缺口 |

### 11.3 AI 使用与核验

每人记录一条：建议内容 → 是否采用 → 如何验证 → 结论。示例：

> 建议：用 `record` 承载 Dependency。
> 采用。验证：编译通过；检查 `equals/hashCode` 行为符合测试预期。
> 结论：减少样板代码，规则清晰。

---

## 12. 发布与交付

### 12.1 版本与制品

| 项 | 内容 |
| --- | --- |
| 版本 | `v0.3.0`：在 `v0.2.0` 基础上把 `--online` 补充信息写入报告并补充 `samples/demo-online/` 用例，附注标签指向最终交付 Commit |
| 制品 | release workflow 按 Tag 生成 `licenselens-${TAG}-linux.tar.gz`（含 `run.sh`）与 `licenselens-${TAG}-windows.zip`（含 `run.bat`），各附 `.sha256`；包内为 cli jar、npm / Go / Python 插件 jar、samples、README、LICENSE 与 `RUN.md` |
| 环境 | JDK 21，无需 IDE |
| 运行 | `mvn -B clean verify` 后在 `distribution/target/dist/` 执行 `java -jar licenselens-cli.jar scan --manifest samples/demo-maven/pom.xml`（发布版以 `RELEASE.md` 中记录的产物名为准） |

### 12.2 发布步骤

按 `docs/LicenseLens分工合作书.md` 6.3 发布前检查执行：确认工作区干净、`mvn -B clean verify` 通过、Tag 目标与 HEAD 一致、核心与扩展场景实跑，并生成 SHA-256。仓库外 `release/RELEASE.md` 记录版本、Commit、Tag、构建与 CI 状态、运行结果、SHA-256、已知限制和 RELEASE / HOLD 决定。

### 12.3 提交结构

```text
组号_LicenseLens.zip
└─ 组号_LicenseLens/
   ├─ project/        # 含 .git、源码、测试、CI、README、LICENSE、docs/DESIGN.docx
   └─ release/        # 交付 ZIP + RELEASE.md
```

---

## 13. 风险清单与应对

| 风险 | 影响 | 概率 | 应对 |
| --- | --- | --- | --- |
| 契约不稳定，扩展反复返工 | 高 | 中 | 先冻结 CONTRACT.md，再并行开发 |
| 许可证快照数据偏差被质疑 | 中 | 中 | README 声明非法律意见，快照可替换 |
| Maven 属性占位符解析不全 | 中 | 高 | 明确只支持直接声明，占位符标记 UNKNOWN |
| npm lock 文件格式多版本 | 中 | 高 | 扩展内做格式嗅探，三种结构各一个用例 |
| 插件类加载失败难排查 | 中 | 中 | 打印插件名与异常类型，不吞异常 |
| 范围膨胀（想加 Web/数据库） | 高 | 中 | 范围边界写进 README，评审时拒绝 |
| 发布后补记录导致 SHA 失效 | 中 | 中 | RELEASE.md 放仓库外 |

---

## 14. 与任务书七项指标的对齐

| 任务书要求 | 本案例的落点 | 证据 |
| --- | --- | --- |
| 一个核心场景 | `scan` 一条命令 → 报告 + 退出码 | 演示脚本 |
| 一种扩展机制 + 独立扩展 | `DependencySource` SPI + npm / Go / Python 三个独立插件（npm 为代表性样例） | 插件 jar + `git log` 证明核心未改 |
| 有效测试 | 259 个用例覆盖三类行为、Python 五类清单、CLI 插件集成与在线补充的离线降级 | 测试报告 |
| 基础质量控制 | Checkstyle + CI | CI 运行记录 |
| 真实协作 | 每人一个 PR + 一次实质 Review | README 协作表 |
| 可追溯发布 | 附注 Tag + SHA-256 | RELEASE.md |
| 设计文档 | 本文档 + 架构图/流程图 | DESIGN.docx |

---

## 15. 演示脚本（约 6 分钟）

按 `docs/LicenseLens方向与实施规划.md` 第十一节执行：Maven 主流程与策略差异 → distribution 装配后扫 npm 扩展 → 移走插件返回 4 → 坏清单返回 3 → 反转排序演示测试红/绿。

## 16. 答辩问题库

| 问题 | 回答要点 |
| --- | --- |
| 许可证数据准确吗？ | 课程级快照当前 54 条，覆盖 Maven / npm / Go / Python；按 `ecosystem:name` 精确匹配并回退纯名称，未命中才为 UNKNOWN；README 声明非法律意见；快照可替换 |
| 这跟依赖检查工具有什么区别？ | 统一模型 + 可插拔生态适配；新增生态只写一个类，核心零改动 |
| 为什么不做传递依赖？ | 需要依赖树与版本仲裁，超出课程范围；明确声明限制优于不准确 |
| 怎么证明扩展独立？ | 扩展 pom 只依赖 spi、源码不 import `core` / `cli`；`git log` 显示新增生态接入时核心业务类无改动；后续 `modules` 展开等 core 加固是独立提交，不计入扩展接入 |
| 插件失败会怎样？ | 加载失败跳过并告警；若因此无可用解析器仍返回 4；清单语法错误返回 3 |
| 为什么用独立类加载器？ | 避免插件依赖污染宿主 classpath，支持插件单独替换 |
| 契约变更怎么处理？ | 记录在 CONTRACT.md，新增默认方法兼容；字段变更升主版本并公告 |
| 报告为什么排序？ | 保证同一输入输出排序一致，便于测试与 diff；报告含生成时间，字节不完全一致 |
| 覆盖率多少？ | 不追求数字；以三类行为的断言覆盖为准，故意改错能被测试发现 |
| 你们的已知限制？ | 声明层、内置离线快照 54 条且支持外置 catalog、未命中按 UNKNOWN、`--online` 仅非权威补充且不参与判定、无 SBOM 导出、非法律意见 |

---

## 17. 后续演进

| 阶段 | 方向 | 状态 / 前置条件 |
| --- | --- | --- |
| v0.4 | 增加 Gradle 解析器 | 契约无需变更；当前未实现 |
| v0.5 | 支持传递依赖（解析依赖树） | 需要新的解析能力与缓存策略 |
| v1.0 | SBOM 导出、权威联网许可证数据源等 | 需明确数据版本、校验与法律边界；外置 catalog 已实现 |
