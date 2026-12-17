package gr.ihu.escapehub.mission.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.journal.dto.JournalEntry;
import gr.ihu.escapehub.journal.service.JournalService;
import gr.ihu.escapehub.mission.dto.MissionDto;
import gr.ihu.escapehub.progress.service.ProgressService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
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
    private static final String ROOM3_MISSIONS_PATH = "missions/room3_missions.json";
    private static final Pattern DENON_CODE_A = Pattern.compile("(?<!\\d)1863(?!\\d)");
    private static final Pattern DENON_CODE_B = Pattern.compile("(?<!\\d)3715(?!\\d)");
    private static final Pattern AUTHOR_IN_MESSAGE = Pattern.compile("\\(από\\s+([^)]+)\\)");

    private final ObjectMapper objectMapper;
    private final JournalService journalService;
    private final Map<Integer, Map<String, MissionDto>> missionsByRoom = new ConcurrentHashMap<>();
    private final Object room3Lock = new Object();
    private long room3JournalBaseline = 0;

    @Autowired(required = false)
    private ProgressService progressService;

    public MissionService(ObjectMapper objectMapper) {
        this(objectMapper, null);
    }

    @Autowired
    public MissionService(ObjectMapper objectMapper, JournalService journalService) {
        this.objectMapper = objectMapper;
        this.journalService = journalService;
        loadRoomMissions(1, ROOM1_MISSIONS_PATH);
        loadRoomMissions(2, ROOM2_MISSIONS_PATH);
        loadRoomMissions(3, ROOM3_MISSIONS_PATH);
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

        syncCompletedFromDatabase(roomId, roomMap);

        if (roomId == 3) {
            synchronized (room3Lock) {
                evaluateRoom3Missions(roomMap);
                return roomMap.values().stream()
                        .sorted(Comparator.comparingInt(MissionDto::getOrder))
                        .map(MissionDto::copy)
                        .toList();
            }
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

    private void syncCompletedFromDatabase(int roomId, Map<String, MissionDto> roomMap) {
        if (progressService == null) {
            return;
        }
        Set<String> completedIds = progressService.getCompletedMissionIds(ProgressService.DEFAULT_TEAM_ID, roomId);
        if (completedIds == null || completedIds.isEmpty()) {
            return;
        }
        for (String missionId : completedIds) {
            MissionDto mission = roomMap.get(missionId);
            if (mission != null) {
                synchronized (mission) {
                    if (!mission.isCompleted()) {
                        mission.setCompleted(true);
                    }
                }
            }
        }
    }

    private void persistMissionCompletion(int roomId, MissionDto mission) {
        if (progressService == null || mission == null) {
            return;
        }
        int resolvedRoomId = (mission.getRoomId() != null && mission.getRoomId() > 0)
                ? mission.getRoomId()
                : roomId;
        progressService.recordMissionCompleted(ProgressService.DEFAULT_TEAM_ID, resolvedRoomId, mission.getId());
    }

    /**
     * Επαναξιολογεί τις αποστολές όλων των δωματίων μετά από ενημέρωση του Κοινού Ημερολογίου
     * και επιστρέφει μόνο όσες μόλις μεταπήδησαν σε completed = true.
     */
    public List<MissionDto> evaluateMissionsAfterJournalUpdate() {
        if (journalService == null) {
            return List.of();
        }

        List<MissionDto> newlyCompleted = new ArrayList<>();

        Map<String, MissionDto> room1 = missionsByRoom.get(1);
        if (room1 != null) {
            newlyCompleted.addAll(evaluateRoom1Missions(room1));
        }

        Map<String, MissionDto> room2 = missionsByRoom.get(2);
        if (room2 != null) {
            newlyCompleted.addAll(evaluateRoom2Missions(room2));
        }

        Map<String, MissionDto> room3 = missionsByRoom.get(3);
        if (room3 != null) {
            synchronized (room3Lock) {
                newlyCompleted.addAll(evaluateRoom3Missions(room3));
            }
        }

        return newlyCompleted;
    }

    private List<MissionDto> evaluateRoom1Missions(Map<String, MissionDto> roomMap) {
        List<JournalEntry> entries = journalService.getEntries();
        if (entries == null || entries.isEmpty()) {
            return List.of();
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
        List<MissionDto> newlyCompleted = new ArrayList<>();

        if (has1722) {
            markCompletedSynced(roomMap.get("mission-1-time"), newlyCompleted);
        }
        if (has160) {
            markCompletedSynced(roomMap.get("mission-2-weight"), newlyCompleted);
        }
        if (dualPlayerConfirmed) {
            markCompletedSynced(roomMap.get("mission-3-sync"), newlyCompleted);
        }

        return newlyCompleted;
    }

    private List<MissionDto> evaluateRoom2Missions(Map<String, MissionDto> roomMap) {
        List<JournalEntry> entries = journalService.getEntries();
        if (entries == null || entries.isEmpty()) {
            return List.of();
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
        List<MissionDto> newlyCompleted = new ArrayList<>();

        List<MissionDto> ordered = roomMap.values().stream()
                .sorted(Comparator.comparingInt(MissionDto::getOrder))
                .toList();

        for (MissionDto mission : ordered) {
            String rule = mission.getValidationRule();
            boolean shouldComplete =
                    ("CONTAINS_1850".equals(rule) && has1850)
                            || ("CONTAINS_1820".equals(rule) && has1820)
                            || ("DUAL_PLAYER_1850_1820".equals(rule) && dualPlayerConfirmed);

            if (shouldComplete) {
                markCompletedSynced(mission, newlyCompleted);
            }
        }

        return newlyCompleted;
    }

    private List<MissionDto> evaluateRoom3Missions(Map<String, MissionDto> roomMap) {
        if (journalService == null) {
            return List.of();
        }

        List<JournalEntry> entries = journalService.getEntries();
        if (entries == null || entries.isEmpty()) {
            return List.of();
        }

        Set<String> authors1863 = new HashSet<>();
        Set<String> authors3715 = new HashSet<>();

        for (JournalEntry entry : entries) {
            if (entry == null || entry.sequence() <= room3JournalBaseline) {
                continue;
            }
            if (!"HANDWRITTEN_NOTE".equals(entry.type())
                    && !"CLUE_ADDED".equals(entry.type())) {
                continue;
            }

            String author = extractAuthor(entry);
            if (author == null) {
                continue;
            }

            String text = entry.message() != null ? entry.message() : "";
            if (entry.author() != null) {
                String prefix = entry.author().trim() + ":";
                if (text.startsWith(prefix)) {
                    text = text.substring(prefix.length()).trim();
                }
            }
            text = text.replaceFirst("\\s*\\(από\\s+[^)]+\\)\\s*$", "");

            if (DENON_CODE_A.matcher(text).find()) {
                authors1863.add(author);
            }
            if (DENON_CODE_B.matcher(text).find()) {
                authors3715.add(author);
            }
        }

        List<MissionDto> newlyCompleted = new ArrayList<>();
        if (hasTwoDistinctAuthors(authors1863, authors3715)) {
            markCompletedSynced(roomMap.get("denon-m3-escape"), newlyCompleted);
        }

        return newlyCompleted;
    }

    private void markCompletedSynced(MissionDto mission, List<MissionDto> newlyCompleted) {
        if (mission == null) {
            return;
        }
        synchronized (mission) {
            if (!mission.isCompleted()) {
                mission.setCompleted(true);
                persistMissionCompletion(mission.getRoomId() != null ? mission.getRoomId() : 1, mission);
                newlyCompleted.add(mission.copy());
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

    public Optional<MissionDto> completeMission(String missionId, int roomId) {
        if (missionId == null) {
            return Optional.empty();
        }
        Map<String, MissionDto> roomMap = missionsByRoom.get(roomId);
        if (roomMap == null) {
            return Optional.empty();
        }

        if (roomId == 3) {
            synchronized (room3Lock) {
                // Η τρίτη αποστολή επιβεβαιώνεται μόνο από το ημερολόγιο.
                if (!"denon-m1-lasers".equals(missionId)
                        && !"denon-m2-qr".equals(missionId)) {
                    return Optional.empty();
                }
                MissionDto mission = roomMap.get(missionId);
                if (mission == null) {
                    return Optional.empty();
                }
                synchronized (mission) {
                    mission.setCompleted(true);
                    persistMissionCompletion(roomId, mission);
                    return Optional.of(mission.copy());
                }
            }
        }

        MissionDto mission = roomMap.get(missionId);
        if (mission == null) {
            return Optional.empty();
        }
        synchronized (mission) {
            mission.setCompleted(true);
            persistMissionCompletion(roomId, mission);
            return Optional.of(mission.copy());
        }
    }

    public Optional<MissionDto> completeMission(String missionId) {
        if (missionId == null) return Optional.empty();
        for (Map<String, MissionDto> roomMap : missionsByRoom.values()) {
            MissionDto mission = roomMap.get(missionId);
            if (mission != null) {
                if (Integer.valueOf(3).equals(mission.getRoomId())) {
                    return completeMission(missionId, 3);
                }
                synchronized (mission) {
                    mission.setCompleted(true);
                    persistMissionCompletion(mission.getRoomId() != null ? mission.getRoomId() : 1, mission);
                    return Optional.of(mission.copy());
                }
            }
        }
        return Optional.empty();
    }

    public List<MissionDto> resetRoom3Missions() {
        synchronized (room3Lock) {
            List<JournalEntry> entries = journalService != null
                    ? journalService.getEntries() : List.of();
            if (entries != null) {
                room3JournalBaseline = entries.stream()
                        .filter(entry -> entry != null)
                        .mapToLong(JournalEntry::sequence)
                        .max()
                        .orElse(room3JournalBaseline);
            }

            Map<String, MissionDto> roomMap = missionsByRoom.get(3);
            if (roomMap == null) {
                return List.of();
            }
            roomMap.values().forEach(mission -> {
                synchronized (mission) {
                    mission.setCompleted(false);
                }
            });
            return roomMap.values().stream()
                    .sorted(Comparator.comparingInt(MissionDto::getOrder))
                    .map(MissionDto::copy)
                    .toList();
        }
    }

    public void resetMissions() {
        missionsByRoom.forEach((roomId, roomMap) -> {
            if (roomId == 3) {
                return;
            }
            roomMap.values().forEach(mission -> {
                synchronized (mission) {
                    mission.setCompleted(false);
                }
            });
        });
        resetRoom3Missions();
    }
}