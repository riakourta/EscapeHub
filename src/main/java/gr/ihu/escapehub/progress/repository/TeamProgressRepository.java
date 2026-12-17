package gr.ihu.escapehub.progress.repository;

import gr.ihu.escapehub.progress.model.TeamProgress;
import gr.ihu.escapehub.progress.model.TeamProgressId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TeamProgressRepository extends JpaRepository<TeamProgress, TeamProgressId> {
    List<TeamProgress> findByTeamIdOrderByRoomIdAsc(String teamId);
}