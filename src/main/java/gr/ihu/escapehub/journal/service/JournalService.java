package gr.ihu.escapehub.journal.service;

import gr.ihu.escapehub.journal.dto.JournalEntry;
import gr.ihu.escapehub.progress.model.TeamJournalEntry;
import gr.ihu.escapehub.progress.repository.TeamJournalEntryRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class JournalService {

    private static final String DEFAULT_SCOPE_TEAM = "default";
    private static final String DEFAULT_SCOPE_SESSION = "default";

    @Nullable
    private final TeamJournalEntryRepository journalRepository;
    private final Map<String, Map<String, JournalEntry>> scopedEntries = new ConcurrentHashMap<>();
    private final AtomicLong nextSequence = new AtomicLong(1);
    private volatile String activeSessionId = DEFAULT_SCOPE_SESSION;

    public JournalService() {
        this(null);
    }

    @Autowired
    public JournalService(@Nullable TeamJournalEntryRepository journalRepository) {
        this.journalRepository = journalRepository;
    }

    @PostConstruct
    public void loadFromDatabase() {
    }

    public void setActiveSessionId(@Nullable String sessionId) {
        this.activeSessionId = normalizeScope(sessionId, DEFAULT_SCOPE_SESSION);
    }

    public String getActiveSessionId() {
        return activeSessionId;
    }

    public void startFreshSession(String sessionId) {
        String resolved = normalizeScope(sessionId, DEFAULT_SCOPE_SESSION);
        this.activeSessionId = resolved;
        Map<String, JournalEntry> bucket = bucketFor(buildScopeKey(DEFAULT_SCOPE_TEAM, resolved));
        synchronized (bucket) {
            bucket.clear();
        }
    }

    public void resumeSessionScope(String teamId, String sessionId) {
        String resolvedTeam = normalizeScope(teamId, DEFAULT_SCOPE_TEAM);
        String resolvedSession = normalizeScope(sessionId, DEFAULT_SCOPE_SESSION);
        this.activeSessionId = resolvedSession;
        Map<String, JournalEntry> bucket = bucketFor(buildScopeKey(resolvedTeam, resolvedSession));
        synchronized (bucket) {
            bucket.clear();
        }
        loadScopeFromDatabase(resolvedTeam, resolvedSession);
    }

    public void loadScopeFromDatabase(String teamId, @Nullable String sessionId) {
        if (journalRepository == null || teamId == null || teamId.isBlank()) {
            return;
        }
        List<TeamJournalEntry> storedEntries = (sessionId != null && !sessionId.isBlank())
                ? journalRepository.findByTeamIdAndSessionIdOrderByIdAsc(teamId.trim(), sessionId.trim())
                : journalRepository.findByTeamIdOrderByIdAsc(teamId.trim());

        for (TeamJournalEntry stored : storedEntries) {
            String key = (stored.getClueKey() != null && !stored.getClueKey().isBlank())
                    ? stored.getClueKey()
                    : "DB_ENTRY:" + stored.getId();
            String[] parts = key.split(":", 2);
            String type = parts[0];
            String targetId = parts.length > 1 ? parts[1] : String.valueOf(stored.getId());
            long id = stored.getId() != null ? stored.getId() : nextSequence.getAndIncrement();
            updateSequenceFloor(id);

            String scopeKey = buildScopeKey(stored.getTeamId(), stored.getSessionId());
            Map<String, JournalEntry> bucket = bucketFor(scopeKey);
            synchronized (bucket) {
                bucket.putIfAbsent(key, new JournalEntry(
                        id,
                        type,
                        targetId,
                        stored.getEntryText(),
                        stored.getAuthorName(),
                        stored.getAuthorColor()
                ));
            }
        }
    }

    public JournalEntry recordExhibit(String exhibitId, String label) {
        return recordExhibit(DEFAULT_SCOPE_TEAM, activeSessionId, 1, exhibitId, label);
    }

    public JournalEntry recordPuzzle(String puzzleId, String label) {
        return recordPuzzle(DEFAULT_SCOPE_TEAM, activeSessionId, 1, puzzleId, label);
    }

    public JournalEntry recordClue(String value, String author) {
        return recordClue(DEFAULT_SCOPE_TEAM, activeSessionId, 1, value, author);
    }

    public List<JournalEntry> recordClue(String clueId, String title, String description, String sourceExhibit) {
        return recordClue(DEFAULT_SCOPE_TEAM, activeSessionId, 1, clueId, title, description, sourceExhibit);
    }

    public List<JournalEntry> recordHandwrittenNote(String noteId, String text, String authorNickname) {
        return recordHandwrittenNote(DEFAULT_SCOPE_TEAM, activeSessionId, 1, noteId, text, authorNickname, null);
    }

    public List<JournalEntry> recordHandwrittenNote(String noteId, String text, String authorNickname, String authorColor) {
        return recordHandwrittenNote(DEFAULT_SCOPE_TEAM, activeSessionId, 1, noteId, text, authorNickname, authorColor);
    }

    public List<JournalEntry> recordHandwrittenNote(String noteId, String text, String authorNickname, String authorColor, int roomId) {
        return recordHandwrittenNote(DEFAULT_SCOPE_TEAM, activeSessionId, roomId, noteId, text, authorNickname, authorColor);
    }

    public List<JournalEntry> getEntries() {
        return getEntries(DEFAULT_SCOPE_TEAM, activeSessionId);
    }

    public JournalEntry recordExhibit(String teamId, String sessionId, int roomId, String exhibitId, String label) {
        String cleanId = requireNonBlank(exhibitId, "exhibitId");
        String cleanLabel = label != null ? label.trim() : cleanId;
        return addOnce(teamId, sessionId, roomId, "EXHIBIT_COLLECTED", cleanId, "Συλλέχθηκε: " + cleanLabel, null, null);
    }

    public JournalEntry recordPuzzle(String teamId, String sessionId, int roomId, String puzzleId, String label) {
        String cleanId = requireNonBlank(puzzleId, "puzzleId");
        String cleanLabel = label != null ? label.trim() : cleanId;
        return addOnce(teamId, sessionId, roomId, "PUZZLE_SOLVED", cleanId, "Λύθηκε: " + cleanLabel, null, null);
    }

    public JournalEntry recordClue(String teamId, String sessionId, int roomId, String value, String author) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Το value του στοιχείου δεν μπορεί να είναι κενό.");
        }
        String cleanAuthor = normalizeAuthor(author, "Παίκτης");
        return addOnce(teamId, sessionId, roomId, "CLUE_ADDED", normalized, "Κλειδί: " + normalized + " (από " + cleanAuthor + ")", cleanAuthor, null);
    }

    public List<JournalEntry> recordClue(String teamId,
                                         String sessionId,
                                         int roomId,
                                         String clueId,
                                         String title,
                                         String description,
                                         String sourceExhibit) {
        String cleanId = requireNonBlank(clueId, "clueId");
        StringBuilder message = new StringBuilder("Στοιχείο");
        if (sourceExhibit != null && !sourceExhibit.isBlank()) {
            message.append(" [").append(sourceExhibit.trim()).append("]");
        }
        message.append(": ").append(title != null ? title.trim() : "");
        if (description != null && !description.isBlank()) {
            message.append(" — ").append(description.trim());
        }
        addOnce(teamId, sessionId, roomId, "CLUE_SHARED", cleanId, message.toString(), null, null);
        return getEntries(teamId, sessionId);
    }

    public List<JournalEntry> recordHandwrittenNote(String teamId,
                                                    String sessionId,
                                                    int roomId,
                                                    String noteId,
                                                    String text,
                                                    String authorNickname,
                                                    String authorColor) {
        String cleanId = requireNonBlank(noteId, "noteId");
        String cleanAuthor = normalizeAuthor(authorNickname, "Παίκτης");
        String cleanText = text != null ? text.trim() : "";
        String cleanColor = (authorColor != null && !authorColor.isBlank()) ? authorColor.trim() : null;
        String formattedMessage = cleanAuthor + ": " + cleanText;

        addOnce(teamId, sessionId, roomId, "HANDWRITTEN_NOTE", cleanId, formattedMessage, cleanAuthor, cleanColor);
        return getEntries(teamId, sessionId);
    }

    public List<JournalEntry> getEntries(String teamId, String sessionId) {
        Map<String, JournalEntry> bucket = bucketFor(buildScopeKey(teamId, sessionId));
        synchronized (bucket) {
            return List.copyOf(bucket.values());
        }
    }

    private JournalEntry addOnce(String teamId,
                                 String sessionId,
                                 int roomId,
                                 String type,
                                 String targetId,
                                 String message,
                                 @Nullable String author,
                                 @Nullable String color) {
        String resolvedTeam = normalizeScope(teamId, DEFAULT_SCOPE_TEAM);
        String resolvedSession = normalizeScope(sessionId, DEFAULT_SCOPE_SESSION);
        int resolvedRoom = roomId > 0 ? roomId : 1;
        String key = type + ":" + targetId;
        String scopeKey = buildScopeKey(resolvedTeam, resolvedSession);
        Map<String, JournalEntry> bucket = bucketFor(scopeKey);

        synchronized (bucket) {
            JournalEntry existing = bucket.get(key);
            if (existing != null) {
                return existing;
            }
        }

        long assignedId;
        if (journalRepository != null) {
            String safeAuthor = normalizeAuthor(author, "Σύστημα");
            TeamJournalEntry saved = journalRepository.save(new TeamJournalEntry(
                    resolvedTeam,
                    resolvedSession,
                    resolvedRoom,
                    safeAuthor,
                    color,
                    message,
                    key
            ));
            assignedId = (saved != null && saved.getId() != null)
                    ? saved.getId()
                    : nextSequence.getAndIncrement();
            updateSequenceFloor(assignedId);
        } else {
            assignedId = nextSequence.getAndIncrement();
        }

        JournalEntry entry = new JournalEntry(assignedId, type, targetId, message, author, color);
        synchronized (bucket) {
            JournalEntry raceWinner = bucket.putIfAbsent(key, entry);
            return raceWinner != null ? raceWinner : entry;
        }
    }

    private Map<String, JournalEntry> bucketFor(String scopeKey) {
        return scopedEntries.computeIfAbsent(scopeKey, k -> new LinkedHashMap<>());
    }

    private String buildScopeKey(String teamId, @Nullable String sessionId) {
        return normalizeScope(teamId, DEFAULT_SCOPE_TEAM) + ":" + normalizeScope(sessionId, DEFAULT_SCOPE_SESSION);
    }

    private String normalizeScope(@Nullable String raw, String fallback) {
        return (raw != null && !raw.isBlank()) ? raw.trim() : fallback;
    }

    private String normalizeAuthor(@Nullable String author, String fallback) {
        return (author != null && !author.isBlank()) ? author.trim() : fallback;
    }

    private String requireNonBlank(@Nullable String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Το πεδίο " + fieldName + " δεν μπορεί να είναι κενό.");
        }
        return value.trim();
    }

    private void updateSequenceFloor(long id) {
        nextSequence.updateAndGet(current -> Math.max(current, id + 1));
    }
}