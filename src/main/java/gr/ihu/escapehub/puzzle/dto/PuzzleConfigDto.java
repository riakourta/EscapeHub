package gr.ihu.escapehub.puzzle.dto;

import java.util.List;

public record PuzzleConfigDto(
        String id,
        String title,
        String description,
        String type,
        Boolean requiresDifferentPlayers,
        Double playerSize,
        List<PlateConfigDto> plates,
        List<String> acceptedSolutions,
        boolean isFinal,
        List<String> requiredKeywords,
        Boolean requireDistinctPlayers,
        String nextRoom,
        String riddleText,
        Integer timerSeconds
) {
    public PuzzleConfigDto(
            String id,
            String title,
            String description,
            String type,
            Boolean requiresDifferentPlayers,
            Double playerSize,
            List<PlateConfigDto> plates,
            List<String> acceptedSolutions,
            boolean isFinal
    ) {
        this(id, title, description, type, requiresDifferentPlayers, playerSize,
                plates, acceptedSolutions, isFinal, List.of(), null, null, null, null);
    }

    public record PlateConfigDto(String id, double x, double y, double width, double height) {}
}