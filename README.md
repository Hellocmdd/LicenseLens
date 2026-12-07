# LicenseLens

开源依赖许可证合规审计器。输入项目的依赖清单，输出带许可证风险判定的 Markdown 或 JSON 报告。

- 仓库地址：[https://github.com/Hellocmdd/LicenseLens](https://github.com/Hellocmdd/LicenseLens)（SSH：`git@github.com:Hellocmdd/LicenseLens.git`）
- 系统设计：`docs/DESIGN.docx`（系统设计文档）、`docs/CONTRACT.md`（扩展契约）、`docs/LicenseLens分工合作书.md`（分工与协作规则）
- 项目状态：**核心链路与三个扩展均已跑通**，当前版本 `v0.3.0`。Maven 清单解析、许可证快照匹配、两种策略、Markdown / JSON 报告与 CLI 退出码均已有测试覆盖；npm `package-lock.json`（v1/v2/v3）、Go `go.mod` 与 Python `requirements.txt` / `pyproject.toml` / `uv.lock` / `environment.yml` / `conda-lock.yml` 均有独立插件与契约测试（39 / 40 / 77 个），`--online` 可选补充信息默认关闭并写入报告的非权威章节，详见“已知限制”。

## 用户、场景与范围

开发者在引入第三方依赖时，需要快速判断许可证是否合规。LicenseLens 的做法是：

```text
依赖清单（pom.xml / package-lock.json / go.mod / requirements.txt / pyproject.toml / uv.lock / environment.yml / conda-lock.yml）
    → 核心调度选择解析器 → 解析为统一依赖列表
    → 查许可证快照 → 策略判定 → 可核对的 Markdown / JSON 报告 + 退出码
```

**基础能力**（内置于核心）：Maven `pom.xml` 解析（递归展开 `<modules>` 并按依赖四元组去重）、内置与外置许可证快照匹配、`campus` 与 `permissive-only` 两种策略、Markdown / JSON 报告、CLI 入口与退出码。

**扩展新增能力**：通过独立 jar 接入新的清单格式。npm `package-lock.json`（v1/v2/v3）、Go `go.mod` 与 Python `requirements.txt` / `pyproject.toml` / `uv.lock` / `environment.yml` / `conda-lock.yml` 均已实现并合入 `master`（39 / 40 / 77 个契约测试）。插件 POM 可单独构建；根 reactor 的 `distribution` 模块会自动把 CLI 与所有插件 jar 装配到 `distribution/target/dist/`，无需手工复制，核心源码无需改动。

**本次不做**：传递依赖分析、SBOM 导出、源码扫描、GUI、Gradle 解析器、插件市场、热加载、多版本兼容。在线许可证查询以默认关闭的 `--online` 提供非权威补充信息（见“快速开始”），写入报告的独立章节；许可证快照为课程级数据，结论不构成法律意见。

**项目起点**：课程提供的 `LicenseLens骨架.zip`（原始压缩包已移除，初始提交保留在 Git 历史中）。本次在其上完成核心链路实现、测试、Checkstyle 与 CI，并补齐样例与本文档。

## 快速开始

环境：JDK 21、Maven 3.9+。Go / Node 仅在需要重新生成 go.mod / package-lock.json 样例时用到，运行项目不需要。

`mvn` 使用的是 `JAVA_HOME` 指向的 JDK：若 `JAVA_HOME` 仍指向 17/11，构建会报"不支持发行版本 21"。先确认 `mvn -v` 输出里的 `Java version` 一行是 21。

以下命令在**项目根目录**执行：

```bash
# 一条命令构建全部模块，并自动装配可运行目录
mvn -B clean verify
```

产物位于 `distribution/target/dist/`：

```text
distribution/target/dist/
├── licenselens-cli.jar
├── plugins/
│   ├── licenselens-npm.jar
│   ├── licenselens-go.jar
│   └── licenselens-python.jar
├── samples/
├── README.md
└── LICENSE
```

插件 POM 仍可单独构建，例如只验证 npm 扩展：

```bash
mvn -B -f plugins/licenselens-npm/pom.xml clean verify
```

单独构建只会把 jar 产在对应模块的 `target/`，不会更新 `distribution/target/dist/`；如需单独验证，请用 `--plugins plugins/licenselens-npm/target` 或手动放入插件目录。

CLI 用法（以下命令在 `distribution/target/dist/` 下执行）：

```bash
cd distribution/target/dist

# 默认 campus 策略：GPL-2.0 依赖被判阻断，退出码 1
java -jar licenselens-cli.jar scan \
  --manifest samples/demo-maven/pom.xml --out report.md

# 换 permissive-only：弱 copyleft 也被阻断
java -jar licenselens-cli.jar scan \
  --manifest samples/demo-maven/pom.xml --policy permissive-only --out report.md

# npm / Go / Python 插件 jar 已在 ./plugins，无需手工复制
java -jar licenselens-cli.jar scan \
  --manifest samples/demo-npm/package-lock.json --out report.md

java -jar licenselens-cli.jar scan \
  --manifest samples/demo-go/go.mod --out report.md

java -jar licenselens-cli.jar scan \
  --manifest samples/demo-python/requirements.txt --out report.md

# Python 新格式
java -jar licenselens-cli.jar scan \
  --manifest samples/demo-python/pyproject.toml --out report.md

java -jar licenselens-cli.jar scan \
  --manifest samples/demo-python/uv.lock --out report.md

java -jar licenselens-cli.jar scan \
  --manifest samples/demo-python/environment.yml --out report.md

java -jar licenselens-cli.jar scan \
  --manifest samples/demo-python/conda-lock.yml --out report.md

# JSON 报告：字段顺序固定，依赖排序与 Markdown 一致
java -jar licenselens-cli.jar scan \
  --manifest samples/demo-maven/pom.xml --format json --out report.json

# 外置许可证快照：缺失或非法时自动回退内置 licenses.json
java -jar licenselens-cli.jar scan \
  --manifest samples/demo-maven/pom.xml --catalog ./my-licenses.json --out report.md

# 在线补充信息：默认关闭；写入报告的“在线补充（非权威）”章节，不影响判定与退出码
java -jar licenselens-cli.jar scan \
  --manifest samples/demo-online/pom.xml --online --out report.md
```

终端摘要是一行，便于从 CI 日志里定位结果：

```text
策略: campus | 依赖数: 4 | 阻断: 1 | 未知: 0
```

扫描 npm 样例时摘要形如 `策略: campus | 依赖数: 1 | 阻断: 0 | 未知: 0`；扫描 Go 样例时摘要形如 `策略: campus | 依赖数: 6 | 阻断: 0 | 未知: 4`；扫描 Python `requirements.txt` 样例时摘要形如 `策略: campus | 依赖数: 3 | 阻断: 0 | 未知: 0`，扫描 `pyproject.toml` / `uv.lock` 样例时摘要形如 `策略: campus | 依赖数: 4 | 阻断: 0 | 未知: 1`（`pytest` 未收录），扫描 `environment.yml` 样例时摘要形如 `策略: campus | 依赖数: 6 | 阻断: 0 | 未知: 4`，扫描 `conda-lock.yml` 样例时摘要形如 `策略: campus | 依赖数: 2 | 阻断: 0 | 未知: 1`（conda 包尚未收录 `conda:` 键，见 issue #15）。许可证快照按 `ecosystem:name` 精确匹配，未命中回退纯名称，最后才按 `UNKNOWN` 处理；当前收录 54 条，覆盖 Maven / npm / Go / Python。

报告写到 `--out` 指定的路径（默认 `./report.md`）。默认 Markdown 报告按风险降序、同风险按名称升序列出每个依赖的许可证、判定与理由；`--format json` 输出同样排序的 JSON，字段顺序固定，便于 CI 解析。

参数：`--manifest <路径>`（必填）、`--policy campus|permissive-only`（默认 campus）、`--plugins <目录>`（默认 `./plugins`，目录不存在只告警）、`--catalog <路径>`（外置许可证快照，默认内置）、`--format markdown|json`（默认 markdown）、`--out <路径>`（默认 `./report.md`，父目录不存在会自动创建）、`--online`（默认关闭，联网查询注册表并把非权威补充信息写入报告）。

`--online` 在国内源优先的前提下查询注册表：npm 走 `registry.npmmirror.com`、PyPI 走清华镜像、Maven 走阿里云（均回退官方源）、Go 走 `goproxy.cn`，GitHub API 只用于取 Go 模块的许可证。优先按清单声明的版本查询，取不到再回退最新版本；Maven 的 `<licenses>` 缺失时会沿 `<parent>` 向上查找。每条请求 3 秒超时、失败最多重试两次、同一次运行内按 URL 缓存、最多 4 线程并行；`404` 记为 `NOT_FOUND`，网络错误重试后记为 `OFFLINE`，响应无法解析记为 `UNREADABLE`，未知生态（如 conda）记为 `SKIPPED`。

启用 `--online` 后，报告新增独立的“在线补充（非权威）”章节（Markdown）或 `online` 对象（JSON），包含声明版本、在线许可证、与快照的一致性（一致 / 不一致 / 无法比对）、最新版本与版本状态（已最新 / 有新版本 / 无法比较）、来源、状态与备注。该章节只作为参考，不参与判定、排序与退出码；`--online` 关闭时报告不含任何在线内容，输出与纯离线模式逐字节一致。

退出码：`0` 正常 / `1` 存在阻断依赖 / `2` 清单文件不存在 / `3` 清单语法错误 / `4` 无可用解析器。参数错误（缺值、未知参数、未知策略、未知报告格式）当前也返回 `2`——契约退出码表暂无"用法错误"一档。详见 `docs/CONTRACT.md`。

交付物运行方式写在仓库外的 `release/RELEASE.md`（发布阶段创建），不纳入仓库提交。

推送 `v*` 版本的 Tag 会触发 `.github/workflows/release.yml`：在 Ubuntu 与 Windows 双平台上分别构建并打包平台专属发行物——Linux 出 `.tar.gz` + `run.sh`，Windows 出 `.zip` + `run.bat`，两者都含 CLI fat jar、插件 jars、samples 和 `RUN.md`，并各生成同名 `.sha256` 校验文件。两份产物经 Artifact 汇总后，以 Tag 为版本号一次性发布到同一个 GitHub Release（自动生成 Release Notes）。`release/RELEASE.md` 由发布者在仓库外维护，记录最终 Commit、产物 SHA-256 与实际运行结果；流水线负责生成并上传各平台的 `.sha256` 校验文件。

## 核心与扩展

| 模块                        | 职责                                                                                | 负责人                     |
| --------------------------- | ----------------------------------------------------------------------------------- | -------------------------- |
| `licenselens-spi`         | 公开契约：`DependencySource` / `Policy` / `Decision` / 数据结构，零第三方依赖 | A                          |
| `licenselens-core`        | 扫描调度、策略引擎、报告渲染、许可证快照；内置 Maven 解析器                         | A（Maven 解析器由 C 负责） |
| `licenselens-cli`         | 参数解析、退出码、`URLClassLoader + ServiceLoader` 插件加载                       | C                          |
| `plugins/licenselens-npm` | 独立扩展：npm `package-lock.json` v1/v2/v3 解析（已合入 `master`）                | B                          |
| `plugins/licenselens-go`  | 独立扩展：Go `go.mod` 解析（已合入 `master`，40 个契约测试）                     | B                          |
| `plugins/licenselens-python` | 独立扩展：Python `requirements.txt` / `pyproject.toml` / `uv.lock` / `environment.yml` / `conda-lock.yml` 解析（已合入 `master`，77 个契约测试） | C |
| `distribution`            | 统一装配 CLI 与插件 jar 到 `target/dist/`，供本地运行和发布打包复用                | C                          |
| `licenselens-it`          | 基于装配产物的 CLI 插件集成测试：T7/T8 与加载失败降级                              | —                          |

扩展只依赖 `licenselens-spi`，pom 中不得出现 `licenselens-core`。接入方式：在扩展 jar 的 `META-INF/services/edu.course.licenselens.spi.DependencySource` 中声明实现类全限定名，并把 jar 放入 `--plugins` 指定目录（只扫描该目录下的一级 `*.jar`）；根 reactor 的 `distribution` 模块会自动完成这一步。禁用则移走 jar。CLI 每次运行都重新加载插件目录，无需重启；插件类加载器在每次扫描结束后关闭。核验“核心源码不变”的方法：对比接入前后 `licenselens-core/` 与 `licenselens-cli/` 的 Git 历史，应无改动。

接口契约、注册规则、错误约定与兼容策略见 `docs/CONTRACT.md`。

## 样例

| 路径 | 说明 |
| --- | --- |
| `samples/demo-maven/pom.xml` | Maven 基础样例，覆盖多种许可证风险等级 |
| `samples/demo-npm/package-lock.json` | 真实 npm 生成的 lockfileVersion 3，CLI 可直接扫描 |
| `samples/demo-npm/package-lock.v1.json` | v1 格式 fixture，npm 契约测试加载；CLI 演示需复制并改名为 `package-lock.json` |
| `samples/demo-npm/package-lock.v2.json` | v2 格式 fixture，同上 |
| `samples/demo-go/go.mod` | 真实 `go mod tidy` 产出，直接依赖与 `// indirect` 分块，供 Go 扩展扫描 |
| `samples/demo-go/go.single-require.mod` | 单行 require 与 `/v8` 主版本后缀变体；CLI 演示需复制并改名为 `go.mod` |
| `samples/edge/empty.xml` | 没有 `<dependencies>` 的 Maven 清单（T3 空输入） |
| `samples/edge/bad-pom.xml` | 未闭合的 XML，用于 T6 的语法错误与行号断言 |
| `samples/edge/placeholder-pom.xml` | 坐标是 `${...}` 占位符，验证原样保留与 UNKNOWN 处理（T4） |
| `samples/edge/management-pom.xml` | 只有 `dependencyManagement` 条目，验证不计入依赖总数 |
| `samples/edge/bad-lock.json` | 未闭合的 JSON；CLI 需复制为 `package-lock.json` 才返回退出码 3，原名会返回 4 |
| `samples/edge/bad-go.mod` | Go 格式错误 fixture，Go 契约测试使用；CLI 演示需复制并改名为 `go.mod` |
| `samples/edge/empty-go.mod` | Go 空清单 fixture，Go 契约测试使用 |
| `samples/demo-python/requirements.txt` | Python 依赖样例：固定版本、范围约束、行尾注释 |
| `samples/demo-python/pyproject.toml` | Python PEP 621 声明清单样例：`[project].dependencies` 与 `[dependency-groups]` |
| `samples/demo-python/uv.lock` | uv 锁文件样例：根包、直接依赖与 dev 分组；解析结果为完整集合 |
| `samples/demo-python/environment.yml` | conda 声明清单样例：conda 条目（channel、范围约束、build 串）与 `pip:` 子列表 |
| `samples/demo-python/conda-lock.yml` | conda 锁文件样例：`package:` 列表、多平台重复条目与 pip manager |
| `samples/edge/bad-requirements.txt` | Python 格式错误 fixture，第 3 行非法；CLI 扫描返回退出码 3 |
| `samples/edge/bad-pyproject/pyproject.toml` | Python 声明清单格式错误 fixture，第 5 行非法；CLI 扫描返回退出码 3 |
| `samples/edge/bad-environment/environment.yml` | conda 清单格式错误 fixture，第 3 行非法；CLI 扫描返回退出码 3 |
| `samples/demo-online/pom.xml` | `--online` 演示：junit-jupiter 快照一致、guava 许可证来自 parent pom |
| `samples/demo-online/package-lock.json` | `--online` 演示：express / lodash 为 v3 格式的 trimmed fixture，用于展示版本新旧与来源 |
| `samples/demo-online/requirements.txt` | `--online` 演示：requests / numpy 固定版本，展示 PyPI 镜像查询 |
| `samples/demo-online/go.mod` | `--online` 演示：google/uuid 与 stretchr/testify，展示 goproxy / GitHub 查询 |

## 测试与检查

构建即检查：`mvn -B clean verify` 现在构建全部 9 个模块（parent、spi、core、cli、三个插件、`distribution` 与 `licenselens-it`），同时执行编译、测试与 Checkstyle（`verify` 阶段绑定 `maven-checkstyle-plugin:check`）。规则集在 `config/checkstyle/checkstyle.xml`，依据项目代码风格硬约束落的最小集合；课程 L08 原始规则集未随仓库提供，拿到后以 L08 为准替换并单独说明。插件 POM 仍通过 `../../config/checkstyle/checkstyle.xml` 引用，`distribution` 无源码故跳过 Checkstyle。检测到告警即构建失败，不使用 suppression 绕过。

CI 配置在 `.github/workflows/ci.yml`，push / PR 到 `main` 或 `master` 时触发，在 Ubuntu 与 Windows 双平台（matrix，`fail-fast: false`）上执行 `mvn -B clean verify`；该命令已覆盖核心、插件与装配模块。装配后还有一步 smoke：断言各生态基础样例在默认 `./plugins` 下的退出码与终端摘要（T7），并在移走 `plugins/` 后断言三种扩展清单返回 4、内置 Maven 样例仍可用（T8）。`.github/workflows/ci-npm-plugin.yml`、`.github/workflows/ci-go-plugin.yml` 与 `.github/workflows/ci-python-plugin.yml` 分别在 `feat/npm-parser`、`feat/go-parser`、`feat/python-plugin`、`feat/python-uv` 与 `feat/python-conda` 分支的 push 及 PR 到 `master` 时单独验证对应扩展；`.github/workflows/release.yml` 在 `v*` Tag 触发双平台打包。本地命令序列见“快速开始”；远端真实运行记录以 GitHub Actions 页面为准。

测试已就位：根目录 `mvn -B clean verify` 运行 259 个用例（core 57 + cli 42 + npm 39 + Go 40 + Python 77 + it 4），覆盖核心链路、Maven 模块展开、外置快照与 JSON 报告、`--online` 补充章节与离线一致性、三种扩展及其新格式、插件加载错误路径与 CLI 端到端插件接入；同时产出可直接运行的 `distribution/target/dist/`。T7/T8 由 `licenselens-it` 的 JUnit 集成测试与 CI smoke 双平台共同覆盖：插件 jar 放入目录后自动发现并解析样例清单，移走后返回 4，损坏 jar 与服务声明错误的 jar 告警后跳过且不影响正常插件。实际执行结果：一条 `BUILD SUCCESS`，259 个测试全通过。故意改错演示：把报告排序比较器由风险降序改成升序，T1 变红；`git checkout --` 恢复后变绿。

## 协作与贡献入口

问题与改动通过 GitHub Issue / PR 协作。流程：建分支（`feat/*` / `fix/*` / `test/*` / `docs/*`）→ 提交 → 推送 → PR → 指定 Reviewer（B 的扩展由 A 必审）→ 针对具体行为提意见 → 处理后复核 → Squash Merge。契约变更须先改 `CONTRACT.md` 并经三人同意。完整规则见 `docs/LicenseLens分工合作书.md`。

代表性 PR 记录（来自 Git 历史）：PR #2（`chore/pre-dev-setup` → `master`）、PR #3（`feat/cli-maven-parser` → `master`）、PR #5（`feat/npm-parser` → `master`）、PR #6（`feat/go-parser` → `master`）、PR #8（`feat(core): expand licenses.json + Policy 单测` → `master`）、PR #12（跨生态许可证查找 → `master`）、PR #16（`feat/python-uv` → `master`）、PR #22（`fix(core): ScanEngine IOException 分类` → `master`）、PR #24（`refactor(core): polish` → `master`）均已合并。具体 Review 意见、处理与复核结果以对应 GitHub PR 页面为准；本仓库不内嵌评审记录，也不代填成员核验结论。

## 成员贡献与AI核验

| 姓名/学号                 | 本人实质改动及Commit/PR | 审查他人的改动及结果 | 关键决策与AI核验 |
| ------------------------- | ----------------------- | -------------------- | ---------------- |
| zzb/张展博(2024302111213)         | spi 全部 8 接口 + core（ScanEngine、LicenseCatalog 54 条快照、PolicyEngine 两种策略、ReportRenderer/JsonReportRenderer）；PR #8（许可证库 4→42 + Policy 单测 13）、PR #12（跨生态许可证 lookup 三阶段匹配）、PR #22（ScanEngine IOException 分类 FileNotFoundException vs 其他）、PR #24（core polish：ScanStats record + unmodifiableMap + 消息统一）、PR #25（TOCTOU 修复 + NoSuchFileException catch + 全局消息英文） | PR #9（fix/parser-selection-order：ScanEngine 按 id() 字典序选解析器）、PR #10（feat/python-plugin：requirements.txt）、PR #14（CONTRACT.md 澄清：id() 示例、退出码 3 场景） | 退出码五档契约冻结；许可证匹配三阶段（ecosystem:name 精确命中 → 纯 name 回退 → UNKNOWN）；TOCTOU 反模式识别与 NIO/IO 异常继承链陷阱修复（Files.newBufferedReader 抛 NoSuchFileException 非 FileNotFoundException 子类） |
| Hellocmdd/谭博友(2024302111237)   | CLI Main + ExitCode + PluginLoader（URLClassLoader）；distribution 统一装配模块；npm 插件（package-lock v1/v2/v3）；Go 插件（go.mod）；PR #2（pre-dev-setup 脚手架）、PR #5（feat/npm-parser）、PR #6（feat/go-parser）、PR #14（chore/build-distribution：统一装配 + 文档事实同步）、PR #17（加固交付链路 + 声明层审计） | 作为仓库 owner，Review 全部 PR 并 Squash Merge | CLI 子命令契约与退出码冻结；distribution 模块自动装配（无需手工复制 jar）；npm/go 插件 supports() 按文件名精确认领策略 |
| GeneralDXL/段绪礼(2024302111046)  | MavenManifestParser（core 内置解析器，DOM + XXE 防护 + modules 递归展开）；Python 插件（requirements.txt / pyproject.toml / uv.lock / environment.yml / conda-lock.yml，单门面 id="python" 内部派发）；OnlineEnricher（--online 联网补充）；PR #3（feat/cli-maven-parser + T1–T6 测试）、PR #10（feat/python-plugin：requirements.txt）、PR #16（feat/python-uv：四种新格式）、PR #23（feat/online-lookup）、PR #27（--online 写入报告 + samples/demo-online） | PR #12（跨生态许可证查找，Reviewer）、PR #14（CONTRACT.md 澄清，[APPROVED]） | supports() 契约对齐（Review PR #9）；Python 插件内部派发架构（issue #13）；OnlineEnricher 确定性优先：联网补充写入报告独立章节、标注非权威、默认关闭 |

## 许可与已知限制

项目采用 MIT License，理由：课程作业以开放协作为目标，MIT 条款简单、对依赖方限制最少。关键依赖：`org.json`（core 解析 `licenses.json`）、JUnit（测试）与 Maven 插件，均按其各自许可证使用，未在仓库中捆绑第三方二进制；`org.json` 的许可证条款（JSON License 及其历史附加条款）需在发布前核对。

已知限制：`supports()` 对 npm 只认精确文件名 `package-lock.json`，对 Go 只认 `go.mod`，对 Python 认文件名含 `requirement` 的 `.txt/.in/.pip`，以及精确文件名 `pyproject.toml`、`uv.lock`、`environment.yml`/`environment.yaml`、`conda-lock.yml`/`conda-lock.yaml`；`uv.lock` 与 `conda-lock.yml` 按解析后的完整集合报告，不区分直接依赖与传递依赖；`environment.yml` 中 `pip:` 子列表按 PyPI 包（ecosystem `python`）记录，其余条目按 `conda` 记录，conda 包尚未收录 `conda:` 键所以多为 `UNKNOWN`（见 issue #15）；`*.v1.json`、`go.single-require.mod`、`bad-pyproject/`、`bad-environment/` 等 fixture 供契约测试使用，手工演示需复制改名；`licenses.json` 收录 54 条，按 `ecosystem:name` 精确匹配并回退纯名称，未命中才为 `UNKNOWN`；参数错误复用退出码 `2`，契约暂无“用法错误”一档；报告含生成时间，同一输入输出排序确定但字节不一致，跨平台路径分隔符也不同；外置快照只替换匹配表，缺失或非法时回退内置，JSON 报告字段顺序固定但同样含生成时间；Maven 解析器会递归展开 `<modules>` 并按依赖四元组去重，但不解析继承、属性占位符或 `<profiles>`，也不做传递依赖分析；策略选择统一由 `PolicyEngine.select()` 完成；`docs/DESIGN.docx` 已随工程提交，本次发布的版本、Commit、Tag、交付物 SHA-256 与实跑结果见交付包内 `release/RELEASE.md`。当前版本可对 Maven、npm、Go 与 Python 多种清单产出审计报告，不覆盖传递依赖分析与源码扫描；`--online` 是默认关闭的可选补充查询，结果以非权威章节写入报告、不参与判定与退出码，国内源优先并自动回退官方源，受网络状况与 GitHub 速率限制影响。
