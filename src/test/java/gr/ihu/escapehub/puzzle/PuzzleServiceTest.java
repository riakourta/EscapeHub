package gr.ihu.escapehub.puzzle;

import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.journal.service.JournalService;
import gr.ihu.escapehub.puzzle.event.DoorUnlockedEvent;
import gr.ihu.escapehub.puzzle.service.PuzzleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PuzzleServiceTest {

    private JournalService journalService;
    private PuzzleService puzzleService;
    private List<DoorUnlockedEvent> publishedEvents;

    @BeforeEach
    void setUp() {
        journalService = new JournalService();
        publishedEvents = new ArrayList<>();
        ApplicationEventPublisher publisher = event -> {
            if (event instanceof DoorUnlockedEvent doorEvent) {
                publishedEvents.add(doorEvent);
            }
        };
        puzzleService = new PuzzleService(new ObjectMapper(), journalService, publisher);
    }

    @Test
    void doorStartsLocked() {
        assertFalse(puzzleService.isDoorUnlocked());
        assertEquals("room2.html", puzzleService.getNextRoom());
    }

    @Test
    void doorRemainsLockedWhenSamePlayerEntersBothCodes() {
        journalService.recordClue("1722", "rozalia");
        journalService.recordClue("140", "rozalia");

        assertFalse(puzzleService.isDoorUnlocked());
        assertTrue(publishedEvents.isEmpty());
    }

    @Test
    void doorRemainsLockedWhenWrongCodeIsEntered() {
        journalService.recordClue("1722", "rozalia");
        journalService.recordClue("999", "eleftheria");

        assertFalse(puzzleService.isDoorUnlocked());
        assertTrue(publishedEvents.isEmpty());
    }

    @Test
    void doorUnlocksAutomaticallyWhenTwoDifferentPlayersEnterValidCodes() {
        journalService.recordClue("1722", "rozalia");
        assertFalse(puzzleService.isDoorUnlocked());

        journalService.recordClue("140", "eleftheria");
        assertTrue(puzzleService.isDoorUnlocked());
        assertEquals(1, publishedEvents.size());
        assertEquals("room2.html", publishedEvents.get(0).nextRoom());
    }

    @Test
    void doorAcceptsDecimalCaratFormatFromSecondPlayer() {
        journalService.recordClue("1722", "player1");
        journalService.recordClue("140,64", "player2");

        assertTrue(puzzleService.isDoorUnlocked());
    }

    @Test
    void room2DoorStartsLockedWithDenonNextRoom() {
        assertFalse(puzzleService.isDoorUnlocked(2));
        assertEquals("denon.html", puzzleService.getNextRoom(2));
    }

    @Test
    void room2DoorRemainsLockedWhenSamePlayerEntersBothYears() {
        journalService.recordClue("Ο Καθιστός Γραφέας βρέθηκε το 1850", "rozalia");
        journalService.recordClue("Η Αφροδίτη της Μήλου βρέθηκε το 1820", "rozalia");

        assertFalse(puzzleService.isDoorUnlocked(2));
        assertTrue(publishedEvents.isEmpty());
    }

    @Test
    void room2DoorRemainsLockedWhenOneYearIsMissing() {
        journalService.recordClue("1850", "rozalia");
        journalService.recordClue("1722", "eleftheria");

        assertFalse(puzzleService.isDoorUnlocked(2));
        assertTrue(publishedEvents.isEmpty());
    }

    @Test
    void room2DoorUnlocksWhenTwoDifferentPlayersShare1850And1820() {
        journalService.recordClue("Ο Γραφέας ανακαλύφθηκε το 1850", "rozalia");
        assertFalse(puzzleService.isDoorUnlocked(2));

        journalService.recordClue("Αφροδίτη της Μήλου - 1820", "eleftheria");
        assertTrue(puzzleService.isDoorUnlocked(2));
        assertEquals(1, publishedEvents.size());
        assertEquals("2", publishedEvents.get(0).roomId());
        assertEquals("denon.html", publishedEvents.get(0).nextRoom());
    }

    @Test
    void room3SamePlayerCannotEscapeAlone() {
        puzzleService.unlockDenonConsole();
        journalService.recordClue("1863", "rozalia");
        journalService.recordClue("3715", "rozalia");

        Map<String, Object> state = puzzleService.getRoom3State();
        assertEquals(true, state.get("consoleUnlocked"));
        assertEquals(true, state.get("has1863"));
        assertEquals(true, state.get("has3715"));
        assertEquals(false, state.get("escaped"));
    }

    @Test
    void room3TwoDistinctPlayersEscapeWithinTimer() {
        puzzleService.unlockDenonConsole();
        journalService.recordClue("1863", "rozalia");
        journalService.recordClue("3715", "eleftheria");

        Map<String, Object> state = puzzleService.getRoom3State();
        assertEquals(true, state.get("escaped"));
        assertEquals(true, state.get("doorUnlocked"));
        assertEquals(false, state.get("captured"));
    }

    @Test
    void room3ResetClearsState() {
        puzzleService.unlockDenonConsole();
        journalService.recordClue("1863", "rozalia");
        journalService.recordClue("3715", "eleftheria");
        puzzleService.getRoom3State();

        puzzleService.resetRoom3();
        Map<String, Object> state = puzzleService.getRoom3State();
        assertEquals(false, state.get("consoleUnlocked"));
        assertEquals(false, state.get("escaped"));
        assertEquals(false, state.get("captured"));
    }
}