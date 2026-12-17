package gr.ihu.escapehub.progress.dto;

import java.time.Instant;

public record MissionProgressDto(
        int roomId,
        String title,
        String url,
        String status,
        int completedSteps,
        int totalSteps,
        long journalEntriesCount,
        Instant startedAt,
        Instant completedAt,
        Integer durationSeconds
) {}