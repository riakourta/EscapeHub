package gr.ihu.escapehub.progress.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "mission_sessions")
public class MissionSession {

    @Id
    @Column(name = "session_id", length = 64, nullable = false)
    private String sessionId;

    @Column(name = "team_id", length = 64, nullable = false)
    private String teamId;

    @Column(name = "room_id", nullable = false)
    private Integer roomId;

    @Column(name = "status", length = 20, nullable = false)
    private String status = "IN_PROGRESS";

    @Column(name = "completed_steps", nullable = false)
    private Integer completedSteps = 0;

    @Column(name = "total_steps", nullable = false)
    private Integer totalSteps = 3;

    @Column(name = "unlocked_stages", columnDefinition = "TEXT", nullable = false)
    private String unlockedStages = "[]";

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "last_note_preview", length = 200)
    private String lastNotePreview;

    public MissionSession() {}

    public MissionSession(String sessionId, String teamId, Integer roomId, Integer totalSteps) {
        Instant now = Instant.now();
        this.sessionId = sessionId;
        this.teamId = teamId;
        this.roomId = roomId;
        this.totalSteps = totalSteps;
        this.status = "IN_PROGRESS";
        this.completedSteps = 0;
        this.unlockedStages = "[]";
        this.startedAt = now;
        this.lastActivityAt = now;
    }

    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }

    public String getTeamId() { return teamId; }
    public void setTeamId(String teamId) { this.teamId = teamId; }

    public Integer getRoomId() { return roomId; }
    public void setRoomId(Integer roomId) { this.roomId = roomId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Integer getCompletedSteps() { return completedSteps; }
    public void setCompletedSteps(Integer completedSteps) { this.completedSteps = completedSteps; }

    public Integer getTotalSteps() { return totalSteps; }
    public void setTotalSteps(Integer totalSteps) { this.totalSteps = totalSteps; }

    public String getUnlockedStages() { return unlockedStages; }
    public void setUnlockedStages(String unlockedStages) { this.unlockedStages = unlockedStages; }

    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }

    public Instant getLastActivityAt() { return lastActivityAt; }
    public void setLastActivityAt(Instant lastActivityAt) { this.lastActivityAt = lastActivityAt; }

    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }

    public Integer getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }

    public String getLastNotePreview() { return lastNotePreview; }
    public void setLastNotePreview(String lastNotePreview) { this.lastNotePreview = lastNotePreview; }
}