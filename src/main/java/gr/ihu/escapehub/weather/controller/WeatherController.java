package gr.ihu.escapehub.weather.controller;

import gr.ihu.escapehub.weather.dto.ThermostatDto;
import gr.ihu.escapehub.weather.service.ParisWeatherService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/weather")
public class WeatherController {

    private final ParisWeatherService parisWeatherService;

    public WeatherController(ParisWeatherService parisWeatherService) {
        this.parisWeatherService = parisWeatherService;
    }

    @GetMapping("/thermostat")
    public ResponseEntity<ThermostatDto.StatusResponse> getThermostatStatus() {
        return ResponseEntity.ok(parisWeatherService.getThermostatStatus());
    }

    @PostMapping("/thermostat")
    public ResponseEntity<ThermostatDto.SubmitResponse> submitThermostatCode(
            @RequestBody(required = false) ThermostatDto.SubmitRequest request
    ) {
        Integer code = request != null ? request.code() : null;
        return ResponseEntity.ok(parisWeatherService.submitCode(code));
    }
}