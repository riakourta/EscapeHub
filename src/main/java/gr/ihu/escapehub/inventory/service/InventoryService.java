package gr.ihu.escapehub.inventory.service;

import gr.ihu.escapehub.inventory.dto.InventoryItemDto;
import gr.ihu.escapehub.journal.dto.JournalEntry;
import gr.ihu.escapehub.journal.service.JournalService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class InventoryService {

    private final Map<String, Map<Long, Map<String, InventoryItemDto>>> sessionInventories = new ConcurrentHashMap<>();
    private final JournalService journalService;
    private final ApplicationEventPublisher eventPublisher;
    private static final int MAX_NOTE_LENGTH = 300;

    public InventoryService(JournalService journalService, ApplicationEventPublisher eventPublisher) {
        this.journalService = journalService;
        this.eventPublisher = eventPublisher;
    }

    private Map<String, InventoryItemDto> itemsFor(Long userId) {
        String sessionKey = journalService != null ? journalService.getActiveSessionId() : "default";
        return sessionInventories
                .computeIfAbsent(sessionKey, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(userId, k -> new LinkedHashMap<>());
    }

    public void clearSession(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            sessionInventories.remove(sessionId.trim());
        }
    }

    public List<InventoryItemDto> getInventory(Long userId) {
        Map<String, InventoryItemDto> items = itemsFor(userId);
        synchronized (items) {
            return List.copyOf(items.values());
        }
    }

    public List<InventoryItemDto> addItem(Long userId, InventoryItemDto item) {
        validateItem(item);

        String normalizedId = item.id().trim();
        InventoryItemDto sanitized = new InventoryItemDto(
                normalizedId,
                item.title().trim(),
                item.description() != null ? item.description().trim() : "",
                item.sourceExhibit() != null ? item.sourceExhibit().trim() : "",
                false
        );

        Map<String, InventoryItemDto> items = itemsFor(userId);
        synchronized (items) {
            items.putIfAbsent(normalizedId, sanitized);
            return List.copyOf(items.values());
        }
    }

    public List<InventoryItemDto> addHandwrittenNote(Long userId, String text, String authorNickname) {
        if (userId == null) {
            throw new IllegalArgumentException("Μη έγκυρος χρήστης.");
        }
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Η χειρόγραφη σημείωση δεν μπορεί να είναι κενή.");
        }
        String cleanText = text.trim();
        if (cleanText.length() > MAX_NOTE_LENGTH) {
            throw new IllegalArgumentException("Η σημείωση δεν μπορεί να ξεπερνά τους " + MAX_NOTE_LENGTH + " χαρακτήρες.");
        }

        String cleanAuthor = (authorNickname != null && !authorNickname.isBlank())
                ? authorNickname.trim()
                : "Παίκτης";

        String noteId = "note-" + java.util.UUID.randomUUID();
        InventoryItemDto noteItem = new InventoryItemDto(
                noteId,
                cleanText,
                "",
                "Χειρόγραφη Σημείωση",
                false,
                cleanAuthor,
                true
        );

        Map<String, InventoryItemDto> items = itemsFor(userId);
        synchronized (items) {
            items.put(noteId, noteItem);
            return List.copyOf(items.values());
        }
    }

    public ShareResult shareItem(Long userId, String itemId) {
        return shareItem(userId, itemId, null, null);
    }

    public ShareResult shareItem(Long userId, String itemId, String fallbackAuthorNickname) {
        return shareItem(userId, itemId, fallbackAuthorNickname, null);
    }

    public ShareResult shareItem(Long userId, String itemId, String fallbackAuthorNickname, String fallbackAuthorColor) {
        if (itemId == null || itemId.isBlank()) {
            throw new IllegalArgumentException("Το itemId είναι υποχρεωτικό.");
        }

        String normalizedId = itemId.trim();
        Map<String, InventoryItemDto> items = itemsFor(userId);

        InventoryItemDto sharedItem;
        List<InventoryItemDto> updatedInventory;

        synchronized (items) {
            InventoryItemDto existing = items.get(normalizedId);
            if (existing == null) {
                throw new IllegalArgumentException("Δεν βρέθηκε το στοιχείο στο inventory: " + normalizedId);
            }
            sharedItem = existing.withShared(true);
            items.put(normalizedId, sharedItem);
            updatedInventory = List.copyOf(items.values());
        }

        List<JournalEntry> journalEntries;
        if (sharedItem.handwritten()) {
            String author = (sharedItem.authorNickname() != null && !sharedItem.authorNickname().isBlank())
                    ? sharedItem.authorNickname()
                    : fallbackAuthorNickname;
            journalEntries = journalService.recordHandwrittenNote(
                    sharedItem.id(),
                    sharedItem.title(),
                    author,
                    fallbackAuthorColor
            );
        } else {
            journalEntries = journalService.recordClue(
                    sharedItem.id(),
                    sharedItem.title(),
                    sharedItem.description(),
                    sharedItem.sourceExhibit()
            );
        }

        publishJournalUpdate(journalEntries);
        return new ShareResult(updatedInventory, journalEntries);
    }

    public List<JournalEntry> addDirectlyToJournal(InventoryItemDto item) {
        validateItem(item);

        List<JournalEntry> journalEntries = journalService.recordClue(
                item.id().trim(),
                item.title().trim(),
                item.description() != null ? item.description().trim() : "",
                item.sourceExhibit() != null ? item.sourceExhibit().trim() : ""
        );

        publishJournalUpdate(journalEntries);
        return journalEntries;
    }

    public List<JournalEntry> getJournalEntries() {
        return journalService.getEntries();
    }

    private void validateItem(InventoryItemDto item) {
        if (item == null || item.id() == null || item.id().isBlank()) {
            throw new IllegalArgumentException("Το στοιχείο πρέπει να έχει έγκυρο id.");
        }
        if (item.title() == null || item.title().isBlank()) {
            throw new IllegalArgumentException("Το στοιχείο πρέπει να έχει τίτλο.");
        }
    }

    private void publishJournalUpdate(List<JournalEntry> entries) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new JournalUpdatedEvent(entries));
        }
    }

    public record ShareResult(List<InventoryItemDto> inventory, List<JournalEntry> entries) {}

    public record JournalUpdatedEvent(List<JournalEntry> entries) {}
}