package com.example.bioplatform.knowledge;

import com.example.bioplatform.knowledge.mapper.KnowledgeMapper;
import com.example.bioplatform.knowledge.model.*;
import com.example.bioplatform.knowledge.service.KnowledgeService;
import com.example.bioplatform.research.common.PublicationValues;
import com.example.bioplatform.research.statistics.prepared.mapper.PreparedStatisticsMapper;
import com.example.bioplatform.research.statistics.prepared.model.PreparedScope;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** H2隔离样本验证真实Mapper、版本范围、去重、分页、趋势与HTTP契约，不访问业务MySQL。 */
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("demo") @Transactional
class KnowledgeIntegrationTest {
    @Test void authorAndInstitutionConditionsApplyToSameSignatureWithCanonicalCounts() throws Exception {
        // 同一篇论文的另一位合作者在Y机构，不能把其机构误配给Alice。
        member(17003,"author",PublicationValues.sha("coauthor-y"),"Bob · University Y","Bob","University Y");
        var r=request();r.setAuthorName("alice");r.setInstitutionName("university x");
        var rows=(List<DiscoveryEntity>)service.entities("AUTHOR",r).get("items");
        assertEquals(1,rows.size());assertEquals(ALICE,rows.get(0).getKey());assertEquals(2L,rows.get(0).getCount());
        r.setInstitutionName("University Y");assertTrue(((List<?>)service.entities("AUTHOR",r).get("items")).isEmpty());
        r.setInstitutionName(null);assertEquals(1,((List<?>)service.entities("AUTHOR",r).get("items")).size());
        r.setAuthorName("Ali");assertTrue(((List<?>)service.entities("AUTHOR",r).get("items")).isEmpty());
        r.setAuthorMatch("CONTAINS");assertEquals(1,((List<?>)service.entities("AUTHOR",r).get("items")).size());
        r.setAuthorName("%");assertTrue(((List<?>)service.entities("AUTHOR",r).get("items")).isEmpty());
        mvc.perform(get("/api/knowledge/entities/INSTITUTION").param("snapshotId","7101").param("authorName","Alice"))
                .andExpect(status().isBadRequest());
    }
    @Test void discoveryContainsOnlyResearchKindsAndRejectsCatalogTargets() throws Exception {
        var r=request();var result=service.search(r);
        assertEquals(4L,result.get("total"));
        assertEquals(Set.of("PAPER","RESOURCE","PATENT"),((List<Map<String,Object>>)result.get("types")).stream().map(x->x.get("code")).collect(java.util.stream.Collectors.toSet()));
        for(String target:List.of("DATABASE","TOOL"))mvc.perform(get("/api/knowledge/search").param("snapshotId","7101").param("target",target)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/databases")).andExpect(status().isOk());
    }
    @Autowired JdbcTemplate db;
    @Autowired KnowledgeService service;
    @Autowired KnowledgeMapper knowledge;
    @Autowired com.example.bioplatform.research.preparation.mapper.PreparationMapper preparationMapper;
    @Autowired PreparedStatisticsMapper prepared;
    @Autowired MockMvc mvc;
    private static final String ALICE=PublicationValues.sha("alice\u001funiversity x");

    @BeforeEach void samples() {
        // 测试复用同一个修订号构造不同样本；生产中的成功修订不可变。
        ((Map<?,?>)org.springframework.test.util.ReflectionTestUtils.getField(service,"entityAliasCache")).clear();
        db.update("INSERT INTO research_preparation_job(id,status,source_codes_json,started_time) VALUES(7001,'SUCCESS','[\"A\",\"B\"]',CURRENT_TIMESTAMP)");
        snapshot(7100,7000,"PAPER",false);
        snapshot(7101,7001,"ALL",false);
        document(17001,"A","PUBLICATION","100","10/test.same","Needle paper",2022,true,7001,null);
        document(17002,"B","PUBLICATION","100","10/test.same","Needle paper",2023,true,7001,null);
        document(17003,"A","PUBLICATION","101",null,"Second paper",2024,true,7001,null);
        document(17004,"B","PUBLICATION",null,"10/test.same","DOI bridge paper",2022,true,7001,null);
        document(17005,"A","RESOURCE",null,null,"Resource dataset",2023,true,7001,null);
        document(17006,"B","PATENT",null,null,"Patent sample",2024,true,7001,null);
        document(17007,"A","PUBLICATION","102",null,"Related paper",2021,false,7001,null);
        document(17008,"A","PUBLICATION","101",null,"Old paper",2019,true,7000,7001L);
        db.update("INSERT INTO research_prepared_identity(revision,doi,pmid) VALUES(7001,'10/test.same','100')");
        for(long id:List.of(17001L,17002L,17003L,17004L))member(id,"author",ALICE,"Alice · University X","Alice","University X");
        member(17008,"author",ALICE,"Alice · University X","Alice","University X");
        member(17005,"author",PublicationValues.sha("bob"),"Bob · Institute Y","Bob","Institute Y");
        member(17006,"author",PublicationValues.sha("pat"),"Pat · Institute Z","Pat","Institute Z");
        for(long id:List.of(17001L,17002L,17003L,17004L))member(id,"institution",PublicationValues.sha("university x"),"University X",null,null);
        member(17003,"fund",PublicationValues.sha("funder"),"Funder",null,null);
        // 首页没有任何维度排名行，仍须从完整成员中找到第61个测试作者。
        for(int i=0;i<60;i++)member(17003,"author",PublicationValues.sha("other"+i),"Other "+i,"Other "+i,null);
        member(17003,"author",PublicationValues.sha("beyond"),"Beyond Fifty","Beyond Fifty",null);
    }
    void snapshot(long id,long revision,String mode,boolean related){
        db.update("INSERT INTO research_stat_snapshot(id,version_no,snapshot_name,status,source_codes,source_count,include_related,include_resources,record_mode,started_time) VALUES(?,?,'test','SUCCESS','A,B',2,?,TRUE,?,CURRENT_TIMESTAMP)",id,id,related,mode);
        db.update("INSERT INTO research_prepared_snapshot(snapshot_id,preparation_revision,source_names_json,topic_scopes_json) VALUES(?,?,?,?)",id,revision,"{\"A\":\"GenBase\",\"B\":\"GSA\"}","{\"SEQ|Sequence\":[\"A\"],\"OTHER|Other\":[\"B\"]}");
    }
    void document(long id,String source,String kind,String pmid,String doi,String title,int year,boolean primary,long from,Long until){
        String key="PUBLICATION".equals(kind)?pmid==null?"D:"+doi:"P:"+pmid:kind+":"+id;
        String sourceKey=pmid==null?kind+":"+id:"PMID:"+pmid;
        db.update("INSERT INTO research_prepared_document(id,source_code,source_key,source_hash,document_key,pmid,doi,title,pub_year,source_url,record_kind,primary_flag,content_hash,seen_run,valid_from,valid_until) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",id,source,sourceKey,PublicationValues.sha(sourceKey),key,pmid,doi,title,year,"https://example.org/"+id,kind,primary,"hash"+id,from,from,until);
    }
    void member(long id,String type,String key,String label,String author,String institution){
        db.update("INSERT INTO research_prepared_"+type+"(document_id,source_code,document_key,member_key,display_name,author_name,institution_name) SELECT id,source_code,document_key,?,?,?,? FROM research_prepared_document WHERE id=?",key,label,author,institution,id);
    }
    DiscoveryRequest request(){var r=new DiscoveryRequest();r.setSnapshotId(7101L);return r;}
    PreparedScope scope(String mode){var q=new PreparedScope();q.setRevision(7001);q.setSources(List.of("A","B"));q.setRecordMode(mode);return q;}

    @Test void recordModesAreDisjointAndLegacyMixedDoesNotAcquirePatents(){
        assertEquals(2,prepared.count(scope("PAPER")));
        assertEquals(1,prepared.count(scope("RESOURCE")));
        assertEquals(1,prepared.count(scope("PATENT")));
        assertEquals(3,prepared.count(scope("PAPER_RESOURCE")));
        assertEquals(4,prepared.count(scope("ALL")));
        var legacy=scope(null);legacy.setIncludeResources(true);assertEquals(3,prepared.count(legacy));
        assertEquals(1,prepared.patents(scope("ALL")));
    }
    @Test void searchesAllMembersAndTrendUsesPublicationYearAndFixedRevision(){
        var r=request();r.setQuery("Beyond Fifty");
        var found=(List<?>)service.entities("AUTHOR",r).get("items");assertEquals(1,found.size());
        r.setQuery(null);r.setFromYear(2021);r.setToYear(2024);
        var trend=service.trend("AUTHOR",ALICE,r);
        assertEquals(2L,trend.get("total"));
        assertEquals(List.of(Map.of("year",2021,"count",0L),Map.of("year",2022,"count",1L),Map.of("year",2023,"count",0L),Map.of("year",2024,"count",1L)),trend.get("series"));
        r.setFromYear(2023);r.setToYear(2023);assertEquals(0L,service.entityRecords("AUTHOR",ALICE,r).get("total"));
        r.setSnapshotId(7100L);r.setFromYear(null);r.setToYear(null);
        assertEquals(List.of(Map.of("year",2019,"count",1L)),service.trend("AUTHOR",ALICE,r).get("series"));
    }
    @Test void wordExpansionAndPriorityAreRealAndWildcardInputIsLiteral(){
        assertTrue(service.expand("Genome Sequence Archive").contains("GSA"));
        var r=request();r.setQuery("Alice");r.setTarget("PAPER");
        var response=service.search(r);assertEquals(2L,response.get("total"));
        var priority=(Map<?,?>)response.get("priorityEntities");assertFalse(((List<?>)priority.get("AUTHOR")).isEmpty());
        r.setQuery("%");assertEquals(0L,service.search(r).get("total"));
    }
    @Test void typeFacetsPaginationSourcesAndInvalidInputsAreObservable() throws Exception {
        var r=request();r.setTarget("PATENT");assertEquals(1L,service.search(r).get("total"));
        r.setTarget("PAPER");r.setSize(1);var first=(List<?>)service.search(r).get("items");
        r.setPage(2);assertNotEquals(first,service.search(r).get("items"));
        assertEquals(3,((List<?>)service.record("P:100",request()).get("sources")).size());
        mvc.perform(get("/api/knowledge/search").param("snapshotId","7101").param("target","INVALID")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/knowledge/entities/AUTHOR/"+ALICE+"/trend").param("snapshotId","7101")).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2));
        mvc.perform(get("/api/knowledge/contracts")).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(4));
        mvc.perform(get("/api/knowledge/contracts")).andExpect(jsonPath("$.data[0].responseFields[0]").value("code"));
        mvc.perform(get("/api/knowledge/search").param("fromYear","2024").param("toYear","2023")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DISCOVERY_INVALID"));
    }
    @Test void filtersKeepMemberCountsConsistentWithCanonicalYearsAndSourceScope(){
        var r=request();r.setQuery("Alice");r.setFromYear(2023);r.setToYear(2023);
        assertTrue(((List<?>)service.entities("AUTHOR",r).get("items")).isEmpty());
        r=request();r.setScope("A");r.setDiscipline("OTHER");r.setTarget("PAPER");
        assertEquals(0L,service.search(r).get("total"));
        r=request();r.setDiscipline("SEQ");r.setTarget("PAPER");
        assertEquals(2L,service.search(r).get("total"));
        db.update("DELETE FROM research_prepared_author WHERE document_id=17006");
        db.update("DELETE FROM research_prepared_document WHERE id=17006");
        r=request();r.setTarget("PATENT");assertEquals(0L,service.search(r).get("total"));
    }
    @Test void emptyTitleDoesNotHideCrossSourceTitleOrLeadDefaultResults(){
        db.update("UPDATE research_prepared_document SET title='   ' WHERE id=17001");
        assertEquals("DOI bridge paper", ((DiscoveryHit)service.record("P:100",request()).get("record")).getTitle());
        document(17009,"A","PUBLICATION","103",null,"",2020,true,7001,null);
        var r=request();r.setTarget("PAPER");
        var rows=(List<DiscoveryHit>)service.search(r).get("items");
        assertEquals("P:103",rows.get(rows.size()-1).getId());
        assertTrue(rows.get(0).getTitle()!=null&&!rows.get(0).getTitle().isBlank());
        // 明确检索标识仍能查到缺标题记录，不把它从结果集合中删除。
        r.setQuery("103");
        assertEquals(1L,service.search(r).get("total"));
    }

    @Test void unicodeSpaceAliasesMergeCountsTrendRecordsAndPagination() {
        String normal=PublicationValues.sha("university x"),nbsp=PublicationValues.sha("university\u00a0x");
        member(17001,"institution",nbsp,"University\u00a0X",null,null); // 同论文重复署名，不可把计数相加。
        document(17010,"A","PUBLICATION","103",null,"Third paper",2024,true,7001,null);
        member(17010,"institution",nbsp,"University\u00a0X",null,null);
        member(17003,"institution",PublicationValues.sha("hospital"),"University X Cancer Hospital",null,null);
        var r=request();r.setQuery("University X");r.setSize(1);r.setSort("COUNT");
        var first=service.entities("INSTITUTION",r);
        assertEquals(2L,first.get("total"));assertEquals(true,first.get("hasMore"));
        var merged=((List<DiscoveryEntity>)first.get("items")).get(0);assertEquals("University X",merged.getName());assertEquals(3L,merged.getCount());
        assertTrue(merged.getSourceCodes().contains("A"));assertTrue(merged.getSourceCodes().contains("B"));
        r.setPage(2);var second=service.entities("INSTITUTION",r);assertEquals(2L,second.get("total"));assertEquals(false,second.get("hasMore"));
        assertEquals("University X Cancer Hospital",((List<DiscoveryEntity>)second.get("items")).get(0).getName());
        r.setPage(3);assertEquals(2L,service.entities("INSTITUTION",r).get("total"));
        for(String key:List.of(normal,nbsp)){
            assertEquals(3L,service.trend("INSTITUTION",key,request()).get("total"));
            assertEquals(3L,service.entityRecords("INSTITUTION",key,request()).get("total"));
        }
        r.setPage(1);r.setSize(20);r.setFromYear(2024);r.setToYear(2024);
        var yearRows=(List<DiscoveryEntity>)service.entities("INSTITUTION",r).get("items");
        assertEquals(2L,yearRows.stream().filter(e->e.getName().equals("University X")).findFirst().orElseThrow().getCount());
        assertEquals(2L,service.trend("INSTITUTION",normal,r).get("total"));
    }

    @Test void recordDetailIncludesAllMembersAndFrozenMetadataWithoutTopFiftyLimit() {
        db.update("UPDATE research_prepared_document SET metadata_json=? WHERE id=17003","{\"authors\":[{\"fullName\":\"Alice\"}],\"funds\":[{\"agency\":\"Funder\",\"grantId\":\"G-1\"}]}");
        var detail=service.record("P:101",request());
        assertEquals(62,((List<?>)detail.get("authors")).size());
        assertEquals(1,((List<?>)detail.get("institutions")).size());assertEquals(1,((List<?>)detail.get("funds")).size());
        var source=((List<DiscoverySource>)detail.get("sources")).get(0);
        assertEquals("GenBase",source.getSourceName());assertEquals("G-1",source.getMetadata().path("funds").get(0).path("grantId").asText());
        assertEquals(true,detail.get("fullMetadataAvailable"));
        assertEquals(false,service.record("P:100",request()).get("fullMetadataAvailable"));
    }

    @Test void preparedDocumentWriterPersistsFrozenDetailMetadata() {
        var d=new com.example.bioplatform.research.preparation.model.PreparedDocument();
        d.setSourceCode("A");d.setSourceKey("PMID:999");d.setSourceHash(PublicationValues.sha("PMID:999"));d.setDocumentKey("P:999");d.setPmid("999");
        d.setTitle("Frozen paper");d.setRecordKind("PUBLICATION");d.setPrimaryFlag(true);d.setContentHash("a".repeat(64));d.setSeenRun(7001L);d.setValidFrom(7001L);
        d.setMetadataJson("{\"funds\":[{\"agency\":\"Agency\",\"grantId\":\"FROZEN-1\"}]}");
        preparationMapper.insertDocument(d);
        var source=((List<DiscoverySource>)service.record("P:999",request()).get("sources")).get(0);
        assertEquals("FROZEN-1",source.getMetadata().path("funds").get(0).path("grantId").asText());
    }
}
