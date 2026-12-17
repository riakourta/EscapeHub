package gr.ihu.escapehub.weather.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.weather.dto.ThermostatDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class ParisWeatherService {

    private static final URI PARIS_WEATHER_URI = URI.create(
            "https://api.open-meteo.com/v1/forecast?latitude=48.8606&longitude=2.3376&current_weather=true"
    );
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);
    private static final int FALLBACK_TEMP_CELSIUS = 12;
    private static final String RIDDLE_TEXT = "Κωδικός: (θερμοκρασία Παρισιού + 3) × 2";

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final Clock clock;
    private final AtomicBoolean lasersDisabled = new AtomicBoolean(false);

    private CachedWeather cachedWeather;

    @Autowired
    public ParisWeatherService(ObjectMapper objectMapper) {
        this(
                objectMapper,
                HttpClient.newBuilder()
                        .connectTimeout(REQUEST_TIMEOUT)
                        .build(),
                Clock.systemUTC()
        );
    }

    public ParisWeatherService(ObjectMapper objectMapper, HttpClient httpClient, Clock clock) {
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
        this.clock = clock;
    }

    public ThermostatDto.StatusResponse getThermostatStatus() {
        CachedWeather reading = getCurrentReading();
        return new ThermostatDto.StatusResponse(
                reading.tempCelsius(),
                lasersDisabled.get(),
                RIDDLE_TEXT,
                reading.fallback()
        );
    }

    public ThermostatDto.SubmitResponse submitCode(Integer code) {
        if (lasersDisabled.get()) {
            return new ThermostatDto.SubmitResponse(
                    true,
                    true,
                    "Το πλέγμα λέιζερ έχει ήδη απενεργοποιηθεί."
            );
        }

        if (code == null) {
            return new ThermostatDto.SubmitResponse(
                    false,
                    false,
                    "Εισάγετε έναν ακέραιο κωδικό βαθμονόμησης."
            );
        }

        CachedWeather reading = getCurrentReading();
        int expectedCode = (reading.tempCelsius() + 3) * 2;

        if (code == expectedCode) {
            lasersDisabled.set(true);
            return new ThermostatDto.SubmitResponse(
                    true,
                    true,
                    "Οι αισθητήρες τυφλώθηκαν! Το πλέγμα λέιζερ απενεργοποιήθηκε."
            );
        }

        return new ThermostatDto.SubmitResponse(
                false,
                false,
                "Λάθος βαθμονόμηση θερμοστάτη. Ελέγξτε ξανά τη θερμοκρασία του Παρισιού."
        );
    }

    public boolean isLasersDisabled() {
        return lasersDisabled.get();
    }

    public void reset() {
        lasersDisabled.set(false);
    }

    public synchronized void clearCache() {
        cachedWeather = null;
    }

    private synchronized CachedWeather getCurrentReading() {
        Instant now = clock.instant();
        if (cachedWeather != null && now.isBefore(cachedWeather.fetchedAt().plus(CACHE_TTL))) {
            return cachedWeather;
        }

        CachedWeather fresh = fetchFromOpenMeteo(now);
        cachedWeather = fresh;
        return fresh;
    }

    private CachedWeather fetchFromOpenMeteo(Instant now) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(PARIS_WEATHER_URI)
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200 || response.body() == null || response.body().isBlank()) {
                return new CachedWeather(FALLBACK_TEMP_CELSIUS, true, now);
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode tempNode = root.path("current_weather").path("temperature");
            if (!tempNode.isNumber()) {
                return new CachedWeather(FALLBACK_TEMP_CELSIUS, true, now);
            }

            int roundedTemp = (int) Math.round(tempNode.asDouble());
            return new CachedWeather(roundedTemp, false, now);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new CachedWeather(FALLBACK_TEMP_CELSIUS, true, now);
        } catch (IOException ex) {
            return new CachedWeather(FALLBACK_TEMP_CELSIUS, true, now);
        }
    }

    private record CachedWeather(int tempCelsius, boolean fallback, Instant fetchedAt) {
    }
}