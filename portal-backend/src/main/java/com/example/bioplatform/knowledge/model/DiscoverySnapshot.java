package com.example.bioplatform.knowledge.model;

import lombok.Data;

/**
 * 从已发布快照读取的冻结输入；不使用后来改动的主题配置覆盖旧快照。
 */
@Data
public class DiscoverySnapshot {
    private Long id, revision;
    private String sourceNamesJson, topicScopesJson, recordMode;
    private Boolean includeRelated, includeResources;
}
