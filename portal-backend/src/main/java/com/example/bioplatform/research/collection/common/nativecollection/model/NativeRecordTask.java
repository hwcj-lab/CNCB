package com.example.bioplatform.research.collection.common.nativecollection.model;

import lombok.Data;

/** 资源或OMIX文章线索队列，不把尚未确认的资源冒充文献。 */
@Data
public class NativeRecordTask {
    /** 数据库主键与所属作业。 */
    private Long id, jobId;
    /** 原库线索稳定键的SHA256，承担本作业内去重。 */
    private String recordHash;
    /** NativeCollectionSeed完整原文，含资源/项目编号。 */
    private String seedJson;
    /** PENDING/SUCCESS/EMPTY/UNMATCHED/FAILED。 */
    private String status;
    /** 无匹配或单条失败原因。 */
    private String lastError;
}
