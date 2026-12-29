package com.example.bioplatform.knowledge.model;

import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * 统一发现和趋势查询的公开参数；内部表名、整理修订由服务端决定。
 */
@Data
public class DiscoveryRequest {
    private Long snapshotId;
    @Size(max = 200)
    private String query;
    /** AUTHOR对象搜索的独立条件；两个条件限定同一作者署名行，不匹配其他合作者的机构。 */
    @Size(max = 200)
    private String authorName;
    @Size(max = 1000)
    private String institutionName;
    /** 完整姓名默认精确匹配；CONTAINS保留姓名片段检索。 */
    @Pattern(regexp = "EXACT|CONTAINS")
    private String authorMatch = "EXACT";
    @Pattern(regexp = "ALL|PAPER|RESOURCE|PATENT")
    private String target = "ALL";
    @Size(max = 40)
    private String dataType;
    @Size(max = 100)
    private String discipline;
    @Size(max = 40)
    private String scope = "TOTAL";
    @Pattern(regexp = "RELEVANCE|NAME|YEAR|COUNT")
    private String sort = "RELEVANCE";
    @Min(1500)
    @Max(2200)
    private Integer fromYear;
    @Min(1500)
    @Max(2200)
    private Integer toYear;
    @Min(1)
    private int page = 1;
    @Min(1)
    @Max(100)
    private int size = 20;
}
