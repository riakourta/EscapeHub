package gr.ihu.escapehub.mission.controller;

import gr.ihu.escapehub.mission.dto.MissionDto;
import gr.ihu.escapehub.mission.service.MissionService;
import gr.ihu.escapehub.movement.handler.MovementHandler;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
    public ResponseEntity<?> completeMission(@PathVariable String missionId) {
        return missionService.completeMission(missionId)
                .map(updated -> {
                    int roomId = updated.getRoomId() != null ? updated.getRoomId() : 1;
                    List<MissionDto> all = missionService.getMissionsByRoom(roomId);
                    movementHandler.broadcastMissionUpdated(updated, all);
                    return ResponseEntity.ok(Map.of("mission", updated, "missions", all));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}