package com.example.bioplatform.research.collection.common.nativecollection.model;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

/** 三个来源共用的任务参数；不接受URL或数据库表名。 */
public record NativeCollectionRequest(@Min(1) @Max(50) Integer pageSize,
        @Min(350) @Max(10000) Long minDelayMs,@Min(1) @Max(5) Integer maxAttempts,
        @Min(0) Integer maxPages) {
    /** BioSample页面支持最大50条，任务创建后冻结该大小。 */
    public int size() { return pageSize == null ? 50 : pageSize; }
    /** 作业内请求最小间隔。 */
    public long delay() { return minDelayMs == null ? 800 : minDelayMs; }
    /** 有限重试，默认3次。 */
    public int attempts() { return maxAttempts == null ? 3 : maxAttempts; }
    /** 本次执行页数预算，0表示不限；达到预算为PAUSED，不假报采集完成。 */
    public int pages() { return maxPages == null ? 0 : maxPages; }
}
