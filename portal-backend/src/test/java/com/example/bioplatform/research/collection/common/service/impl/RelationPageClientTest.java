package com.example.bioplatform.research.collection.common.service.impl;

import com.example.bioplatform.research.collection.common.service.relation.*;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.net.http.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RelationPageClientTest {
    static class Client extends RelationPageClient {
        final Deque<Object> outcomes = new ArrayDeque<>();
        final List<Long> delays = new ArrayList<>();
        int calls;
        HttpRequest request;
        @Override protected HttpResponse<String> send(HttpRequest input) throws IOException, InterruptedException {
            calls++;
            request = input;
            Object result = outcomes.removeFirst();
            if (result instanceof IOException e) throw e;
            if (result instanceof InterruptedException e) throw e;
            @SuppressWarnings("unchecked") var response = (HttpResponse<String>) result;
            return response;
        }
        @Override protected void pause(long ms) { delays.add(ms); }
    }
    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int status) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn("ok");
        return response;
    }
    @Test void timeoutAndRateLimitRetryThenSucceed() throws Exception {
        var client = new Client();
        client.outcomes.addAll(List.of(new HttpTimeoutException("request timed out"), response(429), response(200)));
        assertEquals("ok", client.get("https://example.org/data"));
        assertEquals(3, client.calls);
        assertEquals(List.of(2000L, 4000L), client.delays);
        assertEquals(90L, client.request.timeout().orElseThrow().toSeconds());
    }
    @Test void exhaustedRequestsCarryFailureContext() {
        var client = new Client();
        client.outcomes.addAll(List.of(response(503), response(503), response(503)));
        var error = assertThrows(RelationRequestException.class, () -> client.get("https://example.org/data"));
        assertEquals(3, client.calls);
        assertTrue(error.getMessage().contains("https://example.org/data"));
        assertTrue(error.getMessage().contains("503"));
    }
    @Test void notFoundIsNotRetriedAndInterruptIsNotSwallowed() {
        var client = new Client();
        client.outcomes.add(response(404));
        assertThrows(RelationRequestException.class, () -> client.get("https://example.org/data"));
        assertEquals(1, client.calls);
        assertTrue(client.delays.isEmpty());
        client.outcomes.add(new InterruptedException("stop"));
        assertThrows(InterruptedException.class, () -> client.get("https://example.org/data"));
        assertTrue(client.delays.isEmpty());
    }
}
