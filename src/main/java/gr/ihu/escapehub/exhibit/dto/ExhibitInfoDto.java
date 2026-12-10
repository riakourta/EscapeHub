package gr.ihu.escapehub.exhibit.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ExhibitInfoDto(
        String id,
        String label,
        String name,
        String category,
        String artist,
        String date,
        String imageUrl,
        String description,
        String securityNote,
        double x,
        double y,
        double width,
        double height,
        List<ExhibitClueDto> clues,
        String curatorNote,
        boolean hasQrCode,
        String qrPayload,
        Double radius
) {
    public ExhibitInfoDto(
            String id,
            String label,
            String name,
            String category,
            String artist,
            String date,
            String imageUrl,
            String description,
            String securityNote,
            double x,
            double y,
            double width,
            double height,
            List<ExhibitClueDto> clues
    ) {
        this(id, label, name, category, artist, date, imageUrl, description, securityNote, x, y, width, height, clues, null, false, null, null);
    }

    public ExhibitInfoDto(
            String id,
            String label,
            String name,
            String category,
            String artist,
            String date,
            String imageUrl,
            String description,
            String securityNote,
            double x,
            double y,
            double width,
            double height,
            List<ExhibitClueDto> clues,
            String curatorNote
    ) {
        this(id, label, name, category, artist, date, imageUrl, description, securityNote, x, y, width, height, clues, curatorNote, false, null, null);
    }
}