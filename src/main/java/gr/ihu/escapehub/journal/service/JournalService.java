package gr.ihu.escapehub.journal.service;

import gr.ihu.escapehub.journal.dto.JournalEntry;
import gr.ihu.escapehub.progress.model.TeamJournalEntry;
import gr.ihu.escapehub.progress.repository.TeamJournalEntryRepository;
import gr.ihu.escapehub.progress.service.ProgressService;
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

    public synchronized JournalEntry recordExhibit(String exhibitId, String label) {
        return addOnce("EXHIBIT_COLLECTED", exhibitId, "Συλλέχθηκε: " + label, null);
    }

    public synchronized JournalEntry recordPuzzle(String puzzleId, String label) {
        return addOnce("PUZZLE_SOLVED", puzzleId, "Λύθηκε: " + label, null);
    }

    public synchronized JournalEntry recordClue(String value, String author) {
        String normalized = value == null ? "" : value.trim();
        return addOnce("CLUE_ADDED", normalized, "Κλειδί: " + normalized + " (από " + author + ")", author);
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

        addOnce("CLUE_SHARED", clueId, message.toString());
        return getEntries();
    }

    public synchronized List<JournalEntry> recordHandwrittenNote(
            String noteId,
            String text,
            String authorNickname
    ) {
        return recordHandwrittenNote(noteId, text, authorNickname, null);
    }

    public synchronized List<JournalEntry> recordHandwrittenNote(
            String noteId,
            String text,
            String authorNickname,
            String authorColor
    ) {
        String cleanAuthor = (authorNickname != null && !authorNickname.isBlank())
                ? authorNickname.trim()
                : "Παίκτης";
        String cleanText = text != null ? text.trim() : "";
        String cleanColor = (authorColor != null && !authorColor.isBlank())
                ? authorColor.trim()
                : null;
        String formattedMessage = cleanAuthor + ": " + cleanText;

        addOnce("HANDWRITTEN_NOTE", noteId, formattedMessage, cleanAuthor, cleanColor);
        return getEntries();
    }

    public synchronized List<JournalEntry> getEntries() {
        return List.copyOf(entries.values());
    }

    private JournalEntry addOnce(String type, String targetId, String message) {
        return addOnce(type, targetId, message, null, null);
    }

    private JournalEntry addOnce(String type, String targetId, String message, String author) {
        return addOnce(type, targetId, message, author, null);
    }

    private JournalEntry addOnce(String type, String targetId, String message, String author, String color) {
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
                    1,
                    safeAuthor,
                    message,
                    key
            ));
        }

        return entry;
    }
}