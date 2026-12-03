package gr.ihu.escapehub.translator.controller;

import gr.ihu.escapehub.translator.dto.TranslationResponseDto;
import gr.ihu.escapehub.translator.service.TranslationService;
import gr.ihu.escapehub.translator.service.TranslationService.TranslationUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/translate")
public class TranslatorController {

    private final TranslationService translationService;

    public TranslatorController(TranslationService translationService) {
        this.translationService = translationService;
    }

    @GetMapping
    public ResponseEntity<?> translate(
            @RequestParam(name = "text", required = false) String text,
            @RequestParam(name = "from", defaultValue = "fr") String from,
            @RequestParam(name = "to", defaultValue = "el") String to
    ) {
        try {
            TranslationResponseDto result = translationService.translate(text, from, to);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (TranslationUnavailableException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", ex.getMessage()));
        }
    }
}