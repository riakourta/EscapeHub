package gr.ihu.escapehub.puzzle.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.journal.dto.JournalEntry;
import gr.ihu.escapehub.journal.service.JournalService;
import gr.ihu.escapehub.movement.dto.PlayerState;
import gr.ihu.escapehub.puzzle.dto.*;
import gr.ihu.escapehub.puzzle.event.DoorUnlockedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PuzzleService {

    private final RoomPuzzlesConfigDto config;
    private final JournalService journalService;
    private final ApplicationEventPublisher eventPublisher;
    private final Map<String, Boolean> solvedById = new ConcurrentHashMap<>();
    private volatile boolean doorUnlocked = false;
    private final RoomPuzzlesConfigDto room2Config;
    private final Map<String, Boolean> room2SolvedById = new ConcurrentHashMap<>();
    private volatile boolean room2DoorUnlocked = false;

    public PuzzleService() {
        this(new ObjectMapper(), new JournalService(), null);
    }

    @Autowired
    public PuzzleService(
            ObjectMapper mapper,
            JournalService journalService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.journalService = journalService;
        this.eventPublisher = eventPublisher;
        this.config = loadConfig(mapper);
        for (PuzzleConfigDto p : config.puzzles()) {
            solvedById.put(p.id(), false);
        }
        this.room2Config = loadRoom2Config(mapper);
        for (PuzzleConfigDto p : room2Config.puzzles()) {
            room2SolvedById.put(p.id(), false);
        }
    }

    private RoomPuzzlesConfigDto loadConfig(ObjectMapper mapper) {
        try (InputStream is = getClass().getResourceAsStream("/missions/room1_puzzles.json")) {
            if (is == null) {
                throw new IllegalStateException("Δεν βρέθηκε το missions/room1_puzzles.json");
            }
            return mapper.readValue(is, RoomPuzzlesConfigDto.class);
        } catch (Exception e) {
            throw new IllegalStateException("Σφάλμα φόρτωσης room1_puzzles.json", e);
        }
    }

    private RoomPuzzlesConfigDto loadRoom2Config(ObjectMapper mapper) {
        try (InputStream is = getClass().getResourceAsStream("/missions/room2_puzzles.json")) {
            if (is == null) {
                throw new IllegalStateException("Δεν βρέθηκε το missions/room2_puzzles.json");
            }
            return mapper.readValue(is, RoomPuzzlesConfigDto.class);
        } catch (Exception e) {
            throw new IllegalStateException("Σφάλμα φόρτωσης room2_puzzles.json", e);
        }
    }

    public synchronized PuzzleState getState() {
        evaluateJournalClues();
        return new PuzzleState(config.roomId(), "Πρωτόκολλο Πτέρυγας Richelieu", List.of(), doorUnlocked);
    }

    public synchronized PuzzleState evaluate(List<PlayerState> players) {
        return getState();
    }

    public synchronized List<PuzzleSummaryDto> getAllPuzzles() {
        evaluateJournalClues();
        return config.puzzles().stream()
                .map(p -> new PuzzleSummaryDto(
                        p.id(),
                        p.title(),
                        p.description(),
                        p.type(),
                        Boolean.TRUE.equals(solvedById.get(p.id())),
                        p.isFinal()
                ))
                .toList();
    }

    public synchronized boolean isDoorUnlocked() {
        evaluateJournalClues();
        return doorUnlocked;
    }

    public String getNextRoom() {
        return config.nextRoom();
    }

    public synchronized void evaluateJournalClues() {
        if (journalService == null) {
            return;
        }

        List<JournalEntry> entries = journalService.getEntries();
        boolean requiresDifferentPlayers = false;
        List<Set<String>> authorsPerPuzzle = new ArrayList<>();

        for (PuzzleConfigDto puzzle : config.puzzles()) {
            if (Boolean.TRUE.equals(puzzle.requiresDifferentPlayers())) {
                requiresDifferentPlayers = true;
            }

            Set<String> accepted = new HashSet<>();
            if (puzzle.acceptedSolutions() != null) {
                for (String sol : puzzle.acceptedSolutions()) {
                    accepted.add(sol.trim().toLowerCase(Locale.ROOT));
                }
            }

            Set<String> matchingAuthors = new HashSet<>();
            for (JournalEntry entry : entries) {
                String target = entry.targetId() != null ? entry.targetId().trim().toLowerCase(Locale.ROOT) : "";
                String msg = entry.message() != null ? entry.message().toLowerCase(Locale.ROOT) : "";
                String cleanMsg = msg.replaceFirst("^📝\\s*\\[[^\\]]+\\]:\\s*", "");

                boolean matches = accepted.contains(target)
                        || accepted.stream().anyMatch(sol -> !sol.isEmpty() && cleanMsg.contains(sol));

                if (matches) {
                    String author = (entry.author() != null && !entry.author().isBlank())
                            ? entry.author().trim().toLowerCase(Locale.ROOT)
                            : "anonymous";
                    matchingAuthors.add(author);
                }
            }

            boolean stepSolved = !matchingAuthors.isEmpty();
            solvedById.put(puzzle.id(), stepSolved);
            authorsPerPuzzle.add(matchingAuthors);
        }

        boolean allSolved = config.puzzles().stream()
                .allMatch(p -> Boolean.TRUE.equals(solvedById.get(p.id())));

        boolean distinctPlayersOk = !requiresDifferentPlayers
                || canAssignDistinctAuthors(authorsPerPuzzle, 0, new HashSet<>());

        if (allSolved && distinctPlayersOk && !doorUnlocked) {
            doorUnlocked = true;
            if (eventPublisher != null) {
                eventPublisher.publishEvent(new DoorUnlockedEvent(config.roomId(), config.nextRoom()));
            }
        }
    }

    public synchronized PuzzleSubmitResponseDto submitAnswer(String puzzleId, String rawAnswer) {
        evaluateJournalClues();
        String msg = doorUnlocked
                ? "Οι δύο κωδικοί καταχωρήθηκαν στο Κοινό Ημερολόγιο από δύο διαφορετικούς παίκτες — η πόρτα ξεκλείδωσε!"
                : "Αναμονή καταχώρισης των δύο κωδικών στο Κοινό Ημερολόγιο από δύο διαφορετικούς παίκτες.";
        return new PuzzleSubmitResponseDto(puzzleId, doorUnlocked, doorUnlocked, msg, doorUnlocked, config.nextRoom());
    }

    public synchronized List<PuzzleSummaryDto> getAllPuzzles(int roomId) {
        if (roomId == 2) {
            evaluateRoom2JournalClues();
            return room2Config.puzzles().stream()
                    .map(p -> new PuzzleSummaryDto(
                            p.id(),
                            p.title(),
                            p.description(),
                            p.type(),
                            Boolean.TRUE.equals(room2SolvedById.get(p.id())),
                            p.isFinal()
                    ))
                    .toList();
        }
        return getAllPuzzles();
    }

    public synchronized boolean isDoorUnlocked(int roomId) {
        if (roomId == 2) {
            evaluateRoom2JournalClues();
            return room2DoorUnlocked;
        }
        return isDoorUnlocked();
    }

    public String getNextRoom(int roomId) {
        if (roomId == 2) {
            return room2Config.nextRoom();
        }
        return getNextRoom();
    }

    public synchronized PuzzleSubmitResponseDto evaluateRoom(int roomId, String puzzleId) {
        if (roomId == 2) {
            evaluateRoom2JournalClues();
            String targetId = (puzzleId == null || puzzleId.isBlank())
                    ? room2Config.puzzles().get(0).id()
                    : puzzleId;
            String msg = room2DoorUnlocked
                    ? "Η πόρτα ξεκλείδωσε! Οι δύο χρονολογίες (1850 & 1820) καταχωρήθηκαν από δύο διαφορετικούς παίκτες."
                    : "Αναμονή καταχώρισης των χρονολογιών 1850 και 1820 στο Κοινό Ημερολόγιο από δύο διαφορετικούς παίκτες.";
            return new PuzzleSubmitResponseDto(
                    targetId,
                    room2DoorUnlocked,
                    room2DoorUnlocked,
                    msg,
                    room2DoorUnlocked,
                    getNextRoom(2)
            );
        }
        return submitAnswer(puzzleId, "");
    }

    public synchronized void evaluateRoom2JournalClues() {
        if (journalService == null) {
            return;
        }

        List<JournalEntry> entries = journalService.getEntries();
        String resolvedNextRoom = room2Config.nextRoom();

        for (PuzzleConfigDto puzzle : room2Config.puzzles()) {
            List<String> keywords = puzzle.requiredKeywords() != null
                    ? puzzle.requiredKeywords()
                    : List.of();

            if (keywords.isEmpty()) {
                continue;
            }

            List<Set<String>> matchingAuthorsPerKeyword = new ArrayList<>();
            for (String rawKeyword : keywords) {
                String kw = rawKeyword.trim().toLowerCase(Locale.ROOT);
                Set<String> authors = new HashSet<>();

                for (JournalEntry entry : entries) {
                    if (entry.author() == null || entry.author().isBlank()) {
                        continue;
                    }
                    String noteText = ((entry.message() != null ? entry.message() : "") + " "
                            + (entry.targetId() != null ? entry.targetId() : ""))
                            .toLowerCase(Locale.ROOT);

                    if (noteText.contains(kw)) {
                        authors.add(entry.author().trim().toLowerCase(Locale.ROOT));
                    }
                }
                matchingAuthorsPerKeyword.add(authors);
            }

            boolean requiresDistinct = Boolean.TRUE.equals(puzzle.requireDistinctPlayers());
            boolean puzzleSolved = requiresDistinct
                    ? canAssignDistinctAuthors(matchingAuthorsPerKeyword, 0, new HashSet<>())
                    : matchingAuthorsPerKeyword.stream().noneMatch(Set::isEmpty);

            room2SolvedById.put(puzzle.id(), puzzleSolved);

            if (puzzleSolved && puzzle.nextRoom() != null && !puzzle.nextRoom().isBlank()) {
                resolvedNextRoom = puzzle.nextRoom();
            }
        }

        boolean allSolved = room2Config.puzzles().stream()
                .allMatch(p -> Boolean.TRUE.equals(room2SolvedById.get(p.id())));

        if (allSolved && !room2DoorUnlocked) {
            room2DoorUnlocked = true;
            if (eventPublisher != null) {
                eventPublisher.publishEvent(new DoorUnlockedEvent(room2Config.roomId(), resolvedNextRoom));
            }
        }
    }

    private boolean canAssignDistinctAuthors(List<Set<String>> authorsPerKeyword, int index, Set<String> usedAuthors) {
        if (index == authorsPerKeyword.size()) {
            return true;
        }
        for (String author : authorsPerKeyword.get(index)) {
            if (usedAuthors.add(author)) {
                if (canAssignDistinctAuthors(authorsPerKeyword, index + 1, usedAuthors)) {
                    return true;
                }
                usedAuthors.remove(author);
            }
        }
        return false;
    }
}