# EscapeHub

Συνεργατικό παιχνίδι απόδρασης σε μουσείο, με Spring Boot, PostgreSQL και συγχρονισμό παικτών μέσω WebSockets.

## Απαιτήσεις

- Docker Desktop εγκατεστημένο και σε λειτουργία.
- Browser.
- Σύνδεση στο Internet για την πρώτη λήψη των Docker images.

*(Δεν απαιτείται τοπική εγκατάσταση Java, Maven ή PostgreSQL).*

## Εκκίνηση

1. Κατεβάστε το repository και μπείτε στον φάκελο του project:
   ```bash
   git clone https://github.com/riakourta/EscapeHub.git
   cd EscapeHub
   ```

2. Ξεκινήστε την εφαρμογή και τη βάση δεδομένων:
   ```bash
   docker compose up -d
   ```

3. Ανοίξτε στον browser:
   http://localhost:8080/login.html

Το Docker Compose εκκινεί αυτόματα την εφαρμογή και την PostgreSQL, περιμένοντας να είναι έτοιμη η βάση. Το δημοσιευμένο image της εφαρμογής είναι `ghcr.io/riakourta/escapehub:latest`.

## Δοκιμή Multiplayer

1. Δημιουργήστε τουλάχιστον τρεις διαφορετικούς λογαριασμούς.
2. Χρησιμοποιήστε ξεχωριστά προφίλ browser ή διαφορετικούς browsers (π.χ. Chrome, ανώνυμη περιήγηση και Edge).
3. Επιλέξτε nickname και διαφορετικό χρώμα για κάθε παίκτη.
4. Μπείτε όλοι στο lobby και ξεκινήστε την αποστολή.

> **Σημείωση:** Οι απλές καρτέλες του ίδιου προφίλ browser μοιράζονται τα στοιχεία σύνδεσης μέσω `localStorage`. Όλοι οι παίκτες πρέπει να συνδέονται στον ίδιο server.

## Διαχείριση & Χρήσιμες Εντολές

- **Τοπικό build από τον κώδικα** (για δοκιμή τοπικών αλλαγών):
  ```bash
  docker compose up -d --build
  ```
- **Ενημέρωση στην τελευταία δημοσιευμένη έκδοση:**
  ```bash
  docker compose pull
  docker compose up -d
  ```
- **Διακοπή εφαρμογής:**
  ```bash
  docker compose down
  ```
  *(Τα δεδομένα λογαριασμών παραμένουν στο PostgreSQL volume, ενώ η ενεργή κατάσταση του παιχνιδιού διατηρείται στη μνήμη της εφαρμογής και μηδενίζεται με την επανεκκίνηση).*
- **Έλεγχος λειτουργίας & logs:**
  ```bash
  docker compose ps
  docker compose logs --tail=100 app
  ```

*(Οι θύρες `8080` και `5432` πρέπει να είναι ελεύθερες στον υπολογιστή).*

## CI / CD

Το GitHub Actions workflow (`.github/workflows/ci.yml`) εκτελεί σε κάθε `push` και `pull request`:
1. Build και αυτοματοποιημένα tests με Java 17 και PostgreSQL.
2. Build και δημοσίευση του Docker image στο GitHub Container Registry (`latest` και tag με το SHA του commit) κατά το merge στη `main`.
