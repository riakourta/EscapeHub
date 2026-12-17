package gr.ihu.escapehub.progress.dto;

import java.util.List;

public record ProgressSummaryResponseDto(
        String teamId,
        List<MissionProgressDto> missions
) {}