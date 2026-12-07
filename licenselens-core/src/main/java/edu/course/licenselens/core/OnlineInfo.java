package edu.course.licenselens.core;

import java.util.List;

/**
 * 一次扫描的可选在线补充信息集合。
 * <p>
 * 空实例表示没有联网补充（默认情况），此时报告渲染结果与关闭该功能前完全一致。
 *
 * @param fetchedAt 抓取时间（ISO-8601），空串表示没有联网
 * @param rows      与依赖对应的补充信息，顺序与依赖列表一致
 */
public record OnlineInfo(String fetchedAt, List<OnlineRow> rows) {

    public OnlineInfo {
        fetchedAt = fetchedAt == null ? "" : fetchedAt;
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    /**
     * 没有联网补充时的空实例。
     */
    public static OnlineInfo empty() {
        return new OnlineInfo("", List.of());
    }

    /**
     * @return 是否没有任何在线条目
     */
    public boolean isEmpty() {
        return rows.isEmpty();
    }

    /**
     * @return 是否至少有一条成功获取的记录
     */
    public boolean hasAnyData() {
        return rows.stream().anyMatch(row -> "OK".equals(row.status()));
    }
}
