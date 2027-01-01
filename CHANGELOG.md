# Changelog

Όλες οι αξιοσημείωτες αλλαγές στο project **EscapeHub** καταγράφονται σε αυτό το αρχείο.
Η μορφή βασίζεται στο [Keep a Changelog](https://keepachangelog.com/el/1.1.0/)
και η έκδοση ακολουθεί [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- `.github/CODEOWNERS` με αντιστοίχιση ownership για τα 6 άτομα.
- `.github/pull_request_template.md` με issue link, scope check και checklist.
- `CONTRIBUTING.md` με branch model, naming convention, Conventional Commits και release checklist.
- `.env.example` για τοπική ρύθμιση μεταβλητών περιβάλλοντος (`APP_VERSION`, `POSTGRES_*`).
- Guarded `mutation-testing` job στο `.github/workflows/ci.yml` για αποθήκευση `target/pit-reports/` ως artifact μόλις προστεθεί το PIT plugin στο `pom.xml`.

### Changed
- Ευθυγράμμιση του Docker image tag στο `docker-compose.yml` με Semantic Versioning (`${APP_VERSION:-1.0.0}`).
- Μεταφορά των credentials της PostgreSQL στο `docker-compose.yml` σε environment variables (`${...}`).
- Ενημέρωση του `README.md` με ενότητες Git Workflow, Semantic Versioning και PIT Mutation Testing.

### Fixed
- Συμπλήρωση του `.gitignore` (`*.log`, `hs_err_pid*`, `.DS_Store`, `Thumbs.db`, `.env`, `.env.local`, `*.local.properties`).
- Αφαίρεση `if: failure()` από το upload των test reports στο CI ώστε να ανεβαίνουν πάντα (`if: always()`).

### Security
- Αφαίρεση hardcoded κωδικού βάσης δεδομένων από το `docker-compose.yml`.

### Testing
- Προσθήκη αποθήκευσης `target/surefire-reports/` και `target/pit-reports/` ως GitHub Actions artifacts (14 ημέρες).