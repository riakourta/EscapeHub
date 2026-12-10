package gr.ihu.escapehub.qr.service;

import gr.ihu.escapehub.qr.dto.QrScanDto.ScanResponse;
import gr.ihu.escapehub.qr.dto.QrScanDto.StatusResponse;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class DenonQrService {

    public static final int TOTAL_REQUIRED = 3;

    private static final class ExhibitQrMetadata {
        final String canonicalId;
        final String title;
        final boolean isDecoy;
        final Integer revealedYear;
        final String message;

        ExhibitQrMetadata(String canonicalId, String title, boolean isDecoy, Integer revealedYear, String message) {
            this.canonicalId = canonicalId;
            this.title = title;
            this.isDecoy = isDecoy;
            this.revealedYear = revealedYear;
            this.message = message;
        }
    }

    private static final Map<String, ExhibitQrMetadata> EXHIBITS_BY_CANONICAL_ID;
    private static final Map<String, String> ALIAS_TO_CANONICAL_ID;
    private static final List<String> CANONICAL_ORDER = List.of(
            "mona_lisa",
            "coronation_napoleon",
            "winged_victory"
    );

    static {
        Map<String, ExhibitQrMetadata> exhibits = new LinkedHashMap<>();
        exhibits.put("mona_lisa", new ExhibitQrMetadata(
                "mona_lisa",
                "Μόνα Λίζα (La Joconde)",
                false,
                1911,
                "Αρχείο Ασφαλείας Λούβρου: Η Μόνα Λίζα εκλάπη από την αίθουσα το έτος 1911."
        ));
        exhibits.put("coronation_napoleon", new ExhibitQrMetadata(
                "coronation_napoleon",
                "Η Στέψη του Ναπολέοντα (Le Sacre de Napoléon)",
                false,
                1804,
                "Αυτοκρατορικό Αρχείο: Το ξίφος Joyeuse υψώθηκε στη στέψη του Ναπολέοντα το έτος 1804."
        ));
        exhibits.put("winged_victory", new ExhibitQrMetadata(
                "winged_victory",
                "Νίκη της Σαμοθράκης (Winged Victory)",
                false,
                1863,
                "Κωδικός Σίγασης Συναγερμού: Το άγαλμα ήρθε στο φως στη Σαμοθράκη το έτος 1863."
        ));
        exhibits.put("wedding_cana", new ExhibitQrMetadata(
                "wedding_cana",
                "Ο Γάμος εν Κανά",
                true,
                null,
                "⚠️ ΠΑΓΙΔΑ ΑΝΤΙΠΕΡΙΣΠΑΣΜΟΥ: Απέναντι από τη Μόνα Λίζα δεν κρύβεται κανένας κωδικός ασφαλείας!"
        ));
        exhibits.put("raft_medusa", new ExhibitQrMetadata(
                "raft_medusa",
                "Η Σχεδία της Μέδουσας",
                true,
                null,
                "⚠️ ΠΑΓΙΔΑ ΑΝΤΙΠΕΡΙΣΠΑΣΜΟΥ: Μόνο ναυάγιο και ψεύτικα ίχνη — συνεχίστε την αναζήτηση στα υπόλοιπα έργα."
        ));
        EXHIBITS_BY_CANONICAL_ID = Collections.unmodifiableMap(exhibits);

        Map<String, String> aliases = new LinkedHashMap<>();
        // 1. Μόνα Λίζα
        registerAliases(aliases, "mona_lisa",
                "mona_lisa", "mona-lisa", "monalisa", "denon-mona-lisa", "denon_mona_lisa",
                "la joconde", "joconde", "μονα λιζα", "η μονα λιζα");
        // 2. Η Στέψη του Ναπολέοντα
        registerAliases(aliases, "coronation_napoleon",
                "coronation_napoleon", "coronation-napoleon", "denon-coronation", "denon_coronation",
                "denon-napoleon", "denon_napoleon", "napoleon", "sacre de napoleon", "le sacre de napoleon",
                "η στεψη του ναπολεοντα", "στεψη του ναπολεοντα");
        // 3. Νίκη της Σαμοθράκης
        registerAliases(aliases, "winged_victory",
                "winged_victory", "winged-victory", "denon-victory", "denon_victory",
                "denon-winged-victory", "denon_winged_victory", "nike of samothrace",
                "νικη της σαμοθρακης", "η νικη της σαμοθρακης");
        // 4. Ο Γάμος εν Κανά (Decoy #1)
        registerAliases(aliases, "wedding_cana",
                "wedding_cana", "wedding-cana", "denon-wedding", "denon_wedding",
                "denon-cana", "denon_cana", "wedding at cana",
                "ο γαμος εν κανα", "γαμος εν κανα");
        // 5. Η Σχεδία της Μέδουσας (Decoy #2)
        registerAliases(aliases, "raft_medusa",
                "raft_medusa", "raft-medusa", "denon-medusa", "denon_medusa",
                "denon-raft", "denon_raft", "raft of the medusa",
                "η σχεδια της μεδουσας", "σχεδια της μεδουσας");
        ALIAS_TO_CANONICAL_ID = Collections.unmodifiableMap(aliases);
    }

    private static void registerAliases(Map<String, String> map, String canonicalId, String... rawAliases) {
        for (String alias : rawAliases) {
            map.put(normalizeKey(alias), canonicalId);
        }
    }

    private final Set<String> scannedValidIds = ConcurrentHashMap.newKeySet();

    public StatusResponse getStatus() {
        List<String> orderedScanned = getOrderedScannedIds();
        int count = orderedScanned.size();
        return new StatusResponse(
                orderedScanned,
                count,
                TOTAL_REQUIRED,
                count >= TOTAL_REQUIRED
        );
    }

    public ScanResponse scan(String rawExhibitId) {
        ExhibitQrMetadata metadata = resolveExhibit(rawExhibitId);
        if (metadata == null) {
            throw new IllegalArgumentException("Άγνωστο έκθεμα Πτέρυγας Denon: " + rawExhibitId);
        }

        if (!metadata.isDecoy) {
            scannedValidIds.add(metadata.canonicalId);
        }

        List<String> orderedScanned = getOrderedScannedIds();
        int count = orderedScanned.size();
        boolean allFound = count >= TOTAL_REQUIRED;

        return new ScanResponse(
                metadata.canonicalId,
                metadata.title,
                !metadata.isDecoy,
                metadata.isDecoy,
                metadata.revealedYear,
                metadata.message,
                orderedScanned,
                count,
                TOTAL_REQUIRED,
                allFound
        );
    }

    public void reset() {
        scannedValidIds.clear();
    }

    private List<String> getOrderedScannedIds() {
        List<String> result = new ArrayList<>();
        for (String id : CANONICAL_ORDER) {
            if (scannedValidIds.contains(id)) {
                result.add(id);
            }
        }
        return Collections.unmodifiableList(result);
    }

    private ExhibitQrMetadata resolveExhibit(String rawExhibitId) {
        if (rawExhibitId == null || rawExhibitId.isBlank()) {
            return null;
        }
        String normalized = normalizeKey(rawExhibitId);
        String canonicalId = ALIAS_TO_CANONICAL_ID.get(normalized);
        if (canonicalId == null) {
            String withoutPrefix = normalized.replaceFirst("^denon[-_\\s]+", "");
            canonicalId = ALIAS_TO_CANONICAL_ID.get(withoutPrefix);
        }
        if (canonicalId == null) {
            for (Map.Entry<String, String> entry : ALIAS_TO_CANONICAL_ID.entrySet()) {
                if (normalized.contains(entry.getKey()) && entry.getKey().length() >= 6) {
                    canonicalId = entry.getValue();
                    break;
                }
            }
        }
        return canonicalId != null ? EXHIBITS_BY_CANONICAL_ID.get(canonicalId) : null;
    }

    private static String normalizeKey(String value) {
        String decomposed = Normalizer.normalize(value.trim(), Normalizer.Form.NFD);
        String withoutAccents = decomposed.replaceAll("\\p{M}+", "");
        return withoutAccents
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9α-ω]+", " ")
                .trim();
    }
}