package com.example.bioplatform.knowledge.service;

import com.example.bioplatform.common.BusinessException;
import com.example.bioplatform.knowledge.mapper.KnowledgeMapper;
import com.example.bioplatform.knowledge.model.*;
import com.example.bioplatform.research.common.MemberText;
import com.example.bioplatform.research.statistics.prepared.model.ResearchRecordMode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 统一发现、对象检索及年度趋势集中于本模块。
 * 科研结果固定到成功快照的整理修订，不改写原始数据或已有快照。
 */
@Service
@RequiredArgsConstructor
public class KnowledgeService {
    private final KnowledgeMapper mapper;
    private final ObjectMapper json;
    private volatile List<List<String>> dictionary;
    // 已发布修订的成员不变；按修订缓存历史键别名，避免每次趋势/穿透都扫描成员名称。
    private final Map<String, List<String>> entityAliasCache = Collections.synchronizedMap(new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<String>> e) {
            return size() > 256;
        }
    });
    private static final Map<String, String> LABELS = Map.of("PAPER", "论文", "RESOURCE", "科研数据成果", "PATENT", "专利");
    private static final Map<String, String> TABLES = Map.of("AUTHOR", "research_prepared_author", "INSTITUTION", "research_prepared_institution", "FUND", "research_prepared_fund");

    /**
     * 显式词表扩展可审计，原词永远保留；不把模糊匹配冒充自动实体消歧。
     */
    public List<String> expand(String query) {
        String original = query == null ? "" : query.trim();
        if (original.isEmpty()) return List.of();
        var values = new LinkedHashSet<String>();
        values.add(original);
        for (var group : aliases())
            if (group.stream().anyMatch(v -> v.equalsIgnoreCase(original))) values.addAll(group);
        return List.copyOf(values);
    }

    private List<List<String>> aliases() {
        if (dictionary == null) synchronized (this) {
            if (dictionary == null) try (var in = new ClassPathResource("knowledge/aliases.json").getInputStream()) {
                dictionary = json.readValue(in, new TypeReference<>() {
                });
            } catch (Exception ex) {
                throw new IllegalStateException("无法读取知识发现扩展词表", ex);
            }
        }
        return dictionary;
    }

    /**
     * 统一结果与实体优先区使用同一快照及筛选条件，具体对象用其成员键进一步选择。
     */
    public Map<String, Object> search(DiscoveryRequest request) {
        if ("COUNT".equals(request.getSort()))
            throw invalid("统一结果支持相关度、名称和年份排序，产出量排序用于对象列表");
        var q = scope(request, false);
        var response = audit(q);
        response.put("expandedTerms", expand(request.getQuery()));
        response.put("items", mapper.search(q));
        response.put("total", mapper.count(q));
        response.put("page", request.getPage());
        response.put("size", request.getSize());
        // 类型分面忽略当前选中的类型，方便用户切换；其他筛选条件保持不变。
        String target = q.getTarget();
        q.setTarget("ALL");
        var counts = mapper.kinds(q).stream().collect(Collectors.toMap(DiscoveryFacet::getCode, DiscoveryFacet::getCount));
        q.setTarget(target);
        response.put("types", List.of("PAPER", "RESOURCE", "PATENT").stream().map(k -> Map.of("code", k, "name", LABELS.get(k), "count", counts.getOrDefault(k, 0L))).toList());
        var priority = new LinkedHashMap<String, Object>();
        if (!q.getTokens().isEmpty() && !q.getSources().isEmpty())
            for (String type : List.of("AUTHOR", "INSTITUTION", "FUND")) {
                q.setEntityTable(TABLES.get(type));
                q.setSize(5);
                q.setOffset(0);
                q.setSort("RELEVANCE");
                var matches = mapper.entities(q);
                matches.forEach(row -> {
                    cleanEntity(row);
                    cacheEntityAliases(q, row);
                });
                priority.put(type, matches);
            }
        response.put("priorityEntities", priority);
        response.put("priorityRule", "匹配科研人员、机构、基金资助方时，先展示对象卡片；对象内按精确匹配、产出量及名称排序");
        // 学科分面保留当前关键词、类型和年份，忽略当前学科选择以支持横向导航。
        var disciplineFacets = new ArrayList<Map<String, Object>>();
        var frozen = mapper.snapshot(q.getSnapshotId());
        if (frozen != null) for (var entry : topics(frozen).entrySet()) {
            var candidate = new DiscoveryRequest();
            org.springframework.beans.BeanUtils.copyProperties(request, candidate);
            candidate.setSnapshotId(frozen.getId());
            String[] parts = entry.getKey().split("\\|", 2);
            candidate.setDiscipline(parts[0]);
            disciplineFacets.add(Map.of("code", parts[0], "name", parts.length > 1 ? parts[1] : parts[0], "count", mapper.count(scope(candidate, false))));
        }
        response.put("disciplines", disciplineFacets);
        response.put("catalogVersion", "科研记录使用指定快照冻结的整理修订");
        return response;
    }

    /**
     * 完整成员搜索可翻页，既可找排名靠后的作者，也可区分同名不同机构的候选。
     */
    public Map<String, Object> entities(String type, DiscoveryRequest request) {
        var q = scope(request, true);
        q.setEntityTable(table(type));
        q.setTokens(q.getTokens().stream().map(MemberText::keyText).toList());
        if (!"AUTHOR".equals(type) && (blankToNull(request.getAuthorName()) != null || blankToNull(request.getInstitutionName()) != null))
            throw invalid("作者姓名和署名机构条件仅用于AUTHOR对象搜索");
        q.setAuthorExact(!"CONTAINS".equals(request.getAuthorMatch()));
        q.setAuthorName(q.isAuthorExact() && blankToNull(request.getAuthorName()) != null
                ? MemberText.keyText(request.getAuthorName()) : memberTerm(request.getAuthorName()));
        q.setInstitutionName(memberTerm(request.getInstitutionName()));
        if (blankToNull(request.getQuery()) == null && blankToNull(request.getAuthorName()) != null)
            q.setTerm(request.getAuthorName().trim());
        q.setSize(request.getSize());
        var rows = mapper.entities(q);
        rows.forEach(KnowledgeService::cleanEntity);
        rows.forEach(row -> cacheEntityAliases(q, row));
        long total = rows.isEmpty() ? (request.getPage() > 1 ? mapper.entityTotal(q) : 0L) : rows.get(0).getTotalCount();
        boolean more = (long) request.getPage() * request.getSize() < total;
        var result = audit(q);
        result.put("entityType", type);
        result.put("items", rows);
        result.put("total", total);
        result.put("totalPages", (total + request.getSize() - 1) / request.getSize());
        result.put("sourceNames", names(mapper.snapshot(q.getSnapshotId())));
        result.put("page", request.getPage());
        result.put("size", request.getSize());
        result.put("hasMore", more);
        result.put("definition", "AUTHOR按姓名和署名机构组合区分；FUND为资助方口径，不表示项目编号");
        return result;
    }

    /**
     * 一个固定对象跨年比较，缺失排名不当作0；真实无产出的区间年份补0。
     */
    public Map<String, Object> trend(String type, String key, DiscoveryRequest request) {
        var q = entityScope(type, key, request);
        var entity = mapper.entity(q);
        if (entity == null) throw missing("该对象不在所选快照及来源范围内");
        cleanEntity(entity);
        var rows = mapper.trend(q);
        var byYear = rows.stream().collect(Collectors.toMap(DiscoveryYear::getYear, DiscoveryYear::getCount));
        Integer start = q.getFromYear() != null ? q.getFromYear() : rows.isEmpty() ? null : rows.get(0).getYear();
        Integer end = q.getToYear() != null ? q.getToYear() : rows.isEmpty() ? null : rows.get(rows.size() - 1).getYear();
        var series = new ArrayList<Map<String, Object>>();
        if (start != null && end != null) for (int year = start; year <= end; year++)
            series.add(Map.of("year", year, "count", byYear.getOrDefault(year, 0L)));
        long total = mapper.entityCount(q), known = rows.stream().mapToLong(DiscoveryYear::getCount).sum();
        var result = audit(q);
        result.put("entity", entity);
        result.put("entityType", type);
        result.put("series", series);
        result.put("total", total);
        result.put("unknownYearCount", Math.max(0, total - known));
        result.put("metric", "年度去重产出量");
        result.put("definition", "按发表/发布年份统计，不以快照生成时间替代；不代表综合科研能力评分");
        return result;
    }

    /**
     * 趋势点穿透复用同一成员、年份、来源及去重条件，不依赖前50维度结果。
     */
    public Map<String, Object> entityRecords(String type, String key, DiscoveryRequest request) {
        var q = entityScope(type, key, request);
        if (mapper.entity(q) == null) throw missing("对象不存在或不在所选快照范围内");
        var result = audit(q);
        result.put("items", mapper.search(q));
        result.put("total", mapper.count(q));
        result.put("page", request.getPage());
        result.put("size", request.getSize());
        return result;
    }

    private DiscoveryScope entityScope(String type, String key, DiscoveryRequest request) {
        var q = scope(request, true);
        q.setEntityTable(table(type));
        q.setEntityKey(key);
        // 查询词用于寻找候选对象，选中成员键后不再把姓名当作文章全文过滤条件。
        q.setTokens(List.of());
        q.setTerm("");
        var member = mapper.entity(q);
        if (member == null) throw missing("对象不存在或不在所选快照范围内");
        q.setEntityIdentity(MemberText.identity(type, member.getName(), member.getAuthorName(), member.getInstitutionName()));
        String cacheKey = aliasCacheKey(q, q.getEntityIdentity());
        var aliases = entityAliasCache.get(cacheKey);
        if (aliases == null) {
            aliases = List.copyOf(mapper.entityAliasKeys(q));
            entityAliasCache.put(cacheKey, aliases);
        }
        q.setEntityKeys(aliases);

        return q;
    }

    /**
     * 提供真实可调用的成果元数据详情，来源标识、类型、年份及URL都可核验。
     */
    public Map<String, Object> record(String id, DiscoveryRequest request) {
        var q = scope(request, true);
        q.setRecordId(id);
        q.setTarget("ALL");
        q.setTokens(List.of());
        q.setSize(1);
        q.setOffset(0);
        var record = mapper.search(q).stream().findFirst().orElseThrow(() -> missing("记录不存在或不在所选快照范围内"));
        var result = audit(q);
        result.put("record", record);
        var sources = mapper.recordSources(q);
        var sourceNames = names(mapper.snapshot(q.getSnapshotId()));
        result.put("sourceNames", sourceNames);
        for (var source : sources) {
            source.setSourceName(sourceNames.getOrDefault(source.getSourceCode(), source.getSourceCode()));
            if (source.getMetadataJson() != null) try {
                source.setMetadata(json.readTree(source.getMetadataJson()));
            } catch (Exception ex) {
                throw new IllegalStateException("快照详情元数据JSON损坏", ex);
            }
        }
        result.put("sources", sources);
        q.setDocumentIds(sources.stream().map(DiscoverySource::getDocumentId).toList());
        for (String type : List.of("AUTHOR", "INSTITUTION", "FUND", "TOPIC")) {
            q.setEntityTable(tableForDetail(type));
            var members = sources.isEmpty() ? List.<DiscoveryEntity>of() : mapper.recordMembers(q);
            members.forEach(KnowledgeService::cleanEntity);
            result.put(switch (type) {
                case "AUTHOR" -> "authors";
                case "INSTITUTION" -> "institutions";
                case "FUND" -> "funds";
                default -> "topics";
            }, members);
        }
        result.put("fullMetadataAvailable", !sources.isEmpty() && sources.stream().allMatch(s -> s.getMetadata() != null));
        result.put("metadataNote", sources.stream().allMatch(s -> s.getMetadata() != null) ? "详情使用该快照冻结的全部来源信息" : "此历史版本未保存部分原始作者/基金项目字段；已展示全部已整理成员，不使用当前来源数据覆盖历史详情");
        return result;
    }

    private static String tableForDetail(String type) {
        return "TOPIC".equals(type) ? "research_prepared_topic" : table(type);
    }

    private static String aliasCacheKey(DiscoveryScope q, String identity) {
        return q.getRevision() + "|" + q.getEntityTable() + "|" + q.getScope() + "|" + q.getSourceFilter() + "|" + q.getRecordMode() + "|" + q.getTarget() + "|" + q.isIncludeRelated() + "|" + identity;
    }

    private void cacheEntityAliases(DiscoveryScope q, DiscoveryEntity row) {
        // 无年份限制的列表已读全此范围的成员，顺手缓存；年份子集不能冒充完整别名集合。
        if (q.getFromYear() != null || q.getToYear() != null || row.getMemberKeys() == null || row.getAliasCount() == null)
            return;
        var keys = Arrays.stream(row.getMemberKeys().split(",")).filter(k -> k.matches("[a-fA-F0-9]{64}")).distinct().toList();
        if (keys.size() != row.getAliasCount()) return; // GROUP_CONCAT若被数据库截断，回退完整别名查询。
        String type = "research_prepared_author".equals(q.getEntityTable()) ? "AUTHOR" : "INSTITUTION";
        entityAliasCache.put(aliasCacheKey(q, MemberText.identity(type, row.getName(), row.getAuthorName(), row.getInstitutionName())), keys);
    }

    private static void cleanEntity(DiscoveryEntity row) {
        if (row.getName() != null) row.setName(MemberText.display(row.getName()));
        if (row.getAuthorName() != null) row.setAuthorName(MemberText.display(row.getAuthorName()));
        if (row.getInstitutionName() != null) row.setInstitutionName(MemberText.display(row.getInstitutionName()));
        if (row.getSourceCodes() != null)
            row.setSourceCodes(String.join(",", new LinkedHashSet<>(Arrays.asList(row.getSourceCodes().split(",")))));
    }

    public Map<String, Object> options(Long snapshotId) {
        var request = new DiscoveryRequest();
        request.setSnapshotId(snapshotId);
        var q = scope(request, false);
        var snapshot = mapper.snapshot(snapshotId);
        var disciplines = new ArrayList<Map<String, Object>>();
        if (snapshot != null) for (var entry : topics(snapshot).entrySet()) {
            String[] parts = entry.getKey().split("\\|", 2);
            disciplines.add(Map.of("code", parts[0], "name", parts.length > 1 ? parts[1] : parts[0], "sourceCodes", entry.getValue()));
        }
        var result = audit(q);
        result.put("dataTypes", mapper.dataTypes());
        result.put("disciplines", disciplines);
        result.put("sources", snapshot == null ? Map.of() : names(snapshot));
        result.put("recordTypes", List.of(Map.of("code", 1, "kind", "PAPER", "name", "论文"), Map.of("code", 2, "kind", "RESOURCE", "name", "科研数据成果"), Map.of("code", 3, "kind", "PATENT", "name", "专利")));
        result.put("patentStatus", "已预留专利类型，当前没有专利来源；空结果不表示专利功能已通过真实数据验收");
        result.put("dictionary", aliases());
        return result;
    }

    /**
     * 四类服务提供契约而非远程算法执行承诺，便于Swagger和接口客户端逐项验证。
     */
    public List<Map<String, Object>> contracts() {
        List<Map<String, Object>> services = List.of(
                Map.of("type", "DATABASE", "method", "GET", "path", "/api/databases", "parameters", "dataType、keyword（可选）", "description", "数据库目录查询，详情见/api/databases/{id}", "authentication", "本地应用不要求鉴权，部署网关时按网关契约"),
                Map.of("type", "ENTITY", "method", "GET", "path", "/api/knowledge/records/{id}", "parameters", "id（统一检索返回的记录键）、snapshotId（可选）", "description", "论文、科研数据成果或专利的成果元数据详情，保留来源及访问地址", "authentication", "同应用部署配置"),
                Map.of("type", "TOOL", "method", "GET", "path", "/api/tools/{id}", "parameters", "id（工具目录内部主键）", "description", "工具信息及官方访问入口查询，不承诺远端算法执行", "authentication", "同应用部署配置"),
                Map.of("type", "INTEGRATED_SEARCH", "method", "GET", "path", "/api/knowledge/search", "parameters", "query、target、dataType、discipline、snapshotId、scope、fromYear、toYear、sort、page、size", "description", "冻结科研成果元数据的检索、分面及关联发现", "authentication", "同应用部署配置")
        );
        var result = new ArrayList<Map<String, Object>>();
        for (var service : services) {
            var contract = new LinkedHashMap<String, Object>(service);
            contract.put("responseFields", List.of("code", "message", "data", "timestamp"));
            contract.put("dataFields", switch (service.get("type").toString()) {
                case "DATABASE" -> List.of("id", "dbId", "name", "dbUrl", "tools");
                case "ENTITY" ->
                        List.of("snapshotId", "revision", "record", "sources", "authors", "institutions", "funds", "topics", "fullMetadataAvailable", "metadataNote");
                case "TOOL" -> List.of("id", "btId", "name", "btUrl", "httpMethod");
                default -> 
                        List.of("snapshotId", "revision", "items", "total", "types", "disciplines", "expandedTerms", "priorityEntities");
            });
            contract.put("errorStatuses", List.of(400, 404, 500));
            result.add(contract);
        }
        return result;
    }

    private DiscoveryScope scope(DiscoveryRequest request, boolean requireSnapshot) {
        if (request.getFromYear() != null && request.getToYear() != null && request.getFromYear() > request.getToYear())
            throw invalid("开始年份不能晚于结束年份");
        var snapshot = mapper.snapshot(request.getSnapshotId());
        if (snapshot == null && (requireSnapshot || request.getSnapshotId() != null))
            throw missing("没有可用的成功快照，请先完成整理并生成快照");
        var q = new DiscoveryScope();
        q.setSources(List.of());
        q.setSnapshotId(snapshot == null ? null : snapshot.getId());
        q.setTerm(request.getQuery() == null ? "" : request.getQuery().trim());
        q.setTokens(expand(request.getQuery()).stream().map(v -> v.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_")).distinct().toList());
        q.setTarget(request.getTarget());
        q.setSort(request.getSort());
        q.setDataType(blankToNull(request.getDataType()));
        q.setFromYear(request.getFromYear());
        q.setToYear(request.getToYear());
        q.setSize(request.getSize());
        q.setOffset((long) (request.getPage() - 1) * request.getSize());
        Map<String, String> sourceNames = snapshot == null ? Map.of() : names(snapshot);
        if (snapshot != null) {
            q.setRevision(snapshot.getRevision());
            q.setSources(new ArrayList<>(sourceNames.keySet()));
            q.setIncludeRelated(Boolean.TRUE.equals(snapshot.getIncludeRelated()));
            q.setIncludeResources(Boolean.TRUE.equals(snapshot.getIncludeResources()));
            q.setRecordMode(ResearchRecordMode.resolve(snapshot.getRecordMode(), snapshot.getIncludeResources()).name());
        }
        String scope = request.getScope() == null ? "TOTAL" : request.getScope().trim().toUpperCase(Locale.ROOT);
        if (!"TOTAL".equals(scope) && !sourceNames.containsKey(scope)) throw invalid("所选快照没有此数据库来源");
        q.setScope(scope);
        Set<String> selected = null;
        if (blankToNull(request.getDiscipline()) != null) {
            if (snapshot == null) throw invalid("学科导航需要可用快照的分类配置");
            selected = new LinkedHashSet<>();
            boolean found = false;
            for (var entry : topics(snapshot).entrySet())
                if (entry.getKey().split("\\|", 2)[0].equals(request.getDiscipline())) {
                    selected.addAll(entry.getValue());
                    found = true;
                }
            if (!found) throw invalid("未知学科分类");

        }
        // 来源和主题取交集，保证只返回当前范围的科研成果。
        if (!"TOTAL".equals(scope)) {
            if (selected == null) selected = new LinkedHashSet<>(Set.of(scope));
            else selected.retainAll(Set.of(scope));
        }
        if (q.getDataType() != null) {
            if (mapper.dataTypes().stream().noneMatch(t -> t.getCode().equals(q.getDataType())))
                throw invalid("未知数据类型");
            var catalogNames = mapper.databaseNamesForType(q.getDataType()).stream().map(KnowledgeService::normalize).collect(Collectors.toSet());
            var matching = sourceNames.entrySet().stream().filter(e -> catalogNames.contains(normalize(e.getKey())) || catalogNames.contains(normalize(e.getValue()))).map(Map.Entry::getKey).collect(Collectors.toCollection(LinkedHashSet::new));
            if (selected == null) selected = matching;
            else selected.retainAll(matching);
        }
        if (selected != null) {
            q.setSourceFilter(new ArrayList<>(selected));
        }
        return q;
    }

    private Map<String, Object> audit(DiscoveryScope q) {
        var result = new LinkedHashMap<String, Object>();
        result.put("snapshotId", q.getSnapshotId());
        result.put("revision", q.getSnapshotId() == null ? null : q.getRevision());
        result.put("scope", q.getScope());
        result.put("recordMode", q.getRecordMode());
        result.put("includeRelated", q.isIncludeRelated());
        result.put("fromYear", q.getFromYear());
        result.put("toYear", q.getToYear());
        result.put("message", q.getSnapshotId() == null ? "暂无成功科研快照，当前无可查询成果" : "科研记录固定到所选快照的整理修订");
        return result;
    }

    private Map<String, String> names(DiscoverySnapshot snapshot) {
        try {
            return json.readValue(snapshot.getSourceNamesJson(), new TypeReference<>() {
            });
        } catch (Exception ex) {
            throw new IllegalStateException("快照来源配置无效", ex);
        }
    }

    private Map<String, List<String>> topics(DiscoverySnapshot snapshot) {
        try {
            return json.readValue(snapshot.getTopicScopesJson(), new TypeReference<>() {
            });
        } catch (Exception ex) {
            throw new IllegalStateException("快照分类配置无效", ex);
        }
    }

    private static String table(String type) {
        String table = TABLES.get(type);
        if (table == null) throw invalid("对象类型仅支持AUTHOR、INSTITUTION、FUND");
        return table;
    }

    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String memberTerm(String value) {
        String term = blankToNull(value);
        return term == null ? null : MemberText.keyText(term).replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "DISCOVERY_INVALID", message);
    }

    private static BusinessException missing(String message) {
        return new BusinessException(HttpStatus.NOT_FOUND, "DISCOVERY_NOT_FOUND", message);
    }
}
