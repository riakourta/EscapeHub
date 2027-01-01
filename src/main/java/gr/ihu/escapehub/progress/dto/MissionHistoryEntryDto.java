package gr.ihu.escapehub.progress.dto;

import java.time.Instant;

public record MissionHistoryEntryDto(
        String sessionId,
        String teamId,
        int roomId,
        String title,
        String url,
        String status,
        int completedSteps,
        int totalSteps,
        long journalEntriesCount,
        Instant startedAt,
        Instant lastActivityAt,
        Instant completedAt,
        Integer durationSeconds,
        String lastNotePreview
) {}