package com.example.bioplatform.research.collection.ewas.service.impl;

import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite;
import com.example.bioplatform.research.collection.ewas.mapper.EwasCollectionMapper;
import com.example.bioplatform.research.collection.ewas.model.EwasPublicationTask;
import com.example.bioplatform.research.integration.service.ResearchPublicationIntegrationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EwasPublicationWriterTest {
    @Test void failedRefreshKeepsPriorMetadataAndCompletesTheFailedQueueWithItsReason() throws Exception {
        var mapper=mock(EwasCollectionMapper.class);
        var integration=mock(ResearchPublicationIntegrationService.class);
        var json=new ObjectMapper();
        var old=new PublicationEnrichmentWrite();
        old.setAuthorsJson("[{\"fullName\":\"Alice\",\"affiliation\":\"Institute A\"}]");
        old.setGrantsJson("[{\"agency\":\"Existing Fund\"}]");old.setCncbBanksJson("[]");
        old.setAbstractText("Existing abstract");old.setRawPayload("{\"pmid\":\"28002404\",\"title\":\"Old detail\"}");
        when(mapper.lockPublication("28002404")).thenReturn(old);
        var task=new EwasPublicationTask();task.setId(9L);task.setJobId(3L);task.setPmid("28002404");
        task.setSeedJson("{\"association\":{\"title\":\"EWAS title\"}}");
        var row=new PublicationEnrichmentWrite();row.setPmid("28002404");row.setTitle("EWAS title");
        row.setAuthorsJson("[]");row.setGrantsJson("[]");row.setCncbBanksJson("[]");row.setStatus("FAILED");row.setError("OpenLB code 500");
        new EwasPublicationWriter(mapper,integration,json).save(task,row);
        assertTrue(row.getAuthorsJson().contains("Institute A"));assertTrue(row.getGrantsJson().contains("Existing Fund"));
        assertEquals("Existing abstract",row.getAbstractText());
        assertEquals("Old detail",json.readTree(row.getRawPayload()).path("metadata").path("title").asText());
        assertTrue(json.readTree(row.getRawPayload()).path("ewasLists").has("association"));
        verify(mapper).writePublication(row);
        verify(integration).syncSourceKeys("EWAS",java.util.List.of("PMID:28002404"));
        verify(mapper).finishTask(9L,"FAILED","OpenLB code 500");
        verify(mapper).progress(3L);
    }
}
