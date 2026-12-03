package gr.ihu.escapehub.translator.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.translator.dto.TranslationResponseDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TranslationService {

    public static final int MAX_TEXT_LENGTH = 500;
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(3);
    private static final String MYMEMORY_BASE_URL = "https://api.mymemory.translated.net/get";

    private static final Map<String, String> CURATOR_FALLBACKS = Map.of(
            normalize("Trouvez l'année où Auguste Mariette a découvert cette statue à Saqqarah."),
            "Βρείτε τη χρονιά που ο Auguste Mariette ανακάλυψε αυτό το άγαλμα στη Σακκάρα.",

            normalize("Cherchez l'année de sa découverte sur l'île grecque de Milos."),
            "Αναζητήστε τη χρονιά της ανακάλυψής της στο ελληνικό νησί της Μήλου.",

            normalize("Fausse piste : ce gardien de pierre ne détient aucun code."),
            "Λάθος ίχνος: αυτός ο πέτρινος φύλακας δεν κατέχει κανέναν κωδικό.",

            normalize("La mission ne cherche pas un roi, mais celui qui écrit."),
            "Η αποστολή δεν ψάχνει βασιλιά, αλλά αυτόν που γράφει.",

            normalize("Simple vestige architectural — aucune donnée requise."),
            "Απλό αρχιτεκτονικό κατάλοιπο — δεν απαιτείται κανένα δεδομένο."
    );

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, CachedTranslation> cache = new ConcurrentHashMap<>();

    @Autowired
    public TranslationService(ObjectMapper objectMapper) {
        this(
                HttpClient.newBuilder()
                        .connectTimeout(REQUEST_TIMEOUT)
                        .build(),
                objectMapper
        );
    }

    public TranslationService(HttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    public TranslationResponseDto translate(String text, String from, String to) {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Το κείμενο προς μετάφραση δεν μπορεί να είναι κενό.");
        }

        String trimmedText = text.trim();
        if (trimmedText.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException("Το κείμενο υπερβαίνει το όριο των " + MAX_TEXT_LENGTH + " χαρακτήρων.");
        }

        String sourceLang = normalizeLang(from, "fr");
        String targetLang = normalizeLang(to, "el");
        String normalizedText = normalize(trimmedText);
        String cacheKey = sourceLang + "|" + targetLang + "|" + normalizedText;

        CachedTranslation cached = cache.get(cacheKey);
        if (cached != null) {
            return new TranslationResponseDto(
                    trimmedText,
                    cached.translatedText(),
                    sourceLang,
                    targetLang,
                    true,
                    cached.fallback()
            );
        }

        String externalTranslation = fetchFromMyMemory(trimmedText, sourceLang, targetLang);
        if (externalTranslation != null && !externalTranslation.isBlank()
                && !normalize(externalTranslation).equals(normalizedText)) {
            cache.put(cacheKey, new CachedTranslation(externalTranslation, false));
            return new TranslationResponseDto(
                    trimmedText,
                    externalTranslation,
                    sourceLang,
                    targetLang,
                    false,
                    false
            );
        }

        String fallbackTranslation = resolveFallback(normalizedText, sourceLang, targetLang);
        if (fallbackTranslation != null) {
            cache.put(cacheKey, new CachedTranslation(fallbackTranslation, true));
            return new TranslationResponseDto(
                    trimmedText,
                    fallbackTranslation,
                    sourceLang,
                    targetLang,
                    false,
                    true
            );
        }

        throw new TranslationUnavailableException("Η υπηρεσία μετάφρασης δεν είναι προσωρινά διαθέσιμη.");
    }

    private String fetchFromMyMemory(String text, String sourceLang, String targetLang) {
        try {
            String encodedQuery = URLEncoder.encode(text, StandardCharsets.UTF_8);
            String encodedLangPair = URLEncoder.encode(sourceLang + "|" + targetLang, StandardCharsets.UTF_8);
            URI uri = URI.create(MYMEMORY_BASE_URL + "?q=" + encodedQuery + "&langpair=" + encodedLangPair);

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(REQUEST_TIMEOUT)
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200 || response.body() == null || response.body().isBlank()) {
                return null;
            }

            JsonNode root = objectMapper.readTree(response.body());
            int responseStatus = root.path("responseStatus").asInt(0);
            if (responseStatus != 200) {
                return null;
            }

            String translated = root.path("responseData").path("translatedText").asText("").trim();
            if (translated.isEmpty() || translated.toUpperCase(Locale.ROOT).startsWith("MYMEMORY WARNING")) {
                return null;
            }
            return translated;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private String resolveFallback(String normalizedText, String sourceLang, String targetLang) {
        if (!"fr".equals(sourceLang) || !"el".equals(targetLang)) {
            return null;
        }
        return CURATOR_FALLBACKS.get(normalizedText);
    }

    private static String normalizeLang(String lang, String defaultLang) {
        if (lang == null || lang.trim().isEmpty()) {
            return defaultLang;
        }
        String cleaned = lang.trim().toLowerCase(Locale.ROOT);
        if (!cleaned.matches("[a-z]{2,5}")) {
            throw new IllegalArgumentException("Μη έγκυρος κωδικός γλώσσας: " + lang);
        }
        return cleaned;
    }

    static String normalize(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace('’', '\'')
                .replace('‘', '\'')
                .trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    private record CachedTranslation(String translatedText, boolean fallback) {
    }

    public static class TranslationUnavailableException extends RuntimeException {
        public TranslationUnavailableException(String message) {
            super(message);
        }
    }
}
