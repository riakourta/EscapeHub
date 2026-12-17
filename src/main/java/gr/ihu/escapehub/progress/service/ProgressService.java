package gr.ihu.escapehub.progress.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.progress.dto.MissionProgressDto;
import gr.ihu.escapehub.progress.dto.ProgressSummaryResponseDto;
import gr.ihu.escapehub.progress.dto.RoomProgressDetailDto;
import gr.ihu.escapehub.progress.model.TeamJournalEntry;
import gr.ihu.escapehub.progress.model.TeamProgress;
import gr.ihu.escapehub.progress.model.TeamProgressId;
import gr.ihu.escapehub.progress.repository.TeamJournalEntryRepository;
import gr.ihu.escapehub.progress.repository.TeamProgressRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ProgressService {

    public static final String DEFAULT_TEAM_ID = "default";

    private static final Map<Integer, RoomMeta> ROOM_METADATA = Map.of(
            1, new RoomMeta("Πτέρυγα Richelieu", "/museum.html", 3),
            2, new RoomMeta("Πτέρυγα Sully", "/sully.html", 3),
            3, new RoomMeta("Πτέρυγα Denon", "/denon.html", 3)
    );

    private final TeamProgressRepository progressRepository;
    private final TeamJournalEntryRepository journalRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ProgressService(TeamProgressRepository progressRepository,
                           TeamJournalEntryRepository journalRepository) {
        this.progressRepository = progressRepository;
        this.journalRepository = journalRepository;
    }

    public ProgressSummaryResponseDto getProgressSummary(String teamId) {
        String resolvedTeam = resolveTeamId(teamId);
        List<MissionProgressDto> missions = List.of(1, 2, 3).stream()
                .map(roomId -> {
                    RoomMeta meta = ROOM_METADATA.get(roomId);
                    TeamProgress progress = progressRepository
                            .findById(new TeamProgressId(resolvedTeam, roomId))
                            .orElseGet(() -> new TeamProgress(resolvedTeam, roomId, meta.totalSteps()));
                    long journalCount = journalRepository.countByTeamIdAndRoomId(resolvedTeam, roomId);
                    return new MissionProgressDto(
                            roomId,
                            meta.title(),
                            meta.url(),
                            progress.getStatus(),
                            progress.getCompletedSteps(),
                            progress.getTotalSteps(),
                            journalCount,
                            progress.getStartedAt(),
                            progress.getCompletedAt(),
                            progress.getDurationSeconds()
                    );
                })
                .toList();
        return new ProgressSummaryResponseDto(resolvedTeam, missions);
    }

    public RoomProgressDetailDto getRoomProgress(String teamId, int roomId) {
        String resolvedTeam = resolveTeamId(teamId);
        RoomMeta meta = ROOM_METADATA.getOrDefault(roomId, new RoomMeta("Δωμάτιο " + roomId, "/museum.html", 3));
        TeamProgress progress = progressRepository
                .findById(new TeamProgressId(resolvedTeam, roomId))
                .orElseGet(() -> new TeamProgress(resolvedTeam, roomId, meta.totalSteps()));

        List<RoomProgressDetailDto.JournalEntryDto> entries = journalRepository
                .findByTeamIdAndRoomIdOrderByCreatedAtAsc(resolvedTeam, roomId)
                .stream()
                .map(e -> new RoomProgressDetailDto.JournalEntryDto(
                        e.getId(), e.getAuthorName(), e.getEntryText(), e.getClueKey(), e.getCreatedAt()
                ))
                .toList();

        return new RoomProgressDetailDto(
                resolvedTeam,
                roomId,
                meta.title(),
                meta.url(),
                progress.getStatus(),
                progress.getCompletedSteps(),
                progress.getTotalSteps(),
                progress.getUnlockedStages(),
                progress.getStartedAt(),
                progress.getCompletedAt(),
                progress.getDurationSeconds(),
                entries
        );
    }

    @Transactional
    public RoomProgressDetailDto startRoom(String teamId, int roomId) {
        String resolvedTeam = resolveTeamId(teamId);
        RoomMeta meta = ROOM_METADATA.getOrDefault(roomId, new RoomMeta("Δωμάτιο " + roomId, "/museum.html", 3));

        TeamProgress progress = progressRepository
                .findById(new TeamProgressId(resolvedTeam, roomId))
                .orElseGet(() -> new TeamProgress(resolvedTeam, roomId, meta.totalSteps()));

        if (progress.getStartedAt() == null) {
            progress.setStartedAt(Instant.now());
        }
        if ("NOT_STARTED".equals(progress.getStatus())) {
            progress.setStatus("IN_PROGRESS");
        }
        progress.setUpdatedAt(Instant.now());
        TeamProgress saved = progressRepository.save(progress);

        List<RoomProgressDetailDto.JournalEntryDto> entries = journalRepository
                .findByTeamIdAndRoomIdOrderByCreatedAtAsc(resolvedTeam, roomId)
                .stream()
                .map(e -> new RoomProgressDetailDto.JournalEntryDto(
                        e.getId(), e.getAuthorName(), e.getEntryText(), e.getClueKey(), e.getCreatedAt()
                ))
                .toList();

        return new RoomProgressDetailDto(
                resolvedTeam,
                roomId,
                meta.title(),
                meta.url(),
                saved.getStatus(),
                saved.getCompletedSteps(),
                saved.getTotalSteps(),
                saved.getUnlockedStages(),
                saved.getStartedAt(),
                saved.getCompletedAt(),
                saved.getDurationSeconds(),
                entries
        );
    }

    @Transactional
    public TeamProgress recordMissionCompleted(String teamId, int roomId, String missionId) {
        String resolvedTeam = resolveTeamId(teamId);
        RoomMeta meta = ROOM_METADATA.getOrDefault(roomId, new RoomMeta("Δωμάτιο " + roomId, "/museum.html", 3));

        TeamProgress progress = progressRepository
                .findById(new TeamProgressId(resolvedTeam, roomId))
                .orElseGet(() -> new TeamProgress(resolvedTeam, roomId, meta.totalSteps()));

        Set<String> stages = parseUnlockedStages(progress.getUnlockedStages());
        if (missionId != null && !missionId.isBlank()) {
            stages.add(missionId.trim());
        }

        progress.setUnlockedStages(serializeUnlockedStages(stages));
        progress.setCompletedSteps(stages.size());

        Instant now = Instant.now();
        if (progress.getStartedAt() == null) {
            progress.setStartedAt(now);
        }

        if (progress.getCompletedSteps() >= progress.getTotalSteps()) {
            progress.setStatus("COMPLETED");
            if (progress.getCompletedAt() == null) {
                progress.setCompletedAt(now);
            }
            progress.setDurationSeconds((int) Duration.between(progress.getStartedAt(), progress.getCompletedAt()).toSeconds());
        } else {
            progress.setStatus("IN_PROGRESS");
        }

        progress.setUpdatedAt(now);
        return progressRepository.save(progress);
    }

    public Set<String> getCompletedMissionIds(String teamId, int roomId) {
        String resolvedTeam = resolveTeamId(teamId);
        return progressRepository.findById(new TeamProgressId(resolvedTeam, roomId))
                .map(TeamProgress::getUnlockedStages)
                .map(this::parseUnlockedStages)
                .orElseGet(LinkedHashSet::new);
    }

    @Transactional
    public TeamProgress markRoomCompleted(String teamId, int roomId) {
        String resolvedTeam = resolveTeamId(teamId);
        RoomMeta meta = ROOM_METADATA.getOrDefault(roomId, new RoomMeta("Δωμάτιο " + roomId, "/museum.html", 3));

        TeamProgress progress = progressRepository
                .findById(new TeamProgressId(resolvedTeam, roomId))
                .orElseGet(() -> new TeamProgress(resolvedTeam, roomId, meta.totalSteps()));

        Instant now = Instant.now();
        if (progress.getStartedAt() == null) {
            progress.setStartedAt(now);
        }
        progress.setCompletedAt(now);
        progress.setCompletedSteps(progress.getTotalSteps());
        progress.setStatus("COMPLETED");
        progress.setDurationSeconds((int) Duration.between(progress.getStartedAt(), now).toSeconds());
        progress.setUpdatedAt(now);
        return progressRepository.save(progress);
    }

    @Transactional
    public TeamJournalEntry saveJournalEntry(String teamId, int roomId, String authorName, String entryText, String clueKey) {
        String resolvedTeam = resolveTeamId(teamId);
        String cleanAuthor = (authorName != null && !authorName.isBlank()) ? authorName.trim() : "Παίκτης";
        String cleanText = entryText != null ? entryText.trim() : "";
        return journalRepository.save(new TeamJournalEntry(resolvedTeam, roomId, cleanAuthor, cleanText, clueKey));
    }

    private Set<String> parseUnlockedStages(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashSet<>();
        }
        try {
            List<String> list = objectMapper.readValue(json, new TypeReference<>() {});
            return new LinkedHashSet<>(list);
        } catch (Exception e) {
            return new LinkedHashSet<>();
        }
    }

    private String serializeUnlockedStages(Set<String> stages) {
        try {
            return objectMapper.writeValueAsString(stages);
        } catch (Exception e) {
            return "[]";
        }
    }

    private String resolveTeamId(String teamId) {
        return (teamId != null && !teamId.isBlank()) ? teamId.trim() : DEFAULT_TEAM_ID;
    }

    private record RoomMeta(String title, String url, int totalSteps) {}
}