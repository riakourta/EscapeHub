package gr.ihu.escapehub.progress.repository;

import gr.ihu.escapehub.progress.model.MissionSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MissionSessionRepository extends JpaRepository<MissionSession, String> {
    List<MissionSession> findByTeamIdOrderByLastActivityAtDescStartedAtDesc(String teamId);
    List<MissionSession> findByTeamIdAndRoomIdOrderByLastActivityAtDescStartedAtDesc(String teamId, Integer roomId);
    Optional<MissionSession> findBySessionIdAndTeamId(String sessionId, String teamId);
}