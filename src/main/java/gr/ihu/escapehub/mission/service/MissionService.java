package gr.ihu.escapehub.mission.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.journal.dto.JournalEntry;
import gr.ihu.escapehub.journal.service.JournalService;
import gr.ihu.escapehub.mission.dto.MissionDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MissionService {

    private static final String ROOM1_MISSIONS_PATH = "missions/room1_missions.json";
    private static final String ROOM2_MISSIONS_PATH = "missions/room2_missions.json";
    private static final Pattern AUTHOR_IN_MESSAGE = Pattern.compile("\\(από\\s+([^)]+)\\)");

    private final ObjectMapper objectMapper;
    private final JournalService journalService;
    private final Map<Integer, Map<String, MissionDto>> missionsByRoom = new ConcurrentHashMap<>();

    public MissionService(ObjectMapper objectMapper) {
        this(objectMapper, null);
    }

    @Autowired
    public MissionService(ObjectMapper objectMapper, JournalService journalService) {
        this.objectMapper = objectMapper;
        this.journalService = journalService;
        loadRoomMissions(1, ROOM1_MISSIONS_PATH);
        loadRoomMissions(2, ROOM2_MISSIONS_PATH);
    }

    private record RoomMissionsFile(
            int roomId,
            String protocolTitle,
            String protocolSubtitle,
            List<MissionDto> missions
    ) {}

    private void loadRoomMissions(int defaultRoomId, String path) {
        try (InputStream is = new ClassPathResource(path).getInputStream()) {
            RoomMissionsFile file = objectMapper.readValue(is, RoomMissionsFile.class);
            int roomId = file.roomId() > 0 ? file.roomId() : defaultRoomId;
            Map<String, MissionDto> roomMap = new ConcurrentHashMap<>();
            if (file.missions() != null) {
                for (MissionDto mission : file.missions()) {
                    if (mission.getRoomId() == null) {
                        mission.setRoomId(roomId);
                    }
                    roomMap.put(mission.getId(), mission);
                }
            }
            missionsByRoom.put(roomId, roomMap);
        } catch (IOException e) {
            throw new IllegalStateException("Αποτυχία φόρτωσης αποστολών από " + path, e);
        }
    }

    public List<MissionDto> getAllMissions() {
        return getMissionsByRoom(1);
    }

    public List<MissionDto> getMissionsByRoom(int roomId) {
        Map<String, MissionDto> roomMap = missionsByRoom.get(roomId);
        if (roomMap == null) {
            return List.of();
        }

        if (roomId == 1 && journalService != null) {
            evaluateRoom1Missions(roomMap);
        } else if (roomId == 2 && journalService != null) {
            evaluateRoom2Missions(roomMap);
        }

        return roomMap.values().stream()
                .sorted(Comparator.comparingInt(MissionDto::getOrder))
                .map(MissionDto::copy)
                .toList();
    }
    private void evaluateRoom1Missions(Map<String, MissionDto> roomMap) {
        List<JournalEntry> entries = journalService.getEntries();
        if (entries == null || entries.isEmpty()) {
            return;
        }

        boolean has1722 = false;
        boolean has160 = false;
        Set<String> authors1722 = new HashSet<>();
        Set<String> authors160 = new HashSet<>();

        for (JournalEntry entry : entries) {
            if (entry == null) continue;
            String text = buildEntryText(entry)
                    .replaceFirst("^📝\\s*\\[[^\\]]+\\]:\\s*", "")
                    .toLowerCase();
            String author = extractAuthor(entry);

            if (text.contains("1722")) {
                has1722 = true;
                if (author != null) authors1722.add(author);
            }
            if (text.contains("140.64") || text.contains("140")) {
                has160 = true;
                if (author != null) authors160.add(author);
            }
        }

        boolean dualPlayerConfirmed = hasTwoDistinctAuthors(authors1722, authors160);

        MissionDto m1 = roomMap.get("mission-1-time");
        if (m1 != null && has1722) {
            synchronized (m1) { m1.setCompleted(true); }
        }

        MissionDto m2 = roomMap.get("mission-2-weight");
        if (m2 != null && has160) {
            synchronized (m2) { m2.setCompleted(true); }
        }

        MissionDto m3 = roomMap.get("mission-3-sync");
        if (m3 != null && dualPlayerConfirmed) {
            synchronized (m3) { m3.setCompleted(true); }
        }
    }

    private void evaluateRoom2Missions(Map<String, MissionDto> roomMap) {
        List<JournalEntry> entries = journalService.getEntries();
        if (entries == null || entries.isEmpty()) {
            return;
        }

        boolean has1850 = false;
        boolean has1820 = false;
        Set<String> authors1850 = new HashSet<>();
        Set<String> authors1820 = new HashSet<>();

        for (JournalEntry entry : entries) {
            if (entry == null) continue;
            String text = buildEntryText(entry);
            String author = extractAuthor(entry);

            if (text.contains("1850")) {
                has1850 = true;
                if (author != null) authors1850.add(author);
            }
            if (text.contains("1820")) {
                has1820 = true;
                if (author != null) authors1820.add(author);
            }
        }

        boolean dualPlayerConfirmed = hasTwoDistinctAuthors(authors1850, authors1820);

        for (MissionDto mission : roomMap.values()) {
            String rule = mission.getValidationRule();
            boolean shouldComplete =
                    ("CONTAINS_1850".equals(rule) && has1850)
                            || ("CONTAINS_1820".equals(rule) && has1820)
                            || ("DUAL_PLAYER_1850_1820".equals(rule) && dualPlayerConfirmed);

            if (shouldComplete) {
                synchronized (mission) {
                    mission.setCompleted(true);
                }
            }
        }
    }

    private String buildEntryText(JournalEntry entry) {
        String msg = entry.message() != null ? entry.message() : "";
        String target = entry.targetId() != null ? entry.targetId() : "";
        return msg + " " + target;
    }

    private String extractAuthor(JournalEntry entry) {
        if (entry.author() != null && !entry.author().isBlank()) {
            return entry.author().trim().toLowerCase();
        }
        if (entry.message() != null) {
            Matcher matcher = AUTHOR_IN_MESSAGE.matcher(entry.message());
            if (matcher.find()) {
                String extracted = matcher.group(1).trim();
                if (!extracted.isEmpty()) {
                    return extracted.toLowerCase();
                }
            }
        }
        return null;
    }

    private boolean hasTwoDistinctAuthors(Set<String> authorsA, Set<String> authorsB) {
        for (String a : authorsA) {
            for (String b : authorsB) {
                if (!a.equals(b)) {
                    return true;
                }
            }
        }
        return false;
    }

    public Optional<MissionDto> completeMission(String missionId) {
        if (missionId == null) return Optional.empty();
        for (Map<String, MissionDto> roomMap : missionsByRoom.values()) {
            MissionDto mission = roomMap.get(missionId);
            if (mission != null) {
                synchronized (mission) {
                    mission.setCompleted(true);
                    return Optional.of(mission.copy());
                }
            }
        }
        return Optional.empty();
    }

    public void resetMissions() {
        missionsByRoom.values().forEach(roomMap ->
                roomMap.values().forEach(m -> {
                    synchronized (m) {
                        m.setCompleted(false);
                    }
                })
        );
    }
}