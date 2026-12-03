package gr.ihu.escapehub.search.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import gr.ihu.escapehub.search.dto.SearchResultDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class ExhibitSearchService {

    private static final Duration API_TIMEOUT = Duration.ofSeconds(3);
    private static final int MIN_QUERY_LENGTH = 2;
    private static final int MAX_ARTICLE_LENGTH = 4000;
    private static final int ARTICLE_CHUNK_LENGTH = 700;

    private static final Pattern DIACRITICS =
            Pattern.compile("\\p{M}+");

    private static final Pattern HTML_TAGS =
            Pattern.compile("<[^>]*>");

    private static final Pattern GREEK_CHARS =
            Pattern.compile(".*[\\u0370-\\u03FF\\u1F00-\\u1FFF].*");

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    private final Map<String, List<SearchResultDto>> cache =
            new ConcurrentHashMap<>();

    private record FallbackEntry(
            List<String> keywords,
            SearchResultDto dto
    ) {
    }

    private static final List<FallbackEntry> FALLBACK_EXHIBITS = List.of(
            new FallbackEntry(
                    List.of(
                            "στεμμα", "λουδοβικ", "crown",
                            "louis", "crown of louis xv", "couronne de louis xv",
                            "couronne"
                    ),
                    new SearchResultDto(
                            "Στέμμα του Λουδοβίκου ΙΕ' (Crown of Louis XV)",
                            """
Το Στέμμα του Λουδοβίκου ΙΕ΄ δημιουργήθηκε για τη στέψη του Γάλλου βασιλιά το 1722. Συνδέεται με τους τεχνίτες Claude Rondé και Augustin Duflos και αποτελεί σημαντικό σωζόμενο αντικείμενο των γαλλικών βασιλικών θησαυρών.

Η στέψη του Λουδοβίκου ΙΕ΄ πραγματοποιήθηκε στις 25 Οκτωβρίου 1722 στον καθεδρικό ναό της Ρενς, στη Γαλλία. Το έτος της στέψης είναι επομένως το 1722.

Στην αρχική διακόσμηση του στέμματος χρησιμοποιήθηκαν πολύτιμοι λίθοι, μεταξύ των οποίων το Διαμάντι Regent. Μετά την τελετή, οι πολύτιμοι λίθοι αντικαταστάθηκαν από απομιμήσεις.
""".strip(),
                            null,
                            "Τοπικό εγκυκλοπαιδικό αρχείο (Fallback)",
                            "Claude Rondé και Augustin Duflos",
                            "1722"
                    )
            ),
            new FallbackEntry(
                    List.of(
                            "διαμαντι", "regent", "ρεζαντ",
                            "diamond", "diamant regent", "le regent", "καρατια"
                    ),
                    new SearchResultDto(
                            "Διαμάντι Regent (Le Régent)",
                            "Ένα από τα πιο καθαρά και διάσημα διαμάντια "
                                    + "στον κόσμο, με βάρος 140.64 καράτια "
                                    + "(περίπου 140 καράτια). Ανακαλύφθηκε "
                                    + "στην Ινδία και στόλιζε το στέμμα του "
                                    + "Λουδοβίκου ΙΕ' πριν εκτεθεί ξεχωριστά "
                                    + "στο Λούβρο.\n\n"
                                    + "Το βάρος του είναι 140.64 καράτια. Το καράτι "
                                    + "είναι μονάδα μάζας πολύτιμων λίθων. Η πληροφορία "
                                    + "του βάρους διαφέρει από τη χρονολογία εύρεσης "
                                    + "ή τοποθέτησής του σε βασιλικό κόσμημα.",
                            null,
                            "Αρχείο Μουσείου Λούβρου (Fallback)",
                            "Βασιλικοί Θησαυροί Γαλλίας",
                            "1698 (140.64 καράτια)"
                    )
            ),
            new FallbackEntry(
                    List.of(
                            "κωδικας", "χαμουραμπι",
                            "hammurabi", "code de hammurabi", "code of hammurabi"
                    ),
                    new SearchResultDto(
                            "Κώδικας του Χαμουραμπί",
                            "Μνημειακή στήλη από μαύρο βασάλτη με "
                                    + "χαραγμένους σε πέτρα τους αρχαίους "
                                    + "νόμους της Βαβυλώνας "
                                    + "(περίπου 1750 π.Χ.). Φυλάσσεται "
                                    + "στην Πτέρυγα Richelieu του Λούβρου.\n\n"
                                    + "Στην κορυφή της στήλης υπάρχει ανάγλυφη σκηνή "
                                    + "με τον Χαμουραμπί και τον θεό Σαμάς. Το κείμενο "
                                    + "είναι χαραγμένο σε σφηνοειδή γραφή και περιλαμβάνει "
                                    + "αποφάσεις δικαιοσύνης για ζητήματα όπως η οικογένεια, "
                                    + "η περιουσία και το εμπόριο.",
                            null,
                            "Αρχείο Μουσείου Λούβρου (Fallback)",
                            "Βαβυλωνιακή Δυναστεία",
                            "περ. 1750 π.Χ."
                    )
            ),
            new FallbackEntry(
                    List.of(
                            "φτερωτ", "ταυρ", "χορσαμπαντ",
                            "lamassu", "winged", "bulls", "taureau aile", "taureaux ailes"
                    ),
                    new SearchResultDto(
                            "Φτερωτοί Ταύροι του Χορσαμπάντ (Lamassu)",
                            "Κολοσσιαία ασσυριακά αγάλματα με σώμα "
                                    + "ταύρου, ανθρώπινο κεφάλι και μεγάλα "
                                    + "φτερά που φρουρούσαν τις πύλες του "
                                    + "παλατιού του Σαργών Β'.\n\n"
                                    + "Οι μορφές αυτές ονομάζονται Lamassu και "
                                    + "συνδυάζουν ανθρώπινα και ζωικά χαρακτηριστικά. "
                                    + "Η μνημειακή παρουσία τους στις εισόδους συνδέεται "
                                    + "με τον προστατευτικό ρόλο τους και τη βασιλική εξουσία.",
                            null,
                            "Αρχείο Μουσείου Λούβρου (Fallback)",
                            "Ασσυριακή Τέχνη",
                            "περ. 713–706 π.Χ."
                    )
            ),
            new FallbackEntry(
                    List.of(
                            "ξιφος", "καρλομαγν",
                            "joyeuse", "charlemagne", "sword", "epee de charlemagne"
                    ),
                    new SearchResultDto(
                            "Ξίφος του Καρλομάγνου (Joyeuse)",
                            "Τελετουργικό βασιλικό ξίφος που "
                                    + "χρησιμοποιήθηκε στις στέψεις των "
                                    + "Γάλλων βασιλέων και εκτίθεται "
                                    + "στο Μουσείο του Λούβρου.\n\n"
                                    + "Είναι γνωστό με το όνομα Joyeuse και συνδέεται "
                                    + "παραδοσιακά με τον Καρλομάγνο. Η ονομασία αυτή "
                                    + "δεν σημαίνει ότι όλα τα μέρη του αντικειμένου "
                                    + "κατασκευάστηκαν στην εποχή του. Αποτελεί "
                                    + "αντικείμενο της γαλλικής τελετουργικής παράδοσης.",
                            null,
                            "Αρχείο Μουσείου Λούβρου (Fallback)",
                            "Βασιλικοί Θησαυροί Γαλλίας",
                            "10ος–13ος αιώνας"
                    )
            ),
            new FallbackEntry(
                    List.of(
                            "καθιστος γραφεας",
                            "καθιστοσ γραφεασ",
                            "γραφεα",
                            "seated scribe",
                            "scribe",
                            "le scribe accroupi",
                            "scribe accroupi",
                            "mariette"
                    ),
                    new SearchResultDto(
                            "Ο Καθιστός Γραφέας (Le Scribe accroupi)",
                            """
Ο Καθιστός Γραφέας, γνωστός στα αγγλικά ως Seated Scribe και στα γαλλικά ως Le Scribe accroupi, είναι αρχαίο αιγυπτιακό άγαλμα από ζωγραφισμένο ασβεστόλιθο. Παριστάνει έναν γραφέα καθισμένο σταυροπόδι, με πάπυρο στα γόνατά του, έτοιμο να γράψει.

Ανακαλύφθηκε στις 19 Νοεμβρίου 1850 στη Σακκάρα της Αιγύπτου από τον αρχαιολόγο Auguste Mariette. Το έτος ανακάλυψης είναι το 1850 και δεν πρέπει να συγχέεται με τη χρονολόγηση κατασκευής του αγάλματος στην αρχαιότητα.

Το έργο ανήκει στο Παλαιό Βασίλειο της Αιγύπτου. Τα ένθετα μάτια και η προσεκτική απόδοση του σώματος αποτελούν χαρακτηριστικά της μορφής του. Φυλάσσεται στο Τμήμα Αιγυπτιακών Αρχαιοτήτων του Λούβρου.
""".strip(),
                            null,
                            "Τοπικό εγκυκλοπαιδικό αρχείο (Fallback)",
                            "Άγνωστος Αιγύπτιος δημιουργός",
                            "Ανακάλυψη: 1850"
                    )
            ),
            new FallbackEntry(
                    List.of(
                            "αφροδιτη",
                            "μηλου",
                            "venus de milo",
                            "venus",
                            "venus de melos",
                            "milo",
                            "milos"
                    ),
                    new SearchResultDto(
                            "Η Αφροδίτη της Μήλου (Vénus de Milo)",
                            """
Η Αφροδίτη της Μήλου, γνωστή ως Venus de Milo ή Vénus de Milo, είναι μαρμάρινο άγαλμα της ελληνιστικής περιόδου. Απεικονίζει γυναικεία θεότητα που συνήθως ταυτίζεται με την Αφροδίτη και είναι γνωστή για την απώλεια των χεριών της.

Ανακαλύφθηκε το 1820 στο ελληνικό νησί της Μήλου. Το έτος ανακάλυψης είναι επομένως το 1820. Η ημερομηνία αυτή αφορά την εύρεση του έργου και όχι την αρχαία κατασκευή του.

Το άγαλμα χρονολογείται περίπου στον 2ο αιώνα π.Χ. και παραχωρήθηκε στο Λούβρο το 1821. Αποτελεί ένα από τα πιο αναγνωρίσιμα έργα της αρχαίας ελληνικής γλυπτικής.
""".strip(),
                            null,
                            "Τοπικό εγκυκλοπαιδικό αρχείο (Fallback)",
                            "Αρχαία ελληνική γλυπτική",
                            "Ανακάλυψη: 1820"
                    )
            ),
            new FallbackEntry(
                    List.of(
                            "σφιγγα",
                            "σφιγξ",
                            "τανιδο",
                            "τανισ",
                            "τανις",
                            "great sphinx of tanis",
                            "sphinx",
                            "sphinx de tanis",
                            "tanis"
                    ),
                    new SearchResultDto(
                            "Η Μεγάλη Σφίγγα της Τάνιδος",
                            """
Η Μεγάλη Σφίγγα της Τάνιδος είναι μνημειακό αιγυπτιακό γλυπτό από ροζ γρανίτη. Συνδυάζει σώμα λιονταριού με κεφάλι βασιλιά που φέρει βασιλικά διακριτικά.

Προέρχεται από την Τάνιδα, στο ανατολικό Δέλτα του Νείλου. Έχει μήκος περίπου 4,80 μέτρα και ύψος περίπου 1,83 μέτρα και αποτελεί ένα από τα μεγάλα μνημεία της αιγυπτιακής συλλογής του Λούβρου.

Οι επιγραφές της συνδέονται με περισσότερους από έναν ηγεμόνες και μαρτυρούν τη μακρά ιστορία επαναχρησιμοποίησης του μνημείου. Η ακριβής αρχική χρονολόγησή του έχει αποτελέσει αντικείμενο επιστημονικής συζήτησης.
""".strip(),
                            null,
                            "Τοπικό εγκυκλοπαιδικό αρχείο (Fallback)",
                            "Αρχαία αιγυπτιακή γλυπτική",
                            "Αρχαία Αίγυπτος"
                    )
            ),
            new FallbackEntry(
                    List.of(
                            "ραμση",
                            "ραμσε",
                            "ramses ii",
                            "ramesses ii",
                            "ramses",
                            "ramesses"
                    ),
                    new SearchResultDto(
                            "Ραμσής Β΄ (Ramesses II)",
                            """
Ο Ραμσής Β΄ ήταν φαραώ της 19ης Δυναστείας της αρχαίας Αιγύπτου, κατά την περίοδο του Νέου Βασιλείου. Είναι γνωστός για τη μακρά βασιλεία του και για τα μεγάλα οικοδομικά και μνημειακά έργα που συνδέονται με το όνομά του.

Αγάλματα και ανάγλυφά του παρουσιάζουν τον βασιλιά με σύμβολα εξουσίας και επιγραφές που περιλαμβάνουν τα ονόματα και τους τίτλους του.

Οι συλλογές του Λούβρου περιλαμβάνουν μνημεία που συνδέονται με τον Ραμσή Β΄, μεταξύ των οποίων κολοσσιαίο καθιστό άγαλμα προερχόμενο από την Τάνιδα.
""".strip(),
                            null,
                            "Τοπικό εγκυκλοπαιδικό αρχείο (Fallback)",
                            "Αρχαία αιγυπτιακή γλυπτική",
                            "19η Δυναστεία"
                    )
            )
    );

    @Autowired
    public ExhibitSearchService(ObjectMapper objectMapper) {
        this(
                objectMapper,
                HttpClient.newBuilder()
                        .connectTimeout(API_TIMEOUT)
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .build()
        );
    }

    public ExhibitSearchService(
            ObjectMapper objectMapper,
            HttpClient httpClient
    ) {
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    public List<SearchResultDto> search(String rawQuery) {
        if (rawQuery == null) {
            return List.of();
        }

        String trimmed = rawQuery.trim();

        if (trimmed.length() < MIN_QUERY_LENGTH) {
            return List.of();
        }

        String cacheKey = normalize(trimmed);
        List<SearchResultDto> cached = cache.get(cacheKey);

        if (cached != null) {
            return cached;
        }

        List<SearchResultDto> external = fetchFromWikipedia(trimmed);
        List<SearchResultDto> results = new ArrayList<>();

        // Εμφανίζουμε την τοπική πληροφορία μόνο όταν δεν καλύπτεται
        // επαρκώς από σχετικό άρθρο. Δεν την αποδίδουμε στη Wikipedia.
        for (FallbackEntry entry : matchingFallbackEntries(cacheKey)) {
            boolean covered = external.stream().anyMatch(result ->
                    matchesEntry(normalize(result.title()), entry)
                            && result.summary().length() >= 300
                            && containsRequiredFacts(result.summary(), entry)
            );
            if (!covered) {
                results.add(entry.dto());
            }
        }
        results.addAll(external);

        List<SearchResultDto> immutableResults = List.copyOf(results);
        cache.put(cacheKey, immutableResults);

        return immutableResults;
    }

    private List<SearchResultDto> fetchFromWikipedia(String query) {
        long deadline = System.nanoTime() + API_TIMEOUT.toNanos();
        boolean greekQuery = GREEK_CHARS.matcher(query).matches();
        List<FallbackEntry> known = matchingFallbackEntries(normalize(query));
        String englishQuery = known.size() == 1
                ? englishTitle(known.get(0)) : query;

        try {
            if (!greekQuery) {
                return fetchLanguageSafely(englishQuery, "en", deadline);
            }

            // Αφήνουμε χρόνο και για αγγλικό αποτέλεσμα αν χρειαστεί.
            long greekDeadline = System.nanoTime() + API_TIMEOUT.toNanos() / 2;
            List<SearchResultDto> primary = fetchLanguageSafely(
                    query, "el", Math.min(greekDeadline, deadline)
            );

            boolean adequate = primary.stream().anyMatch(result ->
                    result.summary().length() >= 300
                            && (known.isEmpty() || known.stream().anyMatch(entry ->
                            matchesEntry(normalize(result.title()), entry)
                                    && containsRequiredFacts(result.summary(), entry)))
            );

            if (adequate || System.nanoTime() >= deadline) {
                return primary;
            }

            List<SearchResultDto> english = fetchLanguageSafely(
                    englishQuery, "en", deadline
            );
            List<SearchResultDto> combined = new ArrayList<>(primary);
            combined.addAll(english);
            return combined;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }

    private List<SearchResultDto> fetchLanguageSafely(
            String query, String language, long deadline
    ) throws InterruptedException {
        try {
            return fetchWikipediaArticles(query, language, deadline);
        } catch (IOException | RuntimeException exception) {
            return List.of();
        }
    }

    private List<SearchResultDto> fetchWikipediaArticles(
            String query,
            String language,
            long deadline
    ) throws IOException, InterruptedException {
        String encodedQuery =
                URLEncoder.encode(query, StandardCharsets.UTF_8);

        String apiUrl =
                "https://" + language + ".wikipedia.org/w/api.php";

        String searchUrl = apiUrl
                + "?action=query"
                + "&format=json"
                + "&formatversion=2"
                + "&generator=search"
                + "&gsrnamespace=0"
                + "&gsrlimit=3"
                + "&gsrsearch=" + encodedQuery;

        JsonNode searchResponse = requestWikipediaJson(
                searchUrl,
                deadline
        );

        JsonNode pages = searchResponse.path("query").path("pages");

        if (!pages.isArray()) {
            return List.of();
        }

        List<JsonNode> candidates = new ArrayList<>();
        pages.forEach(candidates::add);

        candidates.sort(Comparator.comparingInt(
                page -> page.path("index").asInt(Integer.MAX_VALUE)
        ));

        List<SearchResultDto> results = new ArrayList<>();

        for (JsonNode candidate : candidates) {
            if (System.nanoTime() >= deadline) {
                break;
            }

            long pageId = candidate.path("pageid").asLong(-1);

            if (pageId <= 0) {
                continue;
            }

            // Πλήρες κείμενο ενός άρθρου ανά αίτημα.
            // Χωρίς exintro, exsentences ή exchars.
            String articleUrl = apiUrl
                    + "?action=query"
                    + "&format=json"
                    + "&formatversion=2"
                    + "&prop=extracts%7Cpageimages"
                    + "&explaintext=1"
                    + "&exsectionformat=wiki"
                    + "&exlimit=1"
                    + "&piprop=thumbnail"
                    + "&pithumbsize=240"
                    + "&pageids=" + pageId;

            try {
                JsonNode articleResponse = requestWikipediaJson(
                        articleUrl,
                        deadline
                );

                results.addAll(
                        parseWikipediaResponse(articleResponse, language)
                );
            } catch (IOException | RuntimeException exception) {
                // Κρατάμε τα αποτελέσματα που έχουν ήδη ανακτηθεί.
                if (System.nanoTime() >= deadline) {
                    break;
                }
            }
        }

        return results;
    }

    private JsonNode requestWikipediaJson(
            String url,
            long deadline
    ) throws IOException, InterruptedException {
        long remainingNanos = deadline - System.nanoTime();

        if (remainingNanos <= 0) {
            throw new HttpTimeoutException(
                    "Wikipedia search time budget exhausted"
            );
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofNanos(remainingNanos))
                .header("Accept", "application/json")
                .header(
                        "User-Agent",
                        "EscapeHub/1.0 "
                                + "(https://github.com/riakourta/EscapeHub; "
                                + "educational exhibit search)"
                )
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );

        if (
                response.statusCode() != 200
                        || response.body() == null
                        || response.body().isBlank()
        ) {
            return objectMapper.createObjectNode();
        }

        JsonNode root = objectMapper.readTree(response.body());

        if (root == null || root.has("error")) {
            return objectMapper.createObjectNode();
        }

        return root;
    }

    private List<SearchResultDto> parseWikipediaResponse(
            JsonNode root,
            String language
    ) {
        JsonNode pages = root.path("query").path("pages");

        if (!pages.isArray()) {
            return List.of();
        }

        List<SearchResultDto> results = new ArrayList<>();

        String sourceLabel = "el".equals(language)
                ? "Wikipedia (EL)"
                : "Wikipedia (EN)";

        for (JsonNode page : pages) {
            String title = page.path("title").asText("").trim();
            String extract = page.path("extract").asText("");

            if (title.isBlank() || extract.isBlank()) {
                continue;
            }

            String summary = selectArticleText(extract);

            if (summary.isBlank()) {
                continue;
            }

            String rawThumbnail = page.path("thumbnail")
                    .path("source")
                    .asText("")
                    .trim();

            String imageUrl = rawThumbnail.startsWith("//")
                    ? "https:" + rawThumbnail
                    : rawThumbnail.isBlank() ? null : rawThumbnail;

            results.add(new SearchResultDto(
                    title,
                    summary,
                    imageUrl,
                    sourceLabel,
                    null,
                    null
            ));
        }

        return results;
    }

    private List<SearchResultDto> searchFallback(String normalizedQuery) {
        return matchingFallbackEntries(normalizedQuery).stream()
                .map(FallbackEntry::dto)
                .toList();
    }

    private List<FallbackEntry> matchingFallbackEntries(String query) {
        return FALLBACK_EXHIBITS.stream()
                .filter(entry -> matchesEntry(query, entry))
                .toList();
    }

    private boolean matchesEntry(String query, FallbackEntry entry) {
        String normalizedQuery = normalize(query);
        if (normalizedQuery.length() < MIN_QUERY_LENGTH) {
            return false;
        }
        String[] queryTokens = normalizedQuery.split("\\s+");

        for (String alias : entry.keywords()) {
            String keyword = normalize(alias);
            if (keyword.isBlank()) {
                continue;
            }
            if (normalizedQuery.equals(keyword)
                    || (" " + normalizedQuery + " ").contains(" " + keyword + " ")) {
                return true;
            }
            for (String queryToken : queryTokens) {
                if (keyword.length() >= 4 && !keyword.contains(" ")
                        && queryToken.startsWith(keyword)) {
                    return true;
                }
                for (String keywordToken : keyword.split("\\s+")) {
                    if (Math.min(queryToken.length(), keywordToken.length()) >= 5
                            && oneTypoApart(queryToken, keywordToken)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean oneTypoApart(String left, String right) {
        if (left.equals(right)) {
            return true;
        }
        if (Math.abs(left.length() - right.length()) > 1) {
            return false;
        }

        int first = 0;
        while (first < Math.min(left.length(), right.length())
                && left.charAt(first) == right.charAt(first)) {
            first++;
        }
        if (first == Math.min(left.length(), right.length())) {
            return true;
        }

        if (left.length() == right.length()) {
            if (left.substring(first + 1).equals(right.substring(first + 1))) {
                return true;
            }
            return first + 1 < left.length()
                    && left.charAt(first) == right.charAt(first + 1)
                    && left.charAt(first + 1) == right.charAt(first)
                    && left.substring(first + 2).equals(right.substring(first + 2));
        }
        return left.length() > right.length()
                ? left.substring(first + 1).equals(right.substring(first))
                : left.substring(first).equals(right.substring(first + 1));
    }

    private String englishTitle(FallbackEntry entry) {
        String title = entry.dto().title();
        if (title.contains("Λουδοβίκου")) return "Crown of Louis XV";
        if (title.contains("Regent")) return "Regent Diamond";
        if (title.contains("Χαμουραμπί")) return "Code of Hammurabi";
        if (title.contains("Lamassu")) return "Lamassu";
        if (title.contains("Joyeuse")) return "Joyeuse";
        if (title.contains("Γραφέας")) return "Seated Scribe";
        if (title.contains("Αφροδίτη")) return "Venus de Milo";
        if (title.contains("Σφίγγα")) return "Great Sphinx of Tanis";
        if (title.contains("Ραμσής")) return "Ramesses II";
        return title;
    }

    private boolean containsRequiredFacts(String text, FallbackEntry entry) {
        String article = normalize(text);
        return switch (englishTitle(entry)) {
            case "Crown of Louis XV" -> article.contains("1722")
                    && article.contains("25");
            case "Regent Diamond" -> article.contains("140 64");
            case "Seated Scribe" -> article.contains("1850");
            case "Venus de Milo" -> article.contains("1820");
            default -> true;
        };
    }

    private String selectArticleText(String extract) {
        String cleaned = cleanHtml(extract)
                .replace("\r\n", "\n")
                .replaceAll("(?m)^[\\t ]*=+[\\t ]*(.*?)[\\t ]*=+[\\t ]*$", "\n\n$1\n\n")
                .replaceAll("\\n[\\t ]*\\n(?:[\\t ]*\\n)+", "\n\n")
                .trim();

        if (cleaned.length() <= MAX_ARTICLE_LENGTH) {
            return cleaned;
        }

        List<String> chunks = new ArrayList<>();
        for (String paragraph : cleaned.split("\\n\\s*\\n")) {
            String remainder = paragraph.trim();
            while (remainder.length() > ARTICLE_CHUNK_LENGTH) {
                int cut = remainder.lastIndexOf(' ', ARTICLE_CHUNK_LENGTH);
                if (cut < ARTICLE_CHUNK_LENGTH / 2) cut = ARTICLE_CHUNK_LENGTH;
                chunks.add(remainder.substring(0, cut).trim());
                remainder = remainder.substring(cut).trim();
            }
            if (!remainder.isBlank()) chunks.add(remainder);
        }

        if (chunks.isEmpty()) return "";

        List<Integer> order = new ArrayList<>();
        for (int index = 1; index < chunks.size(); index++) order.add(index);
        order.sort(Comparator.comparingInt(
                (Integer index) -> paragraphScore(chunks.get(index))
        ).reversed().thenComparingInt(Integer::intValue));

        Set<Integer> selected = new LinkedHashSet<>();
        selected.add(0);
        int length = chunks.get(0).length();
        for (int index : order) {
            int extra = chunks.get(index).length() + 2;
            if (length + extra <= MAX_ARTICLE_LENGTH) {
                selected.add(index);
                length += extra;
            }
        }

        return selected.stream().sorted()
                .map(chunks::get)
                .collect(java.util.stream.Collectors.joining("\n\n"));
    }

    private int paragraphScore(String paragraph) {
        String text = normalize(paragraph);
        int score = 0;
        for (String word : List.of(
                "ανακαλυ", "discov", "decouvert", "στεψη", "coronat", "sacre")) {
            if (text.contains(word)) score += 40;
        }
        for (String word : List.of(
                "ιστορι", "history", "περιγραφ", "description", "mariette")) {
            if (text.contains(word)) score += 15;
        }
        if (text.matches(".*\\b(?:1[0-9]{3}|20[0-9]{2})\\b.*")) score += 10;
        return score;
    }

    private String cleanHtml(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }

        return HTML_TAGS.matcher(text)
                .replaceAll("")
                .replace("&quot;", "\"")
                .replace("&amp;", "&")
                .replace("&#39;", "'")
                .trim();
    }

    private String normalize(String input) {
        String decomposed = Normalizer.normalize(
                input.trim().toLowerCase(Locale.ROOT),
                Normalizer.Form.NFD
        );
        return DIACRITICS.matcher(decomposed).replaceAll("")
                .replace('ς', 'σ')
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim();
    }
}
