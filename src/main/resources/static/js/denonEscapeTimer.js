(() => {
    const isDenon = window.location.pathname.toLowerCase().includes('denon.html')
        || String(document.body && document.body.dataset && document.body.dataset.roomId) === '3'
        || window.CURRENT_ROOM_ID === 3;

    if (!isDenon) return;

    const STORAGE_TOKEN_KEY = 'jwtToken';
    const DEFAULT_TIMER_SECONDS = 120;
    const DEFAULT_RIDDLE = 'Η ασφάλεια πλησιάζει! Για να σβήσει ο συναγερμός και να ανοίξει η μυστική δίοδος, ένας ληστής πρέπει να καταχωρίσει τον κωδικό σίγασης (το έτος της Νίκης) και ο συνεργός του το άθροισμα των δύο μεγάλων κλοπών (Μόνα Λίζα + Στέψη) πριν μηδενίσει το χρονόμετρο!';

    const state = {
        consoleUnlocked: false,
        remainingSeconds: DEFAULT_TIMER_SECONDS,
        riddleText: DEFAULT_RIDDLE,
        escaped: false,
        captured: false,
        has1863: false,
        has3715: false,
        escapedEventSent: false,
        capturedEventSent: false
    };

    let countdownInterval = null;
    let pollInterval = null;

    function getAuthHeaders() {
        const token = localStorage.getItem(STORAGE_TOKEN_KEY);
        const headers = { 'Content-Type': 'application/json' };
        if (token) {
            headers['Authorization'] = `Bearer ${token}`;
        }
        return headers;
    }

    function getMountSlot() {
        let slot = document.getElementById('escape-timer-slot');
        if (slot) return slot;

        // Ασφαλές fallback mount πάνω από το Κοινό Ημερολόγιο πριν το merge του Ατόμου 6
        const journalPanel = document.querySelector('.journal-panel');
        if (journalPanel && journalPanel.parentElement) {
            slot = document.createElement('div');
            slot.id = 'escape-timer-slot';
            journalPanel.parentElement.insertBefore(slot, journalPanel);
            return slot;
        }
        return null;
    }

    function formatTime(totalSeconds) {
        const safe = Math.max(0, Math.floor(Number(totalSeconds) || 0));
        const mm = String(Math.floor(safe / 60)).padStart(2, '0');
        const ss = String(safe % 60).padStart(2, '0');
        return `${mm}:${ss}`;
    }

    function render() {
        const slot = getMountSlot();
        if (!slot) return;

        if (!state.consoleUnlocked && !state.escaped && !state.captured) {
            slot.innerHTML = '';
            return;
        }

        const urgentClass = (state.consoleUnlocked && !state.escaped && !state.captured && state.remainingSeconds <= 20)
            ? ' denon-timer-card--urgent'
            : '';
        const statusClass = state.escaped
            ? ' denon-timer-card--escaped'
            : (state.captured ? ' denon-timer-card--captured' : '');

        const status1863 = state.has1863 ? '✅ Καταχωρήθηκε' : '⏳ Εκκρεμεί';
        const status3715 = state.has3715 ? '✅ Καταχωρήθηκε' : '⏳ Εκκρεμεί';

        const headerLabel = state.escaped
            ? '✅ Ο ΣΥΝΑΓΕΡΜΟΣ ΕΣΒΗΣΕ'
            : (state.captured ? '🚨 Η ΑΣΦΑΛΕΙΑ ΕΦΤΑΣΕ' : '⏳ ΑΝΤΙΣΤΡΟΦΗ ΜΕΤΡΗΣΗ ΑΣΦΑΛΕΙΑΣ');

        slot.innerHTML = `
            <section class="denon-timer-card${urgentClass}${statusClass}">
                <div class="denon-timer-header">
                    <span class="denon-timer-label">${headerLabel}</span>
                </div>
                <div class="denon-timer-display" aria-live="polite">${formatTime(state.remainingSeconds)}</div>
                <p class="denon-timer-riddle">${state.riddleText}</p>
                <ul class="denon-timer-keys">
                    <li class="denon-timer-key-item ${state.has1863 ? 'denon-timer-key-item--done' : ''}">
                        <span>Κωδικός Σίγασης (Παίκτης Α)</span>
                        <span class="denon-timer-key-status">${status1863}</span>
                    </li>
                    <li class="denon-timer-key-item ${state.has3715 ? 'denon-timer-key-item--done' : ''}">
                        <span>Άθροισμα Κλοπών (Παίκτης Β)</span>
                        <span class="denon-timer-key-status">${status3715}</span>
                    </li>
                </ul>
            </section>
        `;
    }

    function stopCountdown() {
        if (countdownInterval) {
            clearInterval(countdownInterval);
            countdownInterval = null;
        }
    }

    function emitOutcomeIfNeeded() {
        if (state.escaped && !state.escapedEventSent) {
            state.escapedEventSent = true;
            stopCountdown();
            window.dispatchEvent(new CustomEvent('denon:escaped', {
                detail: { remainingSeconds: state.remainingSeconds }
            }));
        } else if (state.captured && !state.capturedEventSent) {
            state.capturedEventSent = true;
            stopCountdown();
            window.dispatchEvent(new CustomEvent('denon:captured'));
        }
    }

    function startLocalCountdown() {
        if (countdownInterval || state.escaped || state.captured) return;
        countdownInterval = setInterval(() => {
            if (!state.consoleUnlocked || state.escaped || state.captured) {
                stopCountdown();
                return;
            }
            if (state.remainingSeconds > 0) {
                state.remainingSeconds -= 1;
                render();
            }
            if (state.remainingSeconds <= 0) {
                state.remainingSeconds = 0;
                state.captured = !state.escaped;
                render();
                syncWithBackend();
                emitOutcomeIfNeeded();
            }
        }, 1000);
    }

    function updateKeysFromJournalEntries(entries) {
        if (!Array.isArray(entries)) return;
        let found1863 = false;
        let found3715 = false;

        entries.forEach(entry => {
            const msg = String((entry && entry.message) || '');
            if (msg.includes('1863')) found1863 = true;
            if (msg.includes('3715')) found3715 = true;
        });

        state.has1863 = found1863;
        state.has3715 = found3715;
    }

    function applyBackendState(data) {
        if (!data || typeof data !== 'object') return;

        if (typeof data.consoleUnlocked === 'boolean') {
            state.consoleUnlocked = data.consoleUnlocked;
        }
        if (typeof data.remainingSeconds === 'number') {
            state.remainingSeconds = Math.max(0, data.remainingSeconds);
        }
        if (typeof data.escaped === 'boolean') {
            state.escaped = data.escaped;
        }
        if (typeof data.captured === 'boolean') {
            state.captured = data.captured;
        }
        if (Array.isArray(data.puzzles) && data.puzzles.length > 0) {
            const p = data.puzzles[0];
            if (p && p.riddleText) {
                state.riddleText = p.riddleText;
            }
        }
        if (typeof data.has1863 === 'boolean') state.has1863 = data.has1863;
        if (typeof data.has3715 === 'boolean') state.has3715 = data.has3715;

        if (state.consoleUnlocked && !state.escaped && !state.captured) {
            startLocalCountdown();
        }
        render();
        emitOutcomeIfNeeded();
    }

    async function syncWithBackend() {
        try {
            const res = await fetch('/api/puzzles?roomId=3', {
                method: 'GET',
                headers: getAuthHeaders()
            });
            if (!res.ok) return;
            const data = await res.json();
            applyBackendState(data);
        } catch (err) {
            // Αγνοούμε προσωρινά σφάλματα δικτύου
        }
    }

    async function unlockConsole() {
        try {
            const res = await fetch('/api/puzzles/denon/unlock-console', {
                method: 'POST',
                headers: getAuthHeaders()
            });
            if (!res.ok) return;
            const data = await res.json();
            applyBackendState(data);
        } catch (err) {
            console.error('Αποτυχία ξεκλειδώματος κονσόλας Denon:', err);
        }
    }

    function resetTimerUI() {
        stopCountdown();
        state.consoleUnlocked = false;
        state.remainingSeconds = DEFAULT_TIMER_SECONDS;
        state.escaped = false;
        state.captured = false;
        state.has1863 = false;
        state.has3715 = false;
        state.escapedEventSent = false;
        state.capturedEventSent = false;
        render();
    }

    window.addEventListener('qr:all-found', () => {
        unlockConsole();
    });

    window.addEventListener('ws:message', (event) => {
        const msg = event.detail;
        if (!msg || typeof msg !== 'object') return;
        if (msg.type === 'journal_state' && Array.isArray(msg.entries)) {
            updateKeysFromJournalEntries(msg.entries);
            render();
            if (state.consoleUnlocked) {
                syncWithBackend();
            }
        }
    });

    window.addEventListener('denon:reset', () => {
        resetTimerUI();
    });

    document.addEventListener('DOMContentLoaded', () => {
        render();
        syncWithBackend();
        pollInterval = setInterval(syncWithBackend, 2000);
    });
})();