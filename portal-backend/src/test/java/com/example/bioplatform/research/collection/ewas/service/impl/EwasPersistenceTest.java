package com.example.bioplatform.research.collection.ewas.service.impl;

import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite;
import com.example.bioplatform.research.collection.ewas.mapper.EwasCollectionMapper;
import com.example.bioplatform.research.collection.ewas.model.EwasCollectionJob;
import com.example.bioplatform.research.collection.ewas.model.EwasPublicationTask;
import com.example.bioplatform.research.integration.service.ResearchPublicationIntegrationService;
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

/** 执行实际Mapper XML并验证事务，不连接或改动业务数据库。 */
class EwasPersistenceTest {
    @Configuration
    @EnableTransactionManagement
    static class Config {
        @Bean DataSource dataSource() throws Exception {
            var ds=new JdbcDataSource();
            ds.setURL("jdbc:h2:mem:ewas_"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
            try(var c=ds.getConnection();var s=c.createStatement()) {
                s.execute("""
                    CREATE TABLE ewas_collection_job(id BIGINT AUTO_INCREMENT PRIMARY KEY,status VARCHAR(20),phase VARCHAR(20),
                    dataset_index INT DEFAULT 0,next_offset BIGINT DEFAULT 0,page_size INT,last_page_hash CHAR(64),
                    rows_scanned BIGINT DEFAULT 0,rows_skipped BIGINT DEFAULT 0,metadata_processed BIGINT DEFAULT 0,
                    last_error VARCHAR(1800),started_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,completed_time TIMESTAMP)
                    """);
                s.execute("""
                    CREATE TABLE ewas_collection_task(id BIGINT AUTO_INCREMENT PRIMARY KEY,job_id BIGINT,pmid VARCHAR(32),
                    seed_json TEXT,status VARCHAR(20),last_error VARCHAR(1800),attempt_count INT DEFAULT 0,completed_time TIMESTAMP,
                    UNIQUE(job_id,pmid))
                    """);
                s.execute("""
                    CREATE TABLE ewas_publication(id BIGINT AUTO_INCREMENT PRIMARY KEY,pmid VARCHAR(32) UNIQUE,doi VARCHAR(255),
                    title TEXT,abstract_text TEXT,pub_year INT,journal_title VARCHAR(500),source_url TEXT,authors_json TEXT,
                    affiliation_info TEXT,keyword_list TEXT,mesh_headings_json TEXT,grants_json TEXT,cncb_banks_json TEXT,
                    raw_payload TEXT,is_primary INT DEFAULT 1,is_related INT DEFAULT 0,source_hash CHAR(64),
                    fetched_at TIMESTAMP,update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)
                    """);
            }
            return ds;
        }
        @Bean EwasCollectionMapper mapper(DataSource ds) throws Exception {
            var cfg=new org.apache.ibatis.session.Configuration();cfg.setMapUnderscoreToCamelCase(true);
            var factory=new SqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(cfg);
            factory.setMapperLocations(new ClassPathResource("mapper/research/EwasCollectionMapper.xml"));
            return new SqlSessionTemplate(Objects.requireNonNull(factory.getObject())).getMapper(EwasCollectionMapper.class);
        }
        @Bean DataSourceTransactionManager transactionManager(DataSource ds) { return new DataSourceTransactionManager(ds); }
        @Bean ResearchPublicationIntegrationService integration() { return mock(ResearchPublicationIntegrationService.class); }
        @Bean EwasPublicationWriter writer(EwasCollectionMapper mapper,ResearchPublicationIntegrationService integration) {
            return new EwasPublicationWriter(mapper,integration,new ObjectMapper());
        }
    }

    @Test void xmlUpsertsMainPublicationEvenWithNoBanksAndDoesNotEraseRelatedIdentity() throws Exception {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            var mapper=ctx.getBean(EwasCollectionMapper.class);
            var task=createTask(mapper);
            mapper.queue(List.of(task)); // 同作业同PMID重读不重复创建。
            assertEquals(1,mapper.tasks(task.getJobId(),List.of(task.getPmid())).size());
            mapper.checkpoint(task.getJobId(),2,0,null,2,0);
            assertEquals("ENRICH",mapper.job(task.getJobId()).getPhase());
            var jdbc=new JdbcTemplate(ctx.getBean(DataSource.class));
            jdbc.update("INSERT INTO ewas_publication(pmid,is_primary,is_related,authors_json,grants_json,cncb_banks_json) VALUES(?,0,1,'[]','[]','[]')",task.getPmid());
            var writer=ctx.getBean(EwasPublicationWriter.class);
            writer.save(task,row(task.getPmid()));
            writer.save(task,row(task.getPmid()));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM ewas_publication",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT is_primary FROM ewas_publication",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT is_related FROM ewas_publication",Integer.class));
            assertEquals("[]",jdbc.queryForObject("SELECT cncb_banks_json FROM ewas_publication",String.class));
            assertNull(mapper.next(task.getJobId()));
            mapper.finish(task.getJobId(),"SUCCESS",null);
            assertEquals("COMPLETE",mapper.latest().getPhase());
        }
    }

    @Test void integrationFailureRollsBackPublicationAndQueueCompletionTogether() throws Exception {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)) {
            var mapper=ctx.getBean(EwasCollectionMapper.class);var task=createTask(mapper);
            doThrow(new IllegalStateException("integration failed")).when(ctx.getBean(ResearchPublicationIntegrationService.class))
                    .syncSourceKeys("EWAS",List.of("PMID:"+task.getPmid()));
            assertThrows(IllegalStateException.class,()->ctx.getBean(EwasPublicationWriter.class).save(task,row(task.getPmid())));
            var jdbc=new JdbcTemplate(ctx.getBean(DataSource.class));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM ewas_publication",Integer.class));
            assertEquals("PENDING",mapper.next(task.getJobId()).getStatus());
            assertEquals(0,mapper.job(task.getJobId()).getMetadataProcessed());
        }
    }

    private EwasPublicationTask createTask(EwasCollectionMapper mapper) {
        var job=new EwasCollectionJob();job.setPageSize(20);mapper.create(job);
        var task=new EwasPublicationTask();task.setJobId(job.getId());task.setPmid("28002404");
        task.setSeedJson("{\"association\":{\"pmid\":28002404,\"title\":\"EWAS publication\"}}");
        mapper.queue(List.of(task));return mapper.next(job.getId());
    }
    private PublicationEnrichmentWrite row(String pmid) {
        var row=new PublicationEnrichmentWrite();row.setPmid(pmid);row.setTitle("EWAS publication");row.setPubYear(2017);
        row.setAuthorsJson("[]");row.setGrantsJson("[]");row.setCncbBanksJson("[]");row.setMeshHeadingsJson("[]");row.setStatus("SUCCESS");return row;
    }
}
