package gr.ihu.escapehub.progress.repository;

import gr.ihu.escapehub.progress.model.TeamJournalEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TeamJournalEntryRepository extends JpaRepository<TeamJournalEntry, Long> {
    List<TeamJournalEntry> findByTeamIdAndRoomIdOrderByCreatedAtAsc(String teamId, Integer roomId);
    long countByTeamIdAndRoomId(String teamId, Integer roomId);
}