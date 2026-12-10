package gr.ihu.escapehub.qr.controller;

import gr.ihu.escapehub.qr.dto.QrScanDto.ScanRequest;
import gr.ihu.escapehub.qr.dto.QrScanDto.ScanResponse;
import gr.ihu.escapehub.qr.dto.QrScanDto.StatusResponse;
import gr.ihu.escapehub.qr.service.DenonQrService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/qr/denon")
public class DenonQrController {

    private final DenonQrService denonQrService;

    public DenonQrController(DenonQrService denonQrService) {
        this.denonQrService = denonQrService;
    }

    @GetMapping("/status")
    public ResponseEntity<StatusResponse> getStatus() {
        return ResponseEntity.ok(denonQrService.getStatus());
    }

    @PostMapping("/scan")
    public ResponseEntity<?> scanExhibit(@RequestBody(required = false) ScanRequest request) {
        if (request == null || request.getExhibitId() == null || request.getExhibitId().isBlank()) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Το πεδίο exhibitId είναι υποχρεωτικό."));
        }
        try {
            ScanResponse response = denonQrService.scan(request.getExhibitId());
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/reset")
    public ResponseEntity<StatusResponse> reset() {
        denonQrService.reset();
        return ResponseEntity.ok(denonQrService.getStatus());
    }
}