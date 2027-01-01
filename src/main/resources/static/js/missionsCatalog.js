(() => {
    'use strict';

    const HISTORY_ENDPOINT = '/api/progress/history';
    const SESSIONS_ENDPOINT = '/api/progress/sessions';

    const DEFAULT_ROOMS = [
        { roomId: 1, title: 'Πτέρυγα Richelieu', url: '/museum.html', totalSteps: 3 },
        { roomId: 2, title: 'Πτέρυγα Sully', url: '/sully.html', totalSteps: 3 },
        { roomId: 3, title: 'Πτέρυγα Denon', url: '/denon.html', totalSteps: 3 }
    ];

    const STATUS_META = {
        IN_PROGRESS: {
            label: 'Σε εξέλιξη',
            cardClass: 'mission-card--in-progress',
            badgeClass: 'mission-status-badge--in-progress'
        },
        COMPLETED: {
            label: 'Ολοκληρώθηκε',
            cardClass: 'mission-card--completed',
            badgeClass: 'mission-status-badge--completed'
        },
        PAUSED: {
            label: 'Παύση',
            cardClass: 'mission-card--paused',
            badgeClass: 'mission-status-badge--paused'
        },
        NOT_STARTED: {
            label: 'Παύση',
            cardClass: 'mission-card--paused',
            badgeClass: 'mission-status-badge--paused'
        }
    };

    let liveTimerId = null;
    let allEntries = [];
    let activeFilter = 'all';

    function readStorageToken(storage) {
        if (!storage) return '';
        const tokenKey =
            typeof API_CONFIG !== 'undefined' && API_CONFIG.STORAGE_KEYS && API_CONFIG.STORAGE_KEYS.TOKEN
                ? API_CONFIG.STORAGE_KEYS.TOKEN
                : 'jwtToken';
        return (
            storage.getItem(tokenKey) ||
            storage.getItem('jwtToken') ||
            storage.getItem('token') ||
            storage.getItem('jwt') ||
            storage.getItem('authToken') ||
            storage.getItem('accessToken') ||
            ''
        );
    }

    function getAuthHeaders(includeJsonContentType = false) {
        const token = readStorageToken(window.sessionStorage) || readStorageToken(window.localStorage);
        const headers = { Accept: 'application/json' };
        if (includeJsonContentType) {
            headers['Content-Type'] = 'application/json';
        }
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
        return hours > 0 ? `${hours}:${pad2(mins)}:${pad2(secs)}` : `${pad2(mins)}:${pad2(secs)}`;
    }

    function formatTimestamp(iso) {
        if (!iso || typeof iso !== 'string') return '—';
        const date = new Date(iso);
        if (Number.isNaN(date.getTime())) return '—';
        return date.toLocaleString('el-GR', {
            day: '2-digit',
            month: '2-digit',
            year: 'numeric',
            hour: '2-digit',
            minute: '2-digit'
        });
    }

    function normalizeEntry(raw) {
        const roomId = toNonNegativeInt(raw?.roomId, 1) || 1;
        const preset = DEFAULT_ROOMS.find(r => r.roomId === roomId) || DEFAULT_ROOMS[0];
        const totalSteps = toNonNegativeInt(raw?.totalSteps, preset.totalSteps);
        const completedSteps = Math.min(toNonNegativeInt(raw?.completedSteps, 0), totalSteps || 0);
        const rawStatus = typeof raw?.status === 'string' ? raw.status.trim().toUpperCase() : '';
        const status = STATUS_META[rawStatus] ? rawStatus : (completedSteps >= totalSteps && totalSteps > 0 ? 'COMPLETED' : 'IN_PROGRESS');

        const startedAt = typeof raw?.startedAt === 'string' && !Number.isNaN(Date.parse(raw.startedAt)) ? raw.startedAt : null;
        const lastActivityAt = typeof raw?.lastActivityAt === 'string' && !Number.isNaN(Date.parse(raw.lastActivityAt)) ? raw.lastActivityAt : null;
        const completedAt = typeof raw?.completedAt === 'string' && !Number.isNaN(Date.parse(raw.completedAt)) ? raw.completedAt : null;

        let durationSeconds = null;
        if (raw?.durationSeconds !== null && raw?.durationSeconds !== undefined) {
            const parsed = Number(raw.durationSeconds);
            if (Number.isFinite(parsed) && parsed >= 0) durationSeconds = parsed;
        } else if (status === 'COMPLETED' && startedAt && completedAt) {
            const diffSec = (Date.parse(completedAt) - Date.parse(startedAt)) / 1000;
            if (diffSec >= 0) durationSeconds = diffSec;
        }

        const sortKey = Date.parse(lastActivityAt || completedAt || startedAt || '') || 0;

        return {
            sessionId: typeof raw?.sessionId === 'string' ? raw.sessionId.trim() : '',
            roomId,
            title: typeof raw?.title === 'string' && raw.title.trim() ? raw.title.trim() : preset.title,
            url: resolveSafeUrl(raw?.url, roomId),
            status,
            completedSteps,
            totalSteps,
            journalEntriesCount: toNonNegativeInt(raw?.journalEntriesCount, 0),
            startedAt,
            lastActivityAt,
            completedAt,
            durationSeconds,
            lastNotePreview: typeof raw?.lastNotePreview === 'string' && raw.lastNotePreview.trim() ? raw.lastNotePreview.trim() : null,
            sortKey
        };
    }

    function stopLiveTimer() {
        if (liveTimerId !== null) {
            window.clearInterval(liveTimerId);
            liveTimerId = null;
        }
    }

    function computeTimeDisplay(entry) {
        if (entry.status === 'IN_PROGRESS' && entry.startedAt && entry.durationSeconds === null) {
            const elapsedSec = Math.max(0, (Date.now() - Date.parse(entry.startedAt)) / 1000);
            return formatDuration(elapsedSec) || '—';
        }
        return entry.durationSeconds !== null ? (formatDuration(entry.durationSeconds) || '—') : '—';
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

    function createMetaRow(label, value) {
        const row = document.createElement('div');
        row.className = 'mission-meta-row';
        const dt = document.createElement('dt');
        dt.textContent = label;
        const dd = document.createElement('dd');
        dd.textContent = value;
        row.append(dt, dd);
        return row;
    }

    function renderSummary(entries) {
        const summaryEl = document.getElementById('catalog-summary');
        if (!summaryEl) return;
        const activeCount = entries.filter(e => e.status === 'IN_PROGRESS').length;
        const journalCount = entries.reduce((sum, e) => sum + e.journalEntriesCount, 0);

        document.getElementById('summary-total').textContent = String(entries.length);
        document.getElementById('summary-active').textContent = String(activeCount);
        document.getElementById('summary-journal').textContent = String(journalCount);
        summaryEl.hidden = false;
    }

    async function handleResume(entry, triggerBtn) {
        if (!entry.sessionId) {
            showNotice('Λείπει το αναγνωριστικό συνεδρίας (sessionId) για συνέχεια.', true);
            return;
        }
        hideNotice();
        if (triggerBtn) triggerBtn.disabled = true;

        try {
            const response = await fetch(`${SESSIONS_ENDPOINT}/${encodeURIComponent(entry.sessionId)}/resume`, {
                method: 'POST',
                headers: getAuthHeaders()
            });
            if (!response.ok) {
                throw new Error(`HTTP ${response.status}`);
            }
            const data = await response.json();
            window.location.href = resolveSafeUrl(data?.url || entry.url, entry.roomId);
        } catch (err) {
            showNotice(`Αποτυχία συνέχισης της συνεδρίας ${entry.sessionId} (${err.message || 'Σφάλμα δικτύου'}).`, true);
            if (triggerBtn) triggerBtn.disabled = false;
        }
    }

    async function handleCreateNewSession() {
        const select = document.getElementById('catalog-new-room-select');
        const newBtn = document.getElementById('catalog-new-btn');
        const roomId = select ? toNonNegativeInt(select.value, 1) || 1 : 1;

        hideNotice();
        if (newBtn) newBtn.disabled = true;

        try {
            const response = await fetch(SESSIONS_ENDPOINT, {
                method: 'POST',
                headers: getAuthHeaders(true),
                body: JSON.stringify({ roomId })
            });
            if (!response.ok) {
                throw new Error(`HTTP ${response.status}`);
            }
            const data = await response.json();
            window.location.href = resolveSafeUrl(data?.url, roomId);
        } catch (err) {
            showNotice(`Αποτυχία δημιουργίας νέας αποστολής (${err.message || 'Σφάλμα δικτύου'}).`, true);
            if (newBtn) newBtn.disabled = false;
        }
    }

    function renderHistory() {
        stopLiveTimer();

        const grid = document.getElementById('catalog-grid');
        if (!grid) return;
        grid.replaceChildren();

        renderSummary(allEntries);

        const filtered = activeFilter === 'all'
            ? allEntries
            : allEntries.filter(e => String(e.roomId) === activeFilter);

        const sorted = [...filtered].sort((a, b) => b.sortKey - a.sortKey);

        if (!sorted.length) {
            const empty = document.createElement('div');
            empty.className = 'catalog-state catalog-empty';
            empty.textContent = allEntries.length === 0
                ? 'Δεν υπάρχουν καταχωρήσεις ιστορικού ακόμα. Ξεκίνα μια νέα αποστολή.'
                : 'Δεν βρέθηκαν καταχωρήσεις για αυτή την πτέρυγα.';
            grid.appendChild(empty);
            return;
        }

        const liveNodes = [];

        for (const entry of sorted) {
            const meta = STATUS_META[entry.status] || STATUS_META.IN_PROGRESS;
            const percent = entry.totalSteps > 0
                ? Math.round((entry.completedSteps / entry.totalSteps) * 100)
                : 0;

            const card = document.createElement('article');
            card.className = `mission-card ${meta.cardClass}`;
            card.tabIndex = 0;
            card.setAttribute('role', 'button');
            card.setAttribute('aria-label', `Συνέχιση από ${entry.title}, ${formatTimestamp(entry.lastActivityAt || entry.startedAt)}`);

            const top = document.createElement('div');
            top.className = 'mission-card-top';

            const timestampEl = document.createElement('time');
            timestampEl.className = 'mission-timestamp';
            timestampEl.textContent = formatTimestamp(entry.lastActivityAt || entry.completedAt || entry.startedAt);

            const badge = document.createElement('span');
            badge.className = `mission-status-badge ${meta.badgeClass}`;
            badge.textContent = meta.label;

            top.append(timestampEl, badge);

            const headingWrap = document.createElement('div');
            headingWrap.className = 'mission-heading-wrap';

            const title = document.createElement('h2');
            title.className = 'mission-card-title';
            title.textContent = entry.title;

            const sessionTag = document.createElement('span');
            sessionTag.className = 'mission-session-tag';
            sessionTag.textContent = entry.sessionId ? `#${entry.sessionId}` : `Δωμάτιο ${entry.roomId}`;

            headingWrap.append(title, sessionTag);

            const progressBlock = document.createElement('div');
            progressBlock.className = 'mission-progress-block';

            const progressLabel = document.createElement('div');
            progressLabel.className = 'mission-progress-label';

            const stepsText = document.createElement('span');
            stepsText.textContent = `Πρόοδος: ${entry.completedSteps} / ${entry.totalSteps} στάδια`;

            const percentText = document.createElement('strong');
            percentText.textContent = `${percent}%`;

            progressLabel.append(stepsText, percentText);

            const track = document.createElement('div');
            track.className = 'mission-progress-track';
            track.setAttribute('role', 'progressbar');
            track.setAttribute('aria-valuemin', '0');
            track.setAttribute('aria-valuemax', String(entry.totalSteps || 1));
            track.setAttribute('aria-valuenow', String(entry.completedSteps));

            const fill = document.createElement('div');
            fill.className = 'mission-progress-fill';
            fill.style.width = `${Math.min(100, Math.max(0, percent))}%`;
            track.appendChild(fill);

            progressBlock.append(progressLabel, track);

            const metaList = document.createElement('dl');
            metaList.className = 'mission-meta';
            metaList.appendChild(createMetaRow('Διάρκεια', computeTimeDisplay(entry)));
            if (entry.status === 'IN_PROGRESS' && entry.startedAt && entry.durationSeconds === null) {
                liveNodes.push({ entry, valueEl: metaList.lastElementChild.querySelector('dd') });
            }
            metaList.appendChild(createMetaRow('Ημερολόγιο', `${entry.journalEntriesCount} καταχωρήσεις`));
            if (entry.lastNotePreview) {
                metaList.appendChild(createMetaRow('Τελευταία σημείωση', entry.lastNotePreview));
            }

            const footer = document.createElement('div');
            footer.className = 'mission-card-footer';

            const resumeBtn = document.createElement('button');
            resumeBtn.type = 'button';
            resumeBtn.className = 'catalog-btn catalog-btn--resume';
            resumeBtn.textContent = 'Συνέχιση από εδώ →';

            resumeBtn.addEventListener('click', (e) => {
                e.stopPropagation();
                handleResume(entry, resumeBtn);
            });

            card.addEventListener('click', () => handleResume(entry, resumeBtn));
            card.addEventListener('keydown', (e) => {
                if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    handleResume(entry, resumeBtn);
                }
            });

            footer.appendChild(resumeBtn);
            card.append(top, headingWrap, progressBlock, metaList, footer);
            grid.appendChild(card);
        }

        if (liveNodes.length > 0) {
            liveTimerId = window.setInterval(() => {
                for (const item of liveNodes) {
                    item.valueEl.textContent = computeTimeDisplay(item.entry);
                }
            }, 1000);
        }
    }

    async function loadHistory() {
        const loadingEl = document.getElementById('catalog-loading');
        const refreshBtn = document.getElementById('catalog-refresh-btn');

        if (loadingEl) loadingEl.hidden = false;
        if (refreshBtn) refreshBtn.disabled = true;
        hideNotice();

        try {
            const response = await fetch(HISTORY_ENDPOINT, {
                method: 'GET',
                headers: getAuthHeaders()
            });

            if (response.status === 401 || response.status === 403) {
                allEntries = [];
                renderHistory();
                showNotice('Απαιτείται σύνδεση για την ανάκτηση του ιστορικού αποστολών.', true);
                return;
            }

            if (!response.ok) {
                throw new Error(`HTTP ${response.status}`);
            }

            const payload = await response.json();
            if (!Array.isArray(payload?.entries)) {
                throw new Error('Μη έγκυρη μορφή απόκρισης ιστορικού.');
            }

            updateTeamBadge(payload.teamId);
            allEntries = payload.entries.map(normalizeEntry);
            renderHistory();
        } catch (err) {
            allEntries = [];
            updateTeamBadge(null);
            renderHistory();
            showNotice(`Δεν ήταν δυνατή η φόρτωση του ιστορικού αποστολών (${err.message || 'Σφάλμα δικτύου'}).`, true);
        } finally {
            if (loadingEl) loadingEl.hidden = true;
            if (refreshBtn) refreshBtn.disabled = false;
        }
    }

    function bindFilters() {
        const filters = document.getElementById('catalog-filters');
        if (!filters) return;
        filters.addEventListener('click', (e) => {
            const btn = e.target.closest('.filter-chip');
            if (!btn) return;
            activeFilter = btn.dataset.room || 'all';
            filters.querySelectorAll('.filter-chip').forEach(chip => {
                chip.classList.toggle('filter-chip--active', chip === btn);
            });
            renderHistory();
        });
    }

    function init() {
        const refreshBtn = document.getElementById('catalog-refresh-btn');
        const newBtn = document.getElementById('catalog-new-btn');
        if (refreshBtn) refreshBtn.addEventListener('click', loadHistory);
        if (newBtn) newBtn.addEventListener('click', handleCreateNewSession);
        bindFilters();
        window.addEventListener('pagehide', stopLiveTimer);
        loadHistory();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init, { once: true });
    } else {
        init();
    }
})();