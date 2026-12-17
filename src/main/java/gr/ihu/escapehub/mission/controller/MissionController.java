package gr.ihu.escapehub.mission.controller;

import gr.ihu.escapehub.inventory.service.InventoryService;
import gr.ihu.escapehub.mission.dto.MissionDto;
import gr.ihu.escapehub.mission.service.MissionService;
import gr.ihu.escapehub.movement.handler.MovementHandler;
import org.springframework.context.event.EventListener;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/missions")
public class MissionController {

    private final MissionService missionService;
    private final MovementHandler movementHandler;

    public MissionController(MissionService missionService, MovementHandler movementHandler) {
        this.missionService = missionService;
        this.movementHandler = movementHandler;
    }

    @GetMapping
    public ResponseEntity<List<MissionDto>> getMissions(
            @RequestParam(defaultValue = "1") int roomId) {
        return ResponseEntity.ok(missionService.getMissionsByRoom(roomId));
    }

    @PostMapping("/{missionId}/complete")
    public ResponseEntity<?> completeMission(
            @PathVariable String missionId,
            @RequestParam(required = false) Integer roomId
    ) {
        var result = roomId == null
                ? missionService.completeMission(missionId)
                : missionService.completeMission(missionId, roomId);

        return result
                .map(updated -> {
                    int updatedRoomId = updated.getRoomId() != null
                            ? updated.getRoomId()
                            : 1;
                    List<MissionDto> all =
                            missionService.getMissionsByRoom(updatedRoomId);
                    movementHandler.broadcastMissionUpdated(updated, all);
                    return ResponseEntity.ok(
                            Map.of("mission", updated, "missions", all)
                    );
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/room3/reset")
    public ResponseEntity<List<MissionDto>> resetRoom3Missions() {
        List<MissionDto> missions = missionService.resetRoom3Missions();
        if (!missions.isEmpty()) {
            movementHandler.broadcastMissionUpdated(missions.get(0), missions);
        }
        return ResponseEntity.ok(missions);
    }

    @EventListener
    public void onJournalUpdated(InventoryService.JournalUpdatedEvent event) {
        List<MissionDto> newlyCompleted = missionService.evaluateMissionsAfterJournalUpdate();
        Map<Integer, List<MissionDto>> snapshotByRoom = new HashMap<>();
        for (MissionDto updated : newlyCompleted) {
            int roomId = updated.getRoomId() != null ? updated.getRoomId() : 1;
            List<MissionDto> all = snapshotByRoom.computeIfAbsent(roomId, missionService::getMissionsByRoom);
            movementHandler.broadcastMissionUpdated(updated, all);
        }
    }
}