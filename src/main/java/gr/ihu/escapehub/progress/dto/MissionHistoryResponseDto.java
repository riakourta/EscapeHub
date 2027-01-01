package gr.ihu.escapehub.progress.dto;

import java.util.List;

public record MissionHistoryResponseDto(
        String teamId,
        List<MissionHistoryEntryDto> entries
) {}