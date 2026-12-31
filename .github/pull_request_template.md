# EscapeHub

Συνεργατικό παιχνίδι απόδρασης σε μουσείο, με Spring Boot, PostgreSQL και συγχρονισμό παικτών μέσω WebSockets.

## 📋 Απαιτήσεις

- Docker Desktop εγκατεστημένο και σε λειτουργία.
- Browser.
- Σύνδεση στο Internet για την πρώτη λήψη των Docker images.

*(Δεν απαιτείται τοπική εγκατάσταση Java, Maven ή PostgreSQL).*

## 🚀 Εκκίνηση

1. Κατεβάστε το repository και μπείτε στον φάκελο του project:
   ```bash
   git clone [https://github.com/riakourta/EscapeHub.git](https://github.com/riakourta/EscapeHub.git)
   cd EscapeHub
   ```

2. Αντιγράψτε το `.env.example` σε `.env` και ορίστε το `POSTGRES_PASSWORD`.

3. Ξεκινήστε την εφαρμογή και τη βάση δεδομένων:
   ```bash
   docker compose up -d
   ```

4. Ανοίξτε στον browser:
   http://localhost:8080/login.html

Το Docker Compose εκκινεί αυτόματα την εφαρμογή και την PostgreSQL, περιμένοντας να είναι έτοιμη η βάση. Το δημοσιευμένο image της εφαρμογής ακολουθεί Semantic Versioning (`ghcr.io/riakourta/escapehub:${APP_VERSION:-1.0.0}`).

## 🎮 Δοκιμή Multiplayer

1. Δημιουργήστε τουλάχιστον τρεις διαφορετικούς λογαριασμούς.
2. Χρησιμοποιήστε ξεχωριστά προφίλ browser ή διαφορετικούς browsers (π.χ. Chrome, ανώνυμη περιήγηση και Edge).
3. Επιλέξτε nickname και διαφορετικό χρώμα για κάθε παίκτη.
4. Μπείτε όλοι στο lobby και ξεκινήστε την αποστολή.

> **Σημείωση:** Οι απλές καρτέλες του ίδιου προφίλ browser μοιράζονται τα στοιχεία σύνδεσης μέσω `localStorage`. Όλοι οι παίκτες πρέπει να συνδέονται στον ίδιο server.

## 🛠️ Διαχείριση & Χρήσιμες Εντολές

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

## ⚙️ CI / CD

Το GitHub Actions workflow (`.github/workflows/ci.yml`) εκτελεί σε κάθε `push` και `pull request` προς τη `main`:
1. Build και αυτοματοποιημένα tests με Java 17 και PostgreSQL (`test` job) με αποθήκευση `target/surefire-reports/` ως artifact (`if: always()`).
2. PIT Mutation Testing (`mutation-testing` job) με αποθήκευση `target/pit-reports/` ως artifact μόλις προστεθεί το `pitest-maven` plugin στο `pom.xml`.
3. Build και δημοσίευση του Docker image στο GitHub Container Registry (`latest` και tag με το SHA του commit) κατά το merge στη `main`.

## 🔀 Git Workflow & Branch Protection

- Το `main` είναι **προστατευμένο**: απαγορεύονται τα direct pushes και τα force pushes.
- Κάθε αλλαγή γίνεται σε νέο branch (`feat/`, `fix/`, `test/`, `chore/`, `docs/`, `ci/`) και ενσωματώνεται μέσω **Pull Request (squash-merge)** με τουλάχιστον 1 approval και πράσινο CI check (`test`).
- Αναλυτικοί κανόνες, Conventional Commits και release checklist βρίσκονται στο [CONTRIBUTING.md](CONTRIBUTING.md).

## 🏷️ Εκδόσεις (Semantic Versioning)

- Το project ακολουθεί [Semantic Versioning](https://semver.org/) (`MAJOR.MINOR.PATCH`), ευθυγραμμισμένο σε `pom.xml`, `CHANGELOG.md`, Git annotated tags (`vX.Y.Z`), GitHub Releases και Docker image tags (`ghcr.io/riakourta/escapehub:<version>`).
- Τρέχουσα development έκδοση: `0.1.0-SNAPSHOT` (αναμένεται το release tag μετά το merge όλων των PRs).
- Ιστορικό αλλαγών: [CHANGELOG.md](CHANGELOG.md).

## 🧪 Mutation Testing (PIT)

Για τοπική εκτέλεση του mutation testing (αφού προστεθεί το `pitest-maven` plugin στο `pom.xml` από το Άτομο 6):

```bash
./mvnw org.pitest:pitest-maven:mutationCoverage
```

Το αναλυτικό HTML report παράγεται στο **`target/pit-reports/index.html`** (και στο CI ανεβαίνει αυτόματα ως GitHub Actions artifact `pit-reports`).