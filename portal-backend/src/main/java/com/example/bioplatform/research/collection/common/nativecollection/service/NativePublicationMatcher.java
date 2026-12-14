package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.common.nativecollection.model.NativeCollectionSeed;
import com.example.bioplatform.research.common.PublicationValues;
import com.fasterxml.jackson.databind.JsonNode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 只在已确认BioProject出版列表中匹配，绝不联网按标题搜索或猜PMID。 */
public final class NativePublicationMatcher {
    private NativePublicationMatcher() { }
    /** OMIX匹配当前页面文章；GVM/BioSample按确认口径返回项目全部出版物。 */
    public static List<JsonNode> select(NativeCollectionSeed seed,JsonNode project) {
        var papers=new ArrayList<JsonNode>();
        if(!project.path("listPublication").isArray()) throw new IllegalArgumentException("项目缺少出版列表");
        for(var paper:project.path("listPublication")) {
            if(!seed.matchArticle()) { papers.add(paper); continue; }
            String doi=doi(seed.doi()),candidate=doi(PublicationValues.text(paper,"doi"));
            if(!doi.isEmpty() && doi.equals(candidate)) papers.add(paper);
        }
        if(!seed.matchArticle()) return distinct(papers);
        if(!papers.isEmpty()) { var matched=distinct(papers);return matched.size()==1?matched:List.of(); }
        String title=title(seed.title());
        for(var paper:project.path("listPublication")) {
            String candidateDoi=doi(PublicationValues.text(paper,"doi"));
            if(!doi(seed.doi()).isEmpty() && !candidateDoi.isEmpty() && !doi(seed.doi()).equals(candidateDoi)) continue;
            if(!title.isEmpty() && title.equals(title(PublicationValues.text(paper,"articleTitle")))) papers.add(paper);
        }
        // 多个不同身份的精确标题命中也不强行选第一篇。
        var unique=distinct(papers);
        return unique.size()>1 ? List.of() : unique;
    }
    /** PMID优先，缺失时保留DOI或项目内标题身份，不丢掉已明确存在的论文。 */
    public static String key(JsonNode paper,String project) {
        String pmid=PublicationValues.text(paper,"pubmedId");
        if(pmid.matches("[1-9][0-9]{5,11}")) return "PMID:"+pmid;
        String doi=doi(PublicationValues.text(paper,"doi"));
        if(!doi.isBlank()) return "DOI:"+doi;
        String title=title(PublicationValues.text(paper,"articleTitle"));
        if(title.isBlank()) throw new IllegalArgumentException("出版信息缺少PMID、DOI和标题");
        return "TITLE:"+PublicationValues.sha(project+"\u001f"+title);
    }
    /** 在项目记录内去除同一出版物的重复行。 */
    private static List<JsonNode> distinct(List<JsonNode> rows) {
        var unique=new java.util.LinkedHashMap<String,JsonNode>();
        for(var row:rows) unique.putIfAbsent(key(row,""),row);
        return List.copyOf(unique.values());
    }
    /** DOI前缀、大小写和空白的确定性规范化。 */
    public static String doi(String value) {
        return value==null?"":value.trim().replaceFirst("(?i)^https?://(?:dx\\.)?doi\\.org/","").toLowerCase(Locale.ROOT);
    }
    /** 仅统一Unicode、标点与空白，不做相似度或关键词匹配。 */
    public static String title(String value) {
        return value==null?"":Normalizer.normalize(NativeHtmlTables.plain(value).replace('\u2212','-'),Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[\\p{P}\\p{Z}\\s]+","");
    }
}
