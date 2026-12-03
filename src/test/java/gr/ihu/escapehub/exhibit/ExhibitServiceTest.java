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
    void exhibitRemainsVisibleAfterMultipleInteractions() {
        service.collect("exhibit-1", player("1", 150, 150));
        var second = service.collect("exhibit-1", player("2", 150, 150));

        assertFalse(second.collected());
        assertNull(second.collectedBy());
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
    private PlayerState player(String id, double x, double y) {
        return new PlayerState(
                id, "Player " + id, "blue", x, y, "up"
        );
    }
}