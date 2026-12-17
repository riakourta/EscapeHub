(function () {
    'use strict';

    const SLOT_ID = 'thermostat-slot';
    const API_ENDPOINT = '/api/weather/thermostat';
    const POLL_INTERVAL_MS = 3000;

    const DEFAULT_RIDDLE =
        'Οι ακτίνες τρέφονται από τον ουρανό του Παρισιού. Βρες πόσους βαθμούς Κελσίου έχει έξω από το μουσείο ' +
        'αυτή τη στιγμή (στρογγυλοποιημένους στον πλησιέστερο ακέραιο), πρόσθεσε όσες είναι οι πτέρυγες ' +
        'του Λούβρου που διέσχισες (+3) και πολλαπλασίασε το αποτέλεσμα επί 2 για να τυφλώσεις τους αισθητήρες.';

    function getAuthToken() {
        const keys = ['token', 'jwt', 'jwtToken', 'authToken', 'accessToken'];
        for (const key of keys) {
            const value = localStorage.getItem(key);
            if (value && value.trim()) {
                return value.trim();
            }
        }
        return null;
    }

    function buildHeaders(includeJsonContentType = false) {
        const headers = { Accept: 'application/json' };
        if (includeJsonContentType) {
            headers['Content-Type'] = 'application/json';
        }
        const token = getAuthToken();
        if (token) {
            headers.Authorization = `Bearer ${token}`;
        }
        return headers;
    }

    function isDenonPage() {
        const path = (window.location.pathname || '').toLowerCase();
        return path.includes('denon');
    }

    function resolveMountContainer() {
        const explicitSlot = document.getElementById(SLOT_ID);
        if (explicitSlot) {
            return explicitSlot;
        }

        // Fallback για τοπική δοκιμή στο denon.html πριν το merge του Ατόμου 6 (χωρίς τροποποίηση του denon.html)
        if (!isDenonPage()) {
            return null;
        }

        const sidebar = document.querySelector('.sidebar');
        if (sidebar) {
            const tempSlot = document.createElement('div');
            tempSlot.id = SLOT_ID;
            sidebar.prepend(tempSlot);
            return tempSlot;
        }

        const roomContainer = document.querySelector('.room-container');
        if (roomContainer) {
            const tempSlot = document.createElement('div');
            tempSlot.id = SLOT_ID;
            tempSlot.style.marginBottom = '20px';
            const actionsEl = roomContainer.querySelector('.actions');
            if (actionsEl) {
                roomContainer.insertBefore(tempSlot, actionsEl);
            } else {
                roomContainer.appendChild(tempSlot);
            }
            return tempSlot;
        }

        return null;
    }

    function initThermostatWidget() {
        const container = resolveMountContainer();
        if (!container || container.dataset.thermostatInitialized === 'true') {
            return;
        }

        container.dataset.thermostatInitialized = 'true';
        container.innerHTML = '';

        // 1. Δημιουργία DOM (ταιριάζει ακριβώς με css/thermostatWidget.css)
        const widget = document.createElement('section');
        widget.className = 'thermostat-widget';
        widget.setAttribute('aria-label', 'Θερμοστάτης Ασφαλείας Πτέρυγας Denon');

        const header = document.createElement('div');
        header.className = 'thermostat-header';

        const title = document.createElement('h3');
        title.className = 'thermostat-title';
        title.textContent = '🌡️ Θερμοστάτης Ασφαλείας — Πτέρυγα Denon';

        const statusBadge = document.createElement('span');
        statusBadge.className = 'thermostat-status-badge';
        statusBadge.textContent = '🔴 Λέιζερ Ενεργά';

        header.append(title, statusBadge);

        const sensorBox = document.createElement('div');
        sensorBox.className = 'thermostat-sensor-box';

        const sensorLabel = document.createElement('span');
        sensorLabel.innerHTML = 'Εξωτερική Θερμοκρασία Παρισιού: <strong class="thermostat-temp-value">--°C</strong>';
        const tempValueEl = sensorLabel.querySelector('.thermostat-temp-value');

        const fallbackTag = document.createElement('span');
        fallbackTag.className = 'thermostat-fallback-tag';
        fallbackTag.textContent = 'Εφεδρικός Αισθητήρας';
        fallbackTag.style.display = 'none';

        sensorBox.append(sensorLabel, fallbackTag);

        const riddleEl = document.createElement('p');
        riddleEl.className = 'thermostat-riddle';
        riddleEl.textContent = DEFAULT_RIDDLE;

        const form = document.createElement('form');
        form.className = 'thermostat-form';
        form.setAttribute('autocomplete', 'off');

        const input = document.createElement('input');
        input.type = 'number';
        input.step = '1';
        input.inputMode = 'numeric';
        input.id = 'thermostat-code-input';
        input.className = 'thermostat-input';
        input.placeholder = 'Κωδικός βαθμονόμησης...';
        input.setAttribute('aria-label', 'Κωδικός βαθμονόμησης θερμοστάτη');

        const submitBtn = document.createElement('button');
        submitBtn.type = 'submit';
        submitBtn.className = 'thermostat-submit-btn';
        submitBtn.textContent = 'Εφαρμογή';

        form.append(input, submitBtn);

        const feedbackEl = document.createElement('div');
        feedbackEl.className = 'thermostat-feedback';
        feedbackEl.setAttribute('aria-live', 'polite');

        const unlockedBanner = document.createElement('div');
        unlockedBanner.className = 'thermostat-unlocked-banner';
        unlockedBanner.textContent = '✅ Λέιζερ Απενεργοποιημένα — Πρόσβαση στα Εκθέματα Ελεύθερη';
        unlockedBanner.style.display = 'none';

        widget.append(header, sensorBox, riddleEl, form, feedbackEl, unlockedBanner);
        container.appendChild(widget);

        // 2. Υποχρεωτικό μπλοκάρισμα πλήκτρων (βελάκια, WASD, I, E) όσο πληκτρολογεί ο παίκτης
        const stopHotkeysPropagation = (event) => {
            event.stopPropagation();
        };
        input.addEventListener('keydown', stopHotkeysPropagation);
        input.addEventListener('keyup', stopHotkeysPropagation);
        input.addEventListener('keypress', stopHotkeysPropagation);

        // 3. Διαχείριση κατάστασης & συγχρονισμός λέιζερ
        let lasersAreDisabled = Boolean(window.denonLasersDisabled);
        let pollTimerId = null;

        function setFeedback(message, type) {
            feedbackEl.textContent = message || '';
            feedbackEl.classList.remove('is-error', 'is-success');
            if (type === 'error') {
                feedbackEl.classList.add('is-error');
            } else if (type === 'success') {
                feedbackEl.classList.add('is-success');
            }
        }

        function stopPolling() {
            if (pollTimerId !== null) {
                clearInterval(pollTimerId);
                pollTimerId = null;
            }
        }

        function applyLasersDisabledState(customMessage) {
            const wasAlreadyDisabled = lasersAreDisabled && widget.classList.contains('is-unlocked');
            lasersAreDisabled = true;

            widget.classList.add('is-unlocked');
            statusBadge.textContent = '🟢 Λέιζερ Ανενεργά';
            input.disabled = true;
            submitBtn.disabled = true;
            unlockedBanner.style.display = 'block';

            if (customMessage) {
                setFeedback(customMessage, 'success');
            }

            stopPolling();

            window.denonLasersDisabled = true;
            if (!wasAlreadyDisabled) {
                window.dispatchEvent(
                    new CustomEvent('lasers:disabled', {
                        detail: { lasersDisabled: true }
                    })
                );
            }
        }

        async function fetchThermostatStatus(isInitialLoad = false) {
            try {
                const response = await fetch(API_ENDPOINT, {
                    method: 'GET',
                    headers: buildHeaders(false)
                });

                if (!response.ok) {
                    throw new Error(`HTTP ${response.status}`);
                }

                const data = await response.json();

                if (typeof data.parisTempCelsius === 'number') {
                    tempValueEl.textContent = `${data.parisTempCelsius}°C`;
                }

                fallbackTag.style.display = data.fallback ? 'inline-block' : 'none';

                if (typeof data.riddle === 'string' && data.riddle.trim()) {
                    riddleEl.textContent = data.riddle;
                }

                if (data.lasersDisabled) {
                    applyLasersDisabledState(
                        isInitialLoad
                            ? 'Το πλέγμα λέιζερ έχει ήδη απενεργοποιηθεί.'
                            : 'Ένας συμπαίκτης βαθμονόμησε τον θερμοστάτη!'
                    );
                }
            } catch (err) {
                if (isInitialLoad) {
                    setFeedback('Αδυναμία σύνδεσης με τον αισθητήρα θερμοκρασίας.', 'error');
                }
            }
        }

        async function handleSubmit(event) {
            event.preventDefault();
            if (lasersAreDisabled) {
                return;
            }

            const rawValue = input.value.trim();
            if (!rawValue) {
                setFeedback('Εισάγετε έναν ακέραιο κωδικό βαθμονόμησης.', 'error');
                input.focus();
                return;
            }

            const numericCode = Number.parseInt(rawValue, 10);
            if (Number.isNaN(numericCode)) {
                setFeedback('Ο κωδικός πρέπει να είναι ακέραιος αριθμός.', 'error');
                input.focus();
                return;
            }

            submitBtn.disabled = true;
            setFeedback('Έλεγχος βαθμονόμησης...', null);

            try {
                const response = await fetch(API_ENDPOINT, {
                    method: 'POST',
                    headers: buildHeaders(true),
                    body: JSON.stringify({ code: numericCode })
                });

                if (!response.ok) {
                    throw new Error(`HTTP ${response.status}`);
                }

                const result = await response.json();

                if (result.success) {
                    applyLasersDisabledState(
                        result.message || 'Οι αισθητήρες τυφλώθηκαν! Το πλέγμα λέιζερ απενεργοποιήθηκε.'
                    );
                } else if (result.lasersDisabled) {
                    applyLasersDisabledState('Το πλέγμα λέιζερ έχει ήδη απενεργοποιηθεί.');
                } else {
                    setFeedback(
                        result.message || 'Λάθος βαθμονόμηση θερμοστάτη. Ελέγξτε ξανά τη θερμοκρασία του Παρισιού.',
                        'error'
                    );
                    input.select();
                }
            } catch (err) {
                setFeedback('Σφάλμα επικοινωνίας με τον θερμοστάτη. Δοκιμάστε ξανά.', 'error');
            } finally {
                if (!lasersAreDisabled) {
                    submitBtn.disabled = false;
                }
            }
        }

        form.addEventListener('submit', handleSubmit);

        // Αρχική φόρτωση + διακριτικός συγχρονισμός ανά 3s για co-op παίκτες
        fetchThermostatStatus(true);
        pollTimerId = window.setInterval(() => {
            if (!lasersAreDisabled) {
                fetchThermostatStatus(false);
            } else {
                stopPolling();
            }
        }, POLL_INTERVAL_MS);

        window.addEventListener('beforeunload', stopPolling);
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initThermostatWidget);
    } else {
        initThermostatWidget();
    }
})();