package gr.ihu.escapehub.progress.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "team_progress")
@IdClass(TeamProgressId.class)
public class TeamProgress {

    @Id
    @Column(name = "team_id", length = 64, nullable = false)
    private String teamId;

    @Id
    @Column(name = "room_id", nullable = false)
    private Integer roomId;

    @Column(name = "status", length = 20, nullable = false)
    private String status = "NOT_STARTED";

    @Column(name = "completed_steps", nullable = false)
    private Integer completedSteps = 0;

    @Column(name = "total_steps", nullable = false)
    private Integer totalSteps = 3;

    @Column(name = "unlocked_stages", columnDefinition = "TEXT", nullable = false)
    private String unlockedStages = "[]";

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public TeamProgress() {}

    public TeamProgress(String teamId, Integer roomId, Integer totalSteps) {
        this.teamId = teamId;
        this.roomId = roomId;
        this.totalSteps = totalSteps;
        this.status = "NOT_STARTED";
        this.completedSteps = 0;
        this.unlockedStages = "[]";
        this.updatedAt = Instant.now();
    }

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

    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }

    public Integer getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}