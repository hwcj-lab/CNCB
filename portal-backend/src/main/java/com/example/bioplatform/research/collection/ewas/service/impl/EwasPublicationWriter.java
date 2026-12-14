package com.example.bioplatform.research.collection.ewas.service.impl;

import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite;
import com.example.bioplatform.research.collection.ewas.mapper.EwasCollectionMapper;
import com.example.bioplatform.research.collection.ewas.model.EwasPublicationTask;
import com.example.bioplatform.research.common.GrantPayloads;
import com.example.bioplatform.research.common.PublicationValues;
import com.example.bioplatform.research.common.ResearchPublicationJsonMerger;
import com.example.bioplatform.research.integration.service.ResearchPublicationIntegrationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/** EWAS主表、兼容整合和队列断点的事务边界；不运行关联发现或数据整理。 */
@Service
@RequiredArgsConstructor
public class EwasPublicationWriter {
    /** 专用持久层，固定写ewas_publication。 */
    private final EwasCollectionMapper mapper;
    /** 延续现有来源写入后同步整合表的兼容流程。 */
    private final ResearchPublicationIntegrationService integration;
    /** JSON原文归档及公共JSON合并使用的组件。 */
    private final ObjectMapper json;

    /** 即使详情为空/失败，也保留页面已有文献；失败项可重试，数据库错误回滚本条。 */
    @Transactional(rollbackFor = Exception.class)
    public void save(EwasPublicationTask task, PublicationEnrichmentWrite row) throws Exception {
        var old = mapper.lockPublication(task.getPmid());
        String metadataRaw = row.getRawPayload();
        if (old != null) {
            row.setAuthorsJson(ResearchPublicationJsonMerger.mergeAuthors(old.getAuthorsJson(), row.getAuthorsJson(), json));
            row.setGrantsJson(GrantPayloads.merge(old.getGrantsJson(), row.getGrantsJson(), json));
            row.setCncbBanksJson(ResearchPublicationJsonMerger.mergeBanks(old.getCncbBanksJson(), row.getCncbBanksJson(), json));
            if (blank(row.getKeywordList())) row.setKeywordList(old.getKeywordList());
            if (blank(row.getMeshHeadingsJson()) || "[]".equals(row.getMeshHeadingsJson())) row.setMeshHeadingsJson(old.getMeshHeadingsJson());
            if (blank(row.getAffiliationInfo())) row.setAffiliationInfo(old.getAffiliationInfo());
            if (blank(metadataRaw) && !blank(old.getRawPayload())) {
                var prior = json.readTree(old.getRawPayload());
                metadataRaw = prior.has("metadata") ? prior.path("metadata").toString() : old.getRawPayload();
            }
            if (blank(row.getAbstractText())) row.setAbstractText(old.getAbstractText());
        }
        var raw = json.createObjectNode();
        raw.set("ewasLists", json.readTree(task.getSeedJson()));
        raw.set("metadata", metadataRaw == null ? json.nullNode() : json.readTree(metadataRaw));
        row.setRawPayload(json.writeValueAsString(raw));
        // 状态、错误及任务ID不参与来源摘要；同内容重扫不会产生假的数据变更。
        row.setSourceHash(null);
        var canonical = json.valueToTree(row);
        ((com.fasterxml.jackson.databind.node.ObjectNode) canonical).remove(List.of("id", "status", "error", "sourceHash"));
        row.setSourceHash(PublicationValues.sha(json.writeValueAsString(canonical)));
        mapper.writePublication(row);
        integration.syncSourceKeys("EWAS", List.of("PMID:" + task.getPmid()));
        mapper.finishTask(task.getId(), row.getStatus(), row.getError());
        mapper.progress(task.getJobId());
    }

    /** 空的新值不能覆盖旧库已有有效数据。 */
    private static boolean blank(String value) { return value == null || value.isBlank(); }
}
