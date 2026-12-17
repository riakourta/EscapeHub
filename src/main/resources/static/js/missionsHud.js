(() => {
    let missions = [];
    let modalOpenedOnce = false;
    let hudVisible = false;
    let focusedMissionId = null;
    let newestFetch = 0;
    let missionEpoch = 0;
    let denonResetPending = false;
    let denonWrites = Promise.resolve();

    function getCurrentRoomId() {
        if (typeof window.CURRENT_ROOM_ID === 'number' && window.CURRENT_ROOM_ID > 0) {
            return window.CURRENT_ROOM_ID;
        }
        const bodyRoom = document.body && document.body.dataset
            ? Number(document.body.dataset.roomId)
            : NaN;
        if (Number.isInteger(bodyRoom) && bodyRoom > 0) {
            return bodyRoom;
        }
        const params = new URLSearchParams(window.location ? window.location.search : '');
        const queryRoom = Number(params.get('roomId'));
        if (Number.isInteger(queryRoom) && queryRoom > 0) {
            return queryRoom;
        }
        const path = (window.location && window.location.pathname)
            ? window.location.pathname.toLowerCase()
            : '';
        if (path.includes('denon.html') || path.includes('room3.html')) return 3;
        if (path.includes('sully.html') || path.includes('room2.html')) return 2;
        return 1;
    }

    function getAuthHeaders() {
        const tokenKey =
            typeof API_CONFIG !== 'undefined' && API_CONFIG.STORAGE_KEYS && API_CONFIG.STORAGE_KEYS.TOKEN
                ? API_CONFIG.STORAGE_KEYS.TOKEN
                : 'jwtToken';
        const token =
            localStorage.getItem(tokenKey) ||
            localStorage.getItem('jwtToken') ||
            localStorage.getItem('token') ||
            localStorage.getItem('jwt') ||
            '';
        return token ? { Authorization: `Bearer ${token}` } : {};
    }

    function getProtocolCopy(roomId) {
        if (roomId === 1) {
            return {
                title: '🚨 ΠΡΩΤΟΚΟΛΛΟ ΚΛΕΙΔΩΜΑΤΟΣ — RICHELIEU WING',
                subtitle: 'Η Κεντρική Πύλη της Πυραμίδας σφραγίστηκε. Για να ανοίξει η έξοδος «Προς Πτέρυγα Sully», αποκρυπτογραφήστε το πρωτόκολλο των επιμελητών:'
            };
        }
        if (roomId === 2) {
            return {
                title: '🚨 ΠΡΩΤΟΚΟΛΛΟ ΑΣΦΑΛΕΙΑΣ — ΠΤΕΡΥΓΑ SULLY',
                subtitle: 'Η πρόσβαση προς την Πτέρυγα Denon κλείδωσε. Αποκρυπτογραφήστε τα αρχεία της αίθουσας:'
            };
        }
        if (roomId === 3) {
            return {
                title: '🚨 ΠΡΩΤΟΚΟΛΛΟ ΑΣΦΑΛΕΙΑΣ — ΠΤΕΡΥΓΑ DENON',
                subtitle: 'Η αίθουσα είναι παγιδευμένη με λέιζερ και η ασφάλεια περικυκλώνει το κτίριο:'
            };
        }
        return {
            title: `🚨 ΠΡΩΤΟΚΟΛΛΟ ΑΣΦΑΛΕΙΑΣ — ΔΩΜΑΤΙΟ ${roomId}`,
            subtitle: 'Ολοκληρώστε τις αποστολές της αίθουσας για να ξεκλειδώσετε την έξοδο:'
        };
    }

    async function fetchMissions() {
        const roomId = getCurrentRoomId();
        if (roomId === 3 && denonResetPending) return;
        const requestId = ++newestFetch;
        const epoch = missionEpoch;
        try {
            const res = await fetch(`/api/missions?roomId=${roomId}`, {
                headers: getAuthHeaders()
            });
            if (!res.ok) return;
            const data = await res.json();
            if (requestId !== newestFetch || epoch !== missionEpoch) return;
            if (roomId === 3 && denonResetPending) return;
            if (Array.isArray(data)) {
                applyMissionUpdate({ roomId, missions: data });
            }
        } catch (err) {
            console.error('Αποτυχία φόρτωσης αποστολών:', err);
        }
    }

    function renderHud() {
        const slot = document.getElementById('missions-hud-slot');
        if (!slot) return;

        hudVisible = true;
        slot.innerHTML = '';

        const panel = document.createElement('section');
        panel.className = 'missions-hud-panel';

        const header = document.createElement('div');
        header.className = 'missions-hud-header';
        header.innerHTML = `
            <h2>📋 Αποστολές</h2>
            <button type="button" class="missions-hud-reopen" title="Προβολή αναλυτικά">?</button>
        `;
        header.querySelector('.missions-hud-reopen').addEventListener('click', () => openMissionsModal(true, null));

        const list = document.createElement('ul');
        list.className = 'missions-hud-list';

        missions.forEach((m, idx) => {
            const li = document.createElement('li');
            li.className = `missions-hud-item${m.completed ? ' completed' : ''}`;
            li.setAttribute('role', 'button');
            li.setAttribute('tabindex', '0');
            li.title = 'Κλικ για λεπτομέρειες αποστολής';

            const icon = m.completed ? '✔' : '✖';
            const hasPrefix = typeof m.title === 'string' && m.title.startsWith('Αποστολή');
            li.textContent = hasPrefix ? `${icon} ${m.title}` : `${icon} ${idx + 1}. ${m.title}`;

            li.addEventListener('click', () => openMissionsModal(true, m.id));
            li.addEventListener('keydown', (e) => {
                if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    openMissionsModal(true, m.id);
                }
            });

            list.appendChild(li);
        });

        panel.appendChild(header);
        panel.appendChild(list);
        slot.appendChild(panel);
    }

    function closeMissionsModal(backdrop) {
        focusedMissionId = null;
        if (backdrop) backdrop.remove();
        renderHud();
    }

    function buildModalContent(backdrop) {
        const roomId = getCurrentRoomId();
        const box = document.createElement('div');
        box.className = 'missions-modal-box';

        const closeBtn = document.createElement('button');
        closeBtn.type = 'button';
        closeBtn.className = 'missions-modal-close';
        closeBtn.setAttribute('aria-label', 'Κλείσιμο');
        closeBtn.textContent = '✕';
        closeBtn.addEventListener('click', () => closeMissionsModal(backdrop));

        const copy = getProtocolCopy(roomId);

        const title = document.createElement('h1');
        title.className = 'missions-modal-title';
        title.textContent = copy.title;

        const subtitle = document.createElement('p');
        subtitle.className = 'missions-modal-subtitle';
        subtitle.textContent = copy.subtitle;

        const list = document.createElement('ul');
        list.className = 'missions-modal-list';

        missions.forEach((m, idx) => {
            const li = document.createElement('li');
            const isHighlighted = focusedMissionId && m.id === focusedMissionId;
            li.className = `missions-modal-card${m.completed ? ' completed' : ''}${isHighlighted ? ' highlighted' : ''}`;

            const icon = m.completed ? '✔' : '•';
            const hasPrefix = typeof m.title === 'string' && m.title.startsWith('Αποστολή');
            const heading = hasPrefix
                ? `${icon} ${m.title}`
                : `${icon} Αποστολή ${idx + 1} — ${m.title}`;

            const h3 = document.createElement('h3');
            h3.textContent = heading;

            const p = document.createElement('p');
            p.textContent = m.description || '';

            li.appendChild(h3);
            li.appendChild(p);
            list.appendChild(li);
        });

        box.appendChild(closeBtn);
        box.appendChild(title);
        box.appendChild(subtitle);
        box.appendChild(list);
        return box;
    }

    async function openMissionsModal(forceReopen = false, missionId = null) {
        if (modalOpenedOnce && !forceReopen) return;
        modalOpenedOnce = true;
        focusedMissionId = missionId;

        if (missions.length === 0) {
            await fetchMissions();
        }

        // Προσάρτηση απευθείας στο document.body (όχι στο #modals-root)
        // ώστε το denonQrScanner.js να μην εισάγει QR code μέσα στο modal των αποστολών.
        const root = document.body;
        if (!root) return;

        const existing = document.getElementById('missions-modal-backdrop');
        if (existing) existing.remove();

        const backdrop = document.createElement('div');
        backdrop.id = 'missions-modal-backdrop';
        backdrop.className = 'missions-modal-backdrop';
        backdrop.addEventListener('click', (e) => {
            if (e.target === backdrop) {
                closeMissionsModal(backdrop);
            }
        });

        backdrop.appendChild(buildModalContent(backdrop));
        root.appendChild(backdrop);
    }

    function updateOpenModalIfAny() {
        const backdrop = document.getElementById('missions-modal-backdrop');
        if (!backdrop) return;
        backdrop.innerHTML = '';
        backdrop.appendChild(buildModalContent(backdrop));
    }

    function getMissionRoom(mission) {
        const explicit = Number(mission && mission.roomId);
        if (Number.isInteger(explicit) && explicit > 0) return explicit;
        const id = (mission && (mission.id || mission.missionId)) || '';
        if (id.startsWith('denon-')) return 3;
        if (id.startsWith('sully-')) return 2;
        if (id.startsWith('mission-')) return 1;
        return null;
    }

    function applyMissionUpdate(payload) {
        if (!payload) return;
        const roomId = getCurrentRoomId();
        const explicitRoom = Number(payload.roomId);
        if (Number.isInteger(explicitRoom) && explicitRoom > 0 && explicitRoom !== roomId) return;

        let changed = false;
        if (Array.isArray(payload.missions)) {
            const current = payload.missions.filter(mission =>
                getMissionRoom(mission) === roomId
                || (getMissionRoom(mission) === null
                    && missions.some(existing => existing.id === mission.id))
            );
            if (payload.missions.length > 0 && current.length === 0) return;
            if (payload.missions.length === 0 && explicitRoom !== roomId) return;
            changed = JSON.stringify(missions) !== JSON.stringify(current);
            missions = current;
        } else if (payload.mission && payload.mission.id) {
            if (getMissionRoom(payload.mission) !== null
                && getMissionRoom(payload.mission) !== roomId) return;
            const target = missions.find(m => m.id === payload.mission.id);
            if (target) {
                const completed = Boolean(payload.mission.completed);
                changed = target.completed !== completed;
                target.completed = completed;
            }
        } else if (payload.missionId) {
            const inferredRoom = getMissionRoom({ id: payload.missionId, roomId: payload.roomId });
            if (inferredRoom !== null && inferredRoom !== roomId) return;
            const target = missions.find(m => m.id === payload.missionId);
            if (target) {
                const completed = typeof payload.completed === 'boolean'
                    ? payload.completed
                    : true;
                changed = target.completed !== completed;
                target.completed = completed;
            }
        }
        if (!changed) return;
        // Η σελίδα συγχρονίζει και τον χάρτη από την κατάσταση του server.
        window.dispatchEvent(new CustomEvent('missions:updated', {
            detail: { roomId, missions: missions.map(mission => ({ ...mission })) }
        }));
        if (hudVisible) renderHud();
        updateOpenModalIfAny();
    }

    function queueDenonWrite(action) {
        denonWrites = denonWrites.then(action).catch(error => {
            console.error('Αποτυχία ενημέρωσης αποστολών Denon:', error);
        });
        return denonWrites;
    }

    function completeDenonMission(missionId) {
        if (getCurrentRoomId() !== 3 || denonResetPending) return;
        return queueDenonWrite(async () => {
            if (denonResetPending) return;
            const response = await fetch(
                `/api/missions/${encodeURIComponent(missionId)}/complete?roomId=3`,
                { method: 'POST', headers: getAuthHeaders() }
            );
            if (!response.ok) throw new Error(`Mission update HTTP ${response.status}`);
            const payload = await response.json();
            if (!denonResetPending) {
                ++newestFetch;
                applyMissionUpdate({ ...payload, roomId: 3 });
            }
        });
    }

    function resetDenonMissions() {
        if (getCurrentRoomId() !== 3 || denonResetPending) return;
        denonResetPending = true;
        ++missionEpoch;
        ++newestFetch;
        return queueDenonWrite(async () => {
            try {
                const response = await fetch('/api/missions/room3/reset', {
                    method: 'POST', headers: getAuthHeaders()
                });
                if (!response.ok) throw new Error(`Mission reset HTTP ${response.status}`);
                const data = await response.json();
                if (!Array.isArray(data)) throw new Error('Invalid mission reset response');
                applyMissionUpdate({ roomId: 3, missions: data });
            } finally {
                denonResetPending = false;
            }
        });
    }

    window.addEventListener('lasers:disabled', () => {
        completeDenonMission('denon-m1-lasers');
    });
    window.addEventListener('qr:all-found', () => {
        completeDenonMission('denon-m2-qr');
    });
    window.addEventListener('denon:escaped', () => {
        if (getCurrentRoomId() === 3 && !missions.some(m => m.id === 'denon-m3-escape' && m.completed)) {
            fetchMissions();
        }
    });
    window.addEventListener('denon:reset', resetDenonMissions);

    // Κλείσιμο modal με Escape σε όλα τα δωμάτια
    window.addEventListener('keydown', (e) => {
        if (e.key !== 'Escape') return;
        const backdrop = document.getElementById('missions-modal-backdrop');
        if (backdrop) {
            closeMissionsModal(backdrop);
        }
    });

    // 1. Άνοιγμα όταν χτυπήσει ο συναγερμός στο Δωμάτιο 1
    window.addEventListener('alarm:triggered', () => {
        openMissionsModal(false);
    });

    // Αρχική φόρτωση (μία φορά ανά δωμάτιο — οι επόμενες ενημερώσεις έρχονται από WebSocket)
    // Αρχική φόρτωση (μία φορά ανά δωμάτιο — οι επόμενες ενημερώσεις έρχονται από WebSocket)
    async function initializeMissionsHud() {
        const roomId = getCurrentRoomId();

        try {
            await fetch(`/api/progress/${roomId}/start`, {
                method: 'POST',
                headers: getAuthHeaders()
            });
        } catch (err) {
            console.warn('Αποτυχία καταγραφής έναρξης δωματίου:', err);
        }

        await fetchMissions();

        if (roomId >= 2) {
            openMissionsModal(false);
        } else {
            const startBtn = document.getElementById('start-btn');
            if (startBtn) {
                startBtn.addEventListener('click', () => openMissionsModal(false));
            }
        }
        if (roomId === 3 && window.denonLasersDisabled === true) {
            completeDenonMission('denon-m1-lasers');
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initializeMissionsHud, { once: true });
    } else {
        initializeMissionsHud();
    }

    // 2. Ζωντανή ενημέρωση αποκλειστικά από WebSocket (MISSION_UPDATED)
    window.addEventListener('ws:message', (e) => {
        const msg = e.detail;
        if (!msg || msg.type !== 'MISSION_UPDATED') return;
        if (getCurrentRoomId() !== 3 || !denonResetPending) {
            applyMissionUpdate(msg);
        }
    });

    // 3. Ζωντανή ενημέρωση από puzzle:solved
    window.addEventListener('puzzle:solved', (e) => {
        if (e.detail && e.detail.missionId) {
            applyMissionUpdate({
                missionId: e.detail.missionId,
                roomId: e.detail.roomId,
                completed: true
            });
        } else {
            fetchMissions();
        }
    });
})();