package edu.course.licenselens.cli;

import edu.course.licenselens.core.OnlineInfo;
import edu.course.licenselens.core.OnlineRow;
import edu.course.licenselens.spi.Dependency;
import edu.course.licenselens.spi.LicenseInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * 把联网查询结果组装成报告用的 {@link OnlineInfo}。
 * <p>
 * 负责三件报告需要、但查询本身不关心的事：补上清单里的声明版本、
 * 与本地快照的许可证做比对、以及按语义化版本判断"是否已是最新"。
 */
final class OnlineInfoBuilder {

    private OnlineInfoBuilder() {
    }

    /**
     * @param dependencies 清单解析出的依赖（顺序与查询结果一致）
     * @param rows         联网查询结果
     * @param lookup       本地快照查询（用于比对许可证）
     * @param fetchedAt    抓取时间（ISO-8601）
     * @return 报告用的在线补充信息
     */
    static OnlineInfo build(List<Dependency> dependencies, List<OnlineEnricher.Row> rows,
                            Function<Dependency, LicenseInfo> lookup, String fetchedAt) {
        if (rows.isEmpty()) {
            return OnlineInfo.empty();
        }
        Map<String, Dependency> byKey = new HashMap<>();
        for (Dependency dep : dependencies) {
            byKey.put(key(dep), dep);
        }

        List<OnlineRow> result = new ArrayList<>(rows.size());
        for (OnlineEnricher.Row row : rows) {
            Dependency dep = byKey.get(row.dependency());
            String declaredVersion = dep == null ? "" : dep.version();
            String catalogLicense = dep == null ? "" : lookup.apply(dep).spdxId();
            result.add(new OnlineRow(
                    row.dependency(),
                    declaredVersion,
                    row.license(),
                    licenseStatus(row, catalogLicense),
                    row.latestVersion(),
                    versionStatus(row, declaredVersion),
                    row.source(),
                    row.status(),
                    row.note()));
        }
        return new OnlineInfo(fetchedAt, result);
    }

    private static String key(Dependency dep) {
        return dep.ecosystem().toLowerCase(Locale.ROOT) + ":" + dep.name();
    }

    /**
     * 在线许可证与本地快照比对；在线查询失败或任一为空时记为 UNAVAILABLE。
     */
    static String licenseStatus(OnlineEnricher.Row row, String catalogLicense) {
        if (!"OK".equals(row.status()) || row.license().isBlank() || catalogLicense == null
                || catalogLicense.isBlank()) {
            return "UNAVAILABLE";
        }
        return baseLicense(row.license()).equalsIgnoreCase(baseLicense(catalogLicense))
                ? "SAME" : "DIFFERENT";
    }

    /**
     * 去掉 {@code -only} / {@code -or-later} / {@code +} 后再比较，避免同一许可证因写法不同被误判为不一致。
     */
    private static String baseLicense(String license) {
        String text = license.trim();
        if (text.endsWith("+")) {
            text = text.substring(0, text.length() - 1);
        }
        if (text.endsWith("-only")) {
            text = text.substring(0, text.length() - "-only".length());
        } else if (text.endsWith("-or-later")) {
            text = text.substring(0, text.length() - "-or-later".length());
        }
        return text.trim();
    }

    /**
     * 用语义化版本比较声明版本与注册表最新版本。
     */
    static String versionStatus(OnlineEnricher.Row row, String declaredVersion) {
        String declared = OnlineEnricher.declaredVersion(declaredVersion);
        String latest = OnlineEnricher.declaredVersion(row.latestVersion());
        if (!"OK".equals(row.status()) || declared.isBlank() || latest.isBlank()) {
            return "UNKNOWN";
        }
        int cmp = OnlineEnricher.compareVersions(declared, latest);
        if (cmp == 0) {
            return "CURRENT";
        }
        return cmp < 0 ? "OUTDATED" : "UNKNOWN";
    }
}
