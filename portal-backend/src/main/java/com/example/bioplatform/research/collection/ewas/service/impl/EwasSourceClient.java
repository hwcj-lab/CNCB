package com.example.bioplatform.research.collection.ewas.service.impl;

import com.example.bioplatform.research.collection.bioproject.service.impl.BioProjectRelatedResourceResolver;
import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite;
import com.example.bioplatform.research.collection.common.service.impl.CollectionHttpTransport;
import com.example.bioplatform.research.collection.common.service.impl.PublicationMetadataEnricher;
import com.example.bioplatform.research.collection.ewas.dto.EwasCollectionStartRequest;
import com.example.bioplatform.research.collection.ewas.model.EwasPublicationTask;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** EWAS网络入口：两类列表均为主文献；不判断cncbBanks，不调用关联发现策略。 */
@Component
public class EwasSourceClient {
    /** 固定官方接口，禁止客户端参数决定请求地址。顺序与持久化datasetIndex一致。 */
    private static final List<String> ENDPOINTS = List.of(
            "https://ngdc.cncb.ac.cn/ewas/browse/publication",
            "https://ngdc.cncb.ac.cn/ewas/browseMR/publication_causation");
    /** 复用公共传输实现，但每个EWAS采集器保留自己的限速状态。 */
    private final CollectionHttpTransport http;
    /** 严格解析列表及元数据。 */
    private final ObjectMapper json;
    /** 复用OpenLB原PMID读取、PubMed回退及作者机构基金合并。 */
    private final PublicationMetadataEnricher metadata;

    /** 独立HTTP状态避免EWAS的限速配置影响已完成的其他采集流程。 */
    @org.springframework.beans.factory.annotation.Autowired
    public EwasSourceClient(ObjectMapper json, BioProjectRelatedResourceResolver projects) {
        this(new CollectionHttpTransport(), json, projects);
    }

    /** 测试可替换网络传输，不启动真实采集。 */
    EwasSourceClient(CollectionHttpTransport http, ObjectMapper json, BioProjectRelatedResourceResolver projects) {
        this.http = http;
        this.json = json;
        this.metadata = new PublicationMetadataEnricher(http, json, projects);
    }

    /** 两个接口分别支持limit与size；同时传入，offset按实际返回条数推进。 */
    public Page page(int dataset, long offset, int size, EwasCollectionStartRequest config,
                     BooleanSupplier stop, Consumer<String> progress) throws Exception {
        http.configure(config.delay());
        String url = ENDPOINTS.get(dataset) + "?offset=" + offset + "&limit=" + size + "&size=" + size;
        return parsePage(json.readTree(http.text(url, config.attempts(), stop, progress)), offset);
    }

    /** 校验total/content契约；接口错误或分页提前变空不能伪装为扫描完成。 */
    static Page parsePage(JsonNode root, long offset) throws IOException {
        if (root == null || !root.path("total").canConvertToLong() || !root.path("content").isArray())
            throw new IOException("EWAS列表响应缺少total/content");
        long total = root.path("total").asLong();
        if (total < 0 || root.path("content").isEmpty() && offset < total)
            throw new IOException("EWAS分页尚未到末尾却返回空列表，offset=" + offset + "，total=" + total);
        return new Page(total, root.path("content"));
    }

    /** 原页面PMID直接补全；输入无项目编号，不查询任何资源链接或关联文献。 */
    public PublicationEnrichmentWrite enrich(EwasPublicationTask task, EwasCollectionStartRequest config,
                                             BooleanSupplier stop, Consumer<String> progress) throws Exception {
        http.configure(config.delay());
        return metadata.enrich(EwasPublicationParser.toMetadataTask(task, json), config.attempts(), stop, progress);
    }

    /** 一页原始记录及上游总条数；总数是列表条数，不是两个入口合并后的唯一文献数。 */
    public record Page(long total, JsonNode rows) { }
}
