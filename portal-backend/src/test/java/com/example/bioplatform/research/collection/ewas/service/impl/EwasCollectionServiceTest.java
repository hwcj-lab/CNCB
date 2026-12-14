package com.example.bioplatform.research.collection.ewas.service.impl;

import com.example.bioplatform.research.collection.common.service.impl.PublicationMetadataEnricher;
import com.example.bioplatform.research.collection.ewas.dto.EwasCollectionStartRequest;
import com.example.bioplatform.research.collection.ewas.mapper.EwasCollectionMapper;
import com.example.bioplatform.research.collection.ewas.model.EwasCollectionJob;
import com.example.bioplatform.research.collection.ewas.model.EwasPublicationTask;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionCallbackWithoutResult;
import java.io.IOException;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EwasCollectionServiceTest {
    private final EwasCollectionMapper mapper = mock(EwasCollectionMapper.class);
    private final EwasSourceClient source = mock(EwasSourceClient.class);
    private final EwasPublicationWriter writer = mock(EwasPublicationWriter.class);
    private final ObjectMapper json = new ObjectMapper();
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final EwasCollectionStartRequest config = new EwasCollectionStartRequest(null,null,null);

    private EwasCollectionServiceImpl service() {
        return new EwasCollectionServiceImpl(mapper,source,writer,json,transactions);
    }
    private EwasPublicationTask task(long id,String pmid) throws Exception {
        var t = new EwasPublicationTask();t.setId(id);t.setJobId(1L);t.setPmid(pmid);
        t.setSeedJson("{\"association\":{\"pmid\":\""+pmid+"\",\"title\":\"Known title\"}}");return t;
    }
    @Test void oneMetadataFailureIsSavedAsFailedAndDoesNotStopTheNextPmid() throws Exception {
        var job = new EwasCollectionJob();job.setId(1L);job.setPhase("ENRICH");
        when(mapper.job(1L)).thenReturn(job);
        var a=task(1,"28002404");var b=task(2,"28095459");
        when(mapper.next(1L)).thenReturn(a,b,null);
        when(mapper.failedCount(1L)).thenReturn(1L);
        when(source.enrich(eq(a),any(),any(),any())).thenThrow(new IOException("OpenLB code 500"));
        var good = PublicationMetadataEnricher.fromTask(EwasPublicationParser.toMetadataTask(b,json));good.setStatus("SUCCESS");
        when(source.enrich(eq(b),any(),any(),any())).thenReturn(good);
        var service=service();
        try {
            service.run(1L,config);
            verify(writer).save(eq(a),argThat(r->"FAILED".equals(r.getStatus())&&r.getError().contains("500")&&"Known title".equals(r.getTitle())));
            verify(writer).save(eq(b),eq(good));
            verify(mapper).finish(eq(1L),eq("FAILED"),contains("1篇"));
            verify(source,never()).page(anyInt(),anyLong(),anyInt(),any(),any(),any());
        } finally {service.close();}
    }

    @Test void duplicatePmidAcrossListPagesKeepsBothOriginalRecordsAndOneTask() throws Exception {
        doAnswer(call->{((java.util.function.Consumer<org.springframework.transaction.TransactionStatus>)call.getArgument(0)).accept(null);return null;})
                .when(transactions).executeWithoutResult(any());
        var job=new EwasCollectionJob();job.setId(1L);job.setDatasetIndex(0);job.setNextOffset(0L);
        when(mapper.tasks(eq(1L),anyList())).thenReturn(List.of());
        var service=service();
        try {
            ReflectionTestUtils.invokeMethod(service,"importPage",job,new EwasSourceClient.Page(1,json.readTree("[{\"pmid\":28002404,\"title\":\"Atlas\"}]")));
            var captured=org.mockito.ArgumentCaptor.forClass(List.class);
            verify(mapper).queue(captured.capture());
            var prior=(EwasPublicationTask)captured.getValue().get(0);
            when(mapper.tasks(eq(1L),anyList())).thenReturn(List.of(prior));
            job.setDatasetIndex(1);
            ReflectionTestUtils.invokeMethod(service,"importPage",job,new EwasSourceClient.Page(1,json.readTree("[{\"pmid\":28002404,\"doi\":\"10.x/y\"}]")));
            assertEquals(2,json.readTree(prior.getSeedJson()).size());
            verify(mapper).checkpoint(1L,1,0L,null,1,0);
            verify(mapper).checkpoint(1L,2,0L,null,1,0);
            verifyNoInteractions(source,writer);
        } finally {service.close();}
    }
}
