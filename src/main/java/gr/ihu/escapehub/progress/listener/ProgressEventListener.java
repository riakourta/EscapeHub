package gr.ihu.escapehub.progress.listener;

import gr.ihu.escapehub.progress.service.ProgressService;
import gr.ihu.escapehub.puzzle.event.DoorUnlockedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ProgressEventListener {

    private static final Pattern DIGIT_PATTERN = Pattern.compile("(\\d+)");

    private final ProgressService progressService;

    public ProgressEventListener(ProgressService progressService) {
        this.progressService = progressService;
    }

    @EventListener
    public void onDoorUnlocked(DoorUnlockedEvent event) {
        Integer roomId = parseRoomId(event.roomId());
        if (roomId != null) {
            progressService.markRoomCompleted(ProgressService.DEFAULT_TEAM_ID, roomId);
        }
    }

    private Integer parseRoomId(String rawRoomId) {
        if (rawRoomId == null || rawRoomId.isBlank()) {
            return null;
        }
        String trimmed = rawRoomId.trim();
        try {
            return Integer.parseInt(trimmed);
        } catch (NumberFormatException ignored) {
            Matcher matcher = DIGIT_PATTERN.matcher(trimmed);
            if (matcher.find()) {
                return Integer.parseInt(matcher.group(1));
            }
            return null;
        }
    }
}