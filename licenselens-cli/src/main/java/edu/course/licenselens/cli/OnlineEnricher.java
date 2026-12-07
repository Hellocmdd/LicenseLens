package edu.course.licenselens.cli;

import edu.course.licenselens.spi.Dependency;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 可选的联网补充信息。
 * <p>
 * 为每条依赖查询注册表里的许可证与最新版本，结果可作为"非权威"章节写入 Markdown / JSON 报告，
 * 同时打印到终端。在线数据不参与许可证匹配、策略判定与退出码，默认关闭，由 {@code --online} 开启。
 * <p>
 * 数据源国内优先、失败再回退官方源；每条请求做一次重试并按 URL 缓存，
 * 网络失败降级为 OFFLINE、响应无法解析为 UNREADABLE，均不影响审计结论。
 */
public final class OnlineEnricher {

    /** 单次 HTTP 请求超时。 */
    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(3);
    /** 建立连接超时。 */
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    /** 并发查询数。 */
    private static final int PARALLELISM = 4;
    /** 单条 URL 的最大尝试次数（含首次）。 */
    private static final int MAX_ATTEMPTS = 3;
    /** 重试间隔（毫秒）。 */
    private static final long RETRY_DELAY_MILLIS = 200;
    /** Maven parent 最多向上解析的层数。 */
    private static final int MAX_PARENT_DEPTH = 2;

    private static final String NPM_MIRROR = "https://registry.npmmirror.com";
    private static final String NPM_OFFICIAL = "https://registry.npmjs.org";
    private static final String PYPI_MIRROR = "https://pypi.tuna.tsinghua.edu.cn/pypi";
    private static final String PYPI_OFFICIAL = "https://pypi.org/pypi";
    private static final String PYPI_ALIYUN = "https://mirrors.aliyun.com/pypi/web/json";
    private static final String MAVEN_MIRROR = "https://maven.aliyun.com/repository/public";
    private static final String MAVEN_OFFICIAL = "https://repo1.maven.org/maven2";
    private static final String GO_MIRROR = "https://goproxy.cn";
    private static final String GO_OFFICIAL = "https://proxy.golang.org";
    private static final String GITHUB_API = "https://api.github.com/repos";

    private static final Pattern RELEASE_TAG = Pattern.compile("<release>([^<]+)</release>");
    private static final Pattern LATEST_TAG = Pattern.compile("<latest>([^<]+)</latest>");
    private static final Pattern VERSION_TAG = Pattern.compile("<version>([^<]+)</version>");
    private static final Pattern LICENSE_BLOCK = Pattern.compile("<licenses>(.*?)</licenses>", Pattern.DOTALL);
    private static final Pattern LICENSE_NAME = Pattern.compile("<name>([^<]+)</name>");
    private static final Pattern PARENT_BLOCK = Pattern.compile("<parent>(.*?)</parent>", Pattern.DOTALL);
    private static final Pattern GROUP_ID = Pattern.compile("<groupId>([^<]+)</groupId>");
    private static final Pattern ARTIFACT_ID = Pattern.compile("<artifactId>([^<]+)</artifactId>");
    private static final Pattern EXACT_VERSION =
            Pattern.compile("[0-9]+(\\.[0-9]+)*([-.+][0-9A-Za-z.+-]+)?");
    private static final Pattern RANGE_PREFIX = Pattern.compile("^(>=|<=|==|~=|>|<|=|\\^|~)\\s*");

    private final Fetcher fetcher;
    private final Map<String, String> cache = new ConcurrentHashMap<>();
    private final Map<String, Object> locks = new ConcurrentHashMap<>();

    /** 默认实现：真实 HTTP，请求超时 3 秒。 */
    public OnlineEnricher() {
        this(new HttpFetcher());
    }

    OnlineEnricher(Fetcher fetcher) {
        this.fetcher = fetcher;
    }

    /**
     * 并行查询各依赖的注册表信息，返回顺序与入参一致。
     *
     * @param dependencies 清单解析出的依赖
     * @return 与依赖一一对应的补充信息
     */
    public List<Row> enrich(List<Dependency> dependencies) {
        if (dependencies.isEmpty()) {
            return List.of();
        }
        ExecutorService pool = Executors.newFixedThreadPool(PARALLELISM);
        try {
            List<Future<Row>> futures = new ArrayList<>(dependencies.size());
            for (Dependency dep : dependencies) {
                futures.add(pool.submit(() -> lookup(dep)));
            }
            List<Row> rows = new ArrayList<>(dependencies.size());
            for (int i = 0; i < futures.size(); i++) {
                Dependency dep = dependencies.get(i);
                try {
                    rows.add(futures.get(i).get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    rows.add(Row.offline(dep.ecosystem() + ":" + dep.name()));
                } catch (ExecutionException e) {
                    rows.add(Row.of(dep.ecosystem() + ":" + dep.name(), "UNREADABLE"));
                }
            }
            return rows;
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * 把补充信息打印到终端；状态异常时说明原因。
     *
     * @param out  终端输出
     * @param rows 补充信息
     */
    public void print(PrintStream out, List<Row> rows) {
        out.println();
        out.println("在线补充信息（非权威，国内源优先；已写入报告，不改变审计结论）:");
        for (Row row : rows) {
            switch (row.status()) {
                case "SKIPPED" -> out.printf("  %s -> 暂不支持该生态的联网查询%n", row.dependency());
                case "OFFLINE" -> out.printf("  %s -> 注册表不可达（离线快照结果不受影响）%n", row.dependency());
                case "NOT_FOUND" -> out.printf("  %s -> 注册表未找到该依赖%n", row.dependency());
                case "UNREADABLE" -> out.printf("  %s -> 注册表响应无法解析%n", row.dependency());
                default -> out.printf("  %s -> 许可证 %s | 最新版本 %s | 来源 %s%n",
                        row.dependency(), licenseText(row), blankAsDash(row.latestVersion()), row.source());
            }
        }
    }

    private static String licenseText(Row row) {
        if (row.license().isBlank()) {
            return row.note().isBlank() ? "未声明" : "未声明（" + row.note() + "）";
        }
        return row.note().isBlank() ? row.license() : row.license() + "（" + row.note() + "）";
    }

    private static String blankAsDash(String value) {
        return value.isBlank() ? "-" : value;
    }

    private Row lookup(Dependency dep) {
        String ecosystem = dep.ecosystem().toLowerCase(Locale.ROOT);
        try {
            return switch (ecosystem) {
                case "npm" -> lookupNpm(dep);
                case "python" -> lookupPypi(dep);
                case "maven" -> lookupMaven(dep);
                case "go" -> lookupGo(dep);
                default -> Row.of(dep.ecosystem() + ":" + dep.name(), "SKIPPED");
            };
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Row.offline(dep.ecosystem() + ":" + dep.name());
        } catch (HttpStatusException e) {
            // 404 说明注册表没有这个包/版本；其余状态（鉴权、限流、5xx）按不可达处理。
            if (e.status == 404) {
                return Row.of(dep.ecosystem() + ":" + dep.name(), "NOT_FOUND");
            }
            return Row.offline(dep.ecosystem() + ":" + dep.name());
        } catch (IOException e) {
            return Row.offline(dep.ecosystem() + ":" + dep.name());
        } catch (RuntimeException e) {
            return Row.of(dep.ecosystem() + ":" + dep.name(), "UNREADABLE");
        }
    }

    private Row lookupNpm(Dependency dep) throws IOException, InterruptedException {
        String name = encode(dep.name());
        String declared = declaredVersion(dep.version());
        String latestBody = getFirst(NPM_MIRROR + "/" + name + "/latest",
                NPM_OFFICIAL + "/" + name + "/latest");
        JSONObject latestJson = new JSONObject(latestBody);
        String latestVersion = latestJson.optString("version", "");
        String license = "";
        String note = "";
        if (!declared.isBlank() && !declared.equals(latestVersion)) {
            try {
                String exactBody = getFirst(NPM_MIRROR + "/" + name + "/" + encode(declared),
                        NPM_OFFICIAL + "/" + name + "/" + encode(declared));
                license = licenseOf(new JSONObject(exactBody).opt("license"));
            } catch (IOException e) {
                note = "声明版本未取到，许可证按最新版本";
            }
        }
        if (license.isBlank()) {
            license = licenseOf(latestJson.opt("license"));
        }
        return new Row("npm:" + dep.name(), normalizeLicense(license), latestVersion,
                "npmmirror", "OK", note);
    }

    private Row lookupPypi(Dependency dep) throws IOException, InterruptedException {
        String name = encode(dep.name());
        String latestBody = getFirst(PYPI_MIRROR + "/" + name + "/json",
                PYPI_ALIYUN + "/" + name + "/json", PYPI_OFFICIAL + "/" + name + "/json");
        JSONObject latestInfo = new JSONObject(latestBody).getJSONObject("info");
        String latestVersion = latestInfo.optString("version", "");
        String license = "";
        String note = "";
        String declared = declaredVersion(dep.version());
        if (!declared.isBlank() && !declared.equals(latestVersion)) {
            try {
                String exactBody = getFirst(PYPI_MIRROR + "/" + name + "/" + encode(declared) + "/json",
                        PYPI_OFFICIAL + "/" + name + "/" + encode(declared) + "/json");
                JSONObject exactInfo = new JSONObject(exactBody).getJSONObject("info");
                license = licenseFromInfo(exactInfo);
            } catch (IOException e) {
                note = "声明版本未取到，许可证按最新版本";
            }
        }
        if (license.isBlank()) {
            license = licenseFromInfo(latestInfo);
        }
        return new Row("python:" + dep.name(), normalizeLicense(license), latestVersion,
                "PyPI", "OK", note);
    }

    private static String licenseFromInfo(JSONObject info) {
        String license = "";
        if (info.has("classifiers")) {
            JSONArray classifiers = info.optJSONArray("classifiers");
            if (classifiers != null) {
                license = licenseFromClassifiers(classifiers);
            }
        }
        if (license.isBlank()) {
            license = info.optString("license", "");
        }
        return license;
    }

    private Row lookupMaven(Dependency dep) throws IOException, InterruptedException {
        String coordinate = dep.name();
        int colon = coordinate.indexOf(':');
        if (colon <= 0 || colon == coordinate.length() - 1) {
            return Row.of("maven:" + coordinate, "NOT_FOUND");
        }
        String groupId = coordinate.substring(0, colon);
        String artifactId = coordinate.substring(colon + 1);
        String path = groupId.replace('.', '/') + "/" + artifactId;

        FetchResult metadata;
        String latestVersion;
        try {
            metadata = fetchWithFallback(path + "/maven-metadata.xml");
            latestVersion = mavenLatestVersion(metadata.body());
        } catch (HttpStatusException e) {
            if (e.status != 404) {
                // 404 表示仓库里没有 metadata（例如只有具体版本），其它状态与网络错误
                // 必须上抛，由上层统一标记为 OFFLINE，不能伪装成「未找到」。
                throw e;
            }
            metadata = null;
            latestVersion = "";
        }
        String declared = declaredVersion(dep.version());
        if (latestVersion.isBlank()) {
            latestVersion = declared;
        }
        if (latestVersion.isBlank()) {
            return Row.of("maven:" + coordinate, "NOT_FOUND");
        }

        String lookupVersion = EXACT_VERSION.matcher(declared).matches() ? declared : latestVersion;
        String base = metadata == null ? MAVEN_MIRROR : metadata.base();
        MavenLicense license = mavenLicense(base, path, lookupVersion, 0);
        if (license == null && metadata != null && !base.equals(MAVEN_OFFICIAL)) {
            license = mavenLicense(MAVEN_OFFICIAL, path, lookupVersion, 0);
            if (license != null) {
                base = MAVEN_OFFICIAL;
            }
        }
        if (license == null) {
            return Row.of("maven:" + coordinate, "NOT_FOUND");
        }
        return new Row("maven:" + coordinate, normalizeLicense(license.name()), latestVersion,
                base.equals(MAVEN_MIRROR) ? "Aliyun Maven" : "Maven Central", "OK", license.note());
    }

    /**
     * 读取某个版本的 pom 并取 {@code <licenses>}；缺失时沿 {@code <parent>} 向上查找。
     *
     * @return 许可证名称与来源说明（名称可能为空，表示 pom 与 parent 链都没声明许可证）；
     *         只有首个 pom 本身 404 时才返回 {@code null}，表示仓库里确实没有这个构件
     */
    private MavenLicense mavenLicense(String base, String path, String version, int depth)
            throws IOException, InterruptedException {
        String pom;
        try {
            pom = fetch(base + "/" + path + "/" + version + "/" + artifactName(path) + "-" + version + ".pom");
        } catch (HttpStatusException e) {
            if (e.status != 404) {
                throw e;
            }
            if (depth == 0) {
                return null;
            }
            return new MavenLicense("", "parent pom 未找到");
        }
        String license = firstLicenseName(pom);
        if (!license.isBlank()) {
            return new MavenLicense(license, depth == 0 ? "" : "许可证来自 parent pom");
        }
        if (depth >= MAX_PARENT_DEPTH) {
            return new MavenLicense("", "pom 未声明许可证");
        }
        Parent parent = parseParent(pom);
        if (parent == null) {
            return new MavenLicense("", "pom 未声明许可证");
        }
        MavenLicense fromParent = mavenLicense(base, parent.groupId.replace('.', '/') + "/" + parent.artifactId,
                parent.version, depth + 1);
        if (fromParent == null) {
            return new MavenLicense("", "parent pom 未找到");
        }
        return fromParent.name().isBlank() ? fromParent : new MavenLicense(fromParent.name(), "许可证来自 parent pom");
    }

    private static String artifactName(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    private static Parent parseParent(String pom) {
        Matcher block = PARENT_BLOCK.matcher(pom);
        if (!block.find()) {
            return null;
        }
        String groupId = firstGroup(block.group(1), GROUP_ID);
        String artifactId = firstGroup(block.group(1), ARTIFACT_ID);
        String version = firstGroup(block.group(1), VERSION_TAG);
        if (groupId == null || artifactId == null || version == null) {
            return null;
        }
        return new Parent(groupId, artifactId, version);
    }

    private static String mavenLatestVersion(String metadata) {
        String version = firstGroup(metadata, RELEASE_TAG);
        if (version == null) {
            version = firstGroup(metadata, LATEST_TAG);
        }
        if (version == null) {
            version = lastGroup(metadata, VERSION_TAG);
        }
        return version == null ? "" : version;
    }

    private FetchResult fetchWithFallback(String path) throws IOException, InterruptedException {
        try {
            return new FetchResult(fetch(MAVEN_MIRROR + "/" + path), MAVEN_MIRROR);
        } catch (IOException e) {
            return new FetchResult(fetch(MAVEN_OFFICIAL + "/" + path), MAVEN_OFFICIAL);
        }
    }

    private Row lookupGo(Dependency dep) throws IOException, InterruptedException {
        String module = dep.name();
        String latest = "";
        IOException last = null;
        try {
            latest = maxGoVersion(fetchGoList(module));
        } catch (IOException e) {
            // list 不可用时尝试 @latest 接口；两者都失败则按网络错误上报。
            last = e;
        }
        if (latest.isBlank()) {
            try {
                latest = goLatest(module);
                last = null;
            } catch (IOException e) {
                last = e;
            }
        }
        if (latest.isBlank() && last != null) {
            throw last;
        }
        if (latest.isBlank()) {
            latest = declaredVersion(dep.version());
        }
        String license = "";
        String source = "goproxy.cn";
        if (module.startsWith("github.com/")) {
            String[] parts = module.split("/");
            if (parts.length >= 3) {
                String repo = parts[1] + "/" + parts[2].replace(".git", "");
                try {
                    JSONObject json = new JSONObject(fetch(GITHUB_API + "/" + repo));
                    if (json.has("license") && json.get("license") instanceof JSONObject licenseObj) {
                        license = licenseObj.optString("spdx_id", "");
                        source = "GitHub";
                    }
                } catch (IOException e) {
                    // 拿不到 GitHub 许可证时保留 goproxy 的版本信息即可
                }
            }
        }
        return new Row("go:" + module, normalizeLicense(license), latest, source, "OK", "");
    }

    private String fetchGoList(String module) throws IOException, InterruptedException {
        try {
            return fetch(GO_MIRROR + "/" + module + "/@v/list");
        } catch (IOException e) {
            return fetch(GO_OFFICIAL + "/" + module + "/@v/list");
        }
    }

    private String goLatest(String module) throws IOException, InterruptedException {
        String body = fetch(GO_MIRROR + "/" + module + "/@latest");
        return new JSONObject(body).optString("Version", "");
    }

    /**
     * 从版本行列表中挑出最大的语义化版本（忽略伪版本与无法解析的行）。
     */
    static String maxGoVersion(String list) {
        String best = "";
        for (String line : list.split("\\R")) {
            String candidate = line.trim();
            if (candidate.isEmpty() || candidate.contains("+incompatible")) {
                continue;
            }
            if (!candidate.startsWith("v")) {
                candidate = "v" + candidate;
            }
            if (best.isEmpty() || compareVersions(candidate, best) > 0) {
                best = candidate;
            }
        }
        return best;
    }

    private String getFirst(String... urls) throws IOException, InterruptedException {
        IOException last = null;
        HttpStatusException notFound = null;
        boolean allNotFound = true;
        for (String url : urls) {
            try {
                return fetch(url);
            } catch (HttpStatusException e) {
                last = e;
                if (e.status == 404) {
                    notFound = e;
                } else {
                    allNotFound = false;
                }
            } catch (IOException e) {
                last = e;
                allNotFound = false;
            }
        }
        if (allNotFound && notFound != null) {
            throw notFound;
        }
        throw last == null ? new IOException("没有可用的数据源") : last;
    }

    /**
     * 带缓存与一次重试的抓取；同一 URL 并发请求时只真正发出一次。
     */
    private String fetch(String url) throws IOException, InterruptedException {
        String cached = cache.get(url);
        if (cached != null) {
            return cached;
        }
        Object lock = locks.computeIfAbsent(url, key -> new Object());
        synchronized (lock) {
            cached = cache.get(url);
            if (cached != null) {
                return cached;
            }
            IOException last = null;
            for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
                try {
                    String body = fetcher.fetch(url);
                    cache.put(url, body);
                    return body;
                } catch (HttpStatusException e) {
                    throw e;
                } catch (IOException e) {
                    last = e;
                    if (attempt + 1 < MAX_ATTEMPTS) {
                        Thread.sleep(RETRY_DELAY_MILLIS);
                    }
                }
            }
            throw last == null ? new IOException("请求失败: " + url) : last;
        }
    }

    private static String licenseOf(Object license) {
        if (license instanceof String text) {
            return text;
        }
        if (license instanceof JSONObject object) {
            return object.optString("type", "");
        }
        return "";
    }

    private static String licenseFromClassifiers(JSONArray classifiers) {
        for (int i = 0; i < classifiers.length(); i++) {
            String classifier = classifiers.optString(i, "");
            if (classifier.startsWith("License ::")) {
                String[] parts = classifier.split("::");
                return parts[parts.length - 1].trim();
            }
        }
        return "";
    }

    private static String firstLicenseName(String pom) {
        Matcher block = LICENSE_BLOCK.matcher(pom);
        if (block.find()) {
            Matcher name = LICENSE_NAME.matcher(block.group(1));
            if (name.find()) {
                return name.group(1);
            }
        }
        return "";
    }

    private static String firstGroup(String text, Pattern pattern) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private static String lastGroup(String text, Pattern pattern) {
        Matcher matcher = pattern.matcher(text);
        String last = null;
        while (matcher.find()) {
            last = matcher.group(1).trim();
        }
        return last;
    }

    /**
     * 把清单里的版本约束变成可用于查询的版本号；范围约束返回首个版本。
     * <p>
     * 例：{@code ^1.2.3} → {@code 1.2.3}，{@code >=2.2,<3.0} → {@code 2.2}，{@code ${x}} → 空串。
     */
    static String declaredVersion(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.trim();
        if (text.isEmpty() || text.startsWith("${")) {
            return "";
        }
        int comma = text.indexOf(',');
        if (comma >= 0) {
            text = text.substring(0, comma).trim();
        }
        text = RANGE_PREFIX.matcher(text).replaceFirst("");
        if (text.startsWith("v") || text.startsWith("V")) {
            text = text.substring(1);
        }
        return text;
    }

    /**
     * 比较两个版本号（忽略 {@code v} 前缀与构建元数据）。
     *
     * @return 负数表示 {@code left < right}，0 表示相等，正数表示 {@code left > right}
     */
    static int compareVersions(String left, String right) {
        String[] a = splitVersion(left);
        String[] b = splitVersion(right);
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            String x = i < a.length ? a[i] : "";
            String y = i < b.length ? b[i] : "";
            int cmp = compareSegment(x, y);
            if (cmp != 0) {
                return cmp;
            }
        }
        return 0;
    }

    private static String[] splitVersion(String version) {
        String text = version == null ? "" : version.trim();
        if (text.startsWith("v") || text.startsWith("V")) {
            text = text.substring(1);
        }
        int plus = text.indexOf('+');
        if (plus >= 0) {
            text = text.substring(0, plus);
        }
        String[] core = text.split("-", 2);
        String[] numbers = core[0].split("\\.");
        String[] result = new String[numbers.length + (core.length > 1 ? 1 : 0)];
        System.arraycopy(numbers, 0, result, 0, numbers.length);
        if (core.length > 1) {
            result[numbers.length] = core[1];
        }
        return result;
    }

    private static int compareSegment(String left, String right) {
        if (left.equals(right)) {
            return 0;
        }
        if (left.isEmpty()) {
            return right.isEmpty() ? 0 : -1;
        }
        if (right.isEmpty()) {
            return 1;
        }
        boolean leftNumeric = left.chars().allMatch(Character::isDigit);
        boolean rightNumeric = right.chars().allMatch(Character::isDigit);
        if (leftNumeric && rightNumeric) {
            return Long.compare(Long.parseLong(left), Long.parseLong(right));
        }
        if (leftNumeric != rightNumeric) {
            // 语义化版本中数字段比预发布标识"更新"
            return leftNumeric ? 1 : -1;
        }
        return left.compareTo(right);
    }

    /**
     * 把注册表返回的许可证文本归一为 SPDX 标识；无法识别时原样返回。
     */
    static String normalizeLicense(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String text = raw.trim();
        if (text.length() > 80 || text.indexOf('\n') >= 0) {
            // 注册表常把整篇许可证全文塞进 license 字段，此时按关键词猜测会误判，直接返回空由调用方提示"未声明"。
            return "";
        }
        String upper = text.toUpperCase(Locale.ROOT);
        if ("BSD LICENSE".equals(upper)) {
            return "BSD-3-Clause";
        }
        if ("APACHE SOFTWARE LICENSE".equals(upper)) {
            return "Apache-2.0";
        }
        if (upper.contains("LGPL") || upper.contains("LESSER GENERAL PUBLIC")) {
            if (upper.contains("2.1")) {
                return "LGPL-2.1-only";
            }
            return upper.contains("2") ? "LGPL-2.0-only" : "LGPL-3.0-only";
        }
        if (upper.contains("AGPL")) {
            return upper.contains("2") && !upper.contains("3") ? "AGPL-1.0-only" : "AGPL-3.0-only";
        }
        if (upper.contains("GPL") && upper.contains("3")) {
            return "GPL-3.0-only";
        }
        if (upper.contains("GPL") && upper.contains("2")) {
            return "GPL-2.0-only";
        }
        if (upper.contains("APACHE") && upper.contains("2")) {
            return "Apache-2.0";
        }
        if (upper.contains("BSD") && upper.contains("3")) {
            return "BSD-3-Clause";
        }
        if (upper.contains("BSD") && upper.contains("2")) {
            return "BSD-2-Clause";
        }
        if (upper.contains("MIT") && !upper.contains("MIT-0")) {
            return "MIT";
        }
        if (upper.contains("ISC")) {
            return "ISC";
        }
        if (upper.contains("MPL") && upper.contains("2")) {
            return "MPL-2.0";
        }
        if (upper.contains("EPL") && upper.contains("2")) {
            return "EPL-2.0";
        }
        if (upper.contains("ECLIPSE PUBLIC LICENSE")) {
            return upper.contains("1") && !upper.contains("2") ? "EPL-1.0" : "EPL-2.0";
        }
        if (upper.contains("UNLICENSE")) {
            return "Unlicense";
        }
        if (upper.contains("CC0")) {
            return "CC0-1.0";
        }
        if (upper.equals("PYTHON SOFTWARE FOUNDATION LICENSE")) {
            return "Python-2.0";
        }
        return text;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private record FetchResult(String body, String base) {
    }

    private record Parent(String groupId, String artifactId, String version) {
    }

    private record MavenLicense(String name, String note) {
    }

    /** 联网抓取的最小抽象，便于测试注入固定响应而不访问网络。 */
    interface Fetcher {
        String fetch(String url) throws IOException, InterruptedException;
    }

    /** 带 HTTP 状态码的抓取失败，用于区分"未找到"与"不可达"。 */
    static class HttpStatusException extends IOException {

        private final int status;

        HttpStatusException(int status, String url) {
            super("HTTP " + status + ": " + url);
            this.status = status;
        }
    }

    /** 真实 HTTP 实现。 */
    static final class HttpFetcher implements Fetcher {

        private final HttpClient client = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        @Override
        public String fetch(String url) throws IOException, InterruptedException {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("User-Agent", "LicenseLens/online")
                    .GET()
                    .build();
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) {
                throw new HttpStatusException(response.statusCode(), url);
            }
            return response.body();
        }
    }

    /**
     * 单条依赖的补充信息。
     *
     * @param dependency    依赖标识（生态:名称）
     * @param license       归一后的许可证，未查到为空串
     * @param latestVersion 注册表最新版本
     * @param source        数据来源
     * @param status        OK / NOT_FOUND / OFFLINE / UNREADABLE / SKIPPED
     * @param note          补充说明（如"声明版本未取到，许可证按最新版本"）
     */
    public record Row(String dependency, String license, String latestVersion,
                      String source, String status, String note) {

        static Row of(String dependency, String status) {
            return new Row(dependency, "", "", "", status, "");
        }

        static Row offline(String dependency) {
            return of(dependency, "OFFLINE");
        }
    }
}
