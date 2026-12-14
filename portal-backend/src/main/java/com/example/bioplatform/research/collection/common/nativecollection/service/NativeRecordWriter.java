package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.common.nativecollection.mapper.NativeCollectionMapper;
import com.example.bioplatform.research.collection.common.nativecollection.model.*;
import com.example.bioplatform.research.common.GrantPayloads;
import com.example.bioplatform.research.common.PublicationValues;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.TreeSet;

/** 线索解析结果的事务写入；资源关系、文献去重队列和线索完成标记同时提交。 */
@Service
@RequiredArgsConstructor
public class NativeRecordWriter {
    private final NativeCollectionMapper mapper;
    private final ObjectMapper json;

    /** 同文献新增另一个样本时只增加资源关系，不将它重新变成待HTTP补全。 */
    @Transactional(rollbackFor=Exception.class)
    public void save(String code,NativeRecordTask task,NativeCollectionSeed seed,List<NativeResolvedPaper> papers,
                     String status,String error) throws Exception {
        for(var found:papers) {
            NativePaperTask old=mapper.paper(task.getJobId(),found.key());
            ObjectNode content=old==null?json.createObjectNode():(ObjectNode)json.readTree(old.getSeedJson());
            if(old==null) {
                content.put("accession",seed.accessions().isEmpty()?null:seed.accessions().get(0));
                content.put("sourceUrl",seed.sourceUrl());
                content.set("sourceSeed",json.readTree(seed.rawJson()));
            }
            String pmid=PublicationValues.text(found.paper(),"pubmedId");
            content.put("pmid",pmid.matches("[1-9][0-9]{5,11}")?pmid:null);
            put(content,"doi",NativePublicationMatcher.doi(PublicationValues.text(found.paper(),"doi")));
            put(content,"title",prefer(PublicationValues.text(found.paper(),"articleTitle"),seed.title()));
            put(content,"journalTitle",prefer(PublicationValues.text(found.paper(),"journalTitle"),seed.journal()));
            String year=PublicationValues.text(found.paper(),"year");
            if(year.matches("[12][0-9]{3}")) content.put("pubYear",Integer.parseInt(year));
            else if(!content.hasNonNull("pubYear") && seed.year()!=null) content.put("pubYear",seed.year());
            var projects=new TreeSet<String>();
            content.path("projects").forEach(value->projects.add(value.asText()));
            if(found.project()!=null && !found.project().isBlank()) projects.add(found.project());
            content.set("projects",json.valueToTree(projects));
            String merged=GrantPayloads.merge(content.path("grants").isArray()?content.path("grants").toString():"[]",
                    found.grants()!=null&&found.grants().isArray()?found.grants().toString():"[]",json);
            content.set("grants",json.readTree(merged));
            var paper=new NativePaperTask();paper.setJobId(task.getJobId());paper.setPublicationKey(found.key());
            paper.setSeedJson(json.writeValueAsString(content));paper.setContentHash(PublicationValues.sha(paper.getSeedJson()));
            mapper.queuePaper(paper);
            if(!seed.accessions().isEmpty()) mapper.resources(code,found.key(),content.path("pmid").asText(null),seed.accessions(),String.join(",",projects));
        }
        mapper.finishRecord(task.getId(),status,error);
        mapper.recordProgress(task.getJobId());
    }
    /** 空的新字段不能抹掉已确认的文献元数据。 */
    private static void put(ObjectNode target,String key,String value) { if(value!=null&&!value.isBlank()) target.put(key,value); }
    private static String prefer(String first,String fallback) { return first==null||first.isBlank()?fallback:first; }
}
