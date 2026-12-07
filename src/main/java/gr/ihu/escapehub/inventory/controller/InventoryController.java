package gr.ihu.escapehub.inventory.controller;

import gr.ihu.escapehub.auth.entity.User;
import gr.ihu.escapehub.auth.service.AuthService;
import gr.ihu.escapehub.inventory.dto.InventoryItemDto;
import gr.ihu.escapehub.inventory.service.InventoryService;
import gr.ihu.escapehub.journal.dto.JournalEntry;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class InventoryController {

    private final InventoryService inventoryService;
    private final AuthService authService;
    private final gr.ihu.escapehub.profile.repository.ProfileRepository profileRepository;

    @org.springframework.beans.factory.annotation.Autowired
    public InventoryController(
            InventoryService inventoryService,
            AuthService authService,
            gr.ihu.escapehub.profile.repository.ProfileRepository profileRepository) {
        this.inventoryService = inventoryService;
        this.authService = authService;
        this.profileRepository = profileRepository;
    }

    public InventoryController(InventoryService inventoryService, AuthService authService) {
        this(inventoryService, authService, null);
    }


    private Long resolveUserId(User principalUser, String authHeader) {
        if (principalUser != null) {
            return principalUser.getId();
        }
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            try {
                String token = authHeader.substring(7);
                return authService.extractUserIdFromToken(token);
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    private String resolveNickname(User principalUser, Long userId, String requestedNickname) {
        if (profileRepository != null && userId != null) {
            String profileNick = profileRepository.findAll().stream()
                    .filter(p -> p.getUser() != null && userId.equals(p.getUser().getId()))
                    .map(gr.ihu.escapehub.profile.entity.Profile::getNickname)
                    .filter(n -> n != null && !n.isBlank())
                    .findFirst()
                    .orElse(null);
            if (profileNick != null) {
                return profileNick.trim();
            }
        }
        if (principalUser != null && principalUser.getUsername() != null && !principalUser.getUsername().isBlank()) {
            return principalUser.getUsername().trim();
        }
        if (requestedNickname != null && !requestedNickname.isBlank()) {
            return requestedNickname.trim();
        }
        return "Παίκτης";
    }

    private String resolvePlayerColor(Long userId, String requestedColor) {
        if (profileRepository != null && userId != null) {
            String profileColor = profileRepository.findAll().stream()
                    .filter(p -> p.getUser() != null && userId.equals(p.getUser().getId()))
                    .map(gr.ihu.escapehub.profile.entity.Profile::getAvatarColor)
                    .filter(c -> c != null && !c.isBlank())
                    .findFirst()
                    .orElse(null);
            if (profileColor != null) {
                return profileColor.trim();
            }
        }
        if (requestedColor != null && !requestedColor.isBlank()) {
            return requestedColor.trim();
        }
        return "#38bdf8";
    }

    @GetMapping("/inventory")
    public ResponseEntity<List<InventoryItemDto>> getInventory(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        Long userId = resolveUserId(user, authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(inventoryService.getInventory(userId));
    }

    @PostMapping("/inventory/add")
    public ResponseEntity<?> addToInventory(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody InventoryItemDto item) {
        Long userId = resolveUserId(user, authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            return ResponseEntity.ok(inventoryService.addItem(userId, item));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/inventory/notes")
    public ResponseEntity<?> addHandwrittenNote(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody gr.ihu.escapehub.inventory.dto.HandwrittenNoteRequestDto request) {
        Long userId = resolveUserId(user, authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            String text = request != null ? request.text() : null;
            String reqNick = request != null ? request.nickname() : null;
            String authorNickname = resolveNickname(user, userId, reqNick);
            List<InventoryItemDto> updated = inventoryService.addHandwrittenNote(userId, text, authorNickname);
            return ResponseEntity.ok(updated);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/inventory/share/{itemId}")
    public ResponseEntity<?> shareToJournal(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestHeader(value = "X-Player-Color", required = false) String colorHeader,
            @PathVariable String itemId) {
        Long userId = resolveUserId(user, authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            String authorNickname = resolveNickname(user, userId, null);
            String authorColor = resolvePlayerColor(userId, colorHeader);
            InventoryService.ShareResult result = inventoryService.shareItem(userId, itemId, authorNickname, authorColor);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/journal/add")
    public ResponseEntity<?> addDirectlyToJournal(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody InventoryItemDto item) {
        Long userId = resolveUserId(user, authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            List<JournalEntry> entries = inventoryService.addDirectlyToJournal(item);
            return ResponseEntity.ok(Map.of("entries", entries));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/journal")
    public ResponseEntity<List<JournalEntry>> getJournalEntries(
            @AuthenticationPrincipal User user,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        Long userId = resolveUserId(user, authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(inventoryService.getJournalEntries());
    }
}