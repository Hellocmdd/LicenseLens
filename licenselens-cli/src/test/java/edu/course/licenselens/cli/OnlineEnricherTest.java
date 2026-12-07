package edu.course.licenselens.cli;

import edu.course.licenselens.spi.Dependency;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 联网补充信息的单元测试：全部使用桩数据，不访问网络。
 */
class OnlineEnricherTest {

    private final Map<String, String> bodies = new LinkedHashMap<>();
    private final Map<String, Integer> statuses = new LinkedHashMap<>();
    private final List<String> requested = new ArrayList<>();
    private final OnlineEnricher enricher = new OnlineEnricher(url -> {
        requested.add(url);
        Integer status = statuses.get(url);
        if (status != null) {
            throw new OnlineEnricher.HttpStatusException(status, url);
        }
        String body = bodies.get(url);
        if (body == null) {
            throw new IOException("桩数据未配置: " + url);
        }
        return body;
    });

    @Test
    @DisplayName("npm：优先国内镜像，许可证取 license 字段")
    void shouldResolveNpmFromMirror() {
        bodies.put("https://registry.npmmirror.com/express/latest",
                "{\"version\":\"5.3.0\",\"license\":\"MIT\"}");

        OnlineEnricher.Row row = enricher.enrich(List.of(dep("npm", "express", "5.3.0"))).get(0);

        assertEquals("npm:express", row.dependency());
        assertEquals("MIT", row.license());
        assertEquals("5.3.0", row.latestVersion());
        assertEquals("npmmirror", row.source());
        assertEquals("OK", row.status());
    }

    @Test
    @DisplayName("npm：license 为对象时取 type")
    void shouldResolveNpmLicenseObject() {
        bodies.put("https://registry.npmmirror.com/react/latest",
                "{\"version\":\"19.2.0\",\"license\":{\"type\":\"Apache-2.0\"}}");

        OnlineEnricher.Row row = enricher.enrich(List.of(dep("npm", "react", "19.2.0"))).get(0);

        assertEquals("Apache-2.0", row.license());
    }

    @Test
    @DisplayName("npm：按声明版本查询许可证，最新版本取 latest 接口")
    void shouldLookupNpmDeclaredVersion() {
        bodies.put("https://registry.npmmirror.com/lodash/latest",
                "{\"version\":\"4.17.21\",\"license\":\"MIT\"}");
        bodies.put("https://registry.npmmirror.com/lodash/3.10.1",
                "{\"version\":\"3.10.1\",\"license\":\"MIT\"}");

        OnlineEnricher.Row row = enricher.enrich(List.of(dep("npm", "lodash", "3.10.1"))).get(0);

        assertEquals("4.17.21", row.latestVersion());
        assertEquals("MIT", row.license());
        assertTrue(row.note().isBlank());
        assertTrue(requested.contains("https://registry.npmmirror.com/lodash/3.10.1"));
    }

    @Test
    @DisplayName("npm：声明版本查不到时回退最新版本并给出说明")
    void shouldFallbackToLatestWhenDeclaredVersionMissing() {
        bodies.put("https://registry.npmmirror.com/express/latest",
                "{\"version\":\"5.3.0\",\"license\":\"MIT\"}");

        OnlineEnricher.Row row = enricher.enrich(List.of(dep("npm", "express", "4.0.0"))).get(0);

        assertEquals("OK", row.status());
        assertEquals("MIT", row.license());
        assertEquals("声明版本未取到，许可证按最新版本", row.note());
    }

    @Test
    @DisplayName("PyPI：license 为空时回退到 classifiers")
    void shouldFallbackToPypiClassifiers() {
        bodies.put("https://pypi.tuna.tsinghua.edu.cn/pypi/requests/json",
                "{\"info\":{\"version\":\"2.32.5\",\"license\":\"\","
                        + "\"classifiers\":[\"License :: OSI Approved :: MIT License\"]}}");

        OnlineEnricher.Row row = enricher.enrich(List.of(dep("python", "requests", "2.32.5"))).get(0);

        assertEquals("MIT", row.license());
        assertEquals("2.32.5", row.latestVersion());
        assertEquals("PyPI", row.source());
    }

    @Test
    @DisplayName("PyPI：按声明版本查询许可证")
    void shouldLookupPypiDeclaredVersion() {
        bodies.put("https://pypi.tuna.tsinghua.edu.cn/pypi/requests/json",
                "{\"info\":{\"version\":\"2.32.5\",\"license\":\"Apache-2.0\"}}");
        bodies.put("https://pypi.tuna.tsinghua.edu.cn/pypi/requests/2.31.0/json",
                "{\"info\":{\"version\":\"2.31.0\",\"license\":\"Apache-2.0\"}}");

        OnlineEnricher.Row row = enricher.enrich(List.of(dep("python", "requests", "2.31.0"))).get(0);

        assertEquals("2.32.5", row.latestVersion());
        assertEquals("Apache-2.0", row.license());
    }

    @Test
    @DisplayName("Maven：metadata 取最新版本，pom 按声明版本取 licenses")
    void shouldResolveMavenDeclaredVersion() {
        bodies.put("https://maven.aliyun.com/repository/public/com/google/guava/guava/maven-metadata.xml",
                "<metadata><version>32.0.0</version><release>33.4.8-jre</release></metadata>");
        bodies.put("https://maven.aliyun.com/repository/public/com/google/guava/guava/33.0.0-jre/"
                        + "guava-33.0.0-jre.pom",
                "<project><licenses><license><name>Apache License, Version 2.0</name></license></licenses>"
                        + "</project>");

        OnlineEnricher.Row row = enricher.enrich(
                List.of(dep("maven", "com.google.guava:guava", "33.0.0-jre"))).get(0);

        assertEquals("33.4.8-jre", row.latestVersion());
        assertEquals("Apache-2.0", row.license());
        assertEquals("Aliyun Maven", row.source());
    }

    @Test
    @DisplayName("Maven：pom 没有 licenses 时从 parent 继承")
    void shouldResolveMavenLicenseFromParent() {
        String base = "https://maven.aliyun.com/repository/public/org/springframework/spring-core";
        bodies.put(base + "/maven-metadata.xml",
                "<metadata><release>6.1.0</release></metadata>");
        bodies.put(base + "/6.1.0/spring-core-6.1.0.pom",
                "<project><parent><groupId>org.springframework</groupId>"
                        + "<artifactId>spring-framework</artifactId><version>6.1.0</version></parent>"
                        + "</project>");
        bodies.put("https://maven.aliyun.com/repository/public/org/springframework/spring-framework/6.1.0/"
                        + "spring-framework-6.1.0.pom",
                "<project><licenses><license><name>Apache License, Version 2.0</name></license></licenses>"
                        + "</project>");

        OnlineEnricher.Row row = enricher.enrich(
                List.of(dep("maven", "org.springframework:spring-core", "6.1.0"))).get(0);

        assertEquals("Apache-2.0", row.license());
        assertEquals("许可证来自 parent pom", row.note());
    }

    @Test
    @DisplayName("Maven：pom 存在但未声明许可证时不算未找到")
    void shouldReportMissingLicenseInsteadOfNotFound() {
        String base = "https://maven.aliyun.com/repository/public/com/example/plain";
        bodies.put(base + "/maven-metadata.xml", "<metadata><release>1.2.3</release></metadata>");
        bodies.put(base + "/1.2.3/plain-1.2.3.pom", "<project><artifactId>plain</artifactId></project>");

        OnlineEnricher.Row row = enricher.enrich(List.of(dep("maven", "com.example:plain", "1.2.3"))).get(0);

        assertEquals("OK", row.status());
        assertEquals("", row.license());
        assertEquals("pom 未声明许可证", row.note());
    }

    @Test
    @DisplayName("Maven：构件本身 404 时才标记 NOT_FOUND")
    void shouldMarkMavenNotFoundWhenPomMissing() {
        String base = "https://maven.aliyun.com/repository/public/com/example/missing";
        bodies.put(base + "/maven-metadata.xml", "<metadata><release>9.9.9</release></metadata>");
        statuses.put(base + "/9.9.9/missing-9.9.9.pom", 404);
        statuses.put("https://repo1.maven.org/maven2/com/example/missing/9.9.9/missing-9.9.9.pom", 404);
        OnlineEnricher.Row row = enricher.enrich(List.of(dep("maven", "com.example:missing", "9.9.9"))).get(0);

        assertEquals("NOT_FOUND", row.status());
    }

    @Test
    @DisplayName("Maven：国内镜像不可达时回退官方源")
    void shouldFallbackToMavenCentral() {
        bodies.put("https://repo1.maven.org/maven2/org/json/json/maven-metadata.xml",
                "<metadata><release>20250107</release></metadata>");
        bodies.put("https://repo1.maven.org/maven2/org/json/json/20250107/json-20250107.pom",
                "<project><licenses><license><name>Public Domain</name></license></licenses></project>");

        OnlineEnricher.Row row = enricher.enrich(List.of(dep("maven", "org.json:json", "20250107"))).get(0);

        assertEquals("20250107", row.latestVersion());
        assertEquals("Maven Central", row.source());
        assertEquals("Public Domain", row.license());
    }

    @Test
    @DisplayName("Maven：坐标不完整时标记 NOT_FOUND")
    void shouldMarkInvalidMavenCoordinate() {
        OnlineEnricher.Row row = enricher.enrich(List.of(dep("maven", "guava", "1.0.0"))).get(0);

        assertEquals("NOT_FOUND", row.status());
    }

    @Test
    @DisplayName("Go：版本列表取语义化最大值，GitHub 取许可证")
    void shouldResolveGoMaxVersionAndGitHubLicense() {
        bodies.put("https://goproxy.cn/github.com/google/uuid/@v/list",
                "v1.0.0\nv1.10.0\nv1.9.0\nv2.0.0+incompatible\n");
        bodies.put("https://api.github.com/repos/google/uuid",
                "{\"license\":{\"spdx_id\":\"BSD-3-Clause\"}}");

        OnlineEnricher.Row row = enricher.enrich(
                List.of(dep("go", "github.com/google/uuid", "v1.0.0"))).get(0);

        assertEquals("v1.10.0", row.latestVersion());
        assertEquals("BSD-3-Clause", row.license());
        assertEquals("GitHub", row.source());
    }

    @Test
    @DisplayName("Go：版本列表不可用时回退 @latest 接口")
    void shouldFallbackToGoLatestEndpoint() {
        bodies.put("https://goproxy.cn/github.com/google/uuid/@latest", "{\"Version\":\"v1.6.0\"}");

        OnlineEnricher.Row row = enricher.enrich(
                List.of(dep("go", "github.com/google/uuid", "v1.0.0"))).get(0);

        assertEquals("v1.6.0", row.latestVersion());
        assertEquals("OK", row.status());
    }

    @Test
    @DisplayName("PyPI：classifiers 优先于 license 全文（避免从全文里猜错许可证）")
    void shouldPreferClassifiersOverLicenseText() {
        bodies.put("https://pypi.tuna.tsinghua.edu.cn/pypi/numpy/json",
                "{\"info\":{\"version\":\"2.0.1\","
                        + "\"license\":\"Copyright ... bundled libquadmath is LGPL-2.1-or-later ...\","
                        + "\"classifiers\":[\"License :: OSI Approved :: BSD License\"]}}");

        OnlineEnricher.Row row = enricher.enrich(List.of(dep("python", "numpy", "2.0.1"))).get(0);

        assertEquals("BSD-3-Clause", row.license());
    }

    @Test
    @DisplayName("未知生态：跳过并说明，不发起请求")
    void shouldSkipUnsupportedEcosystem() {
        OnlineEnricher.Row row = enricher.enrich(List.of(dep("conda", "numpy", "1.0"))).get(0);

        assertEquals("SKIPPED", row.status());
        assertTrue(requested.isEmpty(), "不支持的生态不应发起网络请求");
    }

    @Test
    @DisplayName("网络失败：降级为 OFFLINE，异常不外抛")
    void shouldDegradeToOffline() {
        OnlineEnricher.Row row = enricher.enrich(List.of(dep("npm", "express", "5.0.0"))).get(0);

        assertEquals("OFFLINE", row.status());
        assertEquals("", row.license());
    }

    @Test
    @DisplayName("HTTP 404：标记 NOT_FOUND 而不是 OFFLINE")
    void shouldMarkNotFoundOn404() {
        bodies.put("https://registry.npmmirror.com/unknown-pkg/latest", "404");
        OnlineEnricher probe = new OnlineEnricher(url -> {
            requested.add(url);
            if (url.contains("unknown-pkg")) {
                throw new OnlineEnricher.HttpStatusException(404, url);
            }
            throw new IOException("unexpected");
        });

        OnlineEnricher.Row row = probe.enrich(List.of(dep("npm", "unknown-pkg", "1.0.0"))).get(0);

        assertEquals("NOT_FOUND", row.status());
    }

    @Test
    @DisplayName("首次请求失败后重试一次")
    void shouldRetryOnceOnTransientFailure() {
        List<String> attempts = new ArrayList<>();
        OnlineEnricher flaky = new OnlineEnricher(url -> {
            attempts.add(url);
            if (attempts.size() == 1) {
                throw new IOException("瞬时失败");
            }
            return "{\"version\":\"1.0.0\",\"license\":\"MIT\"}";
        });

        OnlineEnricher.Row row = flaky.enrich(List.of(dep("npm", "lodash", "1.0.0"))).get(0);

        assertEquals("OK", row.status());
        assertEquals(2, attempts.size());
    }

    @Test
    @DisplayName("同一 URL 在一次运行内只请求一次")
    void shouldCacheRepeatedRequests() {
        bodies.put("https://registry.npmmirror.com/lodash/latest",
                "{\"version\":\"4.17.21\",\"license\":\"MIT\"}");

        List<OnlineEnricher.Row> rows = enricher.enrich(List.of(
                dep("npm", "lodash", "4.17.21"), dep("npm", "lodash", "4.17.21")));

        assertEquals(2, rows.size());
        assertEquals(1, requested.size(), "相同 URL 应命中缓存");
    }

    @Test
    @DisplayName("返回顺序与依赖顺序一致")
    void shouldPreserveInputOrder() {
        bodies.put("https://registry.npmmirror.com/express/latest",
                "{\"version\":\"5.3.0\",\"license\":\"MIT\"}");
        bodies.put("https://pypi.tuna.tsinghua.edu.cn/pypi/requests/json",
                "{\"info\":{\"version\":\"2.32.5\",\"license\":\"Apache-2.0\"}}");

        List<OnlineEnricher.Row> rows = enricher.enrich(List.of(
                dep("python", "requests", "2.32.5"), dep("npm", "express", "5.3.0"),
                dep("conda", "numpy", "1.0")));

        assertEquals("python:requests", rows.get(0).dependency());
        assertEquals("npm:express", rows.get(1).dependency());
        assertEquals("conda:numpy", rows.get(2).dependency());
    }

    @Test
    @DisplayName("许可证文本归一为 SPDX 标识")
    void shouldNormalizeLicenseNames() {
        assertEquals("MIT", OnlineEnricher.normalizeLicense("MIT License"));
        assertEquals("Apache-2.0", OnlineEnricher.normalizeLicense("Apache License 2.0"));
        assertEquals("BSD-3-Clause",
                OnlineEnricher.normalizeLicense("BSD 3-Clause \"New\" or \"Revised\" License"));
        assertEquals("LGPL-2.1-only",
                OnlineEnricher.normalizeLicense("GNU Lesser General Public License v2.1"));
        assertEquals("LGPL-2.0-only",
                OnlineEnricher.normalizeLicense("GNU Lesser General Public License v2 (LGPLv2)"));
        assertEquals("BSD-3-Clause", OnlineEnricher.normalizeLicense("BSD License"));
        assertEquals("Apache-2.0", OnlineEnricher.normalizeLicense("Apache Software License"));
        assertEquals("", OnlineEnricher.normalizeLicense(
                "这是一整篇许可证全文，长度超过八十个字符就不应该再按关键词去猜它的 SPDX 标识，否则很容易误判成某种 copyleft 许可证。"
                        + "这里再补一句让总长度稳定超过阈值，避免测试因为字符数变化而失效。"));
        assertEquals("GPL-3.0-only", OnlineEnricher.normalizeLicense("GPLv3"));
        assertEquals("EPL-2.0", OnlineEnricher.normalizeLicense("Eclipse Public License v2.0"));
        assertEquals("EPL-1.0", OnlineEnricher.normalizeLicense("Eclipse Public License - v 1.0"));
        assertEquals("自定义许可证", OnlineEnricher.normalizeLicense("自定义许可证"));
        assertEquals("", OnlineEnricher.normalizeLicense(null));
    }

    @Test
    @DisplayName("版本约束转换与比较")
    void shouldNormalizeAndCompareVersions() {
        assertEquals("1.2.3", OnlineEnricher.declaredVersion("^1.2.3"));
        assertEquals("2.2", OnlineEnricher.declaredVersion(">=2.2,<3.0"));
        assertEquals("1.0.0", OnlineEnricher.declaredVersion("1.0.0"));
        assertEquals("", OnlineEnricher.declaredVersion("${revision}"));
        assertEquals(0, OnlineEnricher.compareVersions("1.0.0", "v1.0.0"));
        assertTrue(OnlineEnricher.compareVersions("1.9.0", "1.10.0") < 0);
        assertTrue(OnlineEnricher.compareVersions("2.0.0", "1.99.99") > 0);
        assertFalse(OnlineEnricher.maxGoVersion("v1.0.0\nv1.10.0\n").contains("v1.0.0"));
    }

    private static Dependency dep(String ecosystem, String name, String version) {
        return new Dependency(ecosystem, name, version, "runtime");
    }
}
