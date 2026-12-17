package gr.ihu.escapehub;
import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.weather.dto.ThermostatDto;
import gr.ihu.escapehub.weather.service.ParisWeatherService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ParisWeatherServiceTest {

    private HttpClient httpClient;
    private ParisWeatherService service;

    @BeforeEach
    void setUp() {
        httpClient = mock(HttpClient.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-17T12:00:00Z"), ZoneOffset.UTC);
        service = new ParisWeatherService(new ObjectMapper(), httpClient, fixedClock);
    }

    @Test
    @SuppressWarnings("unchecked")
    void roundsTemperatureAndAcceptsCalculatedCode() throws Exception {
        HttpResponse<String> response = mockResponse(200, "{\"current_weather\":{\"temperature\":14.6}}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);

        ThermostatDto.StatusResponse status = service.getThermostatStatus();

        assertEquals(15, status.parisTempCelsius());
        assertFalse(status.fallback());
        assertFalse(status.lasersDisabled());

        assertFalse(service.submitCode(35).success());
        assertFalse(service.submitCode(null).success());
        assertFalse(service.isLasersDisabled());

        ThermostatDto.SubmitResponse success = service.submitCode(36); // (15 + 3) * 2
        assertTrue(success.success());
        assertTrue(success.lasersDisabled());
        assertTrue(service.isLasersDisabled());

        verify(httpClient, times(1)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void usesFallbackTemperatureOnNetworkError() throws Exception {
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("Connection timeout"));

        ThermostatDto.StatusResponse status = service.getThermostatStatus();

        assertEquals(12, status.parisTempCelsius());
        assertTrue(status.fallback());
        assertFalse(status.lasersDisabled());

        ThermostatDto.SubmitResponse success = service.submitCode(30); // (12 + 3) * 2
        assertTrue(success.success());
        assertTrue(success.lasersDisabled());
    }

    @Test
    @SuppressWarnings("unchecked")
    void usesFallbackTemperatureOnNon200Response() throws Exception {
        HttpResponse<String> response = mockResponse(500, null);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);

        ThermostatDto.StatusResponse status = service.getThermostatStatus();

        assertEquals(12, status.parisTempCelsius());
        assertTrue(status.fallback());
    }

    @Test
    @SuppressWarnings("unchecked")
    void usesFallbackTemperatureOnInvalidJsonPayload() throws Exception {
        HttpResponse<String> response = mockResponse(200, "{\"unexpected\":\"value\"}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);

        ThermostatDto.StatusResponse status = service.getThermostatStatus();

        assertEquals(12, status.parisTempCelsius());
        assertTrue(status.fallback());
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> mockResponse(int statusCode, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(statusCode);
        if (body != null) {
            when(response.body()).thenReturn(body);
        }
        return response;
    }
}