package gr.ihu.escapehub.progress.listener;

import gr.ihu.escapehub.progress.service.ProgressService;
import gr.ihu.escapehub.puzzle.event.DoorUnlockedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ProgressEventListener {

    private final ProgressService progressService;

    public ProgressEventListener(ProgressService progressService) {
        this.progressService = progressService;
    }

    @EventListener
    public void onDoorUnlocked(DoorUnlockedEvent event) {
        try {
            int roomId = Integer.parseInt(event.roomId());
            progressService.markRoomCompleted(ProgressService.DEFAULT_TEAM_ID, roomId);
        } catch (NumberFormatException ignored) {
            // Αν δεν είναι αριθμητικό roomId, αγνοείται με ασφάλεια
        }
    }
}