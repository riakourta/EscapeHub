(function () {
    'use strict';

    const OVERLAY_ID = 'denon-ending-overlay';
    let movementLocked = false;
    let activeEnding = null;

    // Μπλοκάρει τα πλήκτρα κίνησης όσο είναι ανοιχτή η τελική οθόνη
    function blockMovementKeys(e) {
        if (!movementLocked) return;
        const blockedKeys = ['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'w', 'a', 's', 'd', 'W', 'A', 'S', 'D', ' '];
        if (blockedKeys.includes(e.key)) {
            e.preventDefault();
            e.stopPropagation();
        }
    }

    window.addEventListener('keydown', blockMovementKeys, true);

    function getModalsRoot() {
        let root = document.getElementById('modals-root');
        if (!root) {
            root = document.createElement('div');
            root.id = 'modals-root';
            document.body.appendChild(root);
        }
        return root;
    }

    function clearAlarmEffects() {
        document.body.classList.remove('alarm-active', 'denon-alarm', 'red-alert');
        document.querySelectorAll('.alarm-overlay, .red-flash, #alarm-overlay').forEach(el => {
            el.style.display = 'none';
        });
    }

    function getPlayerInfo() {
        const name =
            localStorage.getItem('playerName') ||
            localStorage.getItem('username') ||
            localStorage.getItem('player_name') ||
            'Άγνωστος Πράκτορας';
        const role =
            localStorage.getItem('playerRole') ||
            localStorage.getItem('role') ||
            localStorage.getItem('player_role') ||
            'Μέλος Ομάδας';
        return { name, role };
    }

    function formatTime(seconds) {
        if (typeof seconds !== 'number' || Number.isNaN(seconds) || seconds < 0) return null;
        const m = Math.floor(seconds / 60);
        const s = Math.floor(seconds % 60);
        return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
    }

    function goToLobby() {
        localStorage.removeItem('currentRoom');
        localStorage.removeItem('roomId');
        window.location.href = 'lobby.html';
    }

    function removeOverlay() {
        const existing = document.getElementById(OVERLAY_ID);
        if (existing) existing.remove();
        movementLocked = false;
        activeEnding = null;
    }

    // 1. Οθόνη Επιτυχούς Απόδρασης
    function showEscape(detail = {}) {
        if (activeEnding === 'escape') return;
        removeOverlay();
        clearAlarmEffects();
        movementLocked = true;
        activeEnding = 'escape';

        const { name, role } = getPlayerInfo();
        const remainingFormatted = formatTime(detail.remainingSeconds);

        const overlay = document.createElement('div');
        overlay.id = OVERLAY_ID;
        overlay.className = 'denon-ending-overlay escape';
        overlay.innerHTML = `
            <div class="denon-ending-card" role="dialog" aria-modal="true">
                <h1 class="denon-ending-title">🏆 ΕΠΙΤΥΧΗΣ ΑΠΟΔΡΑΣΗ — ΕΛΕΥΘΕΡΟΙ ΣΤΟ ΠΑΡΙΣΙ!</h1>
                <p class="denon-ending-story">
                    Ο συναγερμός έσβησε ακαριαία! Η μυστική δίοδος πίσω από τις προθήκες της
                    Πτέρυγας Denon άνοιξε διάπλατα και η ομάδα διέφυγε στους νυχτερινούς δρόμους
                    του Παρισιού, κρατώντας το <strong>Ξίφος του Καρλομάγνου</strong> χωρίς να την
                    εντοπίσει η ασφάλεια του Λούβρου.
                </p>
                <div class="denon-ending-summary">
                    <span>👤 <strong>${escapeHtml(name)}</strong> (${escapeHtml(role)})</span>
                    ${remainingFormatted ? `<span>⏱️ Χρόνος που έμεινε: <strong>${remainingFormatted}</strong></span>` : ''}
                </div>
                <div class="denon-ending-actions">
                    <button type="button" class="denon-btn denon-btn-gold" id="denon-escape-lobby-btn">
                        Επιστροφή στο Lobby
                    </button>
                    <button type="button" class="denon-btn denon-btn-secondary" id="denon-escape-profile-btn">
                        Προφίλ Παίκτη
                    </button>
                </div>
            </div>
        `;

        getModalsRoot().appendChild(overlay);

        overlay.querySelector('#denon-escape-lobby-btn').addEventListener('click', goToLobby);
        overlay.querySelector('#denon-escape-profile-btn').addEventListener('click', () => {
            window.location.href = 'profile.html';
        });
    }

    // 2. Οθόνη Σύλληψης
    function showCapture() {
        if (activeEnding === 'capture' || activeEnding === 'escape') return;
        removeOverlay();
        movementLocked = true;
        activeEnding = 'capture';

        const overlay = document.createElement('div');
        overlay.id = OVERLAY_ID;
        overlay.className = 'denon-ending-overlay capture';
        overlay.innerHTML = `
            <div class="denon-shutters" aria-hidden="true"></div>
            <div class="denon-ending-card" role="dialog" aria-modal="true">
                <h1 class="denon-ending-title">🚨 ΣΥΛΛΗΨΗ — ΤΑ ΡΟΛΑ ΑΣΦΑΛΕΙΑΣ ΣΦΡΑΓΙΣΑΝ!</h1>
                <p class="denon-ending-story">
                    Το χρονόμετρο μηδένισε (00:00). Τα βαριά μεταλλικά ρολά σφράγισαν την κρυφή έξοδο
                    και η ομάδα ασφαλείας του Λούβρου εισέβαλε στην Πτέρυγα Denon, περικυκλώνοντας
                    τους ληστές επ' αυτοφώρω με το κλεμμένο ξίφος στα χέρια.
                </p>
                <div class="denon-ending-actions">
                    <button type="button" class="denon-btn denon-btn-danger" id="denon-capture-reset-btn">
                        🔄 Επανάληψη Δωματίου
                    </button>
                    <button type="button" class="denon-btn denon-btn-secondary" id="denon-capture-lobby-btn">
                        Έξοδος στο Lobby
                    </button>
                </div>
            </div>
        `;

        getModalsRoot().appendChild(overlay);

        const resetBtn = overlay.querySelector('#denon-capture-reset-btn');
        resetBtn.addEventListener('click', async () => {
            resetBtn.disabled = true;
            resetBtn.textContent = 'Επαναφορά...';
            await resetRoom();
        });

        overlay.querySelector('#denon-capture-lobby-btn').addEventListener('click', goToLobby);
    }

    function getAuthHeaders() {
        const token = localStorage.getItem('jwtToken');
        const headers = { 'Content-Type': 'application/json' };
        if (token) headers['Authorization'] = `Bearer ${token}`;
        return headers;
    }

    // 3. Επαναφορά Δωματίου 3
    async function resetRoom() {
        const endpoints = [
            '/api/puzzles/denon/reset',
            '/api/puzzles/denon/lasers/reset',
            '/api/puzzles/denon/qr/reset'
        ];

        for (const url of endpoints) {
            try {
                const res = await fetch(url, {
                    method: 'POST',
                    headers: getAuthHeaders()
                });
                if (!res.ok && res.status !== 404 && res.status !== 405) {
                    console.warn(`[DenonEndings] Reset warning for ${url}: HTTP ${res.status}`);
                }
            } catch (err) {
                console.warn(`[DenonEndings] Reset network warning for ${url}:`, err);
            }
        }

        window.denonLasersDisabled = false;
        window.dispatchEvent(new CustomEvent('denon:reset'));
        removeOverlay();
        window.location.reload();
    }

    function escapeHtml(str) {
        return String(str).replace(/[&<>"']/g, ch => ({
            '&': '&amp;',
            '<': '&lt;',
            '>': '&gt;',
            '"': '&quot;',
            "'": '&#39;'
        }[ch]));
    }

    // Custom Events (από Άτομο 4 / denonEscapeTimer.js)
    window.addEventListener('denon:escaped', (e) => {
        showEscape(e.detail || {});
    });

    window.addEventListener('denon:captured', () => {
        showCapture();
    });

// WebSocket Event Bus (gameSocket.js -> ws:message)
    window.addEventListener('ws:message', (e) => {
        const msg = e.detail;
        if (!msg) return;
        const type = msg.type || msg.event || msg.action;
        const room = msg.roomId || msg.data?.roomId;
        const isDenonMsg = !room || room === 3 || room === '3' || room === 'denon-wing';

        if (isDenonMsg && (type === 'DOOR_UNLOCKED' || type === 'DENON_ESCAPED')) {
            showEscape({ remainingSeconds: msg.remainingSeconds ?? msg.data?.remainingSeconds });
        } else if (isDenonMsg && type === 'DENON_CAPTURED') {
            showCapture();
        }
    });

    // Έλεγχος τρέχουσας κατάστασης κατά τη φόρτωση (reload / late join)
    async function checkInitialState() {
        try {
            const res = await fetch('/api/puzzles?roomId=3', {
                headers: getAuthHeaders()
            });
            if (!res.ok) return;
            const data = await res.json();
            if (data && data.escaped === true) {
                showEscape({ remainingSeconds: data.remainingSeconds });
            } else if (data && data.captured === true) {
                showCapture();
            }
        } catch (err) {
            // Αθόρυβη αγνόηση αν δεν έχει ανέβει ακόμα το endpoint
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', checkInitialState);
    } else {
        checkInitialState();
    }

    // Helper για άμεσο testing από την κονσόλα
    window.DenonEndings = {
        showEscape,
        showCapture,
        resetRoom
    };
})();