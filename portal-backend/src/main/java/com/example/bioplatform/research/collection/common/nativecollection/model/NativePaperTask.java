package com.example.bioplatform.research.collection.common.nativecollection.model;

import lombok.Data;

/** 同一作业按PMID/DOI/来源稳定键合并的文献补全队列，避免每个样本重复请求同一篇文献。 */
@Data
public class NativePaperTask {
    /** 队列ID及所属作业。 */
    private Long id, jobId;
    /** 来源内唯一业务键：PMID:、DOI:或TITLE:。 */
    private String publicationKey;
    /** 与当前来源及项目相关的已确认文献种子原文。 */
    private String seedJson;
    /** 实际文献内容摘要；新增同项目资源编号不改变摘要，不重复补全。 */
    private String contentHash;
    /** 本作业已取得的元数据结果；合并新项目基金时可复用，不再次HTTP。 */
    private String metadataJson;
    /** PENDING/SUCCESS/EMPTY/NO_PMID/FAILED。 */
    private String status;
    /** 最近单篇错误。 */
    private String lastError;
}
