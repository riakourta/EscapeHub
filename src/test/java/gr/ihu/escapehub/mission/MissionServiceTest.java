package gr.ihu.escapehub.mission;

import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.inventory.service.InventoryService;
import gr.ihu.escapehub.journal.service.JournalService;
import gr.ihu.escapehub.mission.controller.MissionController;
import gr.ihu.escapehub.mission.dto.MissionDto;
import gr.ihu.escapehub.mission.service.MissionService;
import gr.ihu.escapehub.movement.handler.MovementHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
                .findFirst().orElseThrow();
        assertTrue(stored.isCompleted());
    }

    @Test
    void returnsEmptyForUnknownMissionId() {
        assertTrue(missionService.completeMission("non-existent-id").isEmpty());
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
        assertTrue(missionService.getMissionsByRoom(2).stream().allMatch(MissionDto::isCompleted));
    }

    @Test
    void loadsThreeDenonMissionsInOrder() {
        List<MissionDto> missions = missionService.getMissionsByRoom(3);
        assertEquals(3, missions.size());
        assertEquals(List.of("denon-m1-lasers", "denon-m2-qr", "denon-m3-escape"),
                missions.stream().map(MissionDto::getId).toList());
        assertTrue(missions.stream().allMatch(m -> Integer.valueOf(3).equals(m.getRoomId())));
        assertTrue(missions.stream().noneMatch(MissionDto::isCompleted));
    }

    @Test
    void completesDenonLasersAndQrIndependently() {
        assertTrue(missionService.completeMission("denon-m1-lasers", 3).orElseThrow().isCompleted());
        assertTrue(denonMission(0).isCompleted());
        assertFalse(denonMission(1).isCompleted());
        assertTrue(missionService.completeMission("denon-m2-qr", 3).orElseThrow().isCompleted());
        assertTrue(denonMission(1).isCompleted());
        assertFalse(denonMission(2).isCompleted());
    }

    @Test
    void completesDenonEscapeForTwoDifferentHandwrittenAuthors() {
        shareNote("a", "Ο κωδικός σίγασης είναι 1863", "PlayerA");
        shareNote("b", "Το άθροισμα είναι 3715", "PlayerB");
        assertTrue(denonMission(2).isCompleted());
    }

    @Test
    void acceptsReversedDenonCodeAssignmentsAndLegacyClues() {
        journalService.recordClue("Άθροισμα 3715", "PlayerA");
        journalService.recordClue("Κωδικός 1863", "PlayerB");
        assertTrue(denonMission(2).isCompleted());
    }

    @Test
    void doesNotCompleteDenonEscapeForOneAuthor() {
        shareNote("a", "1863", "PlayerA");
        shareNote("b", "3715", "playera");
        assertFalse(denonMission(2).isCompleted());
    }

    @Test
    void doesNotCompleteDenonEscapeWithOnlyOneCode() {
        shareNote("a", "1863", "PlayerA");
        shareNote("b", "Δεν βρήκα το άθροισμα", "PlayerB");
        assertFalse(denonMission(2).isCompleted());
    }

    @Test
    void doesNotMatchDenonCodesInsideLongerNumbers() {
        shareNote("a", "11863", "PlayerA");
        shareNote("b", "37150", "PlayerB");
        assertFalse(denonMission(2).isCompleted());
    }

    @Test
    void doesNotUseDenonCodesFromNicknameOrNoteId() {
        shareNote("1863", "Δεν βρήκα κωδικό", "Player1863");
        shareNote("b", "3715", "PlayerB");
        assertFalse(denonMission(2).isCompleted());
    }

    @Test
    void doesNotUseExhibitCollectionAsDenonAnswer() {
        journalService.recordExhibit("1863", "1863");
        shareNote("b", "3715", "PlayerB");
        assertFalse(denonMission(2).isCompleted());
    }

    @Test
    void doesNotAllowManualCompletionOfDenonEscape() {
        assertTrue(missionService.completeMission("denon-m3-escape", 3).isEmpty());
        assertTrue(missionService.completeMission("denon-m3-escape").isEmpty());
        assertFalse(denonMission(2).isCompleted());
    }

    @Test
    void rejectsMissionFromAnotherRoom() {
        assertTrue(missionService.completeMission("denon-m1-lasers", 2).isEmpty());
        assertTrue(missionService.completeMission("mission-1-time", 3).isEmpty());
        assertTrue(missionService.completeMission("unknown", 3).isEmpty());
        assertTrue(missionService.getMissionsByRoom(99).isEmpty());
    }

    @Test
    void resetDenonIgnoresOldNotesAndRequiresTwoNewNotes() {
        missionService.completeMission("denon-m1-lasers", 3);
        missionService.completeMission("denon-m2-qr", 3);
        shareNote("old-a", "1863", "PlayerA");
        shareNote("old-b", "3715", "PlayerB");
        assertTrue(missionService.getMissionsByRoom(3).stream().allMatch(MissionDto::isCompleted));

        List<MissionDto> reset = missionService.resetRoom3Missions();
        assertTrue(reset.stream().noneMatch(MissionDto::isCompleted));
        assertTrue(missionService.getMissionsByRoom(3).stream().noneMatch(MissionDto::isCompleted));
        assertEquals(2, journalService.getEntries().size());

        shareNote("new-a", "1863", "PlayerA");
        assertFalse(denonMission(2).isCompleted());
        shareNote("new-b", "3715", "PlayerB");
        assertTrue(denonMission(2).isCompleted());
    }

    @Test
    void resetDenonDoesNotResetOtherRooms() {
        missionService.completeMission("mission-1-time", 1);
        missionService.completeMission("sully-mission-1-egypt", 2);
        missionService.completeMission("denon-m1-lasers", 3);
        missionService.resetRoom3Missions();
        assertTrue(missionService.getAllMissions().get(0).isCompleted());
        assertTrue(missionService.getMissionsByRoom(2).get(0).isCompleted());
        assertFalse(denonMission(0).isCompleted());
    }

    @Test
    void globalResetAlsoIgnoresOldDenonNotes() {
        shareNote("a", "1863", "PlayerA");
        shareNote("b", "3715", "PlayerB");
        assertTrue(denonMission(2).isCompleted());
        missionService.resetMissions();
        assertTrue(missionService.getMissionsByRoom(3).stream().noneMatch(MissionDto::isCompleted));
    }

    @Test
    void denonReturnsCopiesOfStoredMissions() {
        denonMission(0).setCompleted(true);
        assertFalse(denonMission(0).isCompleted());
    }

    @Test
    void evaluateMissionsAfterJournalUpdateHandlesNullJournalService() {
        MissionService standalone = new MissionService(new ObjectMapper());
        assertTrue(standalone.evaluateMissionsAfterJournalUpdate().isEmpty());
    }

    @Test
    void getEndpointReturnsDenonMissions() throws Exception {
        mockMvc(mock(MovementHandler.class)).perform(get("/api/missions").param("roomId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value("denon-m1-lasers"))
                .andExpect(jsonPath("$[2].id").value("denon-m3-escape"));
    }

    @Test
    void completeEndpointSupportsRoomParameterAndBroadcasts() throws Exception {
        MovementHandler handler = mock(MovementHandler.class);
        mockMvc(handler).perform(post("/api/missions/denon-m1-lasers/complete").param("roomId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mission.completed").value(true))
                .andExpect(jsonPath("$.missions.length()").value(3));
        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "denon-m1-lasers".equals(m.getId())
                        && Integer.valueOf(3).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3)
        );
        verifyNoMoreInteractions(handler);
    }

    @Test
    void completeEndpointBroadcastsForRoom2() throws Exception {
        MovementHandler handler = mock(MovementHandler.class);
        mockMvc(handler).perform(post("/api/missions/sully-mission-1-egypt/complete").param("roomId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mission.id").value("sully-mission-1-egypt"))
                .andExpect(jsonPath("$.mission.completed").value(true))
                .andExpect(jsonPath("$.missions.length()").value(3));
        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "sully-mission-1-egypt".equals(m.getId())
                        && Integer.valueOf(2).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3)
        );
        verifyNoMoreInteractions(handler);
    }

    @Test
    void completeEndpointRemainsCompatibleWithoutRoomParameter() throws Exception {
        MovementHandler handler = mock(MovementHandler.class);
        mockMvc(handler).perform(post("/api/missions/mission-1-time/complete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mission.id").value("mission-1-time"))
                .andExpect(jsonPath("$.mission.completed").value(true));
        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "mission-1-time".equals(m.getId())
                        && Integer.valueOf(1).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3)
        );
        verifyNoMoreInteractions(handler);
    }

    @Test
    void completeEndpointCannotBypassDenonEscapeValidation() throws Exception {
        MovementHandler handler = mock(MovementHandler.class);
        mockMvc(handler)
                .perform(post("/api/missions/denon-m3-escape/complete").param("roomId", "3"))
                .andExpect(status().isNotFound());
        assertFalse(denonMission(2).isCompleted());
        verifyNoInteractions(handler);
    }

    @Test
    void completeEndpointDoesNotBroadcastForUnknownMission() throws Exception {
        MovementHandler handler = mock(MovementHandler.class);
        mockMvc(handler)
                .perform(post("/api/missions/unknown-mission/complete"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(handler);
    }

    @Test
    void resetEndpointResetsDenonAndBroadcasts() throws Exception {
        missionService.completeMission("denon-m1-lasers", 3);
        shareNote("a", "1863", "PlayerA");
        shareNote("b", "3715", "PlayerB");
        MovementHandler handler = mock(MovementHandler.class);
        mockMvc(handler).perform(post("/api/missions/room3/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].completed").value(false))
                .andExpect(jsonPath("$[2].completed").value(false));
        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && Integer.valueOf(3).equals(m.getRoomId())
                        && !m.isCompleted()),
                argThat(list -> list != null
                        && list.size() == 3
                        && list.stream().noneMatch(MissionDto::isCompleted))
        );
        verifyNoMoreInteractions(handler);
        assertFalse(denonMission(2).isCompleted());
    }

    @Test
    void journalUpdateEventBroadcastsNewlyCompletedRoom1MissionsOnlyOnce() {
        MovementHandler handler = mock(MovementHandler.class);
        MissionController controller = new MissionController(missionService, handler);

        journalService.recordClue("1722", "PlayerA");
        controller.onJournalUpdated(new InventoryService.JournalUpdatedEvent(journalService.getEntries()));

        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "mission-1-time".equals(m.getId())
                        && Integer.valueOf(1).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3)
        );
        verifyNoMoreInteractions(handler);

        // Δεύτερο event χωρίς νέα αλλαγή δεν πρέπει να ξαναεκπέμψει MISSION_UPDATED.
        controller.onJournalUpdated(new InventoryService.JournalUpdatedEvent(journalService.getEntries()));
        verifyNoMoreInteractions(handler);

        journalService.recordClue("140.64", "PlayerB");
        controller.onJournalUpdated(new InventoryService.JournalUpdatedEvent(journalService.getEntries()));

        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "mission-2-weight".equals(m.getId())
                        && Integer.valueOf(1).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3 && list.stream().allMatch(MissionDto::isCompleted))
        );
        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "mission-3-sync".equals(m.getId())
                        && Integer.valueOf(1).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3 && list.stream().allMatch(MissionDto::isCompleted))
        );
        verifyNoMoreInteractions(handler);
    }

    @Test
    void journalUpdateEventBroadcastsNewlyCompletedRoom2Missions() {
        MovementHandler handler = mock(MovementHandler.class);
        MissionController controller = new MissionController(missionService, handler);

        journalService.recordClue("Ο Γραφέας βρέθηκε το 1850", "PlayerA");
        journalService.recordClue("Η Αφροδίτη βρέθηκε το 1820", "PlayerB");
        controller.onJournalUpdated(new InventoryService.JournalUpdatedEvent(journalService.getEntries()));

        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "sully-mission-1-egypt".equals(m.getId())
                        && Integer.valueOf(2).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3 && list.stream().allMatch(MissionDto::isCompleted))
        );
        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "sully-mission-2-goddess".equals(m.getId())
                        && Integer.valueOf(2).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3 && list.stream().allMatch(MissionDto::isCompleted))
        );
        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "sully-mission-3-confirm".equals(m.getId())
                        && Integer.valueOf(2).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3 && list.stream().allMatch(MissionDto::isCompleted))
        );
        verifyNoMoreInteractions(handler);

        controller.onJournalUpdated(new InventoryService.JournalUpdatedEvent(journalService.getEntries()));
        verifyNoMoreInteractions(handler);
    }

    @Test
    void journalUpdateEventBroadcastsDenonEscapeOnlyOnce() {
        MovementHandler handler = mock(MovementHandler.class);
        MissionController controller = new MissionController(missionService, handler);

        shareNote("a", "1863", "PlayerA");
        controller.onJournalUpdated(new InventoryService.JournalUpdatedEvent(journalService.getEntries()));
        verifyNoInteractions(handler);

        shareNote("b", "3715", "PlayerB");
        controller.onJournalUpdated(new InventoryService.JournalUpdatedEvent(journalService.getEntries()));

        verify(handler).broadcastMissionUpdated(
                argThat(m -> m != null
                        && "denon-m3-escape".equals(m.getId())
                        && Integer.valueOf(3).equals(m.getRoomId())
                        && m.isCompleted()),
                argThat(list -> list != null && list.size() == 3)
        );
        verifyNoMoreInteractions(handler);

        controller.onJournalUpdated(new InventoryService.JournalUpdatedEvent(journalService.getEntries()));
        verifyNoMoreInteractions(handler);
    }

    @Test
    void journalUpdateEventAfterDenonResetDoesNotBroadcastForOldNotes() {
        shareNote("old-a", "1863", "PlayerA");
        shareNote("old-b", "3715", "PlayerB");
        missionService.resetRoom3Missions();

        MovementHandler handler = mock(MovementHandler.class);
        MissionController controller = new MissionController(missionService, handler);
        controller.onJournalUpdated(new InventoryService.JournalUpdatedEvent(journalService.getEntries()));

        verifyNoInteractions(handler);
    }

    private MissionDto denonMission(int index) {
        return missionService.getMissionsByRoom(3).get(index);
    }

    private void shareNote(String id, String text, String author) {
        journalService.recordHandwrittenNote(id, text, author);
    }

    private MockMvc mockMvc(MovementHandler handler) {
        return MockMvcBuilders.standaloneSetup(new MissionController(missionService, handler)).build();
    }
}