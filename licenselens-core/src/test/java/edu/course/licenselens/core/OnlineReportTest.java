package edu.course.licenselens.core;

import edu.course.licenselens.spi.Decision;
import edu.course.licenselens.spi.Dependency;
import edu.course.licenselens.spi.LicenseInfo;
import edu.course.licenselens.spi.RiskLevel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 在线补充信息的报告渲染测试。
 */
class OnlineReportTest {

    private static final List<ReportRenderer.ScanRow> ROWS = List.of(
            row("npm", "lodash", "3.10.1", "MIT", RiskLevel.PERMISSIVE),
            row("npm", "express", "5.3.0", "MIT", RiskLevel.PERMISSIVE));

    private static final CampusPolicy POLICY = new CampusPolicy();

    @Test
    @DisplayName("Markdown：有在线数据时追加非权威章节，并按依赖名排序")
    void shouldAppendMarkdownOnlineSection() {
        OnlineInfo online = new OnlineInfo("2026-12-07T12:00:00Z", List.of(
                onlineRow("npm:express", "5.3.0", "MIT", "SAME", "5.3.0", "CURRENT", "npmmirror", "OK", ""),
                onlineRow("npm:lodash", "3.10.1", "MIT", "SAME", "4.17.21", "OUTDATED", "npmmirror", "OK", "")));

        String report = new ReportRenderer().render(ROWS, POLICY, "package-lock.json", online);

        assertTrue(report.contains("## 在线补充（非权威）"));
        assertTrue(report.contains("2026-12-07T12:00:00Z"));
        assertTrue(report.contains("npmmirror"));
        String section = report.substring(report.indexOf("## 在线补充"));
        int express = section.indexOf("npm:express");
        int lodash = section.indexOf("npm:lodash");
        assertTrue(express >= 0 && express < lodash, "在线表格应按依赖名升序");
        assertTrue(section.contains("有新版本"));
        assertTrue(section.contains("已最新"));
    }

    @Test
    @DisplayName("Markdown：没有在线数据时不出现该章节，输出与旧版一致")
    void shouldKeepMarkdownUnchangedWithoutOnlineData() {
        String plain = new ReportRenderer().render(ROWS, POLICY, "package-lock.json");
        String withEmpty = new ReportRenderer().render(ROWS, POLICY, "package-lock.json", OnlineInfo.empty());

        assertEquals(withoutTimestamp(plain), withoutTimestamp(withEmpty));
        assertFalse(plain.contains("在线补充"));
    }

    @Test
    @DisplayName("JSON：有在线数据时输出 online 对象，且声明为非权威")
    void shouldAppendJsonOnlineBlock() {
        OnlineInfo online = new OnlineInfo("2026-12-07T12:00:00Z", List.of(
                onlineRow("npm:lodash", "3.10.1", "MIT", "DIFFERENT", "4.17.21", "OUTDATED",
                        "npmmirror", "OK", "许可证来自 parent pom")));

        String json = new JsonReportRenderer().render(ROWS, POLICY, "package-lock.json", online);

        assertTrue(json.contains("\"online\": {"));
        assertTrue(json.contains("\"authoritative\": false"));
        assertTrue(json.contains("\"dependency\": \"npm:lodash\""));
        assertTrue(json.contains("\"licenseStatus\": \"DIFFERENT\""));
        assertTrue(json.contains("\"versionStatus\": \"OUTDATED\""));
        assertTrue(json.contains("\"note\": \"许可证来自 parent pom\""));
        assertTrue(json.indexOf("\"online\"") < json.indexOf("\"result\""));
    }

    @Test
    @DisplayName("JSON：没有在线数据时不输出 online 键，输出与旧版一致")
    void shouldKeepJsonUnchangedWithoutOnlineData() {
        String plain = new JsonReportRenderer().render(ROWS, POLICY, "package-lock.json");
        String withEmpty = new JsonReportRenderer().render(ROWS, POLICY, "package-lock.json", OnlineInfo.empty());

        assertEquals(withoutTimestamp(plain), withoutTimestamp(withEmpty));
        assertFalse(plain.contains("\"online\""));
    }

    private static String withoutTimestamp(String report) {
        return report.replaceAll("\\*\\*生成时间\\*\\*: [^\\n]+", "**生成时间**: <ts>")
                .replaceAll("\"generatedAt\": \"[^\"]+\"", "\"generatedAt\": \"<ts>\"");
    }

    private static ReportRenderer.ScanRow row(String ecosystem, String name, String version,
                                              String spdx, RiskLevel risk) {
        Dependency dep = new Dependency(ecosystem, name, version, "runtime");
        LicenseInfo license = new LicenseInfo(spdx, spdx, risk);
        Decision decision = new Decision(true, false, "允许");
        return new ReportRenderer.ScanRow(dep, license, decision);
    }

    private static OnlineRow onlineRow(String dependency, String declared, String license,
                                       String licenseStatus, String latest, String versionStatus,
                                       String source, String status, String note) {
        return new OnlineRow(dependency, declared, license, licenseStatus, latest,
                versionStatus, source, status, note);
    }
}
