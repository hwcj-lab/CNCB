package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.common.nativecollection.mapper.NativeCollectionMapper;
import com.example.bioplatform.research.collection.common.nativecollection.model.*;
import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite;
import com.example.bioplatform.research.collection.common.mapper.RoutedPublicationMapper;
import com.example.bioplatform.research.collection.common.mapper.PublicationRelationCollectionMapper;
import com.example.bioplatform.research.integration.service.ResearchPublicationIntegrationService;
import com.example.bioplatform.research.integration.service.impl.RoutedResearchPublicationSource;
import com.example.bioplatform.research.collection.omix.service.OmixCollectionSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.context.annotation.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import javax.sql.DataSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 执行真实Mapper XML验证来源内去重、资源映射、无PMID读取及写入事务。 */
class NativeCollectionPersistenceTest {
    @Configuration @EnableTransactionManagement
    static class Config {
        @Bean DataSource dataSource()throws Exception {
            var ds=new JdbcDataSource();ds.setURL("jdbc:h2:mem:native_"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
            try(var c=ds.getConnection();var s=c.createStatement()) {
                s.execute("CREATE TABLE research_native_collection_job(id BIGINT AUTO_INCREMENT PRIMARY KEY,source_code VARCHAR(40),status VARCHAR(20),next_page BIGINT DEFAULT 1,page_size INT,list_complete BOOLEAN DEFAULT FALSE,last_page_hash CHAR(64),cache_file TEXT,rows_scanned BIGINT DEFAULT 0,records_processed BIGINT DEFAULT 0,publications_processed BIGINT DEFAULT 0,last_error TEXT,started_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,completed_time TIMESTAMP)");
                s.execute("CREATE TABLE research_native_record_task(id BIGINT AUTO_INCREMENT PRIMARY KEY,job_id BIGINT,record_hash CHAR(64),seed_json TEXT,status VARCHAR(20),attempt_count INT DEFAULT 0,last_error TEXT,completed_time TIMESTAMP,UNIQUE(job_id,record_hash))");
                s.execute("CREATE TABLE research_native_project_cache(id BIGINT AUTO_INCREMENT PRIMARY KEY,job_id BIGINT,accession VARCHAR(64),payload TEXT,last_error TEXT,UNIQUE(job_id,accession))");
                s.execute("CREATE TABLE research_native_paper_task(id BIGINT AUTO_INCREMENT PRIMARY KEY,job_id BIGINT,publication_key VARCHAR(400),seed_json TEXT,content_hash CHAR(64),metadata_json TEXT,status VARCHAR(20),attempt_count INT DEFAULT 0,last_error TEXT,completed_time TIMESTAMP,UNIQUE(job_id,publication_key))");
                s.execute("CREATE TABLE research_native_publication_resource(id BIGINT AUTO_INCREMENT PRIMARY KEY,source_code VARCHAR(40),publication_key VARCHAR(400),pmid VARCHAR(32),resource_accession VARCHAR(100),bioproject_accessions TEXT,UNIQUE(source_code,publication_key,resource_accession))");
                for(String name:List.of("omix","gvm","biosample"))s.execute("CREATE TABLE "+name+"_publication(id BIGINT AUTO_INCREMENT PRIMARY KEY,native_record_key VARCHAR(400) UNIQUE,native_accession VARCHAR(100),bioproject_accession TEXT,pmid VARCHAR(32) UNIQUE,doi TEXT,title TEXT,pub_year INT,journal_title TEXT,abstract_text TEXT,source_url TEXT,authors_json TEXT,affiliation_info TEXT,grants_json TEXT,cncb_banks_json TEXT,keyword_list TEXT,mesh_headings_json TEXT,raw_payload TEXT,is_primary INT DEFAULT 1,is_related INT DEFAULT 0,source_hash CHAR(64),fetched_at TIMESTAMP,update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,relation_status VARCHAR(20) DEFAULT 'PENDING',relation_last_error TEXT,relation_attempt_count INT DEFAULT 0,relation_checked_at TIMESTAMP)");
            }return ds;
        }
        @Bean SqlSessionTemplate sessions(DataSource ds)throws Exception {
            var cfg=new org.apache.ibatis.session.Configuration();cfg.setMapUnderscoreToCamelCase(true);
            var factory=new SqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(cfg);
            factory.setMapperLocations(new ClassPathResource("mapper/research/NativeCollectionMapper.xml"),new ClassPathResource("mapper/research/RoutedPublicationMapper.xml"),new ClassPathResource("mapper/research/PublicationRelationCollectionMapper.xml"));
            return new SqlSessionTemplate(Objects.requireNonNull(factory.getObject()));
        }
        @Bean NativeCollectionMapper mapper(SqlSessionTemplate t){return t.getMapper(NativeCollectionMapper.class);}
        @Bean RoutedPublicationMapper routed(SqlSessionTemplate t){return t.getMapper(RoutedPublicationMapper.class);}
        @Bean DataSourceTransactionManager transactionManager(DataSource ds){return new DataSourceTransactionManager(ds);}
        @Bean ObjectMapper json(){return new ObjectMapper();}
        @Bean NativeSourceFactory sources(ObjectMapper json){return new NativeSourceFactory(List.of(new OmixCollectionSource(json)));}
        @Bean ResearchPublicationIntegrationService integration(){return mock(ResearchPublicationIntegrationService.class);}
        @Bean NativeRecordWriter recordWriter(NativeCollectionMapper m,ObjectMapper j){return new NativeRecordWriter(m,j);}
        @Bean NativePublicationWriter writer(NativeCollectionMapper m,NativeSourceFactory f,ResearchPublicationIntegrationService i,ObjectMapper j){return new NativePublicationWriter(m,f,i,j);}
    }
    NativeCollectionJob job(NativeCollectionMapper m){var j=new NativeCollectionJob();j.setSourceCode("OMIX");j.setPageSize(50);j.setCacheFile("test.json");m.create(j);return m.job(j.getId());}
    NativeRecordTask record(NativeCollectionMapper m,long job,String name){var t=new NativeRecordTask();t.setJobId(job);t.setRecordHash(com.example.bioplatform.research.common.PublicationValues.sha(name));t.setSeedJson("{}");m.records(List.of(t));return m.pendingRecords(job,100).get(0);}
    NativeCollectionSeed seed(String accession){return new NativeCollectionSeed(accession,List.of(accession),List.of("PRJCA002715"),null,null,"Paper",null,2020,"https://ngdc.cncb.ac.cn/omix/release/"+accession,"{}",true);}
    @Test void multipleResourcesReuseOnePaperAndCompletedMetadata()throws Exception {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            var m=ctx.getBean(NativeCollectionMapper.class);var j=job(m);var json=ctx.getBean(ObjectMapper.class);
            var paper=new NativeResolvedPaper("PMID:33257699","PRJCA002715",json.readTree("{\"pubmedId\":\"33257699\",\"articleTitle\":\"Paper\"}"),json.createArrayNode());
            var writer=ctx.getBean(NativeRecordWriter.class);
            writer.save("OMIX",record(m,j.getId(),"a"),seed("OMIX267"),List.of(paper),"SUCCESS",null);
            var task=m.nextPaper(j.getId());m.finishPaper(task.getId(),"SUCCESS","{}",null);
            writer.save("OMIX",record(m,j.getId(),"b"),seed("OMIX268"),List.of(paper),"SUCCESS",null);
            assertNull(m.nextPaper(j.getId()));assertEquals("{}",m.paper(j.getId(),paper.key()).getMetadataJson());
            assertEquals(2,m.publicationResources("OMIX",paper.key(),0,100).size());
            assertFalse(m.paper(j.getId(),paper.key()).getSeedJson().contains("OMIX268"));
            m.finish(j.getId(),"FAILED","test");assertEquals(1,m.resume(j.getId()));
            m.finishRecord(1,"FAILED","temporary");assertEquals(1,m.retryRecords(j.getId()));
        }
    }
    NativePaperTask task(NativeCollectionMapper m,long job,String key)throws Exception {
        var t=new NativePaperTask();t.setJobId(job);t.setPublicationKey(key);t.setContentHash("a".repeat(64));
        t.setSeedJson("{\"accession\":\"OMIX267\",\"sourceUrl\":\"https://ngdc.cncb.ac.cn/omix/release/OMIX267\",\"projects\":[\"PRJCA002715\"],\"grants\":[]}");m.queuePaper(t);return m.nextPaper(job);
    }
    PublicationEnrichmentWrite row(){var r=new PublicationEnrichmentWrite();r.setDoi("10.1234/example");r.setTitle("DOI-only paper");r.setAuthorsJson("[]");r.setGrantsJson("[]");r.setCncbBanksJson("[]");r.setMeshHeadingsJson("[]");r.setStatus("NO_PMID");return r;}
    @Test void doiOnlyPaperIsIdempotentAndReachableByIntegrationSourceKey()throws Exception {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            var m=ctx.getBean(NativeCollectionMapper.class);var j=job(m);var task=task(m,j.getId(),"DOI:10.1234/example");
            var writer=ctx.getBean(NativePublicationWriter.class);writer.save("OMIX",task,row(),"{}");writer.save("OMIX",task,row(),"{}");
            var source=new RoutedResearchPublicationSource("OMIX","OMIX",ctx.getBean(RoutedPublicationMapper.class));
            var papers=source.loadRecordsBySourceKeys(List.of(task.getPublicationKey()));
            assertEquals(1,papers.size());assertNull(papers.get(0).getPmid());
            assertEquals("PRJCA002715",papers.get(0).getBioprojectAccession());
            assertEquals(1,source.countRecords(false));
            verify(ctx.getBean(ResearchPublicationIntegrationService.class),times(2)).syncSourceKeys("OMIX",List.of(task.getPublicationKey()));
        }
    }
    @Test void integrationFailureRollsBackPaperAndCompletion()throws Exception {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            var m=ctx.getBean(NativeCollectionMapper.class);var j=job(m);var task=task(m,j.getId(),"DOI:10.1234/example");
            doThrow(new IllegalStateException("integration failed")).when(ctx.getBean(ResearchPublicationIntegrationService.class)).syncSourceKeys(anyString(),anyList());
            assertThrows(IllegalStateException.class,()->ctx.getBean(NativePublicationWriter.class).save("OMIX",task,row(),null));
            assertNotNull(m.nextPaper(j.getId()));
            assertEquals(0,new JdbcTemplate(ctx.getBean(DataSource.class)).queryForObject("SELECT COUNT(*) FROM omix_publication",Integer.class));
            assertEquals(0,m.job(j.getId()).getPublicationsProcessed());
        }
    }
    @Test void biosampleGroupedPagesRetainEveryResourceWithoutRequeuingCompletedPaper()throws Exception {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            var mapper=ctx.getBean(NativeCollectionMapper.class);
            var job=new NativeCollectionJob();job.setSourceCode("BIOSAMPLE");job.setPageSize(50);job.setCacheFile("test.json");mapper.create(job);
            var json=ctx.getBean(ObjectMapper.class);
            var paper=new NativeResolvedPaper("PMID:33257699","PRJCA002715",json.readTree("{\"pubmedId\":\"33257699\",\"articleTitle\":\"Paper\"}"),json.createArrayNode());
            var first=new NativeCollectionSeed("group:1",List.of("SAMC100001","SAMC100002"),List.of("PRJCA002715"),null,null,null,null,null,"https://ngdc.cncb.ac.cn/biosample/browse/SAMC100001","{}",false);
            var next=new NativeCollectionSeed("SAMC100003",List.of("SAMC100003"),List.of("PRJCA002715"),null,null,null,null,null,"https://ngdc.cncb.ac.cn/biosample/browse/SAMC100003","{}",false);
            var writer=ctx.getBean(NativeRecordWriter.class);
            writer.save("BIOSAMPLE",record(mapper,job.getId(),"first-page"),first,List.of(paper),"SUCCESS",null);
            var queued=mapper.nextPaper(job.getId());mapper.finishPaper(queued.getId(),"SUCCESS","{}",null);
            writer.save("BIOSAMPLE",record(mapper,job.getId(),"next-page"),next,List.of(paper),"SUCCESS",null);
            assertNull(mapper.nextPaper(job.getId()));
            assertEquals(3,mapper.publicationResources("BIOSAMPLE",paper.key(),0,100).size());
            assertEquals(1,new JdbcTemplate(ctx.getBean(DataSource.class)).queryForObject("SELECT COUNT(*) FROM research_native_paper_task",Integer.class));
            assertEquals("{}",mapper.paper(job.getId(),paper.key()).getMetadataJson());
        }
    }
    @Test void newSourcesRelationSqlUsesSavedProjectAndOnlyPrimaryRoots()throws Exception {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            var jdbc=new JdbcTemplate(ctx.getBean(DataSource.class));
            var relations=ctx.getBean(SqlSessionTemplate.class).getMapper(PublicationRelationCollectionMapper.class);
            for(String code:List.of("OMIX","GVM","BIOSAMPLE")) {
                String table=code.toLowerCase(java.util.Locale.ROOT)+"_publication";
                jdbc.update("INSERT INTO "+table+"(native_record_key,doi,title,bioproject_accession,is_primary) VALUES('DOI:10.1234/one','10.1234/one','Main','PRJCA002715',1),('TITLE:two',NULL,'Title only','PRJCA039050',1),('PMID:12345678',NULL,'Related',NULL,0)");
                assertEquals(2,relations.selectPendingRoots(code,false,20).size());
                assertEquals("PRJCA002715",relations.selectSourceRecord(code,"DOI","10.1234/one").bioprojectAccession());
                assertEquals("PRJCA039050",relations.selectSourceRecord(code,"SOURCE_KEY","TITLE:two").bioprojectAccession());
                relations.updatePublicationRelationStatus(code,"SOURCE_KEY","TITLE:two","RUNNING",null);
                relations.updatePublicationRelationStatus(code,"SOURCE_KEY","TITLE:two","COMPLETED",null);
                assertEquals(1,jdbc.queryForObject("SELECT relation_attempt_count FROM "+table+" WHERE native_record_key='TITLE:two'",Integer.class));
            }
        }
    }
}
