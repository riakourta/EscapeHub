package gr.ihu.escapehub.qr;

import gr.ihu.escapehub.qr.dto.QrScanDto.ScanResponse;
import gr.ihu.escapehub.qr.dto.QrScanDto.StatusResponse;
import gr.ihu.escapehub.qr.service.DenonQrService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DenonQrServiceTest {

    private DenonQrService service;

    @BeforeEach
    void setUp() {
        service = new DenonQrService();
    }

    @Test
    void decoysReturnIsDecoyTrueAndKeepCounterAtZero() {
        ScanResponse canaRes = service.scan("wedding_cana");
        assertFalse(canaRes.isValid());
        assertTrue(canaRes.getIsDecoy());
        assertNull(canaRes.getRevealedYear());
        assertEquals(0, canaRes.getFoundCount());
        assertFalse(canaRes.isAllFound());

        ScanResponse medusaRes = service.scan("Η Σχεδία της Μέδουσας");
        assertFalse(medusaRes.isValid());
        assertTrue(medusaRes.getIsDecoy());
        assertNull(medusaRes.getRevealedYear());
        assertEquals(0, medusaRes.getFoundCount());
        assertFalse(medusaRes.isAllFound());
    }

    @Test
    void sequentialScanningOfThreeValidExhibitsCompletesMission() {
        ScanResponse first = service.scan("mona_lisa");
        assertTrue(first.isValid());
        assertFalse(first.getIsDecoy());
        assertEquals(1911, first.getRevealedYear());
        assertEquals(1, first.getFoundCount());
        assertEquals(3, first.getTotalRequired());
        assertFalse(first.isAllFound());

        ScanResponse second = service.scan("coronation_napoleon");
        assertTrue(second.isValid());
        assertFalse(second.getIsDecoy());
        assertEquals(1804, second.getRevealedYear());
        assertEquals(2, second.getFoundCount());
        assertFalse(second.isAllFound());

        ScanResponse third = service.scan("winged_victory");
        assertTrue(third.isValid());
        assertFalse(third.getIsDecoy());
        assertEquals(1863, third.getRevealedYear());
        assertEquals(3, third.getFoundCount());
        assertTrue(third.isAllFound());
        assertEquals(List.of("mona_lisa", "coronation_napoleon", "winged_victory"), third.getScannedIds());
    }

    @Test
    void duplicateScanDoesNotIncrementCounter() {
        ScanResponse first = service.scan("mona_lisa");
        assertEquals(1, first.getFoundCount());

        ScanResponse duplicate = service.scan("La Joconde");
        assertTrue(duplicate.isValid());
        assertEquals(1911, duplicate.getRevealedYear());
        assertEquals(1, duplicate.getFoundCount());
        assertFalse(duplicate.isAllFound());
    }

    @Test
    void resetClearsAllFoundQrCodes() {
        service.scan("mona_lisa");
        service.scan("coronation_napoleon");
        service.scan("winged_victory");
        assertTrue(service.getStatus().isAllFound());

        service.reset();

        StatusResponse status = service.getStatus();
        assertEquals(0, status.getFoundCount());
        assertFalse(status.isAllFound());
        assertTrue(status.getScannedIds().isEmpty());
    }

    @Test
    void unknownExhibitThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> service.scan("unknown_painting_999"));
        assertThrows(IllegalArgumentException.class, () -> service.scan("  "));
    }
}