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

    @Column(name = "room_id", nullable = false)
    private Integer roomId;

    @Column(name = "author_name", length = 100, nullable = false)
    private String authorName;

    @Column(name = "entry_text", columnDefinition = "TEXT", nullable = false)
    private String entryText;

    @Column(name = "clue_key", length = 64)
    private String clueKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public TeamJournalEntry() {}

    public TeamJournalEntry(String teamId, Integer roomId, String authorName, String entryText, String clueKey) {
        this.teamId = teamId;
        this.roomId = roomId;
        this.authorName = authorName;
        this.entryText = entryText;
        this.clueKey = clueKey;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getTeamId() { return teamId; }
    public Integer getRoomId() { return roomId; }
    public String getAuthorName() { return authorName; }
    public String getEntryText() { return entryText; }
    public String getClueKey() { return clueKey; }
    public Instant getCreatedAt() { return createdAt; }
}