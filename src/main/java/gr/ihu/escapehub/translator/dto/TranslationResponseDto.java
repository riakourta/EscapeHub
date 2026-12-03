package gr.ihu.escapehub.translator.dto;

public record TranslationResponseDto(
        String originalText,
        String translatedText,
        String sourceLang,
        String targetLang,
        boolean fromCache,
        boolean fallback
) {
}
