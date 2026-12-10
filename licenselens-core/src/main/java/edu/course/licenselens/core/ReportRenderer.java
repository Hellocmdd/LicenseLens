package edu.course.licenselens.core;

import edu.course.licenselens.spi.Decision;
import edu.course.licenselens.spi.Dependency;
import edu.course.licenselens.spi.LicenseInfo;
import edu.course.licenselens.spi.Policy;
import edu.course.licenselens.spi.RiskLevel;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Markdown 报告渲染器。
 * <p>
 * 关键要求：**确定性排序**——同一输入输出顺序一致（报告含生成时间，字节不完全一致），保证测试可 diff。
 * 排序规则：风险降序（STRONG_COPYLEFT → WEAK_COPYLEFT → PERMISSIVE → UNKNOWN），
 * 同风险内名称升序（按 {@code Dependency::name}）。
 */
public class ReportRenderer {

    private static final List<RiskLevel> RISK_ORDER = List.of(
            RiskLevel.STRONG_COPYLEFT,
            RiskLevel.WEAK_COPYLEFT,
            RiskLevel.PERMISSIVE,
            RiskLevel.UNKNOWN
    );

    static final Comparator<ScanRow> SORTER =
            Comparator.comparingInt((ScanRow r) -> RISK_ORDER.indexOf(r.license().risk()))
                    .thenComparing(r -> r.dep().name());

    /**
     * 一行报告数据。
     */
    public record ScanRow(Dependency dep, LicenseInfo license, Decision decision) {}

    /**
     * 报告摘要统计。两个 Renderer 共用，避免各自重复实现 stream filter。
     *
     * @param total   依赖总数
     * @param blocked 阻断数（decision.allowed() = false）
     * @param warned  警告数（decision.warning() = true）
     * @param unknown 未知许可证数（risk = UNKNOWN）
     */
    record ScanStats(int total, long blocked, long warned, long unknown) {

        static ScanStats from(List<ScanRow> rows) {
            int total = rows.size();
            long blocked = rows.stream().filter(r -> !r.decision().allowed()).count();
            long warned = rows.stream().filter(r -> r.decision().warning()).count();
            long unknown = rows.stream().filter(r -> r.license().risk() == RiskLevel.UNKNOWN).count();
            return new ScanStats(total, blocked, warned, unknown);
        }
    }

    /**
     * 渲染完整 Markdown 报告。
     *
     * @param rows     扫描结果行（排序在此方法内完成）
     * @param policy   使用的策略
     * @param manifest 清单文件路径
     * @return Markdown 字符串
     */
    public String render(List<ScanRow> rows, Policy policy, String manifest) {
        return render(rows, policy, manifest, OnlineInfo.empty());
    }

    /**
     * 渲染完整 Markdown 报告，并按需附上在线补充章节。
     *
     * @param rows     扫描结果行
     * @param policy   使用的策略
     * @param manifest 清单文件路径
     * @param online   在线补充信息；{@link OnlineInfo#empty()} 表示不输出该章节
     * @return Markdown 字符串
     */
    public String render(List<ScanRow> rows, Policy policy, String manifest, OnlineInfo online) {
        List<ScanRow> sorted = new ArrayList<>(rows);
        sorted.sort(SORTER);

        ScanStats stats = ScanStats.from(sorted);

        StringBuilder sb = new StringBuilder();
        sb.append("# LicenseLens 审计报告\n\n");
        sb.append("**清单**: ").append(manifest).append("\n");
        sb.append("**策略**: ").append(policy.id()).append("\n");
        sb.append("**生成时间**: ").append(Instant.now()).append("\n\n");

        sb.append("## 摘要\n\n");
        sb.append("| 指标 | 数值 |\n|---|---|\n");
        sb.append("| 依赖总数 | ").append(stats.total()).append(" |\n");
        sb.append("| 阻断依赖 | ").append(stats.blocked()).append(" |\n");
        sb.append("| 警告依赖 | ").append(stats.warned()).append(" |\n");
        sb.append("| 未知许可证 | ").append(stats.unknown()).append(" |\n\n");

        sb.append("## 详细结果\n\n");
        sb.append("| 风险 | 依赖 | 许可证 | 策略决策 | 理由 |\n");
        sb.append("|---|---|---|---|---|\n");
        for (ScanRow row : sorted) {
            Dependency dep = row.dep();
            LicenseInfo lic = row.license();
            Decision dec = row.decision();
            String risk = lic.risk().name();
            String status = dec.allowed() ? (dec.warning() ? "⚠️ 警告" : "✅ 通过") : "❌ 阻断";
            String licenseDisplay = lic.spdxId() != null ? lic.spdxId() : lic.name();
            sb.append("| ").append(risk)
                    .append(" | ").append(dep.name()).append(":").append(dep.version())
                    .append(" | ").append(licenseDisplay)
                    .append(" | ").append(status)
                    .append(" | ").append(dec.reason())
                    .append(" |\n");
        }
        sb.append("\n");

        if (stats.blocked() > 0) {
            sb.append("## ⚠️ 审计未通过\n\n");
            sb.append("存在 ").append(stats.blocked()).append(" 个阻断依赖，请在合并或发布前处理。\n");
        } else {
            sb.append("## ✅ 审计通过\n\n");
            sb.append("所有依赖符合策略要求。\n");
        }

        appendOnlineSection(sb, online);

        return sb.toString();
    }

    /**
     * 追加"在线补充（非权威）"章节；没有在线数据时什么都不写，保证离线报告字节不变。
     */
    private static void appendOnlineSection(StringBuilder sb, OnlineInfo online) {
        if (online == null || online.isEmpty()) {
            return;
        }
        List<OnlineRow> sorted = new ArrayList<>(online.rows());
        sorted.sort(Comparator.comparing(OnlineRow::dependency).thenComparing(OnlineRow::declaredVersion));
        List<String> sources = sorted.stream()
                .map(OnlineRow::source)
                .filter(source -> !source.isBlank())
                .distinct()
                .sorted()
                .toList();

        sb.append("\n## 在线补充（非权威）\n\n");
        sb.append("- 抓取时间：").append(online.fetchedAt()).append("\n");
        sb.append("- 数据来源：").append(sources.isEmpty() ? "-" : String.join("、", sources)).append("\n");
        sb.append("- 说明：在线信息来自公共注册表，仅供人工核对；不参与策略判定与退出码，审计结论以本地快照为准。\n\n");
        sb.append("| 依赖 | 声明版本 | 在线许可证 | 快照比对 | 最新版本 | 版本状态 | 来源 | 状态 |\n");
        sb.append("|---|---|---|---|---|---|---|---|\n");
        for (OnlineRow row : sorted) {
            sb.append("| ").append(cell(row.dependency()))
                    .append(" | ").append(cell(blankAs(row.declaredVersion())))
                    .append(" | ").append(cell(licenseText(row)))
                    .append(" | ").append(cell(licenseStatusText(row.licenseStatus())))
                    .append(" | ").append(cell(blankAs(row.latestVersion())))
                    .append(" | ").append(cell(versionStatusText(row.versionStatus())))
                    .append(" | ").append(cell(blankAs(row.source())))
                    .append(" | ").append(cell(statusText(row.status())))
                    .append(" |\n");
        }
        sb.append("\n");
    }

    private static String licenseText(OnlineRow row) {
        if (!"OK".equals(row.status())) {
            return "-";
        }
        String license = row.license().isBlank() ? "未声明" : row.license();
        return row.note().isBlank() ? license : license + "（" + row.note() + "）";
    }

    private static String licenseStatusText(String status) {
        return switch (status) {
            case "SAME" -> "✅ 一致";
            case "DIFFERENT" -> "⚠️ 不一致";
            default -> "-";
        };
    }

    private static String versionStatusText(String status) {
        return switch (status) {
            case "CURRENT" -> "已最新";
            case "OUTDATED" -> "有新版本";
            default -> "-";
        };
    }

    private static String statusText(String status) {
        return switch (status) {
            case "OK" -> "OK";
            case "NOT_FOUND" -> "未找到";
            case "OFFLINE" -> "不可达";
            case "UNREADABLE" -> "无法解析";
            case "SKIPPED" -> "不支持该生态";
            default -> status;
        };
    }

    private static String blankAs(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private static String cell(String value) {
        return value.replace("|", "\\|");
    }
}
