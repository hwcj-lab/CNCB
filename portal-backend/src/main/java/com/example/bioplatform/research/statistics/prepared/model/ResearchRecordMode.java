package com.example.bioplatform.research.statistics.prepared.model;

import java.util.Locale;

/** 快照对象范围。旧客户端仍可只传 includeResources，历史快照保持原来的解释。 */
public enum ResearchRecordMode {
    PAPER, RESOURCE, PAPER_RESOURCE, PATENT, ALL;

    /** 不把缺省或旧版混合开关解释为专利，避免历史结果的统计范围扩大。 */
    public static ResearchRecordMode resolve(String value, Boolean includeResources) {
        if (value == null || value.isBlank()) return Boolean.TRUE.equals(includeResources) ? PAPER_RESOURCE : PAPER;
        try { return valueOf(value.trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("未知快照对象范围"); }
    }

    /** 兼容旧页面的资源开关；实际查询范围始终以 recordMode 为准。 */
    public boolean includesResources() { return this == RESOURCE || this == PAPER_RESOURCE || this == ALL; }
}
