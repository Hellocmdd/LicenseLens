# LicenseLens 大作业分工合作书

> 项目：LicenseLens 开源依赖许可证合规审计器
> 课程：《开源软件生态与开发技术》
> 团队：3 人组（组号：待填）
> 版本：v1.0（Gate 0 冻结；2026-12-10 分工对齐与贡献归属校正修订待全员 Review）
> 本文档与 `docs/CONTRACT.md` 共同锁定开发边界，任何变更须走 Review

---

## 一、成员与角色

| 成员 | 学号          | 主要角色                                                                         | GitHub 用户名        |
| ---- | ------------- | -------------------------------------------------------------------------------- | -------------------- |
| A    | 2024302111213 | 核心扫描管线、策略、报告与许可证快照                                             | zzb（张展博）        |
| B    | 2024302111237 | SPI 契约初稿、npm / Go 扩展、CLI 入口与插件加载、装配与发布流水线、core 交付加固 | Hellocmdd（谭博友）  |
| C    | 2024302111046 | Maven 解析器、Python 插件、在线补充与设计文档                                    | GeneralDXL（段绪礼） |

---

## 二、模块分工

### 2.1 模块归属总览

```text
licenselens/
├─ licenselens-spi/
├─ licenselens-core/
│  └─ internal/MavenManifestParser.java
├─ licenselens-cli/
├─ plugins/{licenselens-npm,licenselens-go,licenselens-python}/
├─ distribution/
├─ licenselens-it/
├─ docs/
├─ samples/
└─ .github/workflows/{ci,ci-npm-plugin,ci-go-plugin,ci-python-plugin,release}.yml
```

逐项归属见 2.2；`CONTRACT.md` 由 B 起草、全组 Review，`DESIGN.docx` 由 A 主笔。

### 2.2 详细分工表

| #   | 交付项                                                       | 类型 | 负责人              | 具体内容                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    | 不得触碰                                              |
| --- | ------------------------------------------------------------ | ---- | ------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------- |
| 1   | `licenselens-spi`                                          | 代码 | B 起草 / A 整合     | `Dependency`、`DependencySource`、`Policy`、`Decision`、`RiskLevel`、`SourceException`；B 在 `f7580be` 起草公开契约与 `CONTRACT.md`，A 在 core 管线提交 `1fef27c` 中整合（该提交也含 CLI / npm / Go 早期骨架）                                                                                                                                                                                                                                                                            | 见 5.1 |
| 2   | `licenselens-core/ScanEngine`                              | 代码 | A                   | 扫描调度：选择解析器、收集结果、触发策略                                                                                                                                                                                                                                                                                                                                                                                                                                                                    | 见 5.1 |
| 3   | `licenselens-core/PolicyEngine`                            | 代码 | A                   | 策略引擎：campus + permissive-only 两种策略实现                                                                                                                                                                                                                                                                                                                                                                                                                                                             | 见 5.1 |
| 4   | `licenselens-core/ReportRenderer` / `JsonReportRenderer` | 代码 | A / B               | `ReportRenderer` 由 A 在 core 管线中实现；`JsonReportRenderer` 与确定性 JSON 报告由 B 在 `dd6f8ce` 实现；报告排序统一为风险降序→名称升序                                                                                                                                                                                                                                                                                                                                                             | 见 5.1 |
| 5   | `licenselens-core/licenses.json`                           | 数据 | A / B               | A 维护快照与跨生态 lookup（`73f3f53`）；B 实现外置许可证快照支持（`a112220`）；当前 54 条，先按 `ecosystem:name` 精确匹配再回退纯名称                                                                                                                                                                                                                                                                                                                                                                 | 见 5.1 |
| 6   | `licenselens-core/internal/MavenManifestParser`            | 代码 | C                   | Maven 清单基础解析：pom.xml → `List<Dependency>`，JDK 自带 XML；XML 根元素识别与真实依赖统计由 C 修正（`a6ce9b8`、`23fb4bc`）                                                                                                                                                                                                                                                                                                                                                                        | 见 5.1 |
| 6a  | Maven `modules` 递归展开与去重                             | 代码 | B                   | `15a6046`：递归访问 `<modules>` 子 POM，按依赖四元组去重并用访问集合防循环，新增 3 个测试；不展开 `dependencyManagement` / `profiles`                                                                                                                                                                                                                                                                                                                                                               | 见 5.1 |
| 7   | `licenselens-cli` 入口与插件加载                           | 代码 | B                   | Main / ExitCode / PluginLoader：参数解析（`--manifest/--policy/--plugins/--catalog/--format/--out`）、退出码、插件目录加载（URLClassLoader + ServiceLoader）、终端打印                                                                                                                                                                                                                                                                                                                                    | 见 5.1 |
| 7a  | `licenselens-cli` 在线补充                                 | 代码 | C                   | `OnlineEnricher` 与 `--online` 接入：默认关闭，仅向 Markdown / JSON 报告写入非权威章节，不参与判定与退出码                                                                                                                                                                                                                                                                                                                                                                                              | 见 5.1 |
| 8   | `plugins/licenselens-npm`                                  | 代码 | B                   | 已实现并合入 `master`：`package-lock.json`（v1/v2/v3）→ `List<Dependency>`，39 个契约测试通过                                                                                                                                                                                                                                                                                                                                                                                                        | 见 5.1 |
| 8a  | `plugins/licenselens-go`                                   | 代码 | B                   | 已实现并合入 `master`：`go.mod`（require 块 / 单行 require / `/vN` 主版本）→ `List<Dependency>`，40 个契约测试通过                                                                                                                                                                                                                                                                                                                                                                                 | 见 5.1 |
| 9   | 核心单测（T1-T6）                                            | 测试 | A + C               | T1 正常流程、T2 策略差异、T3 空输入、T4 非预期输入、T5 文件不存在、T6 XML 语法错误                                                                                                                                                                                                                                                                                                                                                                                                                          | 见 5.1 |
| 10  | 扩展契约测试（T9）                                           | 测试 | B / C               | npm 39 例 + Go 40 例 + Python 77 例已通过（不依赖 core），Python 侧覆盖 `requirements.txt` / `pyproject.toml` / `uv.lock` / `environment.yml` / `conda-lock.yml`，验证输入输出字段、错误码与发现规则                                                                                                                                                                                                                                                                                              | 见 5.1 |
| 11  | 扩展集成测试（T7-T8）                                        | 测试 | A + B               | T7/T8 由 `licenselens-it` 基于装配产物验证：自动发现插件、移走后退出码 4、损坏 jar 与错误服务声明降级告警                                                                                                                                                                                                                                                                                                                                                                                                 | —                                                    |
| 12  | `docs/CONTRACT.md`                                         | 文档 | B 起草，全组 Review | 一页纸：接口签名 + 退出码表 + 错误契约 + 兼容策略；初稿随 `f7580be` 提交                                                                                                                                                                                                                                                                                                                                                                                                                                  | —                                                    |
| 13  | `docs/DESIGN.docx`                                         | 文档 | A 主笔              | 架构图（A）、核心流程图（A）、npm / Go / Python 扩展接入示例（B/C）、CLI 退出码与插件加载（B）、在线补充（C）、测试矩阵（A+C）、装配架构与变更记录                                                                                                                                                                                                                                                                                                                                                          | —                                                    |
| 14  | `samples/`                                                 | 样例 | 三人各出            | A：demo-maven/pom.xml；B：demo-npm/package-lock.json + v1/v2 fixture、demo-go/go.mod 及变体与 edge/bad-go.mod、edge/empty-go.mod；C：edge/empty.xml、bad-pom.xml、bad-lock.json、placeholder-pom.xml、management-pom.xml、demo-python/requirements.txt / pyproject.toml / uv.lock / environment.yml / conda-lock.yml 及 bad-pyproject / bad-environment fixture（不设 expected/report.md）；v0.3.0 新增 C 负责的 demo-online/{pom.xml,package-lock.json,requirements.txt,go.mod}（不设 expected/report.md） | —                                                    |
| 15  | GitHub Actions CI / 发布流水线                               | 配置 | B                   | Ubuntu/Windows 双平台 push/PR 触发 `mvn -B clean verify` 与 T7/T8 smoke；`release.yml` 由 `v*` Tag 触发并复用装配目录                                                                                                                                                                                                                                                                                                                                                                                 | —                                                    |
| 16  | Checkstyle 配置                                              | 配置 | C                   | `verify` 阶段绑定 `maven-checkstyle-plugin:check`；规则集在 `config/checkstyle/checkstyle.xml`，含 `UnusedImports` 与 `IllegalCatch(Throwable)`；L08 原件未提供前用最小集合，拿到 L08 后替换                                                                                                                                                                                                                                                                                                      | —                                                    |
| 17  | README.md                                                    | 文档 | 三人协作            | 用户场景 + 快速开始（B）+ 核心与扩展（A）+ 测试与质量（A+C）+ 协作规则（B）+ 成员贡献表（全员填）+ AI 核验（全员填）                                                                                                                                                                                                                                                                                                                                                                                        | —                                                    |
| 18  | RELEASE.md                                                   | 文档 | B 主填              | 版本 + Commit + Tag + SHA-256 + 运行结果，仓库外 release/ 目录；C 补在线补充运行结果                                                                                                                                                                                                                                                                                                                                                                                                                        | —                                                    |
| 19  | `licenselens-it`                                           | 测试 | B                   | 基于装配产物的 CLI 插件集成测试：T7/T8 与加载失败降级                                                                                                                                                                                                                                                                                                                                                                                                                                                       | —                                                    |
| 18a | `distribution/pom.xml`                                     | 配置 | B                   | 根 reactor 的装配模块：收集 CLI 与三个插件 jar 到 `target/dist/`，并复制 samples / README / LICENSE                                                                                                                                                                                                                                                                                                                                                                                                       | —                                                    |

### 2.3 接口关系

`DependencySource` 由 B 起草、A 整合：内置 `MavenManifestParser`（C）直接注入；外部 npm / Go（B）与 Python 三 provider（C）通过 `META-INF/services` 注册。`ScanEngine` 按 `id()` 字典序选第一个 `supports()` 为 `true` 的解析器；CLI 入口与插件加载由 B 维护，C 补 `--online`。Maven 是 core 内置能力，不是扩展。

**铁律**：

- 三个扩展的 pom 只依赖 `licenselens-spi`，源码不 import core / cli；
- Maven 解析器的 `modules` 展开等 core 加固以实际提交为准，经 Review 合入，不改变其内置定位；
- 扩展独立性用 pom / import 边界与“新增生态接入时 core 无改动”核验，不用“某人从未触碰某文件”作为绝对规则。

---

## 三、协作规则

### 3.1 Git 分支模型

| 分支                  | 用途                                                                                  | 命名                                                  |
| --------------------- | ------------------------------------------------------------------------------------- | ----------------------------------------------------- |
| `main` / `master` | 主干，保护分支，只接受合并；当前仓库与 CI 以 `master` 为主，`ci.yml` 同时覆盖两者 | 固定                                                  |
| `feat/*`            | 新功能开发                                                                            | `feat/scanner-engine`、`feat/npm-parser`          |
| `fix/*`             | Bug 修复                                                                              | `fix/sort-order`、`fix/exit-code-4`               |
| `test/*`            | 测试编写                                                                              | `test/t1-normal-scan`                               |
| `docs/*`            | 文档更新                                                                              | `docs/contract-v1`、`docs/readme`                 |
| `chore/*`           | 构建、CI、脚手架与杂项                                                                | `chore/pre-dev-setup`、`chore/build-distribution` |

### 3.2 提交规范

```
<type>(<scope>): <description>

feat(spi): add DependencySource interface
fix(core): correct sort comparator from ascending to descending
test(cli): add T5 file-not-found exit-code test
docs(contract): freeze v1 error codes
chore(ci): add checkstyle step to verify
```

| type         | 说明             |
| ------------ | ---------------- |
| `feat`     | 新功能           |
| `fix`      | Bug 修复         |
| `test`     | 测试相关         |
| `docs`     | 文档             |
| `refactor` | 重构（不改行为） |
| `chore`    | 构建/配置/杂项   |

### 3.3 PR 与 Review 流程

```text
1. 创建分支 → feat/npm-parser
2. 提交代码 → 5-10 commits，每步可回滚
3. 推送 → git push -u origin feat/npm-parser
4. 创建 PR → 标题: feat(npm): implement v1/v2/v3 parser
              描述: 做了什么、怎么测的、需要 Review 什么
5. 指定 Reviewer → A（必选）
6. A 提交 Review → 必须有具体意见（不能只有 "LGTM"）
7. B 回应 → 逐条处理或有依据地拒绝，更新 commits
8. A 复核 → Approve
9. 合并 → Squash Merge，保持 main 历史干净
10. 删除分支 → git branch -d feat/npm-parser
```

**Review 最低要求**：

- 至少一条意见指向**具体行为或边界**（不是代码风格）；
- 示例："parse() 在空 dependencies 时应该返回空 List 而不是 null，T3 测的就是这个"；
- 禁止只有 "Looks good" / "LGTM" / "+1"；
- 契约变更的 PR 必须全组 Review，三人都 Approve 才能合并。

### 3.4 契约变更流程

```text
1. 某人发现需要改接口 → 先改 docs/CONTRACT.md
2. 在 CONTRACT.md 顶部加一条变更记录：
   ### 变更 2026-11-18：RiskLevel 新增 DEPRECATED
   - 原因：需要标记即将废弃的许可证
   - 影响：core 的 Policy 实现需加 default 分支；npm / Go 扩展不受影响
3. 全组 Review CONTRACT.md 变更
4. 三人都同意 → 再改 Java 代码
5. PR 标题前缀 [CONTRACT-CHANGE]
6. 合并后同步更新 DESIGN.docx 对应章节
```

**禁止反向操作**：先改代码再改 CONTRACT.md。一旦发现，PR 打回重写。

---

## 四、时间线与 Gate

### 4.1 阶段与出口标准

| 阶段                      | 负责人                                         | 时间    | 出口标准                                                                                                                                                                                                                               |
| ------------------------- | ---------------------------------------------- | ------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **P0 契约冻结**     | B 起草，全组 Review                            | Day 1   | `CONTRACT.md` 全组 Review 通过后再写代码；正式签字栏未完整留存                                                                                                                                                                       |
| **P1 骨架搭建**     | B 主建，A/C 配合                               | Day 2   | parent pom + 三模块 + npm 空插件；`mvn -B compile` 全过；Checkstyle 配置就绪；CI workflow 推送                                                                                                                                       |
| **P2 核心功能**     | A + C 并行                                     | Day 3-4 | MavenManifestParser 能解析 demo-maven → 4 条 Dependency；ScanEngine + PolicyEngine + ReportRenderer 跑通；核心/CLI 当前 99 个测试全绿（core 57 + cli 42）；故意改错演示准备好                                                         |
| **P3 扩展接入**     | B（npm / Go）+ C（Python）主写，B 接入插件加载 | Day 5   | npm / Go / Python 插件均已实现（39 / 40 / 77 个契约测试通过，Python 含五类清单）；`distribution` 装配后 CLI 自动发现；移走全部插件后退出码 4；T7/T8 由 `licenselens-it` 的 JUnit 集成测试覆盖；A Review 三个扩展（必须提具体意见） |
| **P4 CLI 完善**     | B（C 补 `--online`）                         | Day 5-6 | 参数解析 + 退出码 + 插件加载；四种失败路径退出码正确；终端摘要格式确认；`--online` 默认关闭且只写非权威章节                                                                                                                          |
| **P5 故意改错演示** | A 准备，三人排练                               | Day 6   | 改排序比较器 → T1 红 → 恢复 → 绿；完整流程跑一遍，计时 < 6 分钟                                                                                                                                                                     |
| **P6 质量与发布**   | B 主理，全组配合                               | Day 6-7 | `mvn -B clean verify` 全过并产出 `distribution/target/dist/`；CI 绿色记录；Tag v0.3.0 附注；SHA-256 计算；RELEASE.md 填写                                                                                                          |
| **P7 文档与交付**   | 三人各写自己负责的章节                         | Day 7   | DESIGN.docx 八章齐全 + 架构图 + 流程图；README 无占位符；成员贡献表填写；ZIP 打包；解压自检                                                                                                                                            |

### 4.2 并行度说明

P0/P1 串行；P2 起 `MavenManifestParser`（C）与 `ScanEngine`（A）可并行，npm / Go（B）与 Python（C）扩展可各自独立写（只依赖 spi）；CLI 完善依赖 P2 的 `ScanEngine`，B 可先写参数框架，C 独立补 `--online`；P5–P7 按门禁串行。

关键依赖：`spi (P1) ← core (P2) ← cli (P4)`；`spi (P1) ← npm / Go / Python 扩展 (P3)`，可与 core 并行。

---

## 五、约束条款

### 5.1 模块不可触碰声明

| 负责人                                      | 不得触碰的内容                                                                                                        | 原因                                                                                                              |
| ------------------------------------------- | --------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| A（核心架构）                               | 三个扩展的最终实现文件与契约测试；早期整合骨架 `1fef27c` 单独留痕，不计入最终实现                                   | 最终实现由 B/C 独立完成才能证明扩展接口"足以支持他人使用"                                                         |
| B（npm / Go 扩展 + CLI + 装配 + core 加固） | 未 Review 修改 core 日常业务逻辑；未 Review 修改 C 的 Python 插件与 `--online` 实现（`2240aeb` 是 Review 后小修） | 扩展只能依赖 spi；历史 core 加固（SPI 初稿、`modules` 展开、外置快照、JSON 报告等）已有独立提交，不属于日常越界 |
| C（Maven + Python + 在线补充）              | npm / Go 扩展最终实现文件；CLI 主入口与 distribution 装配（`--online` 及相关参数校验除外）                          | 扩展独立性以 pom/import 边界与接入 diff 核验；CLI 入口与装配由 B 负责                                             |

### 5.2 禁止事项

| # | 禁止行为                                                           | 原因                                                   | 违反后果                          |
| - | ------------------------------------------------------------------ | ------------------------------------------------------ | --------------------------------- |
| 1 | 在 CONTRACT.md 冻结前写业务代码                                    | 契约是开发边界，没冻结就开写会反复返工                 | PR 直接打回，不合并               |
| 2 | 扩展 pom 里添加 core 依赖                                          | 编译期阻断越界，这是架构铁律                           | CI 红，PR 打回                    |
| 3 | Review 只写 "LGTM"                                                 | 任务书要求"至少一条 Review 指向具体行为/边界"          | Review 记录无效，不算贡献         |
| 4 | 先改代码再改 CONTRACT.md                                           | 契约必须先行                                           | PR 打回重写                       |
| 5 | 手动合并而不经过 PR                                                | 任务书要求"问题描述→分支→PR→Review→合并"           | 该提交不算贡献，重走流程          |
| 6 | 打完 Tag 后改仓库                                                  | SHA-256 会失效                                         | Tag 需删除重打，额外记录          |
| 7 | 未经 Review 越界修改他人核心模块；把历史 core 加固贡献写成他人负责 | 跨过模块边界或贡献归属失真，独立扩展与核心职责无法核验 | PR 打回；贡献表与分工文档同步更正 |

### 5.3 范围边界（写进 README）

```text
本次实现：Maven 清单解析（含 modules 递归展开）、npm / Go / Python 清单解析（扩展）、内置与外置许可证快照、两种策略、Markdown / JSON 报告、CLI 入口与退出码、Checkstyle + 双平台 CI、T7/T8 集成测试；v0.3.0 起提供默认关闭的 --online 非权威补充，写入报告独立章节但不参与判定与退出码。
本次不做：传递依赖分析、以在线结果作为权威判定依据、SBOM 导出、源码扫描、GUI、Gradle 解析器、插件市场、热加载、多版本兼容
结论声明：许可证快照为课程级数据，结论不构成法律意见
```

---

## 六、质量门禁

### 6.1 提交前检查（每人自己跑）

```powershell
# 编译并运行全部测试（含插件）
mvn -B clean verify

# 只跑核心与 CLI 测试
mvn -B test -pl licenselens-core,licenselens-cli

# 扩展单独测试（需先安装 parent 与 spi）
mvn -B test -f plugins/licenselens-npm/pom.xml
mvn -B test -f plugins/licenselens-go/pom.xml
mvn -B test -f plugins/licenselens-python/pom.xml

# 风格检查
mvn -B checkstyle:check
```

**任何一项失败不得提交 PR。**

### 6.2 合并前检查（Reviewer 跑）

```powershell
# 全量 verify 并生成装配目录
mvn -B clean verify

# 跑演示脚本（在装配目录内执行）
cd distribution/target/dist
java -jar licenselens-cli.jar scan --manifest samples/demo-maven/pom.xml
java -jar licenselens-cli.jar scan --manifest samples/demo-maven/pom.xml --policy permissive-only
```

**Reviewer 自己确认通过后才能 Approve。**

### 6.3 发布前检查（全体）

```powershell
git status                    # 必须干净
mvn -B clean verify           # 必须通过，并生成 distribution/target/dist/
git rev-list -n 1 v0.3.0      # Tag 必须指向 HEAD
# 实跑演示命令（在装配目录内执行，插件 jar 已就位）
cd distribution/target/dist
java -jar licenselens-cli.jar scan --manifest samples/demo-maven/pom.xml
java -jar licenselens-cli.jar scan --manifest samples/demo-maven/pom.xml --policy permissive-only
java -jar licenselens-cli.jar scan --manifest samples/demo-npm/package-lock.json
java -jar licenselens-cli.jar scan --manifest samples/demo-go/go.mod
java -jar licenselens-cli.jar scan --manifest samples/demo-python/requirements.txt
Get-FileHash release\licenselens-v0.3.0-windows.zip -Algorithm SHA256
```

**发布前必须全员签字确认，任何一人有异议则 HOLD。**

---

## 七、AI 使用与核验

每人在 README 的成员贡献表中填写一条：

| 项       | 内容                                 |
| -------- | ------------------------------------ |
| 建议     | AI 给的具体建议内容                  |
| 是否采用 | 采用 / 拒绝                          |
| 验证方式 | 编译通过？测试通过？手动核对了什么？ |
| 验证结论 | 正确 / 部分正确 / 拒绝理由           |

示例：

> A：建议用 record 承载 Dependency。采用。验证：编译通过；检查 equals/hashCode 行为符合测试预期。结论：减少样板代码，规则清晰。
> B：建议用 org.json 解析 package-lock.json。拒绝。理由：避免引入第三方依赖，改用插件内自维护的最小 JSON 解析器。验证：编译通过，解析三种 lock 格式均正确。
> C：建议 MavenManifestParser 用 DOM 解析。采用。验证：解析 4 条样例依赖，字段全部正确提取。

---

## 八、答辩准备分工

| 成员 | 主讲内容                                                                                                                                                                                                                 | 时长   |
| ---- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------ |
| A    | ScanEngine 调度逻辑 + 策略 / 报告 / 许可证快照 + 故意改错演示（改排序比较器）                                                                                                                                            | 2 分钟 |
| B    | SPI 契约初稿 + npm / Go 扩展怎么写 + 怎么证明扩展独立（pom 只依赖 spi、新增生态接入不改 core） + CLI 插件加载与退出码 + modules 展开 / 外置快照 / JSON 报告等 core 加固 + distribution 装配与发布流程 + 移走扩展报错演示 | 2 分钟 |
| C    | Maven 基础解析与 XML 边界 + Python 五类清单接入 + `--online` 非权威补充边界 + 设计文档章节                                                                                                                             | 2 分钟 |

**每人必须能讲清**：

1. 自己写的模块做了什么、输入输出是什么；
2. 一条完整运行流程（从 CLI 入口到报告输出）；
3. 至少一个其他成员负责的模块/接口（交叉理解）。

---

## 九、变更记录

| 日期       | 变更                                                                                                                                                                                                                                                  | 原因                                                                                                                                                | 审批                                     |
| ---------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------- |
| 2026-11-17 | v1.0 初始版本                                                                                                                                                                                                                                         | Gate 0 契约冻结                                                                                                                                     | 规则约定全员 Review；正式签字栏仅 C 留存 |
| 2026-11-18 | 对齐 Go 扩展的模块归属、测试、门禁与答辩分工；Checkstyle 纳入 verify                                                                                                                                                                                  | 仓库已有 `plugins/licenselens-go`；L08 原件未提供，先按代码风格约束落最小规则集                                                                   | 待全员 Review                            |
| 2026-11-22 | 按当前 master 同步文档状态：npm / Go 均已合入，快照 4 条，测试 26+39+40=105，T7 待补，命令与样例对齐                                                                                                                                                  | 本地 master 已快进至 origin/master `9c865ea`（含 PR #5 / #6），README/DESIGN/规划/案例/工作流同步                                          | 待全员 Review                            |
| 2026-11-23 | 新增 `distribution` 装配模块；插件纳入根 reactor；更新快速开始、Review/发布检查与 DESIGN 架构及修改记录                                                                                                                                             | 消除手工复制插件 jar；插件 POM 仍只依赖 spi，运行契约不变                                                                                           | 待全员 Review                            |
| 2026-11-24 | 同步工程加固后的当前实现状态：Maven modules 展开、外置 catalog、JSON 报告、`licenselens-it` 的 T7/T8 集成测试、插件加载失败降级、测试数更新为 178                                                                                                   | 当前开发分支 `chore/delivery-hardening` 已通过 `mvn -B clean verify`；README、规划、案例与 DESIGN 同步                                          | 待全员 Review                            |
| 2026-11-24 | 合并 `origin/master` 的 Python `pyproject.toml` / `uv.lock` / `environment.yml` / `conda-lock.yml` 支持；测试总数更新为 224（Python 77），README、.agent、规划、案例与 DESIGN 同步                                                          | 合并提交 `c77522b`；README 冲突按“保留双方事实”解决；`mvn -B clean verify` 224 个测试全通过                                                   | 待全员 Review                            |
| 2026-12-08 | 同步 v0.3.0 事实：PR #27 将 `--online` 非权威补充写入 Markdown / JSON 报告并提升查询质量，PR #28 新增 `samples/demo-online/` 并同步 v0.3.0 文档；测试总数更新为 259（core 57 + cli 42 + npm 39 + Go 40 + Python 77 + it 4）                       | HEAD `eb4474e` 已打 `v0.3.0` Tag；`mvn -B clean verify` 259 个测试全通过；README、分工书、规划、案例与 `.agent` 同步                        | 待全员 Review                            |
| 2026-12-10 | 按当前代码与 Git 提交对齐分工：B 负责 npm / Go 扩展、CLI 入口与插件加载、distribution、CI / 发布；C 主责 Maven 基础解析、Python 插件、`--online` 补充；补齐 Python 插件在接口图、答辩与门禁中的缺位                                                 | README 贡献表与分工书原角色行冲突；`git log -- <path>` 显示 CLI/分发/CI 主要由 B 提交，Python / 在线补充由 C 提交；代码现状未变                   | 待全员 Review                            |
| 2026-12-10 | 校正贡献归属：Maven `modules` 递归展开与去重（`15a6046`）、外置快照（`a112220`）、确定性 JSON 报告（`dd6f8ce`）等 core 加固归 B；SPI / `CONTRACT.md` 初稿（`f7580be`）归 B 起草、A 在 core 管线整合；C 保留 Maven 基础解析与 XML 边界修正 | 用户指出 README 将 `modules` 递归展开误写到 C；以 `git log --full-history` 与提交 diff 为准，扩展独立性证据改按 pom/import 边界与接入 diff 核验 | 待全员 Review                            |
| 2026-12-10 | 继续核对跨模块边界：A 的 `1fef27c` 含 CLI / npm / Go 早期骨架，B 的 `2240aeb` 为按 Review 意见修 Python 插件；把"绝对不互改"改为"最终实现作者 + Review 留痕"，并同步 README、规划与案例分析                                                       | 用户追问 A 与其他贡献是否逐条核对；`git log --full-history` 显示早期整合与 Review 后小修确实跨模块，不能用绝对禁令描述                            | 待全员 Review                            |
| 2026-12-10 | 全量事实复核：修正在线查询顺序与 PyPI 回退链、插件专用 CI 触发分支、插件加载失败退出码、契约 / 分工签字状态、Checkstyle 与 CI 命令、性能数字、故意改错示例及 `DESIGN.md` 路径；`DESIGN.docx` 同步 | 以 `OnlineEnricher`、workflow、`pom.xml`、`ReportRenderer`、`CONTRACT.md`、签字栏与实际 `mvn -B clean verify`（259 测试全通过）为准；Tag `v0.3.0` 的 `git rev-list -n 1` 等于 HEAD `eb4474e` | 待全员 Review |

---

## 十、成员签字

我已阅读并同意以上分工、约束与协作规则：

| 成员 | 签名       | 日期       |
| ---- | ---------- | ---------- |
| A    |            |            |
| B    |            |            |
| C    | GeneralDXL | 2026-11-17 |

**签字后本文档正式生效。** 当前 A / B 签字栏尚未补齐，历史协作以 Git 提交与 README 贡献表追溯；任何变更须走 CONTRACT.md 变更流程，三人都同意后才能修改。
