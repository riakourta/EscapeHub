package gr.ihu.escapehub.progress.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.inventory.service.InventoryService;
import gr.ihu.escapehub.journal.service.JournalService;
import gr.ihu.escapehub.progress.dto.MissionHistoryEntryDto;
import gr.ihu.escapehub.progress.dto.MissionHistoryResponseDto;
import gr.ihu.escapehub.progress.dto.MissionProgressDto;
import gr.ihu.escapehub.progress.dto.ProgressSummaryResponseDto;
import gr.ihu.escapehub.progress.dto.RoomProgressDetailDto;
import gr.ihu.escapehub.progress.model.MissionSession;
import gr.ihu.escapehub.progress.model.TeamJournalEntry;
import gr.ihu.escapehub.progress.model.TeamProgress;
import gr.ihu.escapehub.progress.model.TeamProgressId;
import gr.ihu.escapehub.progress.repository.MissionSessionRepository;
import gr.ihu.escapehub.progress.repository.TeamJournalEntryRepository;
import gr.ihu.escapehub.progress.repository.TeamProgressRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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
    @Nullable
    private final MissionSessionRepository sessionRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired(required = false)
    private JournalService journalService;

    @Autowired(required = false)
    private InventoryService inventoryService;

    public ProgressService(TeamProgressRepository progressRepository,
                           TeamJournalEntryRepository journalRepository) {
        this(progressRepository, journalRepository, null);
    }

    @Autowired
    public ProgressService(TeamProgressRepository progressRepository,
                           TeamJournalEntryRepository journalRepository,
                           @Nullable MissionSessionRepository sessionRepository) {
        this.progressRepository = progressRepository;
        this.journalRepository = journalRepository;
        this.sessionRepository = sessionRepository;
    }

    public MissionHistoryResponseDto getHistory(String teamId, @Nullable Integer roomId) {
        String resolvedTeam = resolveTeamId(teamId);
        if (sessionRepository == null) {
            return new MissionHistoryResponseDto(resolvedTeam, List.of());
        }
        List<MissionSession> sessions = (roomId != null && roomId > 0)
                ? sessionRepository.findByTeamIdAndRoomIdOrderByLastActivityAtDescStartedAtDesc(resolvedTeam, roomId)
                : sessionRepository.findByTeamIdOrderByLastActivityAtDescStartedAtDesc(resolvedTeam);

        List<MissionHistoryEntryDto> entries = sessions.stream()
                .map(this::toHistoryDto)
                .toList();
        return new MissionHistoryResponseDto(resolvedTeam, entries);
    }

    @Transactional
    public MissionHistoryEntryDto createSession(String teamId, int roomId) {
        String resolvedTeam = resolveTeamId(teamId);
        int resolvedRoom = ROOM_METADATA.containsKey(roomId) ? roomId : 1;
        RoomMeta meta = ROOM_METADATA.get(resolvedRoom);
        String sessionId = "run-" + UUID.randomUUID().toString().substring(0, 8);
        Instant now = Instant.now();

        MissionSession session = new MissionSession(sessionId, resolvedTeam, resolvedRoom, meta.totalSteps());
        MissionSession saved = (sessionRepository != null) ? sessionRepository.save(session) : session;

        TeamProgress active = progressRepository
                .findById(new TeamProgressId(resolvedTeam, resolvedRoom))
                .orElseGet(() -> new TeamProgress(resolvedTeam, resolvedRoom, meta.totalSteps()));
        active.setStatus("IN_PROGRESS");
        active.setCompletedSteps(0);
        active.setUnlockedStages("[]");
        active.setStartedAt(now);
        active.setCompletedAt(null);
        active.setDurationSeconds(null);
        active.setUpdatedAt(now);
        progressRepository.save(active);

        if (journalService != null) {
            journalService.startFreshSession(sessionId);
        }
        if (inventoryService != null) {
            inventoryService.clearSession(sessionId);
        }

        return toHistoryDto(saved);
    }

    @Transactional
    public MissionHistoryEntryDto resumeSession(String teamId, String sessionId) {
        String resolvedTeam = resolveTeamId(teamId);
        if (sessionRepository == null || sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("Μη έγκυρο αναγνωριστικό συνεδρίας.");
        }
        MissionSession session = sessionRepository.findBySessionIdAndTeamId(sessionId.trim(), resolvedTeam)
                .orElseThrow(() -> new IllegalArgumentException("Η συνεδρία δεν βρέθηκε: " + sessionId));

        Instant now = Instant.now();
        session.setLastActivityAt(now);
        MissionSession saved = sessionRepository.save(session);

        TeamProgress active = progressRepository
                .findById(new TeamProgressId(resolvedTeam, session.getRoomId()))
                .orElseGet(() -> new TeamProgress(resolvedTeam, session.getRoomId(), session.getTotalSteps()));
        active.setStatus(session.getStatus());
        active.setCompletedSteps(session.getCompletedSteps());
        active.setUnlockedStages(session.getUnlockedStages());
        active.setStartedAt(session.getStartedAt());
        active.setCompletedAt(session.getCompletedAt());
        active.setDurationSeconds(session.getDurationSeconds());
        active.setUpdatedAt(now);
        progressRepository.save(active);

        if (journalService != null) {
            journalService.resumeSessionScope(resolvedTeam, saved.getSessionId());
        }

        return toHistoryDto(saved);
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
        TeamProgress saved = progressRepository.save(progress);

        syncLatestSession(resolvedTeam, roomId, meta, saved, now);
        return saved;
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
        TeamProgress saved = progressRepository.save(progress);

        syncLatestSession(resolvedTeam, roomId, meta, saved, now);
        return saved;
    }

    private void syncLatestSession(String teamId, int roomId, RoomMeta meta, TeamProgress progress, Instant now) {
        if (sessionRepository == null) {
            return;
        }
        MissionSession session = sessionRepository
                .findByTeamIdAndRoomIdOrderByLastActivityAtDescStartedAtDesc(teamId, roomId)
                .stream()
                .findFirst()
                .orElseGet(() -> new MissionSession(
                        "run-" + UUID.randomUUID().toString().substring(0, 8),
                        teamId,
                        roomId,
                        meta.totalSteps()
                ));

        session.setUnlockedStages(progress.getUnlockedStages());
        session.setCompletedSteps(progress.getCompletedSteps());
        session.setTotalSteps(progress.getTotalSteps());
        session.setStatus(progress.getStatus());
        session.setLastActivityAt(now);

        if ("COMPLETED".equals(progress.getStatus())) {
            session.setCompletedAt(progress.getCompletedAt() != null ? progress.getCompletedAt() : now);
            session.setDurationSeconds((int) Duration.between(session.getStartedAt(), session.getCompletedAt()).toSeconds());
        } else if (session.getStartedAt() != null) {
            session.setDurationSeconds((int) Duration.between(session.getStartedAt(), now).toSeconds());
        }

        sessionRepository.save(session);
    }

    @Transactional
    public TeamJournalEntry saveJournalEntry(String teamId, int roomId, String authorName, String entryText, String clueKey) {
        String resolvedTeam = resolveTeamId(teamId);
        String cleanAuthor = (authorName != null && !authorName.isBlank()) ? authorName.trim() : "Παίκτης";
        String cleanText = entryText != null ? entryText.trim() : "";
        return journalRepository.save(new TeamJournalEntry(resolvedTeam, roomId, cleanAuthor, cleanText, clueKey));
    }

    private MissionHistoryEntryDto toHistoryDto(MissionSession session) {
        RoomMeta meta = ROOM_METADATA.getOrDefault(session.getRoomId(), new RoomMeta("Δωμάτιο " + session.getRoomId(), "/museum.html", 3));
        long journalCount = journalRepository.countByTeamIdAndSessionId(session.getTeamId(), session.getSessionId());
        String urlWithSession = meta.url() + "?sessionId=" + session.getSessionId();
        return new MissionHistoryEntryDto(
                session.getSessionId(),
                session.getTeamId(),
                session.getRoomId(),
                meta.title(),
                urlWithSession,
                session.getStatus(),
                session.getCompletedSteps(),
                session.getTotalSteps(),
                journalCount,
                session.getStartedAt(),
                session.getLastActivityAt(),
                session.getCompletedAt(),
                session.getDurationSeconds(),
                session.getLastNotePreview()
        );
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