package com.example.bioplatform.knowledge.model;

import lombok.Data;

/**
 * 统一结果保留类型、业务标识、来源和访问地址，不把目录条目混称为科研论文。
 */
@Data
public class DiscoveryHit {
    private String id, kind, title, url, sourceCodes, pmid, doi, resourceAccession;
    private Integer year;
}
