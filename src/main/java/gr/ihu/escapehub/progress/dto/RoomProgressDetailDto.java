package gr.ihu.escapehub.progress.dto;

import java.time.Instant;
import java.util.List;

public record RoomProgressDetailDto(
        String teamId,
        int roomId,
        String title,
        String url,
        String status,
        int completedSteps,
        int totalSteps,
        String unlockedStages,
        Instant startedAt,
        Instant completedAt,
        Integer durationSeconds,
        List<JournalEntryDto> journalEntries
) {
    public record JournalEntryDto(
            Long id,
            String authorName,
            String entryText,
            String clueKey,
            Instant createdAt
    ) {}
}