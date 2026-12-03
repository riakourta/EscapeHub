package gr.ihu.escapehub.translator;

import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.translator.controller.TranslatorController;
import gr.ihu.escapehub.translator.dto.TranslationResponseDto;
import gr.ihu.escapehub.translator.service.TranslationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TranslationServiceTest {

    private HttpClient mockHttpClient;
    private TranslationService translationService;
    private TranslatorController translatorController;

    @BeforeEach
    void setUp() {
        mockHttpClient = mock(HttpClient.class);
        translationService = new TranslationService(mockHttpClient, new ObjectMapper());
        translatorController = new TranslatorController(translationService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void translatesFromMyMemoryApiSuccessfully() throws Exception {
        HttpResponse<String> mockResponse = mock(HttpResponse.class);
        when(mockResponse.statusCode()).thenReturn(200);
        when(mockResponse.body()).thenReturn("""
                {
                  "responseData": {
                    "translatedText": "Καλημέρα στο μουσείο"
                  },
                  "responseStatus": 200
                }
                """);
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(mockResponse);

        TranslationResponseDto dto = translationService.translate("Bonjour au musée", "fr", "el");

        assertEquals("Bonjour au musée", dto.originalText());
        assertEquals("Καλημέρα στο μουσείο", dto.translatedText());
        assertEquals("fr", dto.sourceLang());
        assertEquals("el", dto.targetLang());
        assertFalse(dto.fromCache());
        assertFalse(dto.fallback());
    }

    @Test
    @SuppressWarnings("unchecked")
    void returnsCachedTranslationOnSecondCallWithoutCallingExternalApiAgain() throws Exception {
        AtomicInteger callCount = new AtomicInteger(0);
        HttpResponse<String> mockResponse = mock(HttpResponse.class);
        when(mockResponse.statusCode()).thenReturn(200);
        when(mockResponse.body()).thenReturn("""
                {
                  "responseData": {
                    "translatedText": "Μυστικός κωδικός"
                  },
                  "responseStatus": 200
                }
                """);
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenAnswer(inv -> {
                    callCount.incrementAndGet();
                    return mockResponse;
                });

        TranslationResponseDto first = translationService.translate("Code secret", "fr", "el");
        TranslationResponseDto second = translationService.translate("  CODE   SECRET ", "fr", "el");

        assertFalse(first.fromCache());
        assertTrue(second.fromCache());
        assertEquals("Μυστικός κωδικός", second.translatedText());
        assertEquals(1, callCount.get());
    }

    @Test
    @SuppressWarnings("unchecked")
    void fallsBackToLocalDictionaryForAllFiveCuratorPhrasesWhenApiFails() throws Exception {
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("Network timeout"));

        Map<String, String> expectedPhrases = Map.of(
                "Trouvez l'année où Auguste Mariette a découvert cette statue à Saqqarah.",
                "Βρείτε τη χρονιά που ο Auguste Mariette ανακάλυψε αυτό το άγαλμα στη Σακκάρα.",

                "Cherchez l'année de sa découverte sur l'île grecque de Milos.",
                "Αναζητήστε τη χρονιά της ανακάλυψής της στο ελληνικό νησί της Μήλου.",

                "Fausse piste : ce gardien de pierre ne détient aucun code.",
                "Λάθος ίχνος: αυτός ο πέτρινος φύλακας δεν κατέχει κανέναν κωδικό.",

                "La mission ne cherche pas un roi, mais celui qui écrit.",
                "Η αποστολή δεν ψάχνει βασιλιά, αλλά αυτόν που γράφει.",

                "Simple vestige architectural — aucune donnée requise.",
                "Απλό αρχιτεκτονικό κατάλοιπο — δεν απαιτείται κανένα δεδομένο."
        );

        expectedPhrases.forEach((french, expectedGreek) -> {
            TranslationResponseDto dto = translationService.translate(french, "fr", "el");
            assertEquals(expectedGreek, dto.translatedText());
            assertTrue(dto.fallback());
            assertFalse(dto.fromCache());
        });

        TranslationResponseDto curlyApostropheDto = translationService.translate(
                "TROUVEZ L’ANNÉE OÙ AUGUSTE MARIETTE A DÉCOUVERT CETTE STATUE À SAQQARAH.",
                "fr",
                "el"
        );
        assertEquals(
                "Βρείτε τη χρονιά που ο Auguste Mariette ανακάλυψε αυτό το άγαλμα στη Σακκάρα.",
                curlyApostropheDto.translatedText()
        );
        assertTrue(curlyApostropheDto.fromCache());
        assertTrue(curlyApostropheDto.fallback());
    }

    @Test
    void rejectsBlankOrTooLongTextWithBadRequest() {
        assertThrows(IllegalArgumentException.class, () -> translationService.translate("   ", "fr", "el"));
        assertThrows(IllegalArgumentException.class, () -> translationService.translate(null, "fr", "el"));

        String tooLong = "a".repeat(TranslationService.MAX_TEXT_LENGTH + 1);
        assertThrows(IllegalArgumentException.class, () -> translationService.translate(tooLong, "fr", "el"));

        ResponseEntity<?> badResponse = translatorController.translate("   ", "fr", "el");
        assertEquals(HttpStatus.BAD_REQUEST, badResponse.getStatusCode());
    }
}