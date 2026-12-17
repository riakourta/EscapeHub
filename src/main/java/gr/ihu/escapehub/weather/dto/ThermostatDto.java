package gr.ihu.escapehub.weather.dto;

public final class ThermostatDto {

    private ThermostatDto() {
    }

    public record StatusResponse(
            int parisTempCelsius,
            boolean lasersDisabled,
            String riddle,
            boolean fallback
    ) {
    }

    public record SubmitRequest(Integer code) {
    }

    public record SubmitResponse(
            boolean success,
            boolean lasersDisabled,
            String message
    ) {
    }
}