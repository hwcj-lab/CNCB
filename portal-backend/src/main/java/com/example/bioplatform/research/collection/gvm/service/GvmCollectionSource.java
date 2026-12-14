package com.example.bioplatform.research.collection.gvm.service;

import com.example.bioplatform.research.collection.common.nativecollection.model.NativeCollectionSeed;
import com.example.bioplatform.research.collection.common.nativecollection.service.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import java.nio.file.Path;
import java.util.List;

/** GVM使用页面已验证的ajaxGetAllSubmission分页接口，不解析下载文件或样本明细。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GvmCollectionSource implements NativeCollectionSource {
    private final ObjectMapper json;
    @Override public String code() { return "GVM"; }
    @Override public Page read(long page,int size,Path snapshot,NativeCollectionHttp http) throws Exception {
        String url="https://ngdc.cncb.ac.cn/gvm/ajax/ajaxGetAllSubmission?pageNo="+page+"&pageSize="+size
                +"&sampleType=all&strategy=0&platform=0&sortField=accession&sortOrder=asc";
        return parse(json.readTree(http.get(url)),page,size);
    }
    /** 保留真实GVM编号及BioProject；按用户口径收项目全部出版文献。 */
    public Page parse(JsonNode root,long page,int size) throws Exception {
        if(!root.path("subdataList").isArray() || !root.path("totalCount").asText("").matches("[0-9]+"))
            throw new IllegalStateException("GVM缺少subdataList/totalCount");
        long total=Long.parseLong(root.path("totalCount").asText());
        if(root.path("pageNo").asLong(-1)!=page || root.path("pageSize").asInt(-1)!=size)
            throw new IllegalStateException("GVM分页参数未生效");
        var result=new java.util.ArrayList<NativeCollectionSeed>();
        for(var row:root.path("subdataList")) {
            String accession=row.path("accession").asText("").trim();
            // 原库编号可能有字母、分隔符或版本后缀；只判断包含GVM，不再限制纯数字尾部。
            if(!accession.toUpperCase(java.util.Locale.ROOT).contains("GVM")) {
                log.warn("GVM列表跳过无GVM编号的记录：page={}, dataId={}",page,row.path("dataId").asText(""));
                continue;
            }
            var copy=row.deepCopy(); // 原接口可能返回很长样本列表，保留采集相关字段，不复制样本清单与联系信息。
            ((com.fasterxml.jackson.databind.node.ObjectNode)copy).retain("accession","bioproject","pubmed","journal","year","shortTitle","releaseDate","dataType","dataDesc");
            String pmid=row.path("pubmed").asText("").trim();
            result.add(new NativeCollectionSeed(accession,List.of(accession),NativeHtmlTables.ids(row.path("bioproject").asText(""),"PRJ(?:CA|NA|EB|DA)[A-Z0-9]+"),
                    pmid.matches("[1-9][0-9]{5,11}")?pmid:null,null,null,null,null,
                    "https://ngdc.cncb.ac.cn/gvm/getProjectDetail?project="+java.net.URLEncoder.encode(accession,java.nio.charset.StandardCharsets.UTF_8),copy.toString(),false));
        }
        if(root.path("subdataList").isEmpty() && (page-1)*size<total) throw new IllegalStateException("GVM分页提前为空");
        return new Page(result,page*size>=total,total,root.path("subdataList").size());
    }
}
