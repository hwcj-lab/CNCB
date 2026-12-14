package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.common.nativecollection.mapper.NativeCollectionMapper;
import com.example.bioplatform.research.collection.common.nativecollection.model.*;
import com.example.bioplatform.research.collection.bioproject.service.impl.BioProjectRelatedResourceResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 不调用外站：验证坏项目跳过、后续线索继续，以及已提交页预算的暂停语义。 */
class NativeCollectionRuntimeTest {
    final ObjectMapper json=new ObjectMapper();
    @Test void projectFailureIsRecordedAndNextResourceContinues()throws Exception {
        var mapper=mock(NativeCollectionMapper.class);var project=mock(NativeProjectReader.class);
        var records=mock(NativeRecordWriter.class);var papers=mock(NativePublicationWriter.class);
        var source=mock(NativeCollectionSource.class);when(source.code()).thenReturn("GVM");
        var job=new NativeCollectionJob();job.setId(1L);job.setSourceCode("GVM");job.setListComplete(true);
        when(mapper.job(1)).thenReturn(job);
        var tasks=new ArrayList<NativeRecordTask>();
        for(String id:List.of("PRJCA000001","PRJCA000002")) {
            var task=new NativeRecordTask();task.setId((long)tasks.size()+1);task.setJobId(1L);
            task.setSeedJson(json.writeValueAsString(new NativeCollectionSeed(id,List.of("GVM000001"),List.of(id),null,null,null,null,null,"url","{}",false)));tasks.add(task);
        }
        when(mapper.pendingRecords(1,100)).thenReturn(tasks,List.of());
        when(project.read(eq(1L),eq("PRJCA000001"),any())).thenThrow(new java.io.IOException("timeout"));
        when(project.read(eq(1L),eq("PRJCA000002"),any())).thenReturn(json.readTree("{\"listPublication\":[{\"pubmedId\":\"33257699\",\"articleTitle\":\"Paper\"}],\"listGrants\":[]}"));
        when(mapper.failures(1)).thenReturn(1L);
        var service=new NativeCollectionService(new NativeSourceFactory(List.of(source)),mapper,project,records,papers,mock(BioProjectRelatedResourceResolver.class),json,mock(TransactionTemplate.class));
        try {
            service.run(1,new NativeCollectionRequest(50,350L,1,0));
            verify(records).save(eq("GVM"),eq(tasks.get(0)),any(),eq(List.of()),eq("FAILED"),contains("timeout"));
            verify(records).save(eq("GVM"),eq(tasks.get(1)),any(),argThat(found->found.size()==1),eq("SUCCESS"),isNull());
            verify(mapper).finish(eq(1L),eq("FAILED"),contains("1"));
            verifyNoInteractions(papers);
        }finally {service.close();}
    }
    @Test void projectReaderUsesPersistentCacheAcrossResourceVisits()throws Exception {
        var mapper=mock(NativeCollectionMapper.class);var http=mock(NativeCollectionHttp.class);
        var cached=new NativeProjectCache();
        when(mapper.project(1,"PRJCA002715")).thenAnswer(call->cached.getPayload()==null?null:cached);
        doAnswer(call->{cached.setPayload(call.getArgument(2));return 1;}).when(mapper).saveProject(eq(1L),eq("PRJCA002715"),anyString(),isNull());
        when(http.get(anyString())).thenReturn("{\"message\":\"SUCCESS\",\"listPublication\":[{\"pubmedId\":\"33257699\",\"articleTitle\":\"Paper\"}],\"listGrants\":[]}");
        var reader=new NativeProjectReader(mapper,json);
        assertEquals(reader.read(1,"PRJCA002715",http),reader.read(1,"PRJCA002715",http));
        verify(http,times(1)).get(anyString());
    }
    @Test void groupedSourceCheckpointCountsRawRowsRatherThanProjectGroups()throws Exception {
        var mapper=mock(NativeCollectionMapper.class);var projects=mock(NativeProjectReader.class);
        var source=mock(NativeCollectionSource.class);when(source.code()).thenReturn("BIOSAMPLE");
        var scanning=new NativeCollectionJob();scanning.setId(1L);scanning.setSourceCode("BIOSAMPLE");scanning.setListComplete(false);
        scanning.setNextPage(1L);scanning.setPageSize(50);scanning.setCacheFile("test.json");
        var complete=new NativeCollectionJob();complete.setId(1L);complete.setSourceCode("BIOSAMPLE");complete.setListComplete(true);
        when(mapper.job(1)).thenReturn(scanning,scanning,complete);
        var seed=new NativeCollectionSeed("group",List.of("SAMC100001","SAMC100002"),List.of("PRJCA002715"),null,null,null,null,null,"url","{}",false);
        when(source.read(eq(1L),eq(50),any(),any())).thenReturn(new NativeCollectionSource.Page(List.of(seed),true,3,3));
        var tx=mock(TransactionTemplate.class);
        doAnswer(call->{java.util.function.Consumer<org.springframework.transaction.TransactionStatus> action=call.getArgument(0);action.accept(null);return null;}).when(tx).executeWithoutResult(any());
        var service=new NativeCollectionService(new NativeSourceFactory(List.of(source)),mapper,projects,mock(NativeRecordWriter.class),mock(NativePublicationWriter.class),mock(BioProjectRelatedResourceResolver.class),json,tx);
        try {
            service.run(1,new NativeCollectionRequest(50,350L,1,1));
            verify(mapper).records(argThat(rows->rows.size()==1));
            verify(mapper).checkpoint(eq(1L),eq(2L),eq(true),anyString(),eq(3));
            verify(mapper).finish(1,"SUCCESS",null);
        }finally {service.close();}
    }
}
