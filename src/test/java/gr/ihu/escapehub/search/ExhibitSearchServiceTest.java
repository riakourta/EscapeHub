package gr.ihu.escapehub.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.search.dto.SearchResultDto;
import gr.ihu.escapehub.search.service.ExhibitSearchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExhibitSearchServiceTest {

    @Mock
    private HttpClient httpClient;

    private final ObjectMapper mapper = new ObjectMapper();
    private ExhibitSearchService searchService;

    @BeforeEach
    void setUp() {
        searchService = new ExhibitSearchService(mapper, httpClient);
    }

    @Test
    void search_returnsStructuredResults_whenExternalApiSucceeds() throws Exception {
        String article = "The Regent Diamond weighs 140.64 carats.\n\n"
                + "== History ==\n"
                + "This article describes the jewel and its connection to the French crown. ".repeat(7);
        stubArticle("Regent Diamond", article);

        List<SearchResultDto> results = searchService.search("Regent Diamond");

        assertEquals(1, results.size());
        assertEquals("Regent Diamond", results.get(0).title());
        assertTrue(results.get(0).summary().contains("140.64"));
        assertTrue(results.get(0).summary().contains("History"));
        assertFalse(results.get(0).summary().contains("=="));
        assertEquals("https://upload.wikimedia.org/example.jpg", results.get(0).imageUrl());
        assertEquals("Wikipedia (EN)", results.get(0).source());
    }

    @Test
    void search_usesInMemoryCache_onRepeatedNormalizedQuery() throws Exception {
        stubArticle("Crown of Louis XV", detailedCrownArticle());

        List<SearchResultDto> first = searchService.search("Louis XV");
        List<SearchResultDto> second = searchService.search("  louis xv  ");

        assertEquals(first, second);
        // Ένα αίτημα αναζήτησης + ένα αίτημα πλήρους άρθρου.
        verify(httpClient, times(2)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        assertThrows(UnsupportedOperationException.class, () -> first.clear());
    }

    @Test
    void search_returnsFallback_whenExternalApiTimesOutOrFails() throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new HttpTimeoutException("Request timed out"));

        List<SearchResultDto> results = assertDoesNotThrow(
                () -> searchService.search("Στέμμα Λουδοβίκου"));

        SearchResultDto crown = results.stream()
                .filter(result -> result.title().contains("Λουδοβίκου"))
                .findFirst().orElseThrow();
        assertEquals("1722", crown.date());
        assertTrue(crown.summary().contains("25 Οκτωβρίου 1722"));
    }

    @Test
    void search_returnsFallback_onIoException() throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("Network unreachable"));

        List<SearchResultDto> results = assertDoesNotThrow(() -> searchService.search("regent"));
        assertTrue(results.stream().anyMatch(result -> result.summary().contains("140.64")));
    }

    @Test
    void search_returnsEmptyList_forNullBlankOrTooShortQuery() throws Exception {
        for (String query : new String[]{null, "", "   ", "a"}) {
            assertTrue(searchService.search(query).isEmpty());
        }
        verifyNoInteractions(httpClient);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Καθιστός Γραφέας", "Seated Scribe", "Le Scribe accroupi",
            "Seated Scirbe", "Καθιστός Γραφέσς"
    })
    void search_scribeFallbackContainsDiscoveryYear(String query) throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new HttpTimeoutException("Offline"));

        List<SearchResultDto> results = searchService.search(query);
        assertTrue(results.stream().anyMatch(result ->
                result.summary().contains("1850")
                        && result.summary().contains("Auguste Mariette")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Αφροδίτη της Μήλου", "Venus de Milo", "Vénus de Milo", "Vneus de Milo"
    })
    void search_venusFallbackContainsDiscoveryYear(String query) throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new HttpTimeoutException("Offline"));

        assertTrue(searchService.search(query).stream()
                .anyMatch(result -> result.summary().contains("1820")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "couronne de Louis XV", "diamant Régent", "Code de Hammurabi",
            "taureau ailé", "épée de Charlemagne", "Sphinx de Tanis", "Ramsès II"
    })
    void search_supportsFrenchAliases(String query) throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("Offline"));
        assertFalse(searchService.search(query).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Seated Scribe", "Venus de Milo"})
    void search_liveArticleContainsDiscoveryYear(String query) throws Exception {
        String year = query.contains("Scribe") ? "1850" : "1820";
        String article = query + " is an ancient sculpture.\n\n"
                + "A description of its material and appearance. ".repeat(12)
                + "\n\n== Discovery ==\nIt was discovered in " + year + ".";
        stubArticle(query, article);

        List<SearchResultDto> results = searchService.search(query);
        assertEquals(1, results.size());
        assertEquals("Wikipedia (EN)", results.get(0).source());
        assertTrue(results.get(0).summary().contains(year));
    }

    @Test
    void search_keepsLateCoronationParagraph_inLongArticle() throws Exception {
        String article = "The Crown of Louis XV is a French royal crown.\n\n"
                + ("A decorative feature of the object is described here. ".repeat(10) + "\n\n").repeat(15)
                + "== Coronation history ==\n"
                + "Louis XV's coronation took place on 25 October 1722 in Reims.\n\n";
        stubArticle("Crown of Louis XV", article);

        SearchResultDto result = searchService.search("Crown of Louis XV").get(0);
        assertEquals("Wikipedia (EN)", result.source());
        assertTrue(result.summary().startsWith("The Crown of Louis XV"));
        assertTrue(result.summary().contains("25 October 1722"));
        assertTrue(result.summary().length() <= 4000);
    }

    @Test
    void search_addsClearlyLabelledFallback_whenArticleMissesClue() throws Exception {
        stubArticle("Seated Scribe", "A description without a discovery date. ".repeat(20));

        List<SearchResultDto> results = searchService.search("Seated Scribe");
        assertTrue(results.stream().anyMatch(result -> result.source().contains("Fallback")
                && result.summary().contains("1850")));
        assertTrue(results.stream().anyMatch(result -> result.source().equals("Wikipedia (EN)")));
    }

    @Test
    void search_usesEnglishCanonicalTitle_whenGreekSearchIsEmpty() throws Exception {
        String greekSearch = "{\"query\":{\"pages\":[]}}";
        stubResponses(greekSearch, searchJson("Seated Scribe"),
                articleJson("Seated Scribe", "Discovered in 1850. ".repeat(30)));

        List<SearchResultDto> results = searchService.search("Καθιστός Γραφέας");
        assertTrue(results.stream().anyMatch(result -> result.source().equals("Wikipedia (EN)")
                && result.summary().contains("1850")));

        ArgumentCaptor<HttpRequest> requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient, times(3)).send(requests.capture(), any(HttpResponse.BodyHandler.class));
        assertEquals("el.wikipedia.org", requests.getAllValues().get(0).uri().getHost());
        assertEquals("en.wikipedia.org", requests.getAllValues().get(1).uri().getHost());
        String englishQuery = URLDecoder.decode(
                requests.getAllValues().get(1).uri().getRawQuery(), StandardCharsets.UTF_8);
        assertTrue(englishQuery.contains("gsrsearch=Seated Scribe"));
    }

    @Test
    void search_requestsFullExtract_withBoundedTimeoutAndUserAgent() throws Exception {
        stubArticle("Crown of Louis XV", detailedCrownArticle());
        searchService.search("Crown of Louis XV");

        ArgumentCaptor<HttpRequest> requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient, times(2)).send(requests.capture(), any(HttpResponse.BodyHandler.class));
        for (HttpRequest request : requests.getAllValues()) {
            Duration timeout = request.timeout().orElseThrow();
            assertTrue(timeout.compareTo(Duration.ZERO) > 0);
            assertTrue(timeout.compareTo(Duration.ofSeconds(3)) <= 0);
            assertTrue(request.headers().firstValue("User-Agent").orElseThrow().contains("EscapeHub"));
        }
        String query = URLDecoder.decode(
                requests.getAllValues().get(1).uri().getRawQuery(), StandardCharsets.UTF_8);
        assertTrue(query.contains("prop=extracts|pageimages"));
        assertFalse(query.contains("exintro"));
        assertFalse(query.contains("exchars"));
    }

    @Test
    void search_handlesMalformedJsonWithFallback() throws Exception {
        stubResponses("not JSON");
        assertFalse(assertDoesNotThrow(() -> searchService.search("Venus de Milo")).isEmpty());
    }

    @Test
    void search_cachesFallbackForNormalizedAccentsAndSpacing() throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("Offline"));
        List<SearchResultDto> first = searchService.search("Vénus de Milo");
        List<SearchResultDto> second = searchService.search("  VENUS   DE MILO  ");
        assertEquals(first, second);
        verify(httpClient, times(1)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void search_doesNotReturnUnrelatedFallbackForUnknownQuery() throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("Offline"));
        assertTrue(searchService.search("quantum computing").isEmpty());
    }

    private String detailedCrownArticle() {
        return "The Crown of Louis XV is a French royal crown.\n\n"
                + "A description of its decoration and history. ".repeat(10)
                + "\n\n== Coronation ==\nThe coronation took place on 25 October 1722 in Reims.";
    }

    private void stubArticle(String title, String text) throws Exception {
        stubResponses(searchJson(title), articleJson(title, text));
    }

    private void stubResponses(String... bodies) throws Exception {
        List<HttpResponse<String>> replies = new java.util.ArrayList<>();
        for (String body : bodies) replies.add(response(body));
        java.util.concurrent.atomic.AtomicInteger index = new java.util.concurrent.atomic.AtomicInteger();
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenAnswer(invocation -> replies.get(Math.min(index.getAndIncrement(), replies.size() - 1)));
    }

    private String searchJson(String title) throws Exception {
        return mapper.writeValueAsString(Map.of("query", Map.of("pages", List.of(
                Map.of("pageid", 123, "index", 1, "title", title)))));
    }

    private String articleJson(String title, String text) throws Exception {
        return mapper.writeValueAsString(Map.of("query", Map.of("pages", List.of(
                Map.of("pageid", 123, "title", title, "extract", text,
                        "thumbnail", Map.of("source", "//upload.wikimedia.org/example.jpg"))))));
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(body);
        return response;
    }
}
