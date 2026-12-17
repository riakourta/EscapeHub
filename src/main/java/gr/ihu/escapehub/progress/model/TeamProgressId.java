package gr.ihu.escapehub.progress.model;

import java.io.Serializable;
import java.util.Objects;

public class TeamProgressId implements Serializable {
    private String teamId;
    private Integer roomId;

    public TeamProgressId() {}

    public TeamProgressId(String teamId, Integer roomId) {
        this.teamId = teamId;
        this.roomId = roomId;
    }

    public String getTeamId() { return teamId; }
    public Integer getRoomId() { return roomId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TeamProgressId that)) return false;
        return Objects.equals(teamId, that.teamId) && Objects.equals(roomId, that.roomId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(teamId, roomId);
    }
}