package gr.ihu.escapehub.exhibit;

import gr.ihu.escapehub.exhibit.dto.ExhibitInfoDto;
import gr.ihu.escapehub.exhibit.service.ExhibitService;
import gr.ihu.escapehub.movement.dto.PlayerState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ExhibitServiceTest {

    private final ExhibitService service = new ExhibitService();

    @Test
    void nearbyPlayerCanCollectExhibit() {
        var collected = service.collect(
                "exhibit-1", player("1", 150, 150)
        );

        assertTrue(collected.collected());
        assertEquals("1", collected.collectedBy());

        var stored = service.getExhibits().stream()
                .filter(exhibit -> exhibit.id().equals("exhibit-1"))
                .findFirst()
                .orElseThrow();

        assertEquals(collected, stored);
    }

    @Test
    void distantPlayerCannotCollectExhibit() {
        assertThrows(
                IllegalStateException.class,
                () -> service.collect(
                        "exhibit-1", player("1", 100, 500)
                )
        );

        assertTrue(service.getExhibits().stream()
                .noneMatch(exhibit -> exhibit.collected()));
    }

    @Test
    void exhibitCannotBeCollectedTwice() {
        service.collect("exhibit-1", player("1", 150, 150));

        assertThrows(
                IllegalStateException.class,
                () -> service.collect(
                        "exhibit-1", player("2", 150, 150)
                )
        );

        var stored = service.getExhibits().stream()
                .filter(exhibit -> exhibit.id().equals("exhibit-1"))
                .findFirst()
                .orElseThrow();

        assertEquals("1", stored.collectedBy());
    }

    @Test
    void unknownExhibitIsRejected() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.collect(
                        "unknown", player("1", 150, 150)
                )
        );
    }

    @Test
    void loadsAllExhibitDetailsDynamicallyFromJson() {
        List<ExhibitInfoDto> details = service.getAllExhibitDetails();

        assertEquals(5, details.size());
        assertEquals(5, service.getExhibits().size());

        Optional<ExhibitInfoDto> crown = service.getExhibitDetailsById("exhibit-2");
        assertTrue(crown.isPresent());
        assertEquals("Στέμμα του Λουδοβίκου ΙΕ'", crown.get().name());
        assertFalse(crown.get().clues().isEmpty());
    }

    @Test
    void returnsEmptyDetailsForUnknownOrNullId() {
        assertTrue(service.getExhibitDetailsById("unknown").isEmpty());
        assertTrue(service.getExhibitDetailsById(null).isEmpty());
    }

    @Test
    void loadsRoom2ExhibitsWithCuratorNotes() {
        List<ExhibitInfoDto> room2 = service.getAllExhibitDetails(2);

        assertEquals(5, room2.size());
        assertTrue(room2.stream().allMatch(e -> e.curatorNote() != null && !e.curatorNote().isBlank()));

        Optional<ExhibitInfoDto> scribe = service.getExhibitDetailsById("sully-scribe");
        assertTrue(scribe.isPresent());
        assertTrue(scribe.get().curatorNote().contains("Saqqarah"));
    }

    @Test
    void loadsRoom3DenonExhibitsWithQrMetadata() {
        List<ExhibitInfoDto> room3 = service.getAllExhibitDetails(3);

        assertEquals(5, room3.size());
        assertEquals(5, service.getExhibits(3).size());
        assertEquals(
                List.of("mona_lisa", "coronation_napoleon", "winged_victory", "wedding_cana", "raft_medusa"),
                room3.stream().map(ExhibitInfoDto::id).toList()
        );
        assertTrue(room3.stream().allMatch(ExhibitInfoDto::hasQrCode));
        assertTrue(room3.stream().allMatch(e -> e.qrPayload() != null && !e.qrPayload().isBlank()));

        Optional<ExhibitInfoDto> monaLisa = service.getExhibitDetailsById("mona_lisa");
        assertTrue(monaLisa.isPresent());
        assertTrue(monaLisa.get().qrPayload().contains("1911"));

        Optional<ExhibitInfoDto> victory = service.getExhibitDetailsById(3, "winged_victory");
        assertTrue(victory.isPresent());
        assertTrue(victory.get().qrPayload().contains("1863"));
    }

    @Test
    void room3DoesNotAffectRoom1OrRoom2Exhibits() {
        assertEquals(5, service.getAllExhibitDetails(1).size());
        assertEquals(5, service.getAllExhibitDetails(2).size());
        assertTrue(service.getExhibitDetailsById(1, "mona_lisa").isEmpty());
        assertTrue(service.getExhibitDetailsById(2, "mona_lisa").isEmpty());
    }

    private PlayerState player(String id, double x, double y) {
        return new PlayerState(
                id, "Player " + id, "blue", x, y, "up"
        );
    }
}