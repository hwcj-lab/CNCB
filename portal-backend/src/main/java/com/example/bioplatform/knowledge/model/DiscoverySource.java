package com.example.bioplatform.knowledge.model;

import lombok.Data;

/**
 * 同一成果的各来源业务键，用于准确查询来源范围内的关联关系。
 */
@Data
public class DiscoverySource {
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Long documentId;
    private String sourceCode, sourceKey, recordKind, pmid, doi, sourceUrl;
    private String sourceName, title, journalTitle, resourceAccession, gsaAccessions, bioprojectAccession;
    private Integer pubYear;
    private Boolean primaryFlag;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String metadataJson;
    /**
     * 整理时冻结的逐来源完整作者/资助/主题元数据，旧版本未保存时为空。
     */
    private com.fasterxml.jackson.databind.JsonNode metadata;
}
