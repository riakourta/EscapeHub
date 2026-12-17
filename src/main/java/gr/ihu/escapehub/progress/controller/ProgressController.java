package gr.ihu.escapehub.progress.controller;

import gr.ihu.escapehub.progress.dto.ProgressSummaryResponseDto;
import gr.ihu.escapehub.progress.dto.RoomProgressDetailDto;
import gr.ihu.escapehub.progress.service.ProgressService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/progress")
public class ProgressController {

    private final ProgressService progressService;

    public ProgressController(ProgressService progressService) {
        this.progressService = progressService;
    }

    @GetMapping
    public ResponseEntity<ProgressSummaryResponseDto> getSummary(
            @RequestParam(defaultValue = ProgressService.DEFAULT_TEAM_ID) String teamId
    ) {
        return ResponseEntity.ok(progressService.getProgressSummary(teamId));
    }

    @GetMapping("/{roomId}")
    public ResponseEntity<RoomProgressDetailDto> getRoomDetail(
            @PathVariable int roomId,
            @RequestParam(defaultValue = ProgressService.DEFAULT_TEAM_ID) String teamId
    ) {
        return ResponseEntity.ok(progressService.getRoomProgress(teamId, roomId));
    }

    @PostMapping("/{roomId}/start")
    public ResponseEntity<RoomProgressDetailDto> startRoom(
            @PathVariable int roomId,
            @RequestParam(defaultValue = ProgressService.DEFAULT_TEAM_ID) String teamId
    ) {
        return ResponseEntity.ok(progressService.startRoom(teamId, roomId));
    }
}