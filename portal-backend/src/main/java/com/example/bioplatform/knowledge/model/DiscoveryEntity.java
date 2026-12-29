package com.example.bioplatform.knowledge.model;

import lombok.Data;

/**
 * 完整整理成员中的对象，不受首页前50排名限制；作者键代表姓名与署名机构组合。
 */
@Data
public class DiscoveryEntity {
    private String key, name, authorName, institutionName, sourceCodes;
    private long count;
    /**
     * 窗口计数为完整命中对象数，先分组统计再分页，不是本页行数。
     */
    private Long totalCount;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String memberKeys;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Long aliasCount;
}
