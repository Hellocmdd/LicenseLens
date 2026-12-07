package edu.course.licenselens.core;

/**
 * 一条依赖的在线补充信息（非权威）。
 * <p>
 * 只由 CLI 的 {@code --online} 填充，参与报告渲染但不参与策略判定与退出码；
 * 关闭联网时报告里没有任何在线字段，离线产物保持确定性。
 *
 * @param dependency      依赖标识（{@code 生态:名称}）
 * @param declaredVersion 清单里声明的版本
 * @param license         注册表返回并归一后的 SPDX 标识，未查到为空串
 * @param licenseStatus   与本地快照的比对结果：SAME / DIFFERENT / UNAVAILABLE
 * @param latestVersion   注册表最新版本
 * @param versionStatus   版本状态：CURRENT / OUTDATED / UNKNOWN
 * @param source          数据来源（如 npmmirror、PyPI、Aliyun Maven、GitHub）
 * @param status          OK / NOT_FOUND / OFFLINE / UNREADABLE / SKIPPED
 * @param note            补充说明（如“许可证来自 parent pom”）
 */
public record OnlineRow(
        String dependency,
        String declaredVersion,
        String license,
        String licenseStatus,
        String latestVersion,
        String versionStatus,
        String source,
        String status,
        String note) {

    public OnlineRow {
        dependency = emptyIfNull(dependency);
        declaredVersion = emptyIfNull(declaredVersion);
        license = emptyIfNull(license);
        licenseStatus = emptyIfNull(licenseStatus);
        latestVersion = emptyIfNull(latestVersion);
        versionStatus = emptyIfNull(versionStatus);
        source = emptyIfNull(source);
        status = emptyIfNull(status);
        note = emptyIfNull(note);
    }

    private static String emptyIfNull(String value) {
        return value == null ? "" : value;
    }
}
