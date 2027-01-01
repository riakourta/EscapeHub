package gr.ihu.escapehub.progress.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "team_journal_entries")
public class TeamJournalEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "team_id", length = 64, nullable = false)
    private String teamId;

    @Column(name = "session_id", length = 64)
    private String sessionId;

    @Column(name = "room_id", nullable = false)
    private Integer roomId;

    @Column(name = "author_name", length = 100, nullable = false)
    private String authorName;

    @Column(name = "author_color", length = 32)
    private String authorColor;

    @Column(name = "entry_text", columnDefinition = "TEXT", nullable = false)
    private String entryText;

    @Column(name = "clue_key", length = 128)
    private String clueKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public TeamJournalEntry() {}

    public TeamJournalEntry(String teamId, Integer roomId, String authorName, String entryText, String clueKey) {
        this(teamId, null, roomId, authorName, null, entryText, clueKey);
    }

    public TeamJournalEntry(String teamId,
                            String sessionId,
                            Integer roomId,
                            String authorName,
                            String authorColor,
                            String entryText,
                            String clueKey) {
        this.teamId = teamId;
        this.sessionId = sessionId;
        this.roomId = roomId;
        this.authorName = authorName;
        this.authorColor = authorColor;
        this.entryText = entryText;
        this.clueKey = clueKey;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getTeamId() { return teamId; }
    public String getSessionId() { return sessionId; }
    public Integer getRoomId() { return roomId; }
    public String getAuthorName() { return authorName; }
    public String getAuthorColor() { return authorColor; }
    public String getEntryText() { return entryText; }
    public String getClueKey() { return clueKey; }
    public Instant getCreatedAt() { return createdAt; }
}