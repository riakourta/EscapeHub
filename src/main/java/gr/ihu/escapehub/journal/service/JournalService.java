package gr.ihu.escapehub.journal.service;

import gr.ihu.escapehub.journal.dto.JournalEntry;
import gr.ihu.escapehub.progress.model.TeamJournalEntry;
import gr.ihu.escapehub.progress.repository.TeamJournalEntryRepository;
import gr.ihu.escapehub.progress.service.ProgressService;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class JournalService {

    private final Map<String, JournalEntry> entries = new LinkedHashMap<>();
    private long nextSequence = 1;

    @Autowired(required = false)
    private TeamJournalEntryRepository journalRepository;

    @PostConstruct
    public synchronized void loadFromDatabase() {
        if (journalRepository == null) {
            return;
        }
        List<TeamJournalEntry> storedEntries = journalRepository.findAll();
        for (TeamJournalEntry stored : storedEntries) {
            String key = (stored.getClueKey() != null && !stored.getClueKey().isBlank())
                    ? stored.getClueKey()
                    : "DB_ENTRY:" + stored.getId();
            if (!entries.containsKey(key)) {
                String[] parts = key.split(":", 2);
                String type = parts[0];
                String targetId = parts.length > 1 ? parts[1] : String.valueOf(stored.getId());
                long id = stored.getId() != null ? stored.getId() : nextSequence;
                entries.put(key, new JournalEntry(
                        id,
                        type,
                        targetId,
                        stored.getEntryText(),
                        stored.getAuthorName(),
                        null
                ));
                if (id >= nextSequence) {
                    nextSequence = id + 1;
                }
            }
        }
    }

    public synchronized JournalEntry recordExhibit(String exhibitId, String label) {
        return addOnce("EXHIBIT_COLLECTED", exhibitId, "Συλλέχθηκε: " + label, null, null, 1);
    }

    public synchronized JournalEntry recordPuzzle(String puzzleId, String label) {
        return addOnce("PUZZLE_SOLVED", puzzleId, "Λύθηκε: " + label, null, null, 1);
    }

    public synchronized JournalEntry recordClue(String value, String author) {
        String normalized = value == null ? "" : value.trim();
        return addOnce("CLUE_ADDED", normalized, "Κλειδί: " + normalized + " (από " + author + ")", author, null, 1);
    }

    public synchronized List<JournalEntry> recordClue(
            String clueId,
            String title,
            String description,
            String sourceExhibit
    ) {
        StringBuilder message = new StringBuilder("Στοιχείο");
        if (sourceExhibit != null && !sourceExhibit.isBlank()) {
            message.append(" [").append(sourceExhibit.trim()).append("]");
        }
        message.append(": ").append(title != null ? title.trim() : "");
        if (description != null && !description.isBlank()) {
            message.append(" — ").append(description.trim());
        }

        addOnce("CLUE_SHARED", clueId, message.toString(), null, null, 1);
        return getEntries();
    }

    public synchronized List<JournalEntry> recordHandwrittenNote(
            String noteId,
            String text,
            String authorNickname
    ) {
        return recordHandwrittenNote(noteId, text, authorNickname, null, 1);
    }

    public synchronized List<JournalEntry> recordHandwrittenNote(
            String noteId,
            String text,
            String authorNickname,
            String authorColor
    ) {
        return recordHandwrittenNote(noteId, text, authorNickname, authorColor, 1);
    }

    public synchronized List<JournalEntry> recordHandwrittenNote(
            String noteId,
            String text,
            String authorNickname,
            String authorColor,
            int roomId
    ) {
        String cleanAuthor = (authorNickname != null && !authorNickname.isBlank())
                ? authorNickname.trim()
                : "Παίκτης";
        String cleanText = text != null ? text.trim() : "";
        String cleanColor = (authorColor != null && !authorColor.isBlank())
                ? authorColor.trim()
                : null;
        String formattedMessage = cleanAuthor + ": " + cleanText;

        addOnce("HANDWRITTEN_NOTE", noteId, formattedMessage, cleanAuthor, cleanColor, roomId);
        return getEntries();
    }

    public synchronized List<JournalEntry> getEntries() {
        return List.copyOf(entries.values());
    }

    private JournalEntry addOnce(String type, String targetId, String message) {
        return addOnce(type, targetId, message, null, null, 1);
    }

    private JournalEntry addOnce(String type, String targetId, String message, String author) {
        return addOnce(type, targetId, message, author, null, 1);
    }

    private JournalEntry addOnce(String type, String targetId, String message, String author, String color) {
        return addOnce(type, targetId, message, author, color, 1);
    }

    private JournalEntry addOnce(String type, String targetId, String message, String author, String color, int roomId) {
        String key = type + ":" + targetId;
        JournalEntry existing = entries.get(key);
        if (existing != null) {
            return existing;
        }
        JournalEntry entry = new JournalEntry(nextSequence++, type, targetId, message, author, color);
        entries.put(key, entry);

        if (journalRepository != null) {
            String safeAuthor = (author != null && !author.isBlank()) ? author : "Σύστημα";
            journalRepository.save(new TeamJournalEntry(
                    ProgressService.DEFAULT_TEAM_ID,
                    roomId,
                    safeAuthor,
                    message,
                    key
            ));
        }

        return entry;
    }
}