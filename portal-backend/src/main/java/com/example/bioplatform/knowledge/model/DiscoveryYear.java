package com.example.bioplatform.knowledge.model;

import lombok.Data;

/**
 * 单个对象的发表/发布年度产出量，不以快照生成日期代替发表年份。
 */
@Data
public class DiscoveryYear {
    private Integer year;
    private long count;
}
