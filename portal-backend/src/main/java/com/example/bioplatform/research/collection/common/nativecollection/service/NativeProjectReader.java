package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.bioproject.service.impl.BioProjectDocumentParser;
import com.example.bioplatform.research.collection.common.nativecollection.mapper.NativeCollectionMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.io.IOException;

/** 复用现有已验证BioProject API/页面解析，增加作业持久缓存；正常空列表与请求失败分开。 */
@Component
@RequiredArgsConstructor
public class NativeProjectReader {
    private final NativeCollectionMapper mapper;
    private final ObjectMapper json;

    /** 一个项目在同作业只获取一次，进程重启或翻页也不会因多个样本重复请求。 */
    public JsonNode read(long jobId,String accession,NativeCollectionHttp http) throws Exception {
        var cached=mapper.project(jobId,accession);
        if(cached!=null) {
            if(cached.getLastError()!=null) throw new IOException(cached.getLastError());
            return json.readTree(cached.getPayload());
        }
        JsonNode project;
        try { project=BioProjectDocumentParser.fetch(accession,json,http::get); }
        catch(InterruptedException e) { throw e; }
        catch(Exception e) {
            String message="BioProject "+accession+"："+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());
            mapper.saveProject(jobId,accession,null,message.substring(0,Math.min(1800,message.length())));
            throw e;
        }
        var result=json.createObjectNode().put("prjAccession",accession);
        result.set("listGrants",project.path("listGrants").isArray()?project.path("listGrants"):json.createArrayNode());
        result.set("submitter",json.createObjectNode().put("organization",project.path("submitter").path("organization").asText("")));
        var papers=result.putArray("listPublication");
        for(var paper:project.path("listPublication")) {
            var actual=json.createObjectNode();
            for(String name:java.util.List.of("pubmedId","doi","articleTitle","journalTitle","year","authorList"))
                if(paper.has(name)) actual.set(name,paper.get(name));
            papers.add(actual);
        }
        mapper.saveProject(jobId,accession,json.writeValueAsString(result),null);
        return result;
    }
}
