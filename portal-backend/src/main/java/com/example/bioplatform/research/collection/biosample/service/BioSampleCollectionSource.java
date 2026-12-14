package com.example.bioplatform.research.collection.biosample.service;

import com.example.bioplatform.research.collection.common.nativecollection.model.NativeCollectionSeed;
import com.example.bioplatform.research.collection.common.nativecollection.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/** BioSample只读取NGDC/SAMC浏览分页；不把样本标题当作论文标题。 */
@Component
@RequiredArgsConstructor
public class BioSampleCollectionSource implements NativeCollectionSource {
    private final ObjectMapper json;
    @Override public String code() { return "BIOSAMPLE"; }
    @Override public Page read(long page,int size,Path snapshot,NativeCollectionHttp http) throws Exception {
        String base="https://ngdc.cncb.ac.cn/biosample/browse/";
        http.session(base);
        return parse(http.get(base+"?pageNo="+page+"&pageSize="+size),page,size);
    }
    /** 页面只解析all_table；INSDC表和全站通用引用均不进入本采集范围。 */
    public Page parse(String html,long page,int size) throws Exception {
        var table=NativeHtmlTables.table(html,"all_table");
        var result=new java.util.ArrayList<NativeCollectionSeed>();
        for(var cells:NativeHtmlTables.rows(table)) {
            if(cells.size()<6) throw new IllegalStateException("BioSample列表列数变化");
            var ids=NativeHtmlTables.ids(cells.get(0),"SAMC[0-9]+");
            if(ids.size()!=1) throw new IllegalStateException("BioSample缺少唯一样本编号");
            var projects=NativeHtmlTables.ids(cells.get(3),"PRJ(?:CA|NA|EB|DA)[A-Z0-9]+");
            var raw=json.createObjectNode().put("accession",ids.get(0)).put("sampleTitle",NativeHtmlTables.plain(cells.get(1)))
                    .put("organism",NativeHtmlTables.plain(cells.get(2))).put("releaseDate",NativeHtmlTables.plain(cells.get(5)));
            raw.set("projects",json.valueToTree(projects));
            result.add(new NativeCollectionSeed(ids.get(0),ids,projects,null,null,null,null,null,
                    "https://ngdc.cncb.ac.cn/biosample/browse/"+ids.get(0),raw.toString(),false));
        }
        String plain=NativeHtmlTables.plain(html);
        var total=Pattern.compile("Total Items:\\s*([0-9,]+)").matcher(plain);
        if(!total.find()) throw new IllegalStateException("BioSample列表缺少总数");
        long count=Long.parseLong(total.group(1).replace(",",""));
        // 页面可能含空白分隔的Page 2/46792，检查实际页号，防止会话丢失后被退回第一页。
        var actual=Pattern.compile("Page\\s+([0-9]+)\\s*/\\s*([0-9]+)").matcher(plain);
        if(!actual.find() || Long.parseLong(actual.group(1))!=page
                || Long.parseLong(actual.group(2))!=Math.max(1,(count+size-1)/size))
            throw new IllegalStateException("BioSample分页参数未生效");
        if(result.isEmpty() && (page-1)*size<count) throw new IllegalStateException("BioSample分页提前为空");
        return new Page(groupByProjects(result),page*size>=count,count,result.size());
    }

    /**
     * 请求项目详情之前合并本页相同项目集合的样本，避免逐样本重复解析同一项目出版列表。
     * 各SAMC编号保留在accessions中，由公共写入器一次保存全部资源—文献映射。
     * 键包含本组样本集合，下一页出现新样本时仍会处理映射，不因项目已出现而漏掉资源。
     */
    private List<NativeCollectionSeed> groupByProjects(List<NativeCollectionSeed> samples) {
        var grouped=new java.util.LinkedHashMap<String,java.util.List<NativeCollectionSeed>>();
        for(var sample:samples) {
            String key=sample.projects().isEmpty()?"SAMPLE:"+sample.key()
                    :"PROJECTS:"+String.join(",",new java.util.TreeSet<>(sample.projects()));
            grouped.computeIfAbsent(key,ignored->new java.util.ArrayList<>()).add(sample);
        }
        var result=new java.util.ArrayList<NativeCollectionSeed>();
        for(var group:grouped.values()) {
            var first=group.get(0);
            var accessions=new java.util.LinkedHashSet<String>();
            group.forEach(sample->accessions.addAll(sample.accessions()));
            var projects=List.copyOf(new java.util.TreeSet<>(first.projects()));
            // 单个样本沿用旧业务键，兼容已保存的SAMC任务；组合键不使用易漂移的页号。
            String key=accessions.size()==1?first.key():"BIOSAMPLE_GROUP:"
                    +com.example.bioplatform.research.common.PublicationValues.sha(String.join(",",projects)+"\u001f"+String.join(",",new java.util.TreeSet<>(accessions)));
            result.add(new NativeCollectionSeed(key,List.copyOf(accessions),projects,first.pmid(),first.doi(),
                    first.title(),first.journal(),first.year(),first.sourceUrl(),first.rawJson(),false));
        }
        return result;
    }
}
