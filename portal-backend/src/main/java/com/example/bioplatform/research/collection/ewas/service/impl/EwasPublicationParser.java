package com.example.bioplatform.research.collection.ewas.service.impl;

import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentTask;
import com.example.bioplatform.research.collection.ewas.model.EwasPublicationTask;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** EWAS自身列表结构的纯解析；作者、机构、基金处理交给现有公共元数据组件。 */
public final class EwasPublicationParser {
    private EwasPublicationParser() { }

    /** 接受列表提供的数字或字符串PMID；空值和非编号记录不生成文献任务。 */
    public static String pmid(JsonNode row) {
        String value = row.path("pmid").asText("").trim();
        return value.matches("[1-9][0-9]{5,11}") ? value : null;
    }

    /** 合并两个入口的原文，不以后一入口覆盖前一入口；同入口重读则使用最新列表信息。 */
    public static String mergeSeed(String old, String dataset, JsonNode row, ObjectMapper json) throws Exception {
        ObjectNode seed = old == null ? json.createObjectNode() : (ObjectNode) json.readTree(old);
        seed.set(dataset, row.deepCopy());
        return json.writeValueAsString(seed);
    }

    /** 将列表已有正文元数据作为补全输入；没有标题等信息时不通过DOI或标题猜补PMID。 */
    public static PublicationEnrichmentTask toMetadataTask(EwasPublicationTask task, ObjectMapper json) throws Exception {
        JsonNode seed = json.readTree(task.getSeedJson());
        var result = new PublicationEnrichmentTask();
        result.setId(task.getId());
        result.setRecordKey("PMID:" + task.getPmid());
        result.setPmid(task.getPmid());
        result.setTitle(value(seed, "title"));
        result.setJournalTitle(value(seed, "journal"));
        result.setAbstractText(value(seed, "abst"));
        String doi = value(seed, "doi");
        result.setDoi(doi == null ? null : doi.replaceFirst("(?i)^https?://(?:dx\\.)?doi\\.org/", "").toLowerCase(java.util.Locale.ROOT));
        String date = value(seed, "publicationDate");
        if (date != null && date.matches("[12][0-9]{3}(?:-.*)?")) result.setPubYear(Integer.valueOf(date.substring(0, 4)));
        result.setAuthorsJson("[]");
        result.setGrantsJson("[]");
        result.setCncbBanksJson("[]");
        result.setMeshHeadingsJson("[]");
        // 不设置bioprojectAccession，公共补全仅查原PMID，不进入项目链接或关联发现分支。
        return result;
    }

    /** 优先普通列表的非空信息，缺失时使用因果列表对应字段。 */
    private static String value(JsonNode seed, String field) {
        for (String dataset : java.util.List.of("association", "causation")) {
            JsonNode value = seed.path(dataset).path(field);
            if (value.isValueNode() && !value.isNull() && !value.asText().isBlank()) return value.asText().trim();
        }
        return null;
    }
}
