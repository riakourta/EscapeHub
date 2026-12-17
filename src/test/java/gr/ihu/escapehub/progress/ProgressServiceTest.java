package gr.ihu.escapehub.progress;

import gr.ihu.escapehub.progress.dto.ProgressSummaryResponseDto;
import gr.ihu.escapehub.progress.dto.RoomProgressDetailDto;
import gr.ihu.escapehub.progress.model.TeamJournalEntry;
import gr.ihu.escapehub.progress.model.TeamProgress;
import gr.ihu.escapehub.progress.model.TeamProgressId;
import gr.ihu.escapehub.progress.repository.TeamJournalEntryRepository;
import gr.ihu.escapehub.progress.repository.TeamProgressRepository;
import gr.ihu.escapehub.progress.service.ProgressService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProgressServiceTest {

    @Mock
    private TeamProgressRepository progressRepository;

    @Mock
    private TeamJournalEntryRepository journalRepository;

    private ProgressService progressService;

    @BeforeEach
    void setUp() {
        progressService = new ProgressService(progressRepository, journalRepository);
    }

    @Test
    void startRoomTransitionsFromNotStartedToInProgress() {
        when(progressRepository.findById(new TeamProgressId("default", 1))).thenReturn(Optional.empty());
        when(progressRepository.save(any(TeamProgress.class))).thenAnswer(inv -> inv.getArgument(0));
        when(journalRepository.findByTeamIdAndRoomIdOrderByCreatedAtAsc("default", 1)).thenReturn(List.of());

        RoomProgressDetailDto result = progressService.startRoom("default", 1);

        assertEquals("IN_PROGRESS", result.status());
        assertNotNull(result.startedAt());
        verify(progressRepository, times(1)).save(any(TeamProgress.class));
    }

    @Test
    void startRoomDoesNotOverwriteExistingStartedAt() {
        Instant originalStart = Instant.parse("2026-12-17T18:00:00Z");
        TeamProgress existing = new TeamProgress("default", 1, 3);
        existing.setStatus("IN_PROGRESS");
        existing.setStartedAt(originalStart);

        when(progressRepository.findById(new TeamProgressId("default", 1))).thenReturn(Optional.of(existing));
        when(progressRepository.save(any(TeamProgress.class))).thenAnswer(inv -> inv.getArgument(0));
        when(journalRepository.findByTeamIdAndRoomIdOrderByCreatedAtAsc("default", 1)).thenReturn(List.of());

        RoomProgressDetailDto result = progressService.startRoom("default", 1);

        assertEquals(originalStart, result.startedAt());
        assertEquals("IN_PROGRESS", result.status());
    }

    @Test
    void markRoomCompletedCalculatesDurationSeconds() {
        Instant start = Instant.now().minusSeconds(120);
        TeamProgress existing = new TeamProgress("default", 3, 3);
        existing.setStatus("IN_PROGRESS");
        existing.setStartedAt(start);

        when(progressRepository.findById(new TeamProgressId("default", 3))).thenReturn(Optional.of(existing));
        when(progressRepository.save(any(TeamProgress.class))).thenAnswer(inv -> inv.getArgument(0));

        TeamProgress completed = progressService.markRoomCompleted("default", 3);

        assertEquals("COMPLETED", completed.getStatus());
        assertEquals(3, completed.getCompletedSteps());
        assertNotNull(completed.getCompletedAt());
        assertNotNull(completed.getDurationSeconds());
        assertTrue(completed.getDurationSeconds() >= 119);
    }

    @Test
    void getProgressSummaryReturnsAllThreeRooms() {
        when(progressRepository.findById(any(TeamProgressId.class))).thenReturn(Optional.empty());
        when(journalRepository.countByTeamIdAndRoomId(eq("default"), anyInt())).thenReturn(2L);

        ProgressSummaryResponseDto summary = progressService.getProgressSummary("default");

        assertEquals("default", summary.teamId());
        assertEquals(3, summary.missions().size());
        assertEquals(1, summary.missions().get(0).roomId());
        assertEquals(2L, summary.missions().get(0).journalEntriesCount());
        assertEquals("NOT_STARTED", summary.missions().get(0).status());
    }

    @Test
    void saveJournalEntryPersistsEntry() {
        when(journalRepository.save(any(TeamJournalEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        TeamJournalEntry saved = progressService.saveJournalEntry("default", 3, "rozalia", "Κωδικός 1863", "code_1863");

        assertEquals("default", saved.getTeamId());
        assertEquals(3, saved.getRoomId());
        assertEquals("rozalia", saved.getAuthorName());
        assertEquals("Κωδικός 1863", saved.getEntryText());
    }
}