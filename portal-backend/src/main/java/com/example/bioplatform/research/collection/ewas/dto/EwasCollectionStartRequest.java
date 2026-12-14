package com.example.bioplatform.research.collection.ewas.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** EWAS两类文献列表采集配置；分页大小在创建作业时固定，恢复时沿用原值。 */
public record EwasCollectionStartRequest(
        @Min(1) @Max(100) Integer pageSize,
        @Min(350) @Max(10000) Long minDelayMs,
        @Min(1) @Max(5) Integer maxAttempts) {
    /** 每页最多100条，防止文献摘要造成过大的请求或数据库写入。 */
    public int size() { return pageSize == null ? 100 : pageSize; }
    /** 本采集器独立HTTP实例的请求间隔，不调整其他采集器的限速。 */
    public long delay() { return minDelayMs == null ? 800 : minDelayMs; }
    /** 列表和元数据网络请求的最大尝试次数。 */
    public int attempts() { return maxAttempts == null ? 3 : maxAttempts; }
}
