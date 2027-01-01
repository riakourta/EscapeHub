package gr.ihu.escapehub.progress.controller;

import gr.ihu.escapehub.progress.dto.CreateSessionRequestDto;
import gr.ihu.escapehub.progress.dto.MissionHistoryEntryDto;
import gr.ihu.escapehub.progress.dto.MissionHistoryResponseDto;
import gr.ihu.escapehub.progress.dto.ProgressSummaryResponseDto;
import gr.ihu.escapehub.progress.dto.RoomProgressDetailDto;
import gr.ihu.escapehub.progress.service.ProgressService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/progress")
public class ProgressController {

    private final ProgressService progressService;

    public ProgressController(ProgressService progressService) {
        this.progressService = progressService;
    }

    @GetMapping
    public ResponseEntity<ProgressSummaryResponseDto> getSummary(
            @RequestParam(required = false) String teamId,
            Principal principal
    ) {
        return ResponseEntity.ok(progressService.getProgressSummary(resolveTeam(teamId, principal)));
    }

    @GetMapping("/history")
    public ResponseEntity<MissionHistoryResponseDto> getHistory(
            @RequestParam(required = false) Integer roomId,
            @RequestParam(required = false) String teamId,
            Principal principal
    ) {
        return ResponseEntity.ok(progressService.getHistory(resolveTeam(teamId, principal), roomId));
    }

    @PostMapping("/sessions")
    public ResponseEntity<MissionHistoryEntryDto> createSession(
            @RequestBody(required = false) CreateSessionRequestDto request,
            @RequestParam(required = false) String teamId,
            Principal principal
    ) {
        int roomId = (request != null && request.roomId() != null) ? request.roomId() : 1;
        return ResponseEntity.ok(progressService.createSession(resolveTeam(teamId, principal), roomId));
    }

    @PostMapping("/sessions/{sessionId}/resume")
    public ResponseEntity<MissionHistoryEntryDto> resumeSession(
            @PathVariable String sessionId,
            @RequestParam(required = false) String teamId,
            Principal principal
    ) {
        return ResponseEntity.ok(progressService.resumeSession(resolveTeam(teamId, principal), sessionId));
    }

    @GetMapping("/{roomId}")
    public ResponseEntity<RoomProgressDetailDto> getRoomDetail(
            @PathVariable int roomId,
            @RequestParam(required = false) String teamId,
            Principal principal
    ) {
        return ResponseEntity.ok(progressService.getRoomProgress(resolveTeam(teamId, principal), roomId));
    }

    @PostMapping("/{roomId}/start")
    public ResponseEntity<RoomProgressDetailDto> startRoom(
            @PathVariable int roomId,
            @RequestParam(required = false) String teamId,
            Principal principal
    ) {
        return ResponseEntity.ok(progressService.startRoom(resolveTeam(teamId, principal), roomId));
    }

    private String resolveTeam(String queryTeamId, Principal principal) {
        if (principal != null && principal.getName() != null && !principal.getName().isBlank()) {
            return principal.getName().trim();
        }
        if (queryTeamId != null && !queryTeamId.isBlank()) {
            return queryTeamId.trim();
        }
        return ProgressService.DEFAULT_TEAM_ID;
    }
}