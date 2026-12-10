# LicenseLens 大作业：方向分析与实施规划

> 选题：开源依赖许可证合规审计器（课程场景专用）
> 团队：3 人 | 交付：一个 ZIP（含工程 + release + 设计文档）
> 本文档解决两件事：**方向怎么收**、**接下来按什么顺序做**。
> 配套材料：《LicenseLens案例分析书》《大作业任务书》《项目交付模板与检查清单》

---

## 一、方向定位

### 1.1 一句话产品定义

> 学生开发者在提交课程项目或开源作业前，用一条命令扫描项目的依赖清单，得到一份按风险分级的许可证合规报告，避免无意引入与项目许可证冲突的依赖。

### 1.2 产品名与形态

- 名称：**LicenseLens**
- 形态：命令行工具（Java 21 + Maven），默认离线可重复；v0.3.0 起提供默认关闭的 `--online` 非权威补充
- 一条命令：`licenselens scan --manifest pom.xml --policy campus`

### 1.3 为什么是这个方向

附录 A 把 LicenseLens 列为推荐方案不是偶然——它在任务书框架内是**规格最成熟、风险最低、演示最容易**的选题：

| 对比维度 | LicenseLens | 其他选题 |
| --- | --- | --- |
| 交付稳定性 | **高**：Java/Maven 全栈熟悉，无工具链门槛 | VexRiscv 需过 Scala/Verilator；OpenConvert/LogInsight 虽稳但规格不如 LicenseLens 完整 |
| 扩展机制真实性 | **高**：ServiceLoader SPI，标准 Java 做法 | VexRiscv V2 自建契约；SeatMap/TaskGraph 扩展语义偏弱 |
| 测试可演示性 | **高**：毫秒级，改一行比较器即红，恢复即绿 | VexRiscv 反馈分钟级；SeatMap 需随机种子保证稳定 |
| 协作结构 | **高**：spi/core/cli/plugins 四模块自然切分 | VexRiscv 工具链一人熟悉易形成瓶颈 |
| 答辩素材 | 高：许可证话题贴合课程主题（开源治理） | 各有千秋，打平 |
| 环境风险 | **低**：JDK 21 + Maven 全搞定 | VexRiscv Windows 装 Verilator 麻烦 |

**结论**：如果目标是"一次交付成功、答辩有据可讲"，LicenseLens 是当前最优选择。

---

## 二、核心场景设计

### 2.1 用户旅程（四步）

```text
1. licenselens scan --manifest samples/demo-maven/pom.xml
   → 解析清单 → 匹配许可证快照 → 应用策略 → 生成 report.md
   → 终端打印摘要（依赖数、风险分布、阻断数）
   → 退出码：有阻断=1，否则=0

2. licenselens scan --manifest samples/demo-maven/pom.xml --policy permissive-only
   → 同一输入，更严格策略
   → EPL-2.0 从"允许"变"阻断"
   → 退出码：1

3. 放入 npm 插件后：
   licenselens scan --manifest samples/demo-npm/package-lock.json --plugins plugins
   → 新生态自动生效，report.md 含 npm 依赖行（如 lodash:4.17.21）
   → 核心零改动

4. 故意给一个坏 JSON（npm 插件只认文件名 package-lock.json）：
   cp samples/edge/bad-lock.json /tmp/package-lock.json
   licenselens scan --manifest /tmp/package-lock.json --plugins plugins
   → 退出码 3，提示第 8 行附近格式错误；若直接用 bad-lock.json 则因无解析器返回 4
```

### 2.2 输入与输出

| 项 | 内容 |
| --- | --- |
| 输入 | `pom.xml`、`package-lock.json`、`go.mod`，以及 Python 侧 `requirements.txt` / `pyproject.toml` / `uv.lock` / `environment.yml` / `conda-lock.yml`（通过 `supports()` 自动识别） |
| 参数 | `--manifest`（必填）、`--policy`（默认 campus）、`--plugins`（默认 ./plugins）、`--catalog`（外置许可证快照）、`--format`（默认 markdown，可选 json）、`--out`（默认 ./report.md）、`--online`（默认关闭，写入非权威补充信息） |
| 中间产物 | 无（纯内存处理，报告排序确定） |
| 输出 | Markdown 或 JSON 报告 + 终端摘要 + 退出码 |
| 耗时 | 未实测，不设为验收指标 |

### 2.3 核心能力具体化（三条铁规则）

| 规则 | 说明 | 失败示例 |
| --- | --- | --- |
| R1 策略判定 | campus 策略：STRONG_COPYLEFT 阻断，WEAK_COPYLEFT 警告；permissive-only 策略只允许 PERMISSIVE | GPL 依赖 + campus → 阻断；EPL 依赖 + permissive-only → 阻断 |
| R2 许可证匹配 | 先按 `ecosystem:name` 精确匹配，再回退纯名称；仍未命中才 UNKNOWN，不猜测 | 虚构 artifact → 标记 UNKNOWN，计入汇总 |
| R3 确定性排序 | 报告按风险降序（STRONG → WEAK → PERMISSIVE → UNKNOWN），同风险内名称升序 | 两次运行同一输入排序一致；报告含生成时间，字节不完全一致 |

**这三条规则是本项目"核心能力"的实体**，不是空壳。每条规则都要有对应用例验证。

---

## 三、扩展机制设计

接口签名、字段语义、退出码、错误契约、注册方式与兼容策略均以 `docs/CONTRACT.md` 为唯一事实源，本节不重复抄写。实施时只强调三点：扩展只依赖 spi；CLI 按 `id()` 字典序取第一个 `supports()` 为 `true` 的解析器；无解析器由 core 抛 `UNSUPPORTED_FORMAT`，CLI 映射退出码 4。

## 四、系统结构

```text
┌─────────────────────────────────────────────┐
│  licenselens-cli                             │
│  参数解析 / 插件目录加载 / 退出码 / 终端输出   │
└───────────────┬─────────────────────────────┘
                │ 依赖
┌───────────────▼─────────────────────────────┐
│  licenselens-core                            │
│  扫描调度 / 许可证匹配 / 策略引擎 / 报告渲染   │
│  内置 Maven 解析器 + licenses.json 快照       │
└───────────────┬─────────────────────────────┘
                │ 只依赖（单向）
┌───────────────▼─────────────────────────────┐
│  licenselens-spi                             │
│  Dependency / DependencySource / LicenseInfo │
│  Policy / Decision / SourceException         │
└───────────────▲─────────────────────────────┘
                │ 只依赖
┌───────────────┴─────────────────────────────┐
│  plugins/（独立扩展，只依赖 spi）             │
│  npm: package-lock.json                       │
│  go: go.mod                                   │
│  python: requirements / pyproject / uv / conda │
└─────────────────────────────────────────────┘
```

**依赖方向铁律**：`spi ← core ← cli`，`spi ← npm / Go / Python 插件`。扩展与核心之间**没有**依赖边，靠 SPI 声明在运行时连接。

目录结构见 `README.md`“核心与扩展”和 `docs/LicenseLens分工合作书.md` 2.1。

---

## 五、Gate：先冻结契约，再并行开发

- Gate 0（Day 1）：`CONTRACT.md` 写完，全组 Review（每人至少一条意见或“同意”），退出码 / 错误契约 / 兼容策略三表一致；未通过不得写业务代码，通过后 A/B/C 可并行。
- Gate 1（Day 2）：parent pom 与模块骨架、`mvn compile`、CLI 帮助通过；npm 空插件 pom 只依赖 spi。
- Gate 2（Day 3）：Maven 解析 demo-maven → 4 条依赖；ScanEngine 生成报告；campus 下 GPL 阻断、退出码 1。
- Gate 3（Day 4-5）：三扩展实现并通过 39 / 40 / 77 契约测试；`distribution` 装配后自动发现；移走插件返回 4。
- Gate 4（Day 6）：反转排序 → T1 红 → 恢复绿，完整演示一次。

---

## 六、三人分工

| 成员 | 负责 | 交付证据 | 审查对象 |
| --- | --- | --- | --- |
| A | core 扫描管线与报告骨架 | `ScanEngine` 调度、`LicenseCatalog` 初始实现、`PolicyEngine`、`ReportRenderer`、`licenses.json` 快照与跨生态 lookup、三类测试（正常/边界/失败） | 三个独立扩展的接口契约 |
| B | SPI 契约初稿 + npm / Go 扩展 + CLI 主入口 + 装配发布 + core 加固 | `DependencySource` / `Policy` 等公开契约与 `CONTRACT.md`（`f7580be`）、`plugins/licenselens-npm`、`plugins/licenselens-go`、`licenselens-cli` 入口与插件加载、`distribution`、GitHub Actions CI / release、集成测试、Maven `modules` 递归展开（`15a6046`）、外置快照（`a112220`）、JSON 报告（`dd6f8ce`） | A 或 C |
| C | Maven 基础解析 + Python 扩展 + 在线补充 | `core/internal/MavenManifestParser` 基础解析与 XML 边界修正、`plugins/licenselens-python` 五类清单、`OnlineEnricher` 与 `--online` 非权威章节、设计文档相关章节 | A 或 B |

**约束**：

- 三个扩展的 pom 都只依赖 spi，编译期就阻断越界引用 core；
- 契约变更必须先改 `docs/CONTRACT.md` 并全组确认，任何人不得直接改接口；
- 每人至少一次实质 Review，意见必须指向具体行为或边界（不能只有 "LGTM"）；
- 独立扩展的最终实现作者：npm / Go 由 B 编写，Python 由 C 编写；A 的 `1fef27c` 与 B 的 `2240aeb` 分别是早期骨架整合和 Review 后小修，单独留痕；
- 独立性以"扩展 pom 只依赖 spi、源码不 import core/cli、新增生态接入时 core 无改动"核验，不以"某人从未触碰某文件"作为绝对规则；
- core 加固类跨模块改动（如 `modules` 展开、外置快照、JSON 报告）需单独 Review，并以实际提交为准写入贡献表；不得以"B 从未改 core"作为独立性证据；
- CLI 主入口、退出码与插件加载由 B 维护，C 主要补入 `--online` 及相关参数校验。

---

## 七、实施阶段（按出口标准推进，不按天数）

| 阶段 | 内容 | 出口标准 |
| --- | --- | --- |
| P0 | Gate 0：契约冻结 | CONTRACT.md 全组 Review（签字栏未完整留存），任何代码不得开始 |
| P1 | 骨架搭建 | parent pom + 三模块 + npm 空插件 + Checkstyle + CI；`mvn -B compile` 全过 |
| P2 | 核心功能 | Maven 解析 + 扫描引擎 + 策略引擎 + 报告渲染；demo-maven 闭环跑通；core 57 + CLI 42 个核心/CLI 测试全绿（扩展另计 npm 39 + Go 40 + Python 77 个，`licenselens-it` 4 个，合计 259 个） |
| P3 | 扩展接入 | 三类插件实现 + 契约测试；`distribution` 装配后生效，移走报错；核心零新增提交 |
| P4 | CLI 完善 | 参数解析 + 退出码 + 插件目录加载；两种策略切换与四种失败路径退出码验证 |
| P5 | 故意改错演示 | 排序改升降序 → T1 红 → 恢复 → T1 绿；完整演示一次 |
| P6 | 质量与发布 | `mvn -B clean verify` 全过并产出 `distribution/target/dist/`；CI 绿色记录；附注 Tag v0.3.0；SHA-256 |
| P7 | 文档 | DESIGN.docx 八章齐全；README 无占位符；RELEASE.md 完整 |

**关键顺序约束**：

1. P0 完成前不启动任何其他阶段；
2. P2 完成前不启动 P3（否则契约可能还要变）；
3. P6 之前不做任何"美化"工作；
4. 打完 Tag 后不再改仓库。

---

## 八、测试方案

| 编号 | 类型 | 输入 | 断言 | 覆盖 |
| --- | --- | --- | --- | --- |
| T1 | 正常 | `samples/demo-maven/pom.xml` | 报告 4 行；顺序为 GPL → EPL → Apache | 主流程 + 排序 |
| T2 | 正常 | 同上 + `--policy permissive-only` | EPL 行判定为阻断，退出码 1 | 策略差异 |
| T3 | 边界 | `samples/edge/empty.xml`（无 dependencies） | 0 行，退出码 0，摘要显示“依赖数: 0” | 空输入 |
| T4 | 边界 | 依赖名含 `$` 占位符 | 保留原样并标记 UNKNOWN | 非预期输入 |
| T5 | 失败 | 不存在的路径 | 退出码 2，提示含路径 | 错误反馈 |
| T6 | 失败 | 损坏的 XML（`samples/edge/bad-pom.xml`） | 退出码 3，提示含行号（> 0） | 错误定位 |
| T7 | 扩展 | `distribution` 装配后扫 `package-lock.json` | 报告含 npm 依赖行（如 `lodash:4.17.21`）；`licenselens-it` 的 JUnit 集成测试覆盖 | 扩展接入（已覆盖） |
| T8 | 扩展 | 移走插件 jar 后扫同一文件 | 退出码 4，提示安装插件 | 降级行为 |
| T9 | 契约 | npm 39 例 + Go 40 例 + Python 77 例（不依赖 core） | 解析结果字段、错误码与发现规则正确，Python 侧覆盖五类清单 | 契约稳定性（三个扩展均已覆盖） |

**故意改错演示**：把 `ReportRenderer.SORTER` 的风险序反转或改成自然序，T1 变红；`git checkout -- <file>` 恢复后变绿。

**质量控制**：

| 项 | 选择 |
| --- | --- |
| 构建 | `mvn -B clean verify` |
| 基础检查 | Checkstyle（当前使用 `config/checkstyle/checkstyle.xml` 最小规则集；L08 原件未提供，拿到后替换） |
| CI | GitHub Actions，push / PR 到 `main` / `master` 执行 `mvn -B clean verify`，随后跑 T7/T8 smoke |
| 覆盖率 | 不强制硬门槛，以三类行为断言覆盖为准 |

---

## 九、风险与对策

| 风险 | 影响 | 概率 | 应对 |
| --- | --- | --- | --- |
| 契约没冻结就开写，B 反复返工 | 高 | 高 | Gate 0 强制执行，不通过不许写代码 |
| npm lock 文件格式多版本（v1/v2/v3） | 中 | 高 | 扩展里做格式嗅探，三种结构各一个 fixture |
| 许可证快照被追问准确性 | 中 | 中 | README 声明"课程级快照，非法律意见，可替换" |
| Maven 属性占位符 `${project.version}` 解析不全 | 中 | 高 | 明确只支持直接声明，占位符标记 UNKNOWN |
| 范围膨胀想加 Web/Gradle/传递依赖 | 高 | 高 | 范围边界写进 README，评审时直接拒绝 |
| 插件类加载报错难排查 | 中 | 中 | 已按 jar 输出异常类型与插件名，损坏 jar 结构也显式告警后跳过 |
| 发布后补记录导致 SHA 失效 | 中 | 中 | RELEASE.md 放仓库外 release/ 目录 |

---

## 十、交付物与任务书映射

| 任务书要求 | 本项目落点 |
| --- | --- |
| 一个核心场景 | `scan` 一条命令 → 报告 + 退出码 |
| 一种扩展机制 + 独立扩展 | `DependencySource` SPI + npm / Go / Python 三个独立插件（npm 为代表性样例） |
| 有效测试 | T1—T9（T7/T8 已由 `licenselens-it` 覆盖，T9 已由 npm 39 + Go 40 + Python 77 例覆盖）；故意改错演示 |
| 基础质量控制 | Checkstyle + `mvn -B verify` |
| 真实协作 | 每人一条分支 + 一次实质 Review + README 协作表 |
| CI | GitHub Actions 保留一次绿色运行记录 |
| 可追溯发布 | 附注 Tag v0.3.0 + 双平台制品 SHA-256 + RELEASE.md（仓库外） |
| 设计文档 | `docs/DESIGN.docx`，含架构图 + 流程图 + 契约表 |

**README 必须包含一张表**：

| 能力 | 来源 | 本组增量 |
| --- | --- | --- |
| 许可证判断逻辑 | 本组（licenses.json 快照） | 全部 |
| Maven 解析器 | 本组 | 全部 |
| npm 解析器（独立扩展） | 本组 | 全部 |
| Go 解析器（独立扩展） | 本组 | 全部 |
| Python 解析器（独立扩展） | 本组 | 全部 |
| 扫描引擎 / 策略引擎 / 报告渲染 | 本组 | 全部 |
| CLI / 退出码 / 插件加载 | 本组 | 全部 |

README 同时声明：许可证快照为课程级数据，当前 54 条，覆盖 Maven / npm / Go / Python，按 `ecosystem:name` 精确匹配并回退纯名称，结论不构成法律意见，快照可替换。

---

## 十一、演示脚本（6 分钟）

| 步骤 | 操作 | 讲解要点 |
| --- | --- | --- |
| 1 | `licenselens scan --manifest samples/demo-maven/pom.xml` | 展示 4 行报告与风险排序；mysql-connector-java 阻断 |
| 2 | 加 `--policy permissive-only` | 同一输入，EPL-2.0 从"允许"变"阻断"；退出码 1 |
| 3 | 先构建 npm 插件 jar 放入 `plugins/`，再扫 `package-lock.json` | 新生态自动生效，报告含 npm 依赖行（如 `lodash:4.17.21`）；核心零改动 |
| 4 | 移走插件后重跑 | 退出码 4，提示安装 npm 解析器 |
| 5 | 把 `samples/edge/bad-lock.json` 复制为 `package-lock.json` 后扫描 | 退出码 3，提示第 8 行附近格式错误；直接用原名会返回 4 |
| 6 | 改一行排序代码 → 测试红 → 恢复 → 绿 | 证明测试有效；展示 T1 预期顺序 vs 实际顺序 |

**演示前必做**：提前跑一遍所有命令，确认产物存在；准备好插件在/不在两种状态的目录。

---

## 十二、首日行动清单

```bash
# 1. 建好空仓库骨架
licenselens/
├─ pom.xml                      # parent，packaging=pom
├─ licenselens-spi/             # 空
├─ licenselens-core/            # 空
├─ licenselens-cli/             # 空
├─ plugins/licenselens-npm/     # 空（只依赖 spi，后续纳入根 reactor）
├─ docs/                        # 空
├─ samples/demo-maven/          # 放样例 pom.xml
└─ .github/workflows/ci.yml     # 空

# 2. 写 docs/CONTRACT.md（一页纸，只有接口签名和错误码）

# 3. 全组 Review，签字确认

# 4. 起草 licenses.json（初始 4 条，按样例命中情况扩充至当前 54 条）

# 5. 起草 demo-maven/pom.xml 样例（4 条依赖：GPL + EPL + 2× Apache）
```

同时完成：

- [ ] 三人在各自机器上验证 JDK 21 + Maven 可用
- [ ] 把 CONTRACT.md 初稿全员 Review，得出"冻结/修改"结论
- [ ] 建好 GitHub 仓库，推一次空骨架
- [ ] 把两页选题说明发给老师确认（可复用本文档前两节）

---

## 十三、需要提前和老师确认的一句话

> 我们计划做一个开源依赖许可证合规审计器（LicenseLens），核心是本组实现的 Maven 清单解析 + 许可证快照匹配 + 策略引擎，扩展是一个独立的 npm 解析器插件；核心与扩展通过公开 SPI 契约协作，扩展 jar 可独立构建、按目录加载接入，核心源码不改。这样的选题是否可行？

**这句话必须在 P0 结束前发出。** 如果老师不认可，越早换题损失越小。

---

## 十四、初期假设

初期假设不再单列：已实现的以 `README.md` 与 `docs/CONTRACT.md` 为准，外部确认项（如选题认可）以课程记录为准。

---

## 十五、已知限制（写进 README）

范围边界以 `docs/LicenseLens分工合作书.md` 5.3 和 `README.md`“用户、场景与范围 / 许可与已知限制”为准。核心边界：本次做声明层审计与默认关闭的非权威 `--online`；不做传递依赖、权威联网判定、SBOM、源码扫描、GUI、Gradle、插件市场、热加载与多版本兼容；许可证结论不构成法律意见。
