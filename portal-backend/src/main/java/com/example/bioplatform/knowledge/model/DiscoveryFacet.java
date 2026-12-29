package com.example.bioplatform.knowledge.model;

import lombok.Data;

/**
 * 分面计数在相同查询范围内计算；多标签对象可能同时出现在多个分面。
 */
@Data
public class DiscoveryFacet {
    private String code, name;
    private long count;
}
