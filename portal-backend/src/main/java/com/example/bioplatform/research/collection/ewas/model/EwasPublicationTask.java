package com.example.bioplatform.research.collection.ewas.model;

import lombok.Data;

/** 本作业内同PMID仅一条；seedJson保留普通/因果列表各自原始记录。 */
@Data
public class EwasPublicationTask {
    /** 队列主键。 */
    private Long id;
    /** 所属作业，防止新扫描改变旧任务的失败清单。 */
    private Long jobId;
    /** 从EWAS列表取得的PubMed标识。 */
    private String pmid;
    /** {association:列表原文,causation:列表原文}，按实际存在的键保存。 */
    private String seedJson;
    /** PENDING / SUCCESS / EMPTY / FAILED；EMPTY仍保留原页面文献。 */
    private String status;
    /** 失败原因或元数据正常缺失说明，不挪用关联状态字段。 */
    private String lastError;
}
