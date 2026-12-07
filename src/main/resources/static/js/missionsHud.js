(() => {
    let missions = [];
    let modalOpenedOnce = false;
    let hudVisible = false;
    let focusedMissionId = null;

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
                subtitle: 'Ολοκληρώστε τις τελικές αποστολές της Πτέρυγας Denon για να δραπετεύσετε από το μουσείο:'
            };
        }
        return {
            title: `🚨 ΠΡΩΤΟΚΟΛΛΟ ΑΣΦΑΛΕΙΑΣ — ΔΩΜΑΤΙΟ ${roomId}`,
            subtitle: 'Ολοκληρώστε τις αποστολές της αίθουσας για να ξεκλειδώσετε την έξοδο:'
        };
    }

    async function fetchMissions() {
        const roomId = getCurrentRoomId();
        try {
            const res = await fetch(`/api/missions?roomId=${roomId}`, {
                headers: getAuthHeaders()
            });
            if (!res.ok) return;
            const data = await res.json();
            if (Array.isArray(data)) {
                missions = data;
                if (hudVisible) renderHud();
                updateOpenModalIfAny();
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

        const root = document.getElementById('modals-root') || document.body;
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

    function applyMissionUpdate(payload) {
        if (!payload) return;
        if (Array.isArray(payload.missions)) {
            missions = payload.missions;
        } else if (payload.mission && payload.mission.id) {
            const target = missions.find(m => m.id === payload.mission.id);
            if (target) target.completed = Boolean(payload.mission.completed);
        } else if (payload.missionId) {
            const target = missions.find(m => m.id === payload.missionId);
            if (target) target.completed = true;
        }
        if (hudVisible) renderHud();
        updateOpenModalIfAny();
    }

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

    // Αρχικοποίηση ανά δωμάτιο
        document.addEventListener('DOMContentLoaded', async () => {
            const roomId = getCurrentRoomId();
            await fetchMissions();

            // Περιοδικός έλεγχος σε ΟΛΑ τα δωμάτια για ζωντανή ενημέρωση κόκκινο -> πράσινο
            setInterval(fetchMissions, 2000);

            if (roomId >= 2) {
                // Στα δωμάτια 2+ δεν υπάρχει cutscene συναγερμού — ανοίγουμε αμέσως το παράθυρο αποστολών
                openMissionsModal(false);
            } else {
                const startBtn = document.getElementById('start-btn');
                if (startBtn) {
                    startBtn.addEventListener('click', () => openMissionsModal(false));
                }
            }
        });

    // 2. Ζωντανή ενημέρωση από WebSocket Event Bus (αποστολές + Κοινό Ημερολόγιο)
    window.addEventListener('ws:message', (e) => {
        const msg = e.detail;
        if (!msg) return;
        if (msg.type === 'MISSION_UPDATED') {
            applyMissionUpdate(msg);
        } else if (msg.type === 'journal_state' || msg.type === 'JOURNAL_UPDATED') {
            fetchMissions();
        }
    });

    // 3. Ζωντανή ενημέρωση από puzzle:solved
    window.addEventListener('puzzle:solved', (e) => {
        if (e.detail && e.detail.missionId) {
            applyMissionUpdate({ missionId: e.detail.missionId });
        } else {
            fetchMissions();
        }
    });
})();