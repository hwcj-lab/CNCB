package com.example.bioplatform.research.collection.ewas.service.impl;

import com.example.bioplatform.research.collection.bioproject.service.impl.BioProjectRelatedResourceResolver;
import com.example.bioplatform.research.collection.common.service.impl.CollectionHttpTransport;
import com.example.bioplatform.research.collection.ewas.dto.EwasCollectionStartRequest;
import com.example.bioplatform.research.collection.ewas.model.EwasPublicationTask;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EwasSourceClientTest {
    private final ObjectMapper json = new ObjectMapper();
    private final CollectionHttpTransport http = mock(CollectionHttpTransport.class);
    private final BioProjectRelatedResourceResolver projects = mock(BioProjectRelatedResourceResolver.class);
    private final EwasCollectionStartRequest config = new EwasCollectionStartRequest(20,800L,3);

    @Test void bothObservedEndpointsReceiveTheirActualPagingParameters() throws Exception {
        when(http.text(anyString(),anyInt(),any(),any())).thenReturn("{\"total\":377,\"content\":[{\"pmid\":39401154}]}");
        var client = new EwasSourceClient(http,json,projects);
        assertEquals(1,client.page(0,100,20,config,()->false,v->{}).rows().size());
        client.page(1,20,20,config,()->false,v->{});
        verify(http).text(eq("https://ngdc.cncb.ac.cn/ewas/browse/publication?offset=100&limit=20&size=20"),eq(3),any(),any());
        verify(http).text(eq("https://ngdc.cncb.ac.cn/ewas/browseMR/publication_causation?offset=20&limit=20&size=20"),eq(3),any(),any());
        verifyNoInteractions(projects);
    }

    @Test void errorsAndPrematureEmptyPageAreNotTreatedAsEndOfList() throws Exception {
        assertThrows(IOException.class,()->EwasSourceClient.parsePage(json.readTree("{\"code\":500}"),0));
        assertThrows(IOException.class,()->EwasSourceClient.parsePage(json.readTree("{\"total\":377,\"content\":[]}"),10));
        assertEquals(0,EwasSourceClient.parsePage(json.readTree("{\"total\":0,\"content\":[]}"),0).total());
    }

    @Test void emptyBanksStillProducesAuthorsInstitutionsFundsWithoutAnyLinkDiscovery() throws Exception {
        when(http.text(anyString(),anyInt(),any(),any())).thenReturn("""
                {"code":200,"result":{"data":[{"pmid":"28002404","title":"Detail title","year":2017,
                "authors":[{"fullName":"Alice","affiliation":"Institute A"},{"fullName":"Bob","affiliation":"Institute B"}],
                "grants":[{"agency":"Test Funding Agency","grantId":"G-1"}],"cncbBanks":[]}]}}
                """);
        var task = task("association","{\"pmid\":28002404,\"title\":\"EWAS title\",\"publicationDate\":\"2017-01-05\"}");
        var result = new EwasSourceClient(http,json,projects).enrich(task,config,()->false,v->{});
        assertEquals("SUCCESS",result.getStatus());
        assertEquals("28002404",result.getPmid());
        assertEquals(2,json.readTree(result.getAuthorsJson()).size());
        assertTrue(result.getAffiliationInfo().contains("Institute A"));
        assertTrue(result.getAffiliationInfo().contains("Institute B"));
        assertTrue(result.getGrantsJson().contains("Test Funding Agency"));
        assertEquals("[]",result.getCncbBanksJson());
        verify(http,times(1)).text(eq("https://ngdc.cncb.ac.cn/openlb/api/pmid?pmid=28002404"),eq(3),any(),any());
        verifyNoInteractions(projects);
    }

    @Test void parserMergesTwoListRecordsAndPreservesListMetadata() throws Exception {
        var task = task("association","{\"pmid\":28002404,\"title\":\"Atlas title\",\"abst\":\"Original abstract\",\"publicationDate\":\"2017-01-05\"}");
        task.setSeedJson(EwasPublicationParser.mergeSeed(task.getSeedJson(),"causation",json.readTree("{\"pmid\":28002404,\"doi\":\"https://doi.org/10.X/TEST\",\"abst\":null}"),json));
        var parsed = EwasPublicationParser.toMetadataTask(task,json);
        assertEquals(2,json.readTree(task.getSeedJson()).size());
        assertEquals("Atlas title",parsed.getTitle());
        assertEquals("Original abstract",parsed.getAbstractText());
        assertEquals("10.x/test",parsed.getDoi());
        assertEquals(2017,parsed.getPubYear());
        assertNull(parsed.getBioprojectAccession());
        assertNull(EwasPublicationParser.pmid(json.readTree("{\"pmid\":null}")));
        assertNull(EwasPublicationParser.pmid(json.readTree("{\"pmid\":\"invalid\"}")));
    }

    private EwasPublicationTask task(String dataset,String payload) throws Exception {
        var task = new EwasPublicationTask();task.setId(1L);task.setJobId(1L);task.setPmid("28002404");
        task.setSeedJson(EwasPublicationParser.mergeSeed(null,dataset,json.readTree(payload),json));
        return task;
    }
}
