(() => {
    'use strict';

    const PROGRESS_ENDPOINT = '/api/progress';
    const DEFAULT_ROOMS = [
        { roomId: 1, title: 'Πτέρυγα Richelieu', url: '/museum.html', totalSteps: 3 },
        { roomId: 2, title: 'Πτέρυγα Sully', url: '/sully.html', totalSteps: 3 },
        { roomId: 3, title: 'Πτέρυγα Denon', url: '/denon.html', totalSteps: 3 }
    ];

    const STATUS_META = {
        NOT_STARTED: {
            label: 'Δεν ξεκίνησε',
            buttonLabel: 'Έναρξη',
            cardClass: 'mission-card--not-started',
            badgeClass: 'mission-status-badge--not-started',
            btnClass: 'catalog-btn--start'
        },
        IN_PROGRESS: {
            label: 'Σε εξέλιξη',
            buttonLabel: 'Συνέχιση',
            cardClass: 'mission-card--in-progress',
            badgeClass: 'mission-status-badge--in-progress',
            btnClass: 'catalog-btn--continue'
        },
        COMPLETED: {
            label: 'Ολοκληρώθηκε',
            buttonLabel: 'Ολοκληρώθηκε (Προβολή)',
            cardClass: 'mission-card--completed',
            badgeClass: 'mission-status-badge--completed',
            btnClass: 'catalog-btn--completed'
        }
    };

    let liveTimerId = null;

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
            localStorage.getItem('authToken') ||
            localStorage.getItem('accessToken') ||
            '';
        const headers = { Accept: 'application/json' };
        if (token && token.trim()) {
            headers.Authorization = `Bearer ${token.trim()}`;
        }
        return headers;
    }

    function resolveSafeUrl(rawUrl, roomId) {
        const fallback = DEFAULT_ROOMS.find(r => r.roomId === roomId)?.url || '/lobby.html';
        if (typeof rawUrl !== 'string') return fallback;
        const trimmed = rawUrl.trim();
        if (/^\/[a-zA-Z0-9/_-]+\.html(\?[a-zA-Z0-9=&_%-]+)?$/.test(trimmed)) {
            return trimmed;
        }
        if (/^[a-zA-Z0-9_-]+\.html(\?[a-zA-Z0-9=&_%-]+)?$/.test(trimmed)) {
            return `/${trimmed}`;
        }
        return fallback;
    }

    function toNonNegativeInt(value, fallback = 0) {
        const num = Number(value);
        if (!Number.isFinite(num) || num < 0) return fallback;
        return Math.floor(num);
    }

    function pad2(n) {
        return String(n).padStart(2, '0');
    }

    function formatDuration(seconds) {
        if (!Number.isFinite(seconds) || seconds < 0) return null;
        const total = Math.floor(seconds);
        const hours = Math.floor(total / 3600);
        const mins = Math.floor((total % 3600) / 60);
        const secs = total % 60;
        if (hours > 0) {
            return `${hours}:${pad2(mins)}:${pad2(secs)}`;
        }
        return `${pad2(mins)}:${pad2(secs)}`;
    }

    function formatTimestamp(iso) {
        if (!iso || typeof iso !== 'string') return null;
        const date = new Date(iso);
        if (Number.isNaN(date.getTime())) return null;
        return date.toLocaleString('el-GR', {
            day: '2-digit',
            month: '2-digit',
            year: 'numeric',
            hour: '2-digit',
            minute: '2-digit'
        });
    }

    function normalizeStatus(rawStatus, completedSteps, totalSteps) {
        if (typeof rawStatus === 'string') {
            const upper = rawStatus.trim().toUpperCase();
            if (STATUS_META[upper]) return upper;
        }
        if (totalSteps > 0 && completedSteps >= totalSteps) return 'COMPLETED';
        if (completedSteps > 0) return 'IN_PROGRESS';
        return 'NOT_STARTED';
    }

    function normalizeMission(entry, index) {
        const defaultRoom = DEFAULT_ROOMS[index] || {
            roomId: index + 1,
            title: `Δωμάτιο ${index + 1}`,
            url: '/lobby.html',
            totalSteps: 3
        };
        const roomId = toNonNegativeInt(entry?.roomId, defaultRoom.roomId) || defaultRoom.roomId;
        const preset = DEFAULT_ROOMS.find(r => r.roomId === roomId) || defaultRoom;

        const totalSteps = toNonNegativeInt(entry?.totalSteps, preset.totalSteps);
        const rawCompleted = toNonNegativeInt(entry?.completedSteps, 0);
        const completedSteps = totalSteps > 0 ? Math.min(rawCompleted, totalSteps) : rawCompleted;
        const journalEntriesCount = toNonNegativeInt(entry?.journalEntriesCount, 0);
        const status = normalizeStatus(entry?.status, completedSteps, totalSteps);

        const startedAt = typeof entry?.startedAt === 'string' && !Number.isNaN(Date.parse(entry.startedAt))
            ? entry.startedAt
            : null;
        const completedAt = typeof entry?.completedAt === 'string' && !Number.isNaN(Date.parse(entry.completedAt))
            ? entry.completedAt
            : null;

        let durationSeconds = null;
        if (entry?.durationSeconds !== null && entry?.durationSeconds !== undefined) {
            const parsed = Number(entry.durationSeconds);
            if (Number.isFinite(parsed) && parsed >= 0) {
                durationSeconds = parsed;
            }
        } else if (status === 'COMPLETED' && startedAt && completedAt) {
            const diffSec = (Date.parse(completedAt) - Date.parse(startedAt)) / 1000;
            if (diffSec >= 0) durationSeconds = diffSec;
        }

        return {
            roomId,
            title: typeof entry?.title === 'string' && entry.title.trim() ? entry.title.trim() : preset.title,
            url: resolveSafeUrl(entry?.url, roomId),
            status,
            completedSteps,
            totalSteps,
            journalEntriesCount,
            startedAt,
            completedAt,
            durationSeconds
        };
    }

    function stopLiveTimer() {
        if (liveTimerId !== null) {
            window.clearInterval(liveTimerId);
            liveTimerId = null;
        }
    }

    function computeTimeDisplay(mission) {
        if (mission.durationSeconds !== null) {
            const formatted = formatDuration(mission.durationSeconds);
            return formatted ? formatted : '—';
        }
        if (mission.status === 'IN_PROGRESS' && mission.startedAt) {
            const elapsedSec = Math.max(0, (Date.now() - Date.parse(mission.startedAt)) / 1000);
            const formatted = formatDuration(elapsedSec);
            return formatted ? `Σε εξέλιξη (${formatted})` : 'Σε εξέλιξη';
        }
        return '—';
    }

    function createMetaRow(label, value, valueClass = '') {
        const row = document.createElement('div');
        row.className = 'mission-meta-row';

        const dt = document.createElement('dt');
        dt.textContent = label;

        const dd = document.createElement('dd');
        if (valueClass) dd.className = valueClass;
        dd.textContent = value;

        row.append(dt, dd);
        return row;
    }

    function renderSummary(missions, summaryEl) {
        const completedRooms = missions.filter(m => m.status === 'COMPLETED').length;
        const completedSteps = missions.reduce((sum, m) => sum + m.completedSteps, 0);
        const totalSteps = missions.reduce((sum, m) => sum + m.totalSteps, 0);
        const totalJournal = missions.reduce((sum, m) => sum + m.journalEntriesCount, 0);

        document.getElementById('summary-rooms').textContent = `${completedRooms} / ${missions.length}`;
        document.getElementById('summary-steps').textContent = `${completedSteps} / ${totalSteps}`;
        document.getElementById('summary-journal').textContent = String(totalJournal);
        summaryEl.hidden = false;
    }

    function renderMissions(missions) {
        stopLiveTimer();

        const grid = document.getElementById('catalog-grid');
        const summaryEl = document.getElementById('catalog-summary');
        if (!grid) return;

        grid.replaceChildren();

        if (!missions.length) {
            summaryEl.hidden = true;
            const empty = document.createElement('div');
            empty.className = 'catalog-state';
            empty.textContent = 'Δεν υπάρχουν διαθέσιμες αποστολές αυτή τη στιγμή.';
            grid.appendChild(empty);
            return;
        }

        renderSummary(missions, summaryEl);

        const sorted = [...missions].sort((a, b) => a.roomId - b.roomId);
        const liveNodes = [];

        for (const mission of sorted) {
            const meta = STATUS_META[mission.status] || STATUS_META.NOT_STARTED;
            const percent = mission.totalSteps > 0
                ? Math.round((mission.completedSteps / mission.totalSteps) * 100)
                : 0;

            const card = document.createElement('article');
            card.className = `mission-card ${meta.cardClass}`;

            const top = document.createElement('div');
            top.className = 'mission-card-top';

            const roomTag = document.createElement('span');
            roomTag.className = 'mission-room-tag';
            roomTag.textContent = `Δωμάτιο ${mission.roomId}`;

            const badge = document.createElement('span');
            badge.className = `mission-status-badge ${meta.badgeClass}`;
            badge.textContent = meta.label;

            top.append(roomTag, badge);

            const title = document.createElement('h2');
            title.className = 'mission-card-title';
            title.textContent = mission.title;

            const progressBlock = document.createElement('div');
            progressBlock.className = 'mission-progress-block';

            const progressLabel = document.createElement('div');
            progressLabel.className = 'mission-progress-label';

            const stepsText = document.createElement('span');
            stepsText.textContent = `Πρόοδος: ${mission.completedSteps} / ${mission.totalSteps} στάδια`;

            const percentText = document.createElement('strong');
            percentText.textContent = `${percent}%`;

            progressLabel.append(stepsText, percentText);

            const track = document.createElement('div');
            track.className = 'mission-progress-track';
            track.setAttribute('role', 'progressbar');
            track.setAttribute('aria-label', `Πρόοδος ${mission.title}`);
            track.setAttribute('aria-valuemin', '0');
            track.setAttribute('aria-valuemax', String(mission.totalSteps || 1));
            track.setAttribute('aria-valuenow', String(mission.completedSteps));

            const fill = document.createElement('div');
            fill.className = 'mission-progress-fill';
            fill.style.width = `${Math.min(100, Math.max(0, percent))}%`;
            track.appendChild(fill);

            progressBlock.append(progressLabel, track);

            const metaList = document.createElement('dl');
            metaList.className = 'mission-meta';

            metaList.appendChild(
                createMetaRow('Κοινό Ημερολόγιο', `${mission.journalEntriesCount} στοιχεία`)
            );

            const timeLabel = mission.status === 'COMPLETED' ? 'Χρόνος ολοκλήρωσης' : 'Χρόνος';
            const timeRow = createMetaRow(timeLabel, computeTimeDisplay(mission));
            if (mission.status === 'IN_PROGRESS' && mission.startedAt && mission.durationSeconds === null) {
                const valueEl = timeRow.querySelector('dd');
                liveNodes.push({ mission, valueEl });
            }
            metaList.appendChild(timeRow);

            const formattedCompletedAt = formatTimestamp(mission.completedAt);
            const formattedStartedAt = formatTimestamp(mission.startedAt);
            if (formattedCompletedAt) {
                metaList.appendChild(createMetaRow('Ολοκληρώθηκε', formattedCompletedAt));
            } else if (formattedStartedAt) {
                metaList.appendChild(createMetaRow('Έναρξη', formattedStartedAt));
            }

            const footer = document.createElement('div');
            footer.className = 'mission-card-footer';

            const actionLink = document.createElement('a');
            actionLink.className = `catalog-btn catalog-btn--block ${meta.btnClass}`;
            actionLink.href = mission.url;
            actionLink.textContent = meta.buttonLabel;

            if (mission.status === 'NOT_STARTED') {
                actionLink.addEventListener('click', async (e) => {
                    e.preventDefault();
                    try {
                        await fetch(`${PROGRESS_ENDPOINT}/${mission.roomId}/start`, {
                            method: 'POST',
                            headers: getAuthHeaders()
                        });
                    } catch (_) {
                        // Η μετάβαση συνεχίζεται κανονικά και το missionsHud.js ξαναπροσπαθεί το /start
                    }
                    window.location.href = mission.url;
                });
            }



            footer.appendChild(actionLink);
            card.append(top, title, progressBlock, metaList, footer);
            grid.appendChild(card);
        }

        // Τοπική ενημέρωση δευτερολέπτων μόνο για ενεργές αποστολές (χωρίς polling στο backend)
        if (liveNodes.length > 0) {
            liveTimerId = window.setInterval(() => {
                for (const item of liveNodes) {
                    item.valueEl.textContent = computeTimeDisplay(item.mission);
                }
            }, 1000);
        }
    }

    async function fetchFallbackMissions() {
        const headers = getAuthHeaders();
        const settled = await Promise.allSettled(
            DEFAULT_ROOMS.map(async (room) => {
                const res = await fetch(`/api/missions?roomId=${room.roomId}`, { headers });
                if (!res.ok) throw new Error(`HTTP ${res.status}`);
                const data = await res.json();
                if (!Array.isArray(data)) throw new Error('Invalid missions array');
                const totalSteps = data.length;
                const completedSteps = data.filter(m => m && m.completed).length;
                return normalizeMission({
                    roomId: room.roomId,
                    title: room.title,
                    url: room.url,
                    completedSteps,
                    totalSteps,
                    journalEntriesCount: 0,
                    startedAt: null,
                    completedAt: null,
                    durationSeconds: null
                }, room.roomId - 1);
            })
        );

        let usedLiveFallback = false;
        const missions = settled.map((result, idx) => {
            if (result.status === 'fulfilled') {
                usedLiveFallback = true;
                return result.value;
            }
            return normalizeMission(DEFAULT_ROOMS[idx], idx);
        });

        return { missions, usedLiveFallback };
    }

    function showNotice(message, isError = false) {
        const noticeEl = document.getElementById('catalog-notice');
        if (!noticeEl) return;
        noticeEl.textContent = message;
        noticeEl.className = isError ? 'catalog-notice catalog-notice--error' : 'catalog-notice';
        noticeEl.hidden = false;
    }

    function hideNotice() {
        const noticeEl = document.getElementById('catalog-notice');
        if (!noticeEl) return;
        noticeEl.hidden = true;
        noticeEl.textContent = '';
    }

    function updateTeamBadge(teamId) {
        const badge = document.getElementById('catalog-team-badge');
        if (!badge) return;
        if (typeof teamId === 'string' && teamId.trim()) {
            badge.textContent = `Ομάδα: ${teamId.trim()}`;
            badge.hidden = false;
        } else {
            badge.hidden = true;
        }
    }

    async function loadCatalog() {
        const loadingEl = document.getElementById('catalog-loading');
        const refreshBtn = document.getElementById('catalog-refresh-btn');

        if (loadingEl) loadingEl.hidden = false;
        if (refreshBtn) refreshBtn.disabled = true;
        hideNotice();

        try {
            const response = await fetch(PROGRESS_ENDPOINT, {
                method: 'GET',
                headers: getAuthHeaders()
            });

            if (response.status === 401 || response.status === 403) {
                const { missions } = await fetchFallbackMissions();
                updateTeamBadge(null);
                renderMissions(missions);
                showNotice('Απαιτείται σύνδεση για την ανάκτηση της αποθηκευμένης προόδου της ομάδας.', true);
                return;
            }

            if (!response.ok) {
                throw new Error(`HTTP_${response.status}`);
            }

            const payload = await response.json();
            const rawList = Array.isArray(payload?.missions) ? payload.missions : null;
            if (!rawList) {
                throw new Error('INVALID_PROGRESS_PAYLOAD');
            }

            updateTeamBadge(payload.teamId);
            const normalized = rawList.map((entry, idx) => normalizeMission(entry, idx));
            renderMissions(normalized);
        } catch (err) {
            const { missions, usedLiveFallback } = await fetchFallbackMissions();
            updateTeamBadge(null);
            renderMissions(missions);

            if (err && err.message === 'HTTP_404') {
                showNotice(
                    usedLiveFallback
                        ? 'Η υπηρεσία αποθηκευμένης προόδου (/api/progress) δεν είναι ακόμα διαθέσιμη. Προβάλλονται προσωρινά τα τρέχοντα στάδια από τα δωμάτια.'
                        : 'Η υπηρεσία αποθηκευμένης προόδου (/api/progress) δεν είναι ακόμα διαθέσιμη. Προβάλλονται οι διαθέσιμες αποστολές χωρίς αποθηκευμένους χρόνους.',
                    false
                );
            } else {
                showNotice(
                    'Δεν ήταν δυνατή η φόρτωση της αποθηκευμένης προόδου (/api/progress). Εμφανίζεται προσωρινή προβολή των αποστολών.',
                    true
                );
            }
        } finally {
            if (loadingEl) loadingEl.hidden = true;
            if (refreshBtn) refreshBtn.disabled = false;
        }
    }

    function init() {
        const refreshBtn = document.getElementById('catalog-refresh-btn');
        if (refreshBtn) {
            refreshBtn.addEventListener('click', loadCatalog);
        }
        window.addEventListener('pagehide', stopLiveTimer);
        loadCatalog();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init, { once: true });
    } else {
        init();
    }
})();