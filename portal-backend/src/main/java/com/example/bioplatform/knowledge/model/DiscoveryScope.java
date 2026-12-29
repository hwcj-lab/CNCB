package com.example.bioplatform.knowledge.model;

import com.example.bioplatform.research.statistics.prepared.model.PreparedScope;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 服务器构造的只读查询上下文，复用正式快照的修订、来源和去重规则。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DiscoveryScope extends PreparedScope {
    private Long snapshotId;
    private String term = "", target = "ALL", sort = "RELEVANCE", dataType;
    private List<String> tokens = List.of();
    /**
     * 精确姓名为普通小写文本；包含匹配和机构名称已额外转义LIKE通配符。
     */
    private String authorName, institutionName;
    private boolean authorExact = true;
    private Integer fromYear, toYear;
    private long offset;
    private int size = 20;
    /**
     * entityTable只能由固定枚举映射赋值，不接受HTTP参数中的表名。
     */
    private String entityTable, entityKey;
    /**
     * 同一规范名称对应的历史成员键；用于趋势和穿透同时包含旧空白变体。
     */
    private List<String> entityKeys = List.of();
    private String entityIdentity;
    private List<Long> documentIds = List.of();
    private String recordId;
}
