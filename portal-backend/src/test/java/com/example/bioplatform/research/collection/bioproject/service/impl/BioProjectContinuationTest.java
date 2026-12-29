package com.example.bioplatform.research.collection.bioproject.service.impl;

import com.example.bioplatform.research.collection.bioproject.dto.*;
import com.example.bioplatform.research.collection.bioproject.mapper.BioProjectCollectionMapper;
import com.example.bioplatform.research.collection.common.service.impl.NativeResourceObservations;
import com.example.bioplatform.research.integration.service.ResearchPublicationIntegrationService;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 不访问网络/业务库，验证坏项目不会阻断后续项目、补全失败不阻断后续论文，停止仍保留断点。 */
class BioProjectContinuationTest {
    Path dir;
    final ObjectMapper json = new ObjectMapper();
    BioProjectCollectionMapper mapper;
    NativeResourceObservations observations;
    BioProjectCollectionMetadataClient metadata;
    BioProjectCollectionServiceImpl service;
    final BioProjectCollectionStartRequest config = new BioProjectCollectionStartRequest(10, 800L, 1, null);

    @BeforeEach void setup() throws Exception {
        // 使用工作区测试目录，避免Windows受限环境清理系统临时目录时触发realPath权限错误。
        var root=Path.of("target","test-work");Files.createDirectories(root);dir=Files.createTempDirectory(root,"bioproject-");
        mapper=mock(BioProjectCollectionMapper.class);observations=mock(NativeResourceObservations.class);
        metadata=mock(BioProjectCollectionMetadataClient.class);
        var tx=mock(TransactionTemplate.class);
        doAnswer(i->{Consumer<TransactionStatus> action=i.getArgument(0);action.accept(mock(TransactionStatus.class));return null;}).when(tx).executeWithoutResult(any());
        service=spy(new BioProjectCollectionServiceImpl(observations,mapper,metadata,mock(ResearchPublicationIntegrationService.class),json,tx));
    }
    @AfterEach void shutdown() throws Exception {
        service.close();
        if(dir!=null){try(var files=Files.list(dir)){for(var file:files.toList())Files.deleteIfExists(file);}Files.deleteIfExists(dir);}
    }

    @Test void failedProjectPreservesSeedAndCauseWhileNextProjectImports() throws Exception {
        var error=new IllegalStateException("页面无出版信息表");error.addSuppressed(new java.io.IOException("API HTTP 503"));
        doThrow(error).when(service).fetchProject(eq("PRJCA021919"),any());
        doReturn(json.readTree("{\"listPublication\":[{\"pubmedId\":\"36057605\",\"articleTitle\":\"A real paper\"}],\"listGrants\":[]}")).when(service).fetchProject(eq("PRJCA000002"),any());
        Path cache=dir.resolve("projects.json"), issues=BioProjectIssueLog.path(cache.toString());
        Files.writeString(cache,"[{\"accession\":\"PRJCA021919\",\"title\":\"Existing duck project\",\"organization\":\"University\"},{\"accession\":\"PRJCA000002\"}]");
        var imported=new ArrayList<JsonNode>();var cursors=new ArrayList<Long>();
        assertTrue(BioProjectStatisticsReader.read(cache,0,10,json,row->service.projectDocument(row,config,issues),(rows,next)->{imported.addAll(rows);cursors.add(next);return true;}));
        assertEquals(List.of(1L,2L),cursors);assertEquals(1,imported.size());assertEquals("36057605",imported.get(0).path("pubmedId").asText());
        var saved=BioProjectIssueLog.read(issues,20,json);assertEquals(1L,saved.get("total"));
        var detail=((List<JsonNode>)saved.get("items")).get(0);
        assertEquals("Existing duck project",detail.path("existingInformation").path("title").asText());
        assertTrue(detail.path("errors").toString().contains("API HTTP 503"));
        verify(observations,never()).bioProject(eq("PRJCA021919"),any());
        verify(observations).bioProject(eq("PRJCA000002"),any());
    }

    @Test void interruptionIsNotRecordedAsFailedOrSkippedProject() throws Exception {
        doThrow(new InterruptedException("stop")).when(service).fetchProject(anyString(),any());
        var file=dir.resolve("issues.jsonl");
        assertThrows(InterruptedException.class,()->service.projectDocument(json.readTree("{\"accession\":\"PRJCA021919\"}"),config,file));
        assertFalse(Files.exists(file));verifyNoInteractions(observations);
    }

    @Test void failedMetadataKeepsExistingTitleAndDoesNotBlockNextPaper() throws Exception {
        var bad=new BioProjectEnrichmentTask();bad.setId(1L);bad.setPmid("36057605");bad.setRecordKey("PMID:36057605");bad.setTitle("Existing title");
        var good=new BioProjectEnrichmentTask();good.setId(2L);good.setPmid("36316343");good.setRecordKey("PMID:36316343");
        when(mapper.pending(10)).thenReturn(List.of(bad,good),List.of());when(mapper.lockMetadata(anyList())).thenReturn(List.of(bad,good));
        when(metadata.enrich(eq(bad),eq(config),any(),any())).thenThrow(new java.io.IOException("upstream failed"));
        var write=BioProjectCollectionMetadataClient.fromTask(good);write.setTitle("New title");write.setStatus("SUCCESS");
        when(metadata.enrich(eq(good),eq(config),any(),any())).thenReturn(write);
        service.enrich(7L,config,dir.resolve("issues.jsonl"));
        ArgumentCaptor<List<BioProjectEnrichmentWrite>> captured=ArgumentCaptor.forClass(List.class);verify(mapper).updateMetadata(captured.capture());
        assertEquals("FAILED",captured.getValue().get(0).getStatus());assertEquals("Existing title",captured.getValue().get(0).getTitle());
        assertEquals("SUCCESS",captured.getValue().get(1).getStatus());assertEquals("New title",captured.getValue().get(1).getTitle());
        verify(mapper).progress(7L,2);verify(mapper,times(2)).pending(10);
    }

    @Test void existingPendingIsEnrichedBeforeResumingProjectScan() throws Exception {
        Path cache=dir.resolve("scan.json");Files.writeString(cache,"[{\"accession\":\"PRJCA021919\"}]");
        var job=new com.example.bioplatform.research.collection.bioproject.vo.BioProjectCollectionJob();
        job.setId(7L);job.setPhase("IMPORT");job.setCacheFile(cache.toString());job.setNextIndex(0L);when(mapper.latest()).thenReturn(job);
        var task=new BioProjectEnrichmentTask();task.setId(1L);task.setPmid("36057605");task.setRecordKey("PMID:36057605");
        when(mapper.pending(10)).thenReturn(List.of(task),List.of(),List.of());when(mapper.lockMetadata(anyList())).thenReturn(List.of(task));
        var write=BioProjectCollectionMetadataClient.fromTask(task);write.setTitle("Filled title");write.setStatus("SUCCESS");
        when(metadata.enrich(eq(task),eq(config),any(),any())).thenReturn(write);
        doReturn(json.readTree("{\"listPublication\":[]}")).when(service).fetchProject(anyString(),any());
        service.run(7L,config);
        var order=inOrder(metadata,service);
        order.verify(metadata).enrich(eq(task),eq(config),any(),any());order.verify(service).fetchProject("PRJCA021919",config);
        verify(mapper).advance(7L,1L,0);verify(mapper).finish(7L,"SUCCESS",null);
    }
}
