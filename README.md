# LicenseLens

开源依赖许可证合规审计器。输入项目的依赖清单，输出带许可证风险判定的 Markdown 或 JSON 报告。

- 仓库地址：[https://github.com/Hellocmdd/LicenseLens](https://github.com/Hellocmdd/LicenseLens)（SSH：`git@github.com:Hellocmdd/LicenseLens.git`）
- 系统设计：`docs/DESIGN.docx`（系统设计文档）、`docs/CONTRACT.md`（扩展契约）、`docs/LicenseLens分工合作书.md`（分工与协作规则）
- 项目状态：**核心链路与三个扩展均已跑通**，当前版本 `v0.3.0`；插件与测试细节见“核心与扩展”“测试与检查”，`--online` 默认关闭且为非权威补充。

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

各样例摘要（`campus` 策略）：

| 清单 | 依赖 | 阻断 | 未知 |
| --- | ---: | ---: | ---: |
| `demo-maven/pom.xml` | 4 | 1 | 0 |
| `demo-npm/package-lock.json` | 1 | 0 | 0 |
| `demo-go/go.mod` | 6 | 0 | 4 |
| `demo-python/requirements.txt` | 3 | 0 | 0 |
| `demo-python/pyproject.toml` / `uv.lock` | 4 | 0 | 1（`pytest` 未收录） |
| `demo-python/environment.yml` | 6 | 0 | 4 |
| `demo-python/conda-lock.yml` | 2 | 0 | 1（conda 包未收录 `conda:` 键，见 issue #15） |

许可证快照 54 条，按 `ecosystem:name` 精确匹配 → 纯名称回退 → `UNKNOWN`，覆盖 Maven / npm / Go / Python。

报告写到 `--out` 指定的路径（默认 `./report.md`）。默认 Markdown 报告按风险降序、同风险按名称升序列出每个依赖的许可证、判定与理由；`--format json` 输出同样排序的 JSON，字段顺序固定，便于 CI 解析。

参数：`--manifest <路径>`（必填）、`--policy campus|permissive-only`（默认 campus）、`--plugins <目录>`（默认 `./plugins`，目录不存在只告警）、`--catalog <路径>`（外置许可证快照，默认内置）、`--format markdown|json`（默认 markdown）、`--out <路径>`（默认 `./report.md`，父目录不存在会自动创建）、`--online`（默认关闭，联网查询注册表并把非权威补充信息写入报告）。

`--online` 在国内源优先的前提下查询注册表：npm 走 `registry.npmmirror.com`、PyPI 先走清华镜像再试阿里云、Maven 走阿里云、Go 走 `goproxy.cn`，均回退官方源；GitHub API 只用于取 Go 模块的许可证。查询时先取最新信息用于版本比较，声明版本与最新不同时再查声明版本的许可证，声明版本未取到才回退最新版本；Maven 的 `<licenses>` 缺失时会沿 `<parent>` 向上查找。每条请求 3 秒超时、失败最多重试两次、同一次运行内按 URL 缓存、最多 4 线程并行；`404` 记为 `NOT_FOUND`，网络错误重试后记为 `OFFLINE`，响应无法解析记为 `UNREADABLE`，未知生态（如 conda）记为 `SKIPPED`。

启用 `--online` 后，报告新增独立的“在线补充（非权威）”章节（Markdown）或 `online` 对象（JSON），包含声明版本、在线许可证、与快照的一致性（一致 / 不一致 / 无法比对）、最新版本与版本状态（已最新 / 有新版本 / 无法比较）、来源、状态与备注。该章节只作为参考，不参与判定、排序与退出码；`--online` 关闭时报告不含任何在线内容，输出与纯离线模式逐字节一致。

退出码：`0` 正常 / `1` 存在阻断依赖 / `2` 清单文件不存在 / `3` 清单语法错误 / `4` 无可用解析器。参数错误（缺值、未知参数、未知策略、未知报告格式）当前也返回 `2`——契约退出码表暂无"用法错误"一档。详见 `docs/CONTRACT.md`。

交付物运行方式写在仓库外的 `release/RELEASE.md`（发布阶段创建），不纳入仓库提交。

推送 `v*` 版本的 Tag 会触发 `.github/workflows/release.yml`：在 Ubuntu 与 Windows 双平台上分别构建并打包平台专属发行物——Linux 出 `.tar.gz` + `run.sh`，Windows 出 `.zip` + `run.bat`，两者都含 CLI fat jar、插件 jars、samples 和 `RUN.md`，并各生成同名 `.sha256` 校验文件。两份产物经 Artifact 汇总后，以 Tag 为版本号一次性发布到同一个 GitHub Release（自动生成 Release Notes）。`release/RELEASE.md` 由发布者在仓库外维护，记录最终 Commit、产物 SHA-256 与实际运行结果；流水线负责生成并上传各平台的 `.sha256` 校验文件。

## 核心与扩展

| 模块                        | 职责                                                                                | 负责人                     |
| --------------------------- | ----------------------------------------------------------------------------------- | -------------------------- |
| `licenselens-spi`         | 公开契约：`DependencySource` / `Policy` / `Decision` / 数据结构，零第三方依赖 | B 起草公开契约，A 在 core 管线中整合 |
| `licenselens-core`        | 扫描调度、策略引擎、报告渲染、许可证快照；内置 Maven 解析器                         | A（C 主责 Maven 解析器；B 贡献 modules 展开等交付加固） |
| `licenselens-cli`         | 参数解析、退出码、`URLClassLoader + ServiceLoader` 插件加载                       | B（入口与插件加载）/ C（`--online` 及相关参数校验） |
| `plugins/licenselens-npm` | 独立扩展：npm `package-lock.json` v1/v2/v3 解析（已合入 `master`）                | B                          |
| `plugins/licenselens-go`  | 独立扩展：Go `go.mod` 解析（已合入 `master`，40 个契约测试）                     | B                          |
| `plugins/licenselens-python` | 独立扩展：Python `requirements.txt` / `pyproject.toml` / `uv.lock` / `environment.yml` / `conda-lock.yml` 解析（已合入 `master`，77 个契约测试） | C |
| `distribution`            | 统一装配 CLI 与插件 jar 到 `target/dist/`，供本地运行和发布打包复用                | B                          |
| `licenselens-it`          | 基于装配产物的 CLI 插件集成测试：T7/T8 与加载失败降级                              | B                          |

扩展只依赖 `licenselens-spi`，pom 中不得出现 `licenselens-core`。接入方式：在扩展 jar 的 `META-INF/services/edu.course.licenselens.spi.DependencySource` 中声明实现类全限定名，并把 jar 放入 `--plugins` 指定目录（只扫描该目录下的一级 `*.jar`）；根 reactor 的 `distribution` 模块会自动完成这一步。禁用则移走 jar。CLI 每次运行都重新加载插件目录，无需重启；插件类加载器在每次扫描结束后关闭。核验“新增生态接入不改核心”的方法：对比该插件接入前后的 `licenselens-core/` 与 `licenselens-cli/` Git 历史，应无因接入该插件而产生的改动；后续独立的交付加固提交另行核对。

新增插件的实操步骤见下一节；接口契约、注册规则、错误约定与兼容策略见 `docs/CONTRACT.md`。

## 外部开发者如何新增清单插件

唯一扩展点是 `DependencySource`；策略、报告格式和 `--online` 不是插件点，Maven 为 core 内置。新增清单格式不改 core/cli：产出一个只依赖 `licenselens-spi` 的 jar，按 SPI 声明解析器，再放入 `--plugins` 目录。

### 1. 模块与依赖

```text
plugins/licenselens-<eco>/
├─ pom.xml
├─ src/main/java/.../<Eco>ManifestParser.java
├─ src/main/resources/META-INF/services/edu.course.licenselens.spi.DependencySource
└─ src/test/java/.../<Eco>ManifestParserTest.java
```

编译依赖只允许 `edu.course:licenselens-spi:0.1.0-SNAPSHOT`，JUnit 限 `test` 范围；不得依赖 core/cli 或 import 其包。独立仓库先在本项目根目录安装 parent 与 spi：

```bash
mvn -B -N install
mvn -B -pl licenselens-spi install -DskipTests
```

要随本仓库发布时，才把模块加入根 `pom.xml` 的 `<modules>`，并在 `distribution/pom.xml` 增加 `artifactItem`。

### 2. 实现与注册

实现 `DependencySource` 的 `id()` / `supports(ManifestRef)` / `parse(Path)`；签名和 `Dependency` 四元组见 `docs/CONTRACT.md` 1.1。要点：

- `id()` 唯一；`maven` / `npm` / `go` / `python` / `python-uv` / `python-conda` 已占用。CLI 按 `id()` 字典序取第一个 `supports()` 为 `true` 的解析器。
- `supports()` 用 `fileName` 和首行特征窄范围认领，避免与现有插件重叠；不应抛异常。
- `parse()` 按声明顺序返回 `List<Dependency>`，无依赖返回 `List.of()`；不判许可证、策略，不联网。路径不存在抛 `FILE_NOT_FOUND`（退出码 2），语法错误抛 `PARSE_ERROR` 并给出行号（退出码 3）；无解析器由 core 抛 `UNSUPPORTED_FORMAT`（退出码 4）。

在 jar 内保留 `src/main/resources/META-INF/services/edu.course.licenselens.spi.DependencySource`，每行一个实现类全限定名：

```text
edu.course.licenselens.eco.EcoManifestParser
```

类必须 `public` 且有公开无参构造器；一个 jar 可声明多个 provider（Python 的三个 provider 分别认领 `requirements.txt`、`pyproject.toml` / `uv.lock`、`environment.yml` / `conda-lock.yml`）。

### 3. 测试、构建与接入

契约测试覆盖 `id()`、`supports()`、`parse()`、字段值、空清单、边界格式、错误码与行号，不依赖 core；示例见 `plugins/licenselens-npm/src/test/`。

```bash
mvn -B -f plugins/licenselens-<eco>/pom.xml clean verify
jar tf plugins/licenselens-<eco>/target/licenselens-<eco>-0.1.0-SNAPSHOT.jar \
  | grep META-INF/services/edu.course.licenselens.spi.DependencySource
java -jar distribution/target/dist/licenselens-cli.jar scan \
  --manifest <你的样例清单路径> \
  --plugins plugins/licenselens-<eco>/target
```

`--plugins` 只扫一级 `*.jar`（行为见“快速开始”）；也可把 jar 放入 `distribution/target/dist/plugins/` 使用默认目录。验收：自动发现、移走 jar 后外部生态返回 4、内置 Maven 仍可扫描、损坏 jar 告警跳过；插件接入前后 core/cli 无因该插件产生的改动。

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

`mvn -B clean verify` 构建全部 9 个 Maven project（parent、spi、core、cli、三个插件、`distribution`、`licenselens-it`），执行测试与 Checkstyle。规则集为 `config/checkstyle/checkstyle.xml` 最小集合（L08 原件未提供；插件 POM 引用同一文件，`distribution` 无源码跳过），有告警即失败。

主 CI：`.github/workflows/ci.yml` 在 push / PR 到 `main` / `master` 时于 Ubuntu / Windows 跑 `mvn -B clean verify`，并做 T7/T8 smoke。插件 CI：npm / go 在对应 `feat/*` 分支 push / PR 触发；Python 在三条 `feat/*` 分支 push 及 PR 到 `master` 触发。`release.yml` 由 `v*` Tag 触发。远端记录以 GitHub Actions 页面为准。

本地实测 `BUILD SUCCESS`：259 tests（core 57 + cli 42 + npm 39 + Go 40 + Python 77 + it 4），0 failures / errors。覆盖核心链路、modules 展开、外置快照与 JSON、`--online` 离线一致性、三扩展、插件加载错误路径和 CLI 端到端。T7/T8 同时由 `licenselens-it` 与 CI smoke 覆盖。故意改错：反转 `ReportRenderer.SORTER` 风险序 → T1 红 → 恢复绿。

## 协作与贡献入口

问题与改动通过 GitHub Issue / PR 协作。流程：建分支（`feat/*` / `fix/*` / `test/*` / `docs/*` / `chore/*`）→ 提交 → 推送 → PR → 指定 Reviewer（扩展 PR 由 A 必审，其余 PR 至少 1 名非作者审查）→ 针对具体行为提意见 → 处理后复核 → Squash Merge。契约变更须先改 `CONTRACT.md` 并经三人同意。完整规则见 `docs/LicenseLens分工合作书.md`。

代表性 PR（来自 Git 历史）：#2 脚手架、#3 CLI/Maven、#5 npm、#6 Go、#8 许可证库、#12 跨生态 lookup、#14 distribution、#16 Python uv、#17 交付加固、#23/#27 `--online`、#28 demo-online 均已合并；其余见 Git 历史。具体 Review 意见、处理与复核结果以 GitHub PR 页面为准，本仓库不代填成员核验结论。

## 成员贡献与AI核验

| 姓名/学号                 | 本人实质改动及Commit/PR | 审查他人的改动及结果 | 关键决策与AI核验 |
| ------------------------- | ----------------------- | -------------------- | ---------------- |
| zzb/张展博(2024302111213)         | core 扫描管线（ScanEngine、LicenseCatalog 初始实现、CampusPolicy / PermissiveOnlyPolicy、ReportRenderer）；`1fef27c` 含 CLI / npm / Go 早期骨架整合；PR #8（许可证库 4→42 + Policy 单测 13）、PR #12（跨生态许可证 lookup 三阶段匹配）、PR #22（ScanEngine IOException 分类 FileNotFoundException vs 其他）、PR #24（core polish：ScanStats record + unmodifiableMap + 消息统一）、PR #25（TOCTOU 修复 + NoSuchFileException catch + 全局消息英文） | PR #9（fix/parser-selection-order：ScanEngine 按 id() 字典序选解析器）、PR #10（feat/python-plugin：requirements.txt）、PR #14（CONTRACT.md 澄清：id() 示例、退出码 3 场景） | 退出码五档契约冻结；许可证匹配三阶段（ecosystem:name 精确命中 → 纯 name 回退 → UNKNOWN）；TOCTOU 反模式识别与 NIO/IO 异常继承链陷阱修复（Files.newBufferedReader 抛 NoSuchFileException 非 FileNotFoundException 子类） |
| Hellocmdd/谭博友(2024302111237)   | SPI 公开契约与 `CONTRACT.md` 初稿（`f7580be`）；CLI Main + ExitCode + PluginLoader（URLClassLoader）；distribution 统一装配模块、CI / release；npm 插件（package-lock v1/v2/v3）；Go 插件（go.mod）；core 交付加固：Maven modules 递归展开与去重（`15a6046`，含 3 个测试）、外置许可证快照（`a112220`）、确定性 JSON 报告（`dd6f8ce`）、UTF-8 与流式首行读取（`22e5575`）、策略选择与退出码映射（`2f731d7`）；按 Review 意见修 Python 插件（`2240aeb`）；`licenselens-it`（`3deff3f`）；PR #2（pre-dev-setup 脚手架）、PR #5（feat/npm-parser）、PR #6（feat/go-parser）、PR #14（chore/build-distribution：统一装配 + 文档事实同步）、PR #17（加固交付链路 + 声明层审计） | 作为仓库 owner，Review 全部 PR 并 Squash Merge | CLI 子命令契约与退出码冻结；distribution 模块自动装配（无需手工复制 jar）；npm/go 插件 supports() 按文件名精确认领；modules 递归展开按依赖四元组去重并防循环 |
| GeneralDXL/段绪礼(2024302111046)  | MavenManifestParser 基础解析与 XML 边界修正（`a6ce9b8`、`23fb4bc`，PR #3）；解析器按 `id()` 字典序选择（`f819e5a`）、CLI 参数错误校验（`b5420d3`）与 T3/T4 边界用例（`36922d0`）；Python 插件（requirements.txt / pyproject.toml / uv.lock / environment.yml / conda-lock.yml，按文件名由 `python` / `python-uv` / `python-conda` 三个 provider 分别认领）；OnlineEnricher（--online 联网补充）；PR #10（feat/python-plugin：requirements.txt）、PR #16（feat/python-uv：四种新格式）、PR #23（feat/online-lookup）、PR #27（在线补充写入报告并提升查询质量）、PR #28（新增 samples/demo-online 并同步 v0.3.0 文档） | PR #12（跨生态许可证查找，Reviewer）、PR #14（CONTRACT.md 澄清，[APPROVED]） | supports() 契约对齐（Review PR #9）；Python 插件按文件名分开注册；OnlineEnricher 确定性优先：联网补充写入报告独立章节、标注非权威、默认关闭 |

## 许可与已知限制

项目采用 MIT License，理由：课程作业以开放协作为目标，MIT 条款简单、对依赖方限制最少。关键依赖：`org.json`（core 解析 `licenses.json`）、JUnit（测试）与 Maven 插件，均按其各自许可证使用，未在仓库中捆绑第三方二进制；`org.json` 的许可证条款（JSON License 及其历史附加条款）需在发布前核对。

已知限制：

- `supports()` 认领范围：npm 精确 `package-lock.json`；Go 精确 `go.mod`；Python 为含 `requirement` 的 `.txt/.in/.pip`，以及 `pyproject.toml`、`uv.lock`、`environment.yml`/`.yaml`、`conda-lock.yml`/`.yaml`。
- `uv.lock` / `conda-lock.yml` 报告完整集合，不区分直接与传递依赖；`environment.yml` 的 `pip:` 子列表按 ecosystem `python`，其余按 `conda`，conda 尚未收录 `conda:` 键，多为 `UNKNOWN`（issue #15）。
- fixture（`*.v1.json`、`go.single-require.mod`、`bad-pyproject/`、`bad-environment/`）供契约测试使用，手工演示需复制改名。
- `licenses.json` 54 条，按 `ecosystem:name` 精确匹配后回退纯名称，未命中为 `UNKNOWN`；外置 catalog 缺失或非法时回退内置；JSON 字段顺序固定但同样含生成时间。
- 参数错误复用退出码 `2`，契约无“用法错误”档；报告含生成时间，排序确定但字节不一致，跨平台路径分隔符也不同。
- Maven 展开 `<modules>` 并按四元组去重，但不解析继承、属性占位符或 `<profiles>`，不做传递依赖；策略统一由 `PolicyEngine.select()` 选择。
- `--online` 默认关闭、非权威、不参与判定与退出码，受网络状况与 GitHub 速率限制影响。
- 发布版本、Commit、Tag、SHA-256 与实跑结果见仓库外 `release/RELEASE.md`；`docs/DESIGN.docx` 已随工程提交。
