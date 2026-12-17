package gr.ihu.escapehub.puzzle.controller;

import gr.ihu.escapehub.puzzle.dto.PuzzleSubmitRequestDto;
import gr.ihu.escapehub.puzzle.dto.PuzzleSubmitResponseDto;
import gr.ihu.escapehub.puzzle.service.PuzzleService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/puzzles")
public class PuzzleController {

    private final PuzzleService puzzleService;

    public PuzzleController(PuzzleService puzzleService) {
        this.puzzleService = puzzleService;
    }

    @GetMapping
    public ResponseEntity<?> getPuzzles(@RequestParam(defaultValue = "1") int roomId) {
        if (roomId == 3) {
            return ResponseEntity.ok(puzzleService.getRoom3State());
        }
        return ResponseEntity.ok(Map.of(
                "roomId", roomId,
                "puzzles", puzzleService.getAllPuzzles(roomId),
                "doorUnlocked", puzzleService.isDoorUnlocked(roomId),
                "nextRoom", puzzleService.getNextRoom(roomId)
        ));
    }

    @PostMapping("/evaluate")
    public ResponseEntity<PuzzleSubmitResponseDto> evaluatePuzzles(@RequestParam(defaultValue = "2") int roomId) {
        return ResponseEntity.ok(puzzleService.evaluateRoom(roomId, null));
    }

    @PostMapping("/{puzzleId}/solve")
    public ResponseEntity<PuzzleSubmitResponseDto> solvePuzzle(
            @PathVariable String puzzleId,
            @RequestParam(defaultValue = "1") int roomId,
            @RequestBody(required = false) PuzzleSubmitRequestDto request
    ) {
        if (roomId == 2) {
            return ResponseEntity.ok(puzzleService.evaluateRoom(2, puzzleId));
        }
        String answer = request != null ? request.answer() : "";
        return ResponseEntity.ok(puzzleService.submitAnswer(puzzleId, answer));
    }

    @PostMapping("/denon/unlock-console")
    public ResponseEntity<?> unlockDenonConsole() {
        return ResponseEntity.ok(puzzleService.unlockDenonConsole());
    }

    @PostMapping("/denon/reset")
    public ResponseEntity<?> resetDenonRoom() {
        puzzleService.resetRoom3();
        return ResponseEntity.ok(puzzleService.getRoom3State());
    }
}
