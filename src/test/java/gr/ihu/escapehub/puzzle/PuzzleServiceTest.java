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
}