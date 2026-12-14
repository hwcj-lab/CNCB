package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite;
import com.example.bioplatform.research.collection.common.nativecollection.mapper.NativeCollectionMapper;
import com.example.bioplatform.research.collection.common.nativecollection.model.NativePaperTask;
import com.example.bioplatform.research.common.GrantPayloads;
import com.example.bioplatform.research.common.PublicationValues;
import com.example.bioplatform.research.common.ResearchPublicationJsonMerger;
import com.example.bioplatform.research.integration.service.ResearchPublicationIntegrationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.TreeSet;

/** 三个来源主文献写入的事务边界；不根据cncbBanks分流、不自动调用关联或整理任务。 */
@Service
@RequiredArgsConstructor
public class NativePublicationWriter {
    private final NativeCollectionMapper mapper;
    private final NativeSourceFactory sources;
    private final ResearchPublicationIntegrationService integration;
    private final ObjectMapper json;

    /** 合并原始作者基金、保存项目与资源摘要，并与队列完成同步提交。 */
    @Transactional(rollbackFor=Exception.class)
    public void save(String code,NativePaperTask task,PublicationEnrichmentWrite row,String metadataCache) throws Exception {
        sources.require(code);
        var seed=json.readTree(task.getSeedJson());
        var old=mapper.lockPaper(code,task.getPublicationKey(),row.getPmid());
        var context=mapper.paperContext(code,task.getPublicationKey(),row.getPmid());
        String rawMetadata=row.getRawPayload();
        row.setId(old==null?null:old.getId());
        if(old!=null) {
            row.setAuthorsJson(ResearchPublicationJsonMerger.mergeAuthors(old.getAuthorsJson(),row.getAuthorsJson(),json));
            row.setGrantsJson(GrantPayloads.merge(old.getGrantsJson(),row.getGrantsJson(),json));
            row.setCncbBanksJson(ResearchPublicationJsonMerger.mergeBanks(old.getCncbBanksJson(),row.getCncbBanksJson(),json));
            if(blank(row.getAbstractText())) row.setAbstractText(old.getAbstractText());
            if(blank(row.getAffiliationInfo())) row.setAffiliationInfo(old.getAffiliationInfo());
            if(blank(row.getKeywordList())) row.setKeywordList(old.getKeywordList());
            if(blank(row.getMeshHeadingsJson()) || "[]".equals(row.getMeshHeadingsJson())) row.setMeshHeadingsJson(old.getMeshHeadingsJson());
            if(blank(rawMetadata) && !blank(old.getRawPayload())) {
                var raw=json.readTree(old.getRawPayload());
                rawMetadata=raw.has("metadata")?raw.path("metadata").toString():old.getRawPayload();
            }
        }
        row.setGrantsJson(GrantPayloads.merge(row.getGrantsJson(),seed.path("grants").toString(),json));
        var projects=new TreeSet<String>();
        seed.path("projects").forEach(value->projects.add(value.asText()));
        if(context!=null && context.get("bioproject_accession")!=null)
            projects.addAll(NativeHtmlTables.ids(context.get("bioproject_accession").toString(),"PRJ(?:CA|NA|EB|DA)[A-Z0-9]+"));
        String accession=seed.path("accession").asText(null);
        if(context!=null && context.get("native_accession")!=null) accession=context.get("native_accession").toString();
        var raw=json.createObjectNode();raw.set("nativeSource",seed);
        raw.set("metadata",rawMetadata==null?json.nullNode():json.readTree(rawMetadata));
        row.setRawPayload(json.writeValueAsString(raw));
        row.setSourceHash(null);
        ObjectNode digest=json.valueToTree(row);digest.remove(List.of("id","status","error","sourceHash"));
        row.setSourceHash(PublicationValues.sha(json.writeValueAsString(digest)+projects));
        mapper.writePaper(code,task.getPublicationKey(),String.join(",",projects),accession,seed.path("sourceUrl").asText(),row);
        integration.syncSourceKeys(code,List.of(task.getPublicationKey()));
        mapper.finishPaper(task.getId(),row.getStatus(),"FAILED".equals(row.getStatus())?null:metadataCache,row.getError());
        mapper.paperProgress(task.getJobId());
    }
    private static boolean blank(String value) { return value==null || value.isBlank(); }
}
