package gr.ihu.escapehub.mission;

import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.journal.service.JournalService;
import gr.ihu.escapehub.mission.dto.MissionDto;
import gr.ihu.escapehub.mission.service.MissionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MissionServiceTest {

    private JournalService journalService;
    private MissionService missionService;

    @BeforeEach
    void setUp() {
        journalService = new JournalService();
        missionService = new MissionService(new ObjectMapper(), journalService);
    }

    @Test
    void loadsMissionsFromJsonInOrder() {
        List<MissionDto> missions = missionService.getAllMissions();
        assertEquals(3, missions.size());
        assertEquals("mission-1-time", missions.get(0).getId());
        assertFalse(missions.get(0).isCompleted());
    }

    @Test
    void completesExistingMission() {
        Optional<MissionDto> updated = missionService.completeMission("mission-1-time");
        assertTrue(updated.isPresent());
        assertTrue(updated.get().isCompleted());

        MissionDto stored = missionService.getAllMissions().stream()
                .filter(m -> m.getId().equals("mission-1-time"))
                .findFirst()
                .orElseThrow();
        assertTrue(stored.isCompleted());
    }

    @Test
    void returnsEmptyForUnknownMissionId() {
        Optional<MissionDto> result = missionService.completeMission("non-existent-id");
        assertTrue(result.isEmpty());
    }

    @Test
    void loadsRoom2SullyMissionsInOrder() {
        List<MissionDto> missions = missionService.getMissionsByRoom(2);
        assertEquals(3, missions.size());
        assertEquals("sully-mission-1-egypt", missions.get(0).getId());
        assertEquals("sully-mission-2-goddess", missions.get(1).getId());
        assertEquals("sully-mission-3-confirm", missions.get(2).getId());
        assertTrue(missions.stream().noneMatch(MissionDto::isCompleted));
    }

    @Test
    void completesRoom2Mission1When1850IsInJournal() {
        journalService.recordClue("Ο Καθιστός Γραφέας βρέθηκε το 1850", "PlayerA");

        List<MissionDto> missions = missionService.getMissionsByRoom(2);
        assertTrue(missions.get(0).isCompleted());
        assertFalse(missions.get(1).isCompleted());
        assertFalse(missions.get(2).isCompleted());
    }

    @Test
    void completesRoom2Mission2When1820IsInJournal() {
        journalService.recordClue("Η Αφροδίτη της Μήλου ανακαλύφθηκε το 1820", "PlayerB");

        List<MissionDto> missions = missionService.getMissionsByRoom(2);
        assertFalse(missions.get(0).isCompleted());
        assertTrue(missions.get(1).isCompleted());
        assertFalse(missions.get(2).isCompleted());
    }

    @Test
    void doesNotCompleteRoom2Mission3WhenSamePlayerSubmitsBothKeys() {
        journalService.recordClue("1850", "PlayerA");
        journalService.recordClue("1820", "PlayerA");

        List<MissionDto> missions = missionService.getMissionsByRoom(2);
        assertTrue(missions.get(0).isCompleted());
        assertTrue(missions.get(1).isCompleted());
        assertFalse(missions.get(2).isCompleted());
    }

    @Test
    void completesAllRoom2MissionsWhenTwoDifferentPlayersShare1850And1820() {
        journalService.recordClue("Ο Γραφέας βρέθηκε το 1850", "PlayerA");
        journalService.recordClue("Η Αφροδίτη βρέθηκε το 1820", "PlayerB");

        List<MissionDto> missions = missionService.getMissionsByRoom(2);
        assertTrue(missions.get(0).isCompleted());
        assertTrue(missions.get(1).isCompleted());
        assertTrue(missions.get(2).isCompleted());
    }
}